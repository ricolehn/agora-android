package org.agora.app

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.agora.app.data.AiFileLimits
import org.agora.app.data.AiStatus
import org.agora.app.data.local.ThemeMode
import org.agora.app.data.model.User
import org.agora.app.ui.ai.AiChatScreen
import org.agora.app.ui.ai.AiChatViewModel
import org.agora.app.ui.ai.conversationTime
import org.agora.app.ui.components.ProvideAppLocals
import org.agora.app.ui.theme.AgoraTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The AI chat with a server that keeps the conversations and reads files (DRAGON BONE CATACOMBS): pictures, photos and
 * PDFs go along with a question, a failed one comes back whole, and earlier conversations are listed, opened, gone on
 * with and deleted. Servers of earlier versions: [AiChatTest].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
class AiConversationsTest {
    @get:Rule val compose = createComposeRule()

    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val server = FakeServer()
    private val container by lazy {
        AppContainer(context).apply {
            api.baseUrl = server.base
            api.token = "token"
        }
    }
    private val pickers = Pickers()

    /** The pickers of the system: they give back what [picked] holds, the camera writes a photo. */
    private inner class Pickers : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry get() = this
        var picked: List<Uri> = emptyList()
        var most = 0
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            if (contract is ActivityResultContracts.TakePicture) {
                context.contentResolver.openOutputStream(input as Uri)!!.use { picture(1200, 1600).compress(Bitmap.CompressFormat.JPEG, 90, it) }
                dispatchResult(requestCode, true)
                return
            }
            (input as? PickVisualMediaRequest)?.let { most = it.maxItems }
            dispatchResult(requestCode, picked)
        }
    }

    private fun picture(width: Int, height: Int): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 180, 150)) }

    private fun pictureFile(name: String): Uri = Uri.fromFile(File(context.cacheDir, name).apply {
        outputStream().use { picture(400, 300).compress(Bitmap.CompressFormat.PNG, 100, it) }
    })

    private fun pdfFile(name: String, bytes: Int = 2_000): Uri =
        Uri.fromFile(File(context.cacheDir, name).apply { writeBytes("%PDF-1.4".toByteArray() + ByteArray(bytes)) })

    private fun stream(vararg events: String, end: Boolean = true) =
        events.joinToString("") { "data: $it\n\n" } + if (end) "data: [DONE]\n\n" else ""

    private fun answered(id: String = "c1", title: String = "What is this?", text: String = "A receipt over **12 €**.") =
        stream("""{"content":"$text"}""", """{"conversation":{"id":"$id","title":"$title","updatedAt":"2026-12-30T10:00:00.000Z"}}""")

    @Before
    fun setUp() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, true)
        server.on("GET", "/api/ai/conversations") { 200 to """{"conversations":[],"more":false}""" }
        server.on("POST", "/api/ai/files") {
            val name = Regex("filename=\"(.*?)\"").find(server.calls("POST", "/api/ai/files").last().body)!!.groupValues[1]
            200 to """{"id":"${name.substringBefore('.')}","name":"$name","type":"${if (name.endsWith(".pdf")) "application/pdf" else "image/jpeg"}","size":1000}"""
        }
        server.on("POST", "/api/ai/chat") { 200 to answered() }
        can(AiFileLimits(images = true, pdf = true))
    }

    @After
    fun tearDown() = server.close()

    /** What the assistant of the server can do. */
    private fun can(files: AiFileLimits?, conversations: Boolean = true) =
        container.store.updateData { it.copy(ai = AiStatus(enabled = true, conversations = conversations, files = files)) }

    private fun open(show: (@Composable () -> Unit) -> Unit = { compose.setContent(it) }) = show {
        AgoraTheme(ThemeMode.LIGHT) {
            ProvideAppLocals(container, SnackbarHostState()) {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickers) {
                    AiChatScreen(User(uid = "u1", firstName = "Anna", canAccessAi = true), PaddingValues())
                }
            }
        }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun count(matcher: SemanticsMatcher) = compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size
    /** Lets the app go on until [condition] holds. */
    private fun until(condition: () -> Boolean) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }
    private fun waitFor(matcher: SemanticsMatcher, times: Int = 1) = until { count(matcher) == times }
    private fun waitForText(text: String) = until { count(hasText(text, substring = true)) > 0 }
    private fun tap(label: Int) = compose.onNodeWithContentDescription(text(label)).performClick()
    private fun tapText(label: Int) = compose.onNodeWithText(text(label)).performClick()
    private val send get() = compose.onNodeWithContentDescription(text(R.string.send))
    private val typed get() = compose.onNode(hasSetTextAction()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    private fun ask(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        send.performClick()
    }

    private fun questions() = server.calls("POST", "/api/ai/chat").map { call ->
        val question = call.json()
        val message = question["message"]!!.jsonObject
        Triple(
            question["conversation"].takeUnless { it is JsonNull }?.jsonPrimitive?.content,
            message["content"]!!.jsonPrimitive.content,
            message["files"]!!.jsonArray.map { it.jsonPrimitive.content }
        )
    }

    private val uploads get() = server.calls("POST", "/api/ai/files").size

    /** Attaches [files] of the gallery and waits until all of them (or as many as [arrive]) have reached the server. */
    private fun attach(vararg files: Uri, arrive: Int = files.size) {
        pickers.picked = files.toList()
        val before = uploads
        tap(R.string.ai_attach)
        tapText(R.string.ai_attach_gallery)
        until { uploads >= before + arrive }
        waitForUploads()
    }

    /** No ring turns around a ✕ any more. */
    private fun waitForUploads() = waitFor(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), times = 0)

    @Test
    fun `a question goes out with its pictures - the next one into the same conversation`() {
        open()
        send.assertIsNotEnabled()
        attach(pictureFile("bon.png"), pictureFile("bon2.png"))
        // The gallery may give back as many as there is room for
        assertEquals(5, pickers.most)
        val sent = server.calls("POST", "/api/ai/files").map { it.body }
        assertTrue(sent.all { it.contains("Content-Type: image/jpeg") && it.contains("JFIF") })
        waitFor(hasContentDescription(text(R.string.ai_file_remove, "bon.jpg")))

        ask("What is this?")
        waitForText("A receipt over")
        // The files are in the chat now, the row above the text is empty
        assertEquals(0, count(hasContentDescription(text(R.string.ai_file_remove, "bon.jpg"))))
        waitFor(hasContentDescription("bon.jpg"))
        ask("And now?")
        until { questions().size == 2 }
        assertEquals(listOf(Triple(null, "What is this?", listOf("bon", "bon2")), Triple("c1", "And now?", emptyList<String>())), questions())
    }

    @Test
    fun `a photo and a PDF go along without a word`() {
        open()
        tap(R.string.ai_attach)
        tapText(R.string.ai_attach_camera)
        waitFor(hasContentDescription(text(R.string.ai_file_remove, text(R.string.ai_photo_name) + ".jpg")))
        until { uploads == 1 }
        // The app keeps no copy of the photo
        until { File(context.cacheDir, "media/ai").walk().none { it.isFile } }
        pickers.picked = listOf(pdfFile("Rechnung.pdf"))
        tap(R.string.ai_attach)
        tapText(R.string.ai_attach_document)
        // The sign beside the name says that it is a PDF
        waitForText("Rechnung")
        assertEquals(0, count(hasText("Rechnung.pdf")))
        until { uploads == 2 }
        waitForUploads()
        assertTrue(server.calls("POST", "/api/ai/files").last().body.contains("Content-Type: application/pdf"))

        send.assertIsEnabled().performClick()
        waitForText("A receipt over")
        assertEquals(listOf(Triple(null, "", listOf(text(R.string.ai_photo_name), "Rechnung"))), questions())
    }

    @Test
    fun `a file is taken off again and the server forgets it`() {
        server.on("DELETE", "/api/ai/files/bon") { 200 to """{"success":true}""" }
        open()
        attach(pictureFile("bon.png"))
        compose.onNodeWithContentDescription(text(R.string.ai_file_remove, "bon.jpg")).performClick()
        until { server.calls("DELETE", "/api/ai/files/bon").size == 1 }
        waitFor(hasContentDescription(text(R.string.ai_file_remove, "bon.jpg")), times = 0)
        send.assertIsNotEnabled()
    }

    @Test
    fun `what does not go along says why`() {
        can(AiFileLimits(images = true, pdf = true, perQuestion = 2, pdfBytes = 1_000))
        open()
        // Too large, no picture at all, one too many
        pickers.picked = listOf(pdfFile("Rechnung.pdf"))
        tap(R.string.ai_attach)
        tapText(R.string.ai_attach_document)
        waitForText(text(R.string.ai_file_too_large, "Rechnung.pdf", "1,000 B"))
        pickers.picked = listOf(pdfFile("kaputt.png"))
        tap(R.string.ai_attach)
        tapText(R.string.ai_attach_gallery)
        waitForText(text(R.string.ai_picture_unreadable, "kaputt.png"))
        assertEquals(0, uploads)
        attach(pictureFile("1.png"), pictureFile("2.png"), pictureFile("3.png"), arrive = 2)
        waitForText(text(R.string.ai_files_too_many, 2))
        assertEquals(2, uploads)
    }

    @Test
    fun `a failed question comes back with its files and can be asked again`() {
        server.on("POST", "/api/ai/chat") { 200 to stream("""{"error":"The AI is not available."}""") }
        server.on("GET", "/api/admin/ai-status") { 200 to """{"enabled":true,"conversations":true,"files":{"images":true,"pdf":true}}""" }
        open()
        attach(pictureFile("bon.png"))
        ask("What is this?")
        waitForText("The AI is not available.")
        until { typed == "What is this?" }
        waitFor(hasContentDescription(text(R.string.ai_file_remove, "bon.jpg")))
        // It can be written on at its end, and the file is not uploaded a second time; the error makes room
        server.on("POST", "/api/ai/chat") { 200 to answered() }
        ask(" And when?")
        waitForText("A receipt over")
        assertEquals(0, count(hasText("The AI is not available.", substring = true)))
        assertEquals(listOf("What is this?", "What is this? And when?").map { Triple(null, it, listOf("bon")) }, questions())
        assertEquals(1, uploads)
    }

    @Test
    fun `a question begun goes on at its end when the phone is turned`() {
        val phone = StateRestorationTester(compose)
        open(phone::setContent)
        attach(pictureFile("bon.png"))
        compose.onNode(hasSetTextAction()).performTextInput("What is")
        phone.emulateSavedInstanceStateRestore()
        ask(" this?")
        waitForText("A receipt over")
        assertEquals(listOf(Triple(null, "What is this?", listOf("bon"))), questions())
    }

    @Test
    fun `a model that turns out to read no pictures - the question goes on without`() {
        server.on("POST", "/api/ai/chat") { 200 to stream("""{"error":"The AI model chosen in the settings cannot read pictures."}""") }
        server.on("GET", "/api/admin/ai-status") { 200 to """{"enabled":true,"conversations":true,"files":{"images":false,"pdf":false}}""" }
        server.on("DELETE", "/api/ai/files/bon") { 200 to """{"success":true}""" }
        open()
        attach(pictureFile("bon.png"))
        ask("What is this?")
        waitForText("cannot read pictures")
        waitFor(hasContentDescription(text(R.string.ai_file_remove, "bon.jpg")), times = 0)
        waitFor(hasContentDescription(text(R.string.ai_attach)), times = 0)
        until { typed == "What is this?" }
        send.assertIsEnabled()
    }

    /** Opens a stored conversation that fills more than the page, and asks [question] in it; the [answer] takes its time. */
    private fun goOnWithALongOne(question: String, answer: String) {
        val long = (1..14).joinToString("\\n\\n") { "Paragraph $it of what was said earlier." }
        server.on("GET", "/api/ai/conversations") { 200 to """{"conversations":[{"id":"c8","title":"Fees of 2025","updatedAt":"2025-11-03T10:00:00.000Z"}],"more":false}""" }
        server.on("GET", "/api/ai/conversations/c8") {
            200 to """{"id":"c8","title":"Fees of 2025","messages":[{"id":"m1","role":"user","content":"Who owes fees?","files":[]},{"id":"m2","role":"assistant","content":"$long","files":[]}]}"""
        }
        server.on("POST", "/api/ai/chat") {
            Thread.sleep(600)
            200 to answer
        }
        open()
        tap(R.string.ai_conversations)
        waitForText("Fees of 2025")
        compose.onNodeWithText("Fees of 2025").performClick()
        // It opens at its end
        waitForText("Paragraph 14 of")
        waitFor(hasText(text(R.string.ai_conversations_private)), times = 0)
        assertAboveInput("Paragraph 14 of")
        ask(question)
    }

    /** [words] can be read: they stand between the header and the input bar, not under it. */
    private fun assertAboveInput(words: String) {
        compose.waitForIdle()
        val line = compose.onAllNodesWithText(words, substring = true).onLast().getUnclippedBoundsInRoot()
        val input = compose.onNodeWithText(text(R.string.ai_disclaimer)).getUnclippedBoundsInRoot()
        assertTrue("$line is under the input at ${input.top}", line.bottom <= input.top && line.top >= 40.dp)
    }

    @Test
    fun `an answer stays clear of the input while it grows`() {
        goOnWithALongOne("And the paint?", answered("c8", text = "Yes.\\n\\nIt was 28 €.\\n\\nThe roller was 4 €.\\n\\nTogether 32 €.\\n\\nBoth are booked."))
        waitForText("Both are booked.")
        waitFor(hasText(text(R.string.ai_report)), times = 2)
        assertAboveInput("Both are booked.")
        assertAboveInput(text(R.string.ai_report))
    }

    @Test
    fun `the steps of an answer unfold in sight`() {
        goOnWithALongOne("Which receipts are there?", stream(
            """{"lookup":{"id":"l1","tool":"receipts","step":"Reading the receipts of May"}}""", """{"lookupDone":{"id":"l1","count":2,"unit":"receipts"}}""",
            """{"content":"Two of them."}""", """{"conversation":{"id":"c8","title":"Fees of 2025","updatedAt":"2026-12-30T10:00:00.000Z"}}"""
        ))
        waitForText("Two of them.")
        waitForText(text(R.string.ai_thought_lookups, 1))
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.ai_thought_lookups, 1)).performClick()
        waitForText("Reading the receipts of May")
        assertAboveInput("Reading the receipts of May")
        assertAboveInput(text(R.string.ai_thought_lookups, 1))
    }

    @Test
    fun `an earlier conversation opens and goes on`() {
        server.on("GET", "/api/ai/conversations") {
            200 to """{"conversations":[{"id":"c9","title":"","updatedAt":"2026-12-29T10:00:00.000Z"},{"id":"c8","title":"Fees of 2025","updatedAt":"2025-11-03T10:00:00.000Z"}],"more":false}"""
        }
        server.on("GET", "/api/ai/conversations/c8") {
            200 to """{"id":"c8","title":"Fees of 2025","messages":[{"id":"m1","role":"user","content":"Who owes fees?","files":[{"id":"f7","name":"Liste.pdf","type":"application/pdf","size":2048}]},{"id":"m2","role":"assistant","content":"Nobody does.","files":[]}]}"""
        }
        server.on("POST", "/api/ai/chat") { 200 to answered("c8", "Fees of 2025", "Still nobody.") }
        open()
        tap(R.string.ai_conversations)
        // A conversation that began with a picture has no words of its own
        waitForText(text(R.string.ai_picture))
        waitForText("Fees of 2025")
        compose.onNodeWithText("Fees of 2025").performClick()
        waitForText("Nobody does.")
        waitForText("Who owes fees?")
        waitForText("PDF · 2 KB")
        waitFor(hasText(text(R.string.ai_conversations_private)), times = 0)

        ask("And now?")
        waitForText("Still nobody.")
        assertEquals(Triple("c8", "And now?", emptyList<String>()), questions().single())
        // It is the newest one now
        tap(R.string.ai_conversations)
        waitForText("Fees of 2025")
        // A new chat begins a new conversation
        compose.onNodeWithContentDescription(text(R.string.close)).performClick()
        waitFor(hasText(text(R.string.ai_conversations_private)), times = 0)
        tap(R.string.ai_new_chat)
        waitForText(text(R.string.ai_chat_hello))
        ask("Something else")
        until { questions().size == 2 }
        assertNull(questions().last().first)
    }

    @Test
    fun `the list shows older ones, deletes one and all`() {
        fun page(vararg ids: String, more: Boolean) = 200 to
            """{"conversations":[${ids.joinToString(",") { """{"id":"$it","title":"Talk $it","updatedAt":"2026-12-0${it.last()}T10:00:00.000Z"}""" }}],"more":$more}"""
        server.on("GET", "/api/ai/conversations") { query -> if (query["before"] == "2026-12-08T10:00:00.000Z") page("c8", "c7", more = false) else page("c9", "c8", more = true) }
        server.on("DELETE", "/api/ai/conversations/c8") { 404 to """{"error":"This conversation does not exist any more."}""" }
        server.on("DELETE", "/api/ai/conversations") { 200 to """{"success":true,"deleted":2}""" }
        open()
        tap(R.string.ai_conversations)
        waitForText("Talk c8")
        tapText(R.string.ai_steps_more)
        waitForText("Talk c7")
        assertEquals(1, count(hasText("Talk c8")))
        waitFor(hasText(text(R.string.ai_steps_more)), times = 0)

        // Deleted on another device already: it is gone here, too
        compose.onNodeWithContentDescription(text(R.string.ai_conversation_delete, "Talk c8")).performClick()
        waitForText(text(R.string.ai_conversation_delete_confirm, "Talk c8"))
        tapText(R.string.delete)
        waitFor(hasText("Talk c8"), times = 0)
        assertEquals(1, count(hasText("Talk c9")))

        tapText(R.string.ai_conversations_delete_all)
        waitForText(text(R.string.ai_conversations_delete_all_confirm))
        tapText(R.string.delete)
        waitForText(text(R.string.ai_conversations_empty))
        assertEquals(1, server.calls("DELETE", "/api/ai/conversations").size)
    }

    @Test
    fun `what the list cannot load or open it says itself`() {
        server.on("GET", "/api/ai/conversations") { 500 to """{"error":"The conversations could not be loaded."}""" }
        open()
        tap(R.string.ai_conversations)
        waitForText("The conversations could not be loaded.")
        server.on("GET", "/api/ai/conversations") { 200 to """{"conversations":[{"id":"c9","title":"Talk","updatedAt":"2026-12-29T10:00:00.000Z"}],"more":false}""" }
        tapText(R.string.fee_retry)
        waitForText("Talk")
        server.on("GET", "/api/ai/conversations/c9") { 404 to """{"error":"This conversation does not exist any more."}""" }
        compose.onNodeWithText("Talk").performClick()
        waitForText("This conversation does not exist any more.")
        waitFor(hasText("Talk"), times = 0)
        waitForText(text(R.string.ai_conversations_empty))
    }

    @Test
    fun `a conversation deleted on another device - the question begins a new one`() {
        open()
        ask("What is this?")
        waitForText("A receipt over")
        server.on("POST", "/api/ai/chat") { 404 to """{"error":"This conversation does not exist any more."}""" }
        ask("And now?")
        waitForText("This conversation does not exist any more.")
        until { typed == "And now?" }
        server.on("POST", "/api/ai/chat") { 200 to answered("c2") }
        send.performClick()
        until { questions().size == 3 }
        assertEquals(listOf(null, "c1", null), questions().map { it.first })
    }

    @Test
    fun `an answer that could not be stored says so`() {
        server.on("POST", "/api/ai/chat") { 200 to stream("""{"content":"It is a bill."}""", """{"notSaved":true}""") }
        open()
        ask("What is this?")
        waitForText("It is a bill.")
        waitForText(text(R.string.ai_not_saved))
    }

    @Test
    fun `an older server has neither a list nor files`() {
        can(files = null, conversations = false)
        open()
        compose.waitForIdle()
        assertEquals(0, count(hasContentDescription(text(R.string.ai_conversations))))
        assertEquals(0, count(hasContentDescription(text(R.string.ai_attach))))
        compose.onNodeWithText(text(R.string.ai_new_chat)).assertExists()
    }

    @Test
    fun `a chat the system had closed is there again`() {
        server.on("GET", "/api/ai/conversations/c1") { 200 to """{"id":"c1","messages":[{"role":"user","content":"What is this?","files":[]},{"role":"assistant","content":"A receipt.","files":[]}]}""" }
        val saved = SavedStateHandle(mapOf("conversation" to "c1", "input" to "And now?", "files" to """[{"id":"f1","name":"bon.jpg","type":"image/jpeg","size":1000}]"""))
        val vm = AiChatViewModel(container, context, saved)
        until { vm.entries.value.size == 2 }
        assertEquals(listOf("What is this?", "A receipt."), vm.entries.value.map { it.content })
        assertFalse(vm.opening.value)
        vm.send()
        until { questions().size == 1 }
        assertEquals(Triple("c1", "And now?", listOf("f1")), questions().single())
    }

    @Test
    fun `what was typed meanwhile stays behind a failed question`() {
        server.on("POST", "/api/ai/chat") {
            Thread.sleep(400)
            200 to stream("""{"error":"The AI is not available."}""")
        }
        val vm = AiChatViewModel(container, context, SavedStateHandle())
        vm.type("What is this?")
        vm.send()
        assertEquals("", vm.input)
        vm.type("And this?")
        until { !vm.busy.value }
        assertEquals("What is this?\n\nAnd this?", vm.input)
        // A new chat keeps what is typed
        vm.clear()
        assertEquals("What is this?\n\nAnd this?", vm.input)
        assertTrue(vm.entries.value.isEmpty())
    }

    @Test
    fun `the list says when a conversation went on last`() {
        val today = LocalDate.of(2026, 12, 30)
        fun at(day: Int, month: Int, year: Int) = LocalDateTime.of(year, month, day, 14, 5).atZone(ZoneId.systemDefault()).toInstant().toString()
        assertEquals("Dec 24", conversationTime(at(24, 12, 2026), context, today))
        assertEquals("Nov 3, 2025", conversationTime(at(3, 11, 2025), context, today))
        assertEquals("", conversationTime("", context, today))
        val now = LocalDate.now()
        assertEquals("${text(R.string.today)}, 14:05", conversationTime(at(now.dayOfMonth, now.monthValue, now.year), context))
        val german = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale.GERMANY) })
        assertEquals("24. Dez.", conversationTime(at(24, 12, 2026), german, today))
        assertEquals("3. Nov. 2025", conversationTime(at(3, 11, 2025), german, today))
    }
}

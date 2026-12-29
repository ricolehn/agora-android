package org.agora.app

import android.app.Application
import android.content.Context
import androidx.activity.ComponentDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.allowHardware
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.agora.app.EventSamples.ADVENT
import org.agora.app.EventSamples.LENA
import org.agora.app.EventSamples.PROGRAMS
import org.agora.app.EventSamples.SONGS
import org.agora.app.data.AppStore
import org.agora.app.data.PlanSong
import org.agora.app.data.local.ThemeMode
import org.agora.app.data.PlanSongs
import org.agora.app.data.Program
import org.agora.app.data.ProgramItem
import org.agora.app.data.model.Candidate
import org.agora.app.data.model.Candidates
import org.agora.app.data.model.Duty
import org.agora.app.ui.components.LocalPictureVersions
import org.agora.app.ui.components.ProvideAppLocals
import org.agora.app.ui.events.EventDetailScreen
import org.agora.app.util.Dates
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The entry sheet of the plan in the Adventsfeier, opened by its organiser: adding (a task with people in the order, a
 * name the plan has, a song with another key) and changing an entry (a duration, another place, asking more, taking
 * someone off, leaving the order, deleting), checked by what reaches the server, how the sheet moves with the keyboard,
 * that nothing of it is cut meanwhile, on a small phone, with a large font or held sideways either, and that what leaves
 * does not change on its way out. With -PscreenshotsOut=<dir> it is also saved there as pictures on a phone, light and dark.
 */
@OptIn(DelicateCoilApi::class, ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "de-w411dp-h2600dp-xhdpi")
class PlanEntrySheetTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out = System.getProperty("agora.screenshots.out").orEmpty()
    private var theme by mutableStateOf(ThemeMode.LIGHT)
    /** How much larger than the phone's font the plan is shown (its sheet has the phone's). */
    private var larger by mutableFloatStateOf(1f)
    private lateinit var store: AppStore
    private val snackbar = SnackbarHostState()
    private val server = FakeServer()
    private val json = Json { encodeDefaults = true }
    private val duties = "/api/events/${ADVENT.id}/duties"
    private val program = "/api/events/${ADVENT.id}/program"

    private val people = Candidates(
        candidates = listOf(
            Candidate("u-jonas", "Jonas Weber"), Candidate("u-mia", "Mia Schneider"), Candidate("u-tim", "Tim Becker"),
            Candidate("u-anna", "Anna Bauer"), Candidate("u-lena", "Lena Hoffmann")
        ),
        groups = EventSamples.GROUPS
    )

    @Before
    fun serve() {
        EventSamples.serve(server, json)
        server.on("GET", "/api/songs") { 200 to json.encodeToString(PlanSongs.serializer(), PlanSongs(SONGS + PlanSong("s3", "Stille Nacht", "Franz Xaver Gruber", "B"))) }
        server.on("GET", "/api/events/candidates") { 200 to json.encodeToString(Candidates.serializer(), people) }
        server.on("POST", duties) { 200 to "{}" }
        server.on("PUT", program) { 200 to json.encodeToString(Program.serializer(), PROGRAMS.getValue(ADVENT.id)) }
    }

    @After
    fun stop() = server.close()

    /** Taps [row] in the plan of the Adventsfeier (one of its entries), or "Eintrag hinzufügen" for null. */
    private fun open(row: String?) {
        showPlan()
        openAgain(row)
    }

    private fun openAgain(row: String?) {
        val entry = hasText(row ?: "Eintrag hinzufügen")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(entry)
        // Not with a finger: on a low screen the bars of the event lie over the end of the plan
        compose.onNode(entry).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /** The plan of the Adventsfeier as Lena sees it. */
    private fun showPlan() {
        val app = AppContainer(context).apply {
            api.baseUrl = server.base
            api.token = "token"
        }
        SingletonImageLoader.setUnsafe { ctx ->
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { app.api.http }))
                add(coil3.decode.BitmapFactoryDecoder.Factory())
            }.allowHardware(false).build()
        }
        store = app.store
        store.updateData { it.copy(loaded = true, events = EventSamples.EVENTS, groups = EventSamples.GROUPS) }
        compose.setContent {
            AgoraTheme(theme) {
                ProvideAppLocals(app, snackbar) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalPictureVersions provides emptyMap(), LocalDensity provides Density(density.density, density.fontScale * larger)) {
                        EventDetailScreen(ADVENT.id, LENA, onBack = {}, onEdit = {})
                    }
                }
            }
        }
        settle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Ablauf"))
        compose.onNodeWithText("Ablauf").performClick()
        settle(3)
    }

    /** The order of the Adventsfeier with twenty more items: it does not fit on a phone. */
    private fun aLongOrder() {
        val order = PROGRAMS.getValue(ADVENT.id)
        val long = order.copy(items = order.items + (1..20).map { ProgramItem("l$it", "Beitrag $it", 5, "") })
        server.on("GET", program) { 200 to json.encodeToString(Program.serializer(), long) }
    }

    /** The server keeps the order it is sent and answers with it. */
    private fun keepTheOrder() {
        server.on("PUT", program) { 200 to server.calls("PUT", program).last().body }
        server.on("GET", program) { 200 to server.calls("PUT", program).last().body }
    }

    /** The tasks of the Adventsfeier change behind the sheet, as with a live update; the order comes afresh with them. */
    private fun plan(change: (List<Duty>) -> List<Duty>) = store.updateData { data -> data.copy(events = data.events.map { if (it.id == ADVENT.id) it.copy(duties = change(it.duties)) else it }) }

    private fun settle(rounds: Int = 6) = repeat(rounds) {
        Thread.sleep(150)
        compose.waitForIdle()
    }

    /** Taps [node], scrolled into sight where it can scroll (the sheet's button stays put). */
    private fun tap(node: SemanticsNodeInteraction) {
        runCatching { node.performScrollTo() }
        node.performClick()
        settle(3)
    }

    private fun text(text: String) = compose.onNodeWithText(text)

    /** What the app says once something is done. */
    private fun message() = snackbar.currentSnackbarData?.visuals?.message

    /** Saves the whole screen as [name] and [name]-dark with -PscreenshotsOut. */
    private fun draw(name: String) {
        if (out.isBlank()) return
        settle(3)
        captureScreenRoboImage("$out/$name.png")
        compose.runOnIdle { theme = ThemeMode.DARK }
        settle(3)
        captureScreenRoboImage("$out/$name-dark.png")
        compose.runOnIdle { theme = ThemeMode.LIGHT }
        settle(3)
    }

    /** What the sheet's rows open: "Wer hilft?", "Wann?", "Tonart" (the row says its question and its answer). */
    private fun row(question: String) = compose.onNode(hasContentDescription(question, substring = true) and hasClickAction())

    /** The line a new entry is named on. */
    private fun name() = compose.onNode(hasSetTextAction() and hasContentDescription("Name des Eintrags"))

    /** A person or group to pick (their names also stand in the plan behind the sheet). */
    private fun face(name: String) = compose.onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))

    /** An item of the order on the page of "Wann" (the plan behind the sheet has it too): a tap puts the entry there. */
    private fun line(title: String) = compose.onNode(hasText(title) and movesHere)

    private val movesHere = SemanticsMatcher("moves the entry here") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "hierhin verschieben" }

    /** The entry in the order, which a screen reader moves with actions. */
    private fun block() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))

    /** How long the entry takes: the number to type and the buttons beside it. */
    private fun number() = compose.onNode(hasSetTextAction() and hasContentDescription("Dauer in Minuten", substring = true))
    private fun shorter() = compose.onNodeWithContentDescription("5 Minuten kürzer")
    private fun longer() = compose.onNodeWithContentDescription("5 Minuten länger")
    private fun minutes() = number().fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    /** All of these are in sight, no edge of a page and no keyboard cuts into them. */
    private fun assertWhole(vararg nodes: SemanticsNodeInteraction) = nodes.forEach {
        val node = it.fetchSemanticsNode()
        val (seen, size) = node.boundsInRoot to node.size
        assertTrue("$seen of $size: ${node.config}", seen.width >= size.width - 2 && seen.height >= size.height - 2)
    }

    /** Every one of these texts has the room it needs: in one line, without dots, and nothing hangs out of its frame. */
    private fun assertFits(vararg texts: String) = texts.forEach { text ->
        val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(text, nodes.isNotEmpty())
        nodes.forEach { node ->
            val layout = textOf(node)
            assertEquals("$text: ${layout.lineCount} lines", text.length, layout.getLineEnd(0, visibleEnd = true))
            assertFalse(text, layout.isLineEllipsized(0))
            assertTrue("$text in ${node.size}", layout.getLineRight(0) <= node.size.width + 1 && layout.getLineBottom(0) <= node.size.height + 1)
        }
    }

    private fun textOf(node: SemanticsNode) = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.first()

    /** Everything the sheet says, from top to bottom, with a tick for who is picked and [WAITS] for a button at work; null without a sheet. */
    private fun said(): List<String>? {
        if (compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()) return null
        return compose.onAllNodes(hasAnyAncestor(isDialog()), useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
            val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty() + listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText))
            texts.map { it.text } + listOfNotNull(
                "✓".takeIf { node.config.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState.On }, WAITS.takeIf { SemanticsProperties.ProgressBarRangeInfo in node.config }
            )
        }
    }

    /** What the sheet says after [act], frame by frame until it is gone, [frames] at the most. */
    private fun film(frames: Int, act: () -> Unit): List<List<String>> {
        compose.mainClock.autoAdvance = false
        act()
        val film = generateSequence {
            Thread.sleep(4)
            compose.mainClock.advanceTimeByFrame()
            said()
        }.take(frames).toList()
        compose.mainClock.autoAdvance = true
        settle(3)
        return film
    }

    private fun type(text: String) {
        name().performTextInput(text)
        settle(2)
    }

    private fun back() {
        goBack()
        settle(3)
    }

    private fun goBack() = compose.runOnIdle { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

    private fun savedItems() = server.calls("PUT", program).last().json()["items"]!!.jsonArray.map { it.jsonObject }

    /** Every step on a phone, with the button in sight: a new task and a song, a task with people, an item. */
    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun drawsTheSheetOnAPhone() {
        open(null)
        text("Hinzufügen").assertIsDisplayed()
        draw("plan-entry-new")
        type("Begrüßung")
        tap(row("Wer hilft?"))
        tap(face("Jonas"))
        tap(face("Mia"))
        tap(face("Band"))
        text("Fertig").assertIsDisplayed()
        draw("plan-entry-who")
        tap(text("Fertig"))
        tap(row("Wann?"))
        draw("plan-entry-during")
        tap(text("Im Ablauf"))
        tap(line("Kaffee & Plätzchen"))
        tap(line("Krippenspiel der Kinder"))
        draw("plan-entry-when")
        tap(text("Fertig"))
        text("Hinzufügen & 2 anfragen").assertIsDisplayed()
        draw("plan-entry-ready")
        back()

        tap(text("Eintrag hinzufügen"))
        tap(text("Lied"))
        draw("plan-entry-songs")
        tap(text("Stille Nacht"))
        draw("plan-entry-song")
        tap(row("Tonart"))
        draw("plan-entry-key")
        back()
        back()

        tap(text("Eintrag hinzufügen"))
        type("Lobpreis")
        text("Hinzufügen").assertIsDisplayed()
        draw("plan-entry-known")
        tap(row("Wann?"))
        draw("plan-entry-known-when")
        tap(line("Krippenspiel der Kinder"))
        tap(text("Fertig"))
        text("Hinzufügen").assertIsDisplayed()
        draw("plan-entry-known-again")
        back()

        tap(text("Aufbau"))
        draw("plan-entry-task")
        tap(row("Wer hilft?"))
        draw("plan-entry-people")
        back()
        back()

        tap(text("Krippenspiel der Kinder"))
        tap(row("Wann?"))
        repeat(2) { tap(compose.onNodeWithContentDescription("5 Minuten kürzer")) }
        text("Speichern").assertIsDisplayed()
        draw("plan-entry-item")
        back()
        text("Speichern").assertIsDisplayed()
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("Löschen").assertIsDisplayed()
        draw("plan-entry-delete")
        back()
        back()

        tap(text("Macht hoch die Tür"))
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        assertWhole(*wholeQuestion())
        draw("plan-entry-delete-song")
    }

    /** All of the question whether a song goes, with who stays all the same. */
    private fun wholeQuestion() = arrayOf(text("„Macht hoch die Tür“ löschen?"), text("Wer dabei ist, bleibt für „Tochter Zion“ dabei."), text("Abbrechen"), text("Löschen"))

    @Test
    fun aNewTaskInTheOrderAsksItsPeopleWithOneButton() {
        open(null)
        type("Begrüßung")
        tap(row("Wer hilft?"))
        tap(face("Jonas"))
        tap(face("Mia"))
        tap(face("Band"))
        tap(text("Fertig"))
        text("Jonas, Mia und Band").assertExists()
        // Wann: into the order at the end, ten minutes by default, then after "Tochter Zion"
        tap(row("Wann?"))
        tap(text("Im Ablauf"))
        text("Ende, 10 Min. später").assertExists()
        tap(line("Kaffee & Plätzchen"))
        tap(line("Krippenspiel der Kinder"))
        tap(text("Fertig"))
        row("15:40 – 15:50 Uhr, nach „Tochter Zion“").assertExists()
        tap(text("Hinzufügen & 2 anfragen"))
        settle()

        val asked = server.calls("POST", duties).map { it.json() }
        assertEquals(listOf("Begrüßung", "Begrüßung", "Begrüßung"), asked.map { it.text("roleName") })
        assertEquals(listOf("u-jonas", "u-mia", null), asked.map { it.text("targetUserId") })
        assertEquals(listOf(null, null, "g-band"), asked.map { it.text("targetGroupId") })
        val items = savedItems()
        assertEquals(8, items.size)
        assertEquals(listOf("Begrüßung", "Begrüßung", "10"), listOf(items[3].text("title"), items[3].text("who"), items[3].text("minutes")))
    }

    @Test
    fun aNameThePlanHasJoinsItsTask() {
        open(null)
        type("Aufbau")
        text("Gibt es schon – wer dazukommt, wird dort ergänzt.").assertExists()
        tap(row("Wer hilft?"))
        // Jonas and Mia do the Aufbau already
        face("Jonas").assertDoesNotExist()
        tap(face("Anna"))
        tap(text("Fertig"))
        tap(text("Hinzufügen & anfragen"))
        settle()

        val asked = server.calls("POST", duties).map { it.json() }
        assertEquals(listOf("Aufbau" to "u-anna"), asked.map { it.text("roleName") to it.text("targetUserId") })
        assertEquals(0, server.calls("PUT", program).size)
        assertEquals("Zu „Aufbau“ hinzugefügt · Anfrage gesendet", message())
    }

    /** "Lobpreis" is the task of two songs: one more for the band is asked for it, and both songs stay where they are. */
    @Test
    fun aNameInTheOrderIsJoinedWhereItIs() {
        open(null)
        type("Lobpreis")
        text("Gibt es schon – wer dazukommt, wird dort ergänzt.").assertExists()
        row("Wann?, Wie bisher im Ablauf, bei „Macht hoch die Tür“ und „Tochter Zion“").assertExists()
        tap(row("Wer hilft?"))
        face("Band").assertDoesNotExist()
        tap(face("Anna"))
        tap(text("Fertig"))
        tap(text("Hinzufügen & anfragen"))
        settle()

        val asked = server.calls("POST", duties).map { it.json() }
        assertEquals(listOf("Lobpreis" to "u-anna"), asked.map { it.text("roleName") to it.text("targetUserId") })
        assertEquals(0, server.calls("PUT", program).size)
        assertEquals("Zu „Lobpreis“ hinzugefügt · Anfrage gesendet", message())
    }

    /** Given a place it comes into the order once more, with the band on it, and nothing else moves. */
    @Test
    fun aNameInTheOrderWithAPlaceComesInOnceMore() {
        open(null)
        keepTheOrder()
        type("Lobpreis")
        tap(row("Wann?"))
        text("Wie bisher").assertExists()
        text("Wer dazukommt, hilft dort, wo es schon im Ablauf steht.").assertExists()
        tap(line("Krippenspiel der Kinder"))
        tap(text("Fertig"))
        row("Wann?, 15:40 – 15:50 Uhr, nach „Tochter Zion“").assertExists()
        text("Steht schon im Ablauf – kommt mit allen, die dabei sind, noch einmal dazu.").assertExists()
        tap(text("Hinzufügen"))
        settle()

        val items = savedItems()
        assertEquals(listOf("p1", "p2", "p3", "", "p4", "p5", "p6", "p7"), items.map { it.text("id").orEmpty() })
        assertEquals(listOf("Lobpreis", "Lobpreis", "10"), listOf(items[3].text("title"), items[3].text("who"), items[3].text("minutes")))
        assertEquals(listOf("5", "5"), listOf(items[1].text("minutes"), items[2].text("minutes")))
        assertEquals(0, server.calls("POST", duties).size)
        assertEquals("„Lobpreis“ steht im Ablauf", message())

        // The band has three entries now: too many for the row to name them all
        openAgain(null)
        type("Lobpreis")
        row("Wann?, Wie bisher im Ablauf, bei 3 Einträgen").assertExists()
    }

    /** The same song again at the end: the first one stays where it is, in its key and with its minutes. */
    @Test
    fun aSongInTheOrderCanBeSungAgain() {
        open(null)
        tap(text("Lied"))
        tap(compose.onNode(hasText("Tochter Zion") and hasAnyAncestor(isDialog())))
        text("Steht schon im Ablauf – kommt mit allen, die dabei sind, noch einmal dazu.").assertExists()
        tap(text("Hinzufügen"))
        settle()

        val items = savedItems()
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p6", "p7", ""), items.map { it.text("id").orEmpty() })
        // The band is on their task, so it plays the second time as well
        assertEquals(listOf("s2", "Lobpreis", "5"), listOf(items.last().text("songId"), items.last().text("who"), items.last().text("minutes")))
        assertEquals(0, server.calls("POST", duties).size)
    }

    /** With nobody picked and no place of its own there is nothing to add to an item of that name. */
    @Test
    fun aNameInTheOrderAloneChangesNothing() {
        open(null)
        type("Andacht")
        text("Gibt es schon – wer dazukommt, wird dort ergänzt.").assertExists()
        compose.onNode(hasContentDescription("Wann?, Wie bisher im Ablauf") and hasClickAction()).assertExists()
        tap(text("Hinzufügen"))
        settle()

        assertNull(said())
        assertEquals(0, server.calls("PUT", program).size)
        assertEquals(0, server.calls("POST", duties).size)
        assertEquals("„Andacht“ steht im Ablauf", message())
    }

    @Test
    fun aNewSongGoesToTheEndOfTheOrderWithItsKey() {
        open(null)
        name().assertIsFocused()
        tap(text("Lied"))
        // The search goes on where the name was written, so the keyboard stays
        compose.onNode(hasSetTextAction()).assertIsFocused()
        tap(text("Stille Nacht"))
        text("Franz Xaver Gruber · aus dem Liederbuch").assertExists()
        // A song goes into the order at the end, with five minutes and its original key
        row("17:35 – 17:40 Uhr, nach „Konzert des Gospelchors“").assertExists()
        tap(row("Tonart B"))
        text("Original: B").assertExists()
        tap(compose.onNodeWithContentDescription("Tonart F#"))
        // One tap and the sheet is back at the entry
        row("Tonart F#, Original: B").assertExists()
        tap(text("Hinzufügen"))
        settle()

        assertEquals(0, server.calls("POST", duties).size)
        val song = savedItems().last()
        assertEquals(listOf("", "s3", "F#", "5"), listOf(song.text("title"), song.text("songId"), song.text("songKey"), song.text("minutes")))
    }

    @Test
    fun aSongIsFoundByItsNameUntilItIsWrittenOver() {
        open(null)
        type("stille")
        tap(text("Stille Nacht"))
        row("Tonart B").assertExists()
        // Written on, it is a task of that name: without a key and during the event
        type(" singen")
        row("Tonart").assertDoesNotExist()
        row("Wann?, Während des ganzen Events").assertExists()
        tap(text("Hinzufügen"))
        settle()
        assertEquals(listOf("Stille Nacht singen"), server.calls("POST", duties).map { it.json().text("roleName") })
        assertEquals(0, server.calls("PUT", program).size)
    }

    @Test
    fun anItemSavesItsNewDurationAndKeepsItsWho() {
        open("Krippenspiel der Kinder")
        // Its who is only text: the sheet says so instead of asking anyone
        row("Wer hilft?, Kinderkirche, nur als Text, ohne Anfrage").assertExists()
        text("Speichern").assertDoesNotExist()
        tap(row("Wann?, 15:40 – 16:05 Uhr"))
        repeat(2) { tap(compose.onNodeWithContentDescription("5 Minuten kürzer")) }
        // Ten minutes shorter: what follows starts earlier
        text("Ende, 10 Min. früher").assertExists()
        tap(text("Speichern"))
        settle()

        assertEquals(0, server.calls("POST", duties).size)
        val item = savedItems().first { it.text("id") == "p4" }
        assertEquals(listOf("15", "Kinderkirche"), listOf(item.text("minutes"), item.text("who")))
    }

    @Test
    fun anItemIsDraggedToItsPlace() {
        open("Krippenspiel der Kinder")
        tap(row("Wann?"))
        // Up past "Tochter Zion" and "Macht hoch die Tür", held a little before it is let go
        val up = line("Tochter Zion").getUnclippedBoundsInRoot().run { bottom - top } * 2
        block().performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, -(up.toPx() + viewConfiguration.touchSlop) / 20)) }
            advanceEventTime(300)
            up()
        }
        settle(3)
        tap(text("Speichern"))
        settle()
        assertEquals(listOf("p1", "p4", "p2", "p3", "p5", "p6", "p7"), savedItems().map { it.text("id") })
    }

    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun aLongOrderOpensAtTheEntryAndScrollsUnderTheDraggedBlock() {
        aLongOrder()
        open("Beitrag 18")
        tap(row("Wann?"))
        block().assertIsDisplayed()
        line("Ankommen & Punsch").assertIsNotDisplayed()
        // Up to the edge of the page and held there: the order runs back to its start
        val page = compose.onNode(hasScrollAction() and hasAnyDescendant(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)))
        val up = block().getUnclippedBoundsInRoot().top - page.getUnclippedBoundsInRoot().top
        block().performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, -(up.toPx() + viewConfiguration.touchSlop) / 20)) }
        }
        settle(3)
        line("Ankommen & Punsch").assertIsDisplayed()
        block().performTouchInput { up() }
        settle(3)
        tap(text("Speichern"))
        settle()
        assertEquals(listOf("l18", "p1", "p2"), savedItems().take(3).map { it.text("id") })
    }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-xhdpi")
    fun theEntryStaysInSightWhereverItGoes() {
        aLongOrder()
        open(null)
        type("Begrüßung")
        tap(row("Wann?"))
        // To the end of a long order the page goes along: it is in sight all the way
        compose.mainClock.autoAdvance = false
        text("Im Ablauf").performClick()
        repeat(60) {
            compose.mainClock.advanceTimeByFrame()
            compose.onNode(hasText("Begrüßung") and !hasClickAction()).assertIsDisplayed()
        }
        compose.mainClock.autoAdvance = true
        settle(2)
        assertWhole(block(), shorter(), longer())
        // At the lower edge of the page there is only room for a line: the page makes it for the minutes too
        line("Ankommen & Punsch").performScrollTo()
        settle(2)
        val lowest = compose.onAllNodes(movesHere).fetchSemanticsNodes().filter { it.boundsInRoot.height >= it.size.height - 1 }.maxBy { it.boundsInRoot.top }
        line(lowest.config[SemanticsProperties.Text].last().text).performClick()
        settle(3)
        assertWhole(block(), shorter(), longer())
        // The same with a screen reader, which moves it line by line
        repeat(6) {
            compose.runOnIdle { block().fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Eins nach hinten" }.action() }
            settle(1)
        }
        settle(2)
        assertWhole(block(), shorter(), longer())
    }

    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun theMinutesAreTypedInSight() = typesTheMinutes(FakeKeyboard(compose, 312.dp))

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-xhdpi")
    fun theMinutesAreTypedInSightOnASmallPhone() = typesTheMinutes(FakeKeyboard(compose, 260.dp))

    /** The duration over the number pad: the entry and the line after it, whose time counts along, stay in sight, and so does every digit. */
    private fun typesTheMinutes(keyboard: FakeKeyboard) {
        aLongOrder()
        open("Beitrag 6")
        tap(row("Wann?"))
        // At the lower edge, where the number pad comes
        repeat(3) { line("Beitrag ${7 + it}").performClick(); settle(2) }
        val start = block().fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        compose.mainClock.autoAdvance = false
        // A tap takes all of the number, also the second one: no handle between its digits, which hangs out of the block
        repeat(2) {
            number().performTouchInput { click() }
            repeat(45) { keyboard.frame() }
            assertEquals(TextRange(0, 1), number().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
            compose.onNode(isPopup()).assertDoesNotExist()
        }
        assertTrue(keyboard.up > 0)
        for (typed in listOf("4", "45", "", "1", "12", "120")) {
            number().performTextReplacement(typed)
            repeat(4) { keyboard.frame() }
            assertWhole(block(), shorter(), number(), longer(), line("Beitrag 10"))
            // The number with the cursor behind it: with less room it would scroll and lose the edge of a digit
            val field = number().fetchSemanticsNode()
            assertTrue(typed, field.size.width >= textOf(field).getLineRight(0) + with(compose.density) { 2.dp.toPx() })
            // Emptied for another number it keeps its time instead of showing its place meanwhile
            assertEquals(start, block().fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        }
    }

    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun theMinutesRunOnUnderTheFinger() {
        aLongOrder()
        open("Beitrag 6")
        tap(row("Wann?"))
        val place = longer().getUnclippedBoundsInRoot()
        compose.mainClock.autoAdvance = false
        longer().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        // The thumb slides off the button meanwhile: it neither lets go of it nor takes the page or the block along
        repeat(10) {
            longer().performTouchInput { moveBy(Offset(0f, -6.dp.toPx())) }
            compose.mainClock.advanceTimeByFrame()
        }
        val then = minutes().toInt()
        compose.mainClock.advanceTimeBy(1500)
        val held = minutes().toInt()
        assertTrue("$then, $held", then > 5 && held >= then + 50)
        longer().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(held.toString(), minutes())
        // From three digits to none the buttons stay where the finger is
        assertEquals(place, longer().getUnclippedBoundsInRoot())
        shorter().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(6000)
        shorter().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1000)
        assertEquals("", minutes())
        assertEquals(place, longer().getUnclippedBoundsInRoot())
    }

    @Test
    @Config(qualifiers = "de-w780dp-h360dp-land-xhdpi")
    fun heldSidewaysAllTheRoomIsForWhatIsTyped() {
        val keyboard = FakeKeyboard(compose, 200.dp)
        aLongOrder()
        open(null)
        type("Begrüßung")
        repeat(45) { keyboard.frame() }
        assertWhole(name())
        // The button waits until the keyboard closes
        text("Hinzufügen").assertDoesNotExist()
        name().performImeAction()
        repeat(45) { keyboard.frame() }
        text("Hinzufügen").assertIsDisplayed()

        tap(row("Wann?"))
        tap(text("Im Ablauf"))
        assertWhole(block(), shorter(), number(), longer(), text("Fertig"))
        number().performTouchInput { click() }
        repeat(45) { keyboard.frame() }
        assertTrue(keyboard.up > 0)
        number().performTextReplacement("120")
        repeat(4) { keyboard.frame() }
        assertWhole(block(), shorter(), number(), longer())
        text("Fertig").assertDoesNotExist()
        number().performImeAction()
        repeat(45) { keyboard.frame() }
        assertWhole(text("Wann?"), text("Im Ablauf"), block(), shorter(), number(), longer(), text("Fertig"))
        repeat(2) { back() }

        openAgain("Macht hoch die Tür")
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        assertWhole(*wholeQuestion())
    }

    /** With the largest font a phone has, labels get smaller and a name takes more lines instead of losing something. */
    @Test
    @Config(qualifiers = "de-w360dp-h780dp-xhdpi")
    fun aVeryLargeFontCutsNothing() {
        RuntimeEnvironment.setFontScale(2f)
        open(null)
        type("Technik für das Konzert des Gospelchors aufbauen und wieder abbauen")
        name().fetchSemanticsNode().let { assertTrue(textOf(it).lineCount > 3 && textOf(it).size.height <= it.size.height) }
        tap(row("Wer hilft?"))
        assertFits("Person oder Gruppe suchen…")
        tap(face("Jonas"))
        tap(text("Fertig"))
        assertFits("Hinzufügen & anfragen")
        tap(row("Wann?"))
        assertFits("Im Ablauf", "Ganzes Event")
        back()
        back()

        tap(text("Aufbau"))
        tap(row("Wer hilft?"))
        tap(compose.onNodeWithContentDescription("Jonas Weber entfernen"))
        assertFits("Abbrechen", "Entfernen")
        repeat(3) { back() }

        openAgain("Macht hoch die Tür")
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        assertWhole(*wholeQuestion())
        assertFits("Abbrechen", "Löschen")
        back()
        tap(row("Wann?"))
        tap(text("Ganzes Event"))
        assertFits("Im Ablauf", "Ganzes Event", "Speichern")
        assertWhole(text("Wird eine Aufgabe für das ganze Event, ohne Uhrzeit und Tonart. Wer dabei ist, bleibt für „Tochter Zion“ dabei."))
    }

    /** "15:00" and under it "120 Min.", each in one line, whatever the font size; also the initials in their small circles, the headings and the bar under the plan. */
    @Test
    @Config(qualifiers = "de-w360dp-h2600dp-xhdpi")
    fun thePlanHasRoomForLongDurations() {
        val order = PROGRAMS.getValue(ADVENT.id)
        server.on("GET", program) { 200 to json.encodeToString(Program.serializer(), order.copy(items = order.items.map { it.copy(minutes = 120) })) }
        showPlan()
        for (scale in listOf(1f, 1.15f, 1.3f, 2f)) {
            compose.runOnIdle { larger = scale }
            settle(1)
            assertFits("15:00", "17:00", "120 Min.", "JW", "WÄHREND DES EVENTS", "Du bist dabei")
            // Twice as large the bar's date is too long for a line that can still be read
            if (scale < 2f) assertFits(Dates.eventWhen(context, ADVENT))
            val initials = compose.onNodeWithText("JW", useUnmergedTree = true).fetchSemanticsNode()
            assertTrue("$scale: ${initials.size}", initials.size.height <= with(compose.density) { 18.dp.toPx() })
        }
    }

    @Test
    fun anItemWithATaskOfAnotherNameSaysWhatTheOrderCallsIt() {
        open("Kaffee & Plätzchen")
        text("Kuchenbuffet").assertExists()
        text("Im Ablauf als „Kaffee & Plätzchen“").assertExists()
        // In the order it goes by its own name, as a task of the whole event by the task's
        tap(row("Wann?"))
        block().assertTextEquals("Kaffee & Plätzchen")
        tap(text("Ganzes Event"))
        text("Kuchenbuffet").assertExists()
        tap(text("Speichern"))
        settle()
        assertEquals(listOf("p1", "p2", "p3", "p4", "p6", "p7"), savedItems().map { it.text("id") })
        assertEquals(0, server.calls("POST", duties).size)
    }

    @Test
    fun anExistingTaskAsksRightAway() {
        server.on("POST", "/api/events/duties/d7/assign") { 200 to "{}" }
        open("Abbau")
        // Nobody does the Abbau yet: Wer shows the people at once, the first one fills its open place
        tap(row("Wer hilft?"))
        tap(face("Tim"))
        tap(text("1 Person anfragen"))
        settle()
        val assigned = server.calls("POST", "/api/events/duties/d7/assign").map { it.json().text("targetUserId") }
        assertEquals(listOf("u-tim"), assigned)
    }

    @Test
    fun moreAreAskedForATaskWithPeople() {
        open("Aufbau")
        tap(row("Wer hilft?, Jonas und Mia, 2 zugesagt"))
        text("Jonas Weber").assertExists()
        tap(text("Weitere anfragen"))
        tap(face("Anna"))
        tap(text("1 Person anfragen"))
        settle()
        val asked = server.calls("POST", duties).map { it.json() }
        assertEquals(listOf("Aufbau" to "u-anna"), asked.map { it.text("roleName") to it.text("targetUserId") })
    }

    @Test
    fun theLastPersonGoesAndTheTaskStays() {
        server.on("DELETE", "/api/events/duties/d6") { 200 to "{}" }
        open("Technik")
        tap(row("Wer hilft?, Tim, angefragt"))
        tap(compose.onNodeWithContentDescription("Tim Becker entfernen"))
        text("Tim Becker aus „Technik“ entfernen?").assertExists()
        tap(text("Entfernen"))
        settle()
        assertEquals(1, server.calls("DELETE", "/api/events/duties/d6").size)
        val added = server.calls("POST", duties).map { it.json() }
        assertEquals(listOf("Technik" to null), added.map { it.text("roleName") to it.text("targetUserId") })
    }

    @Test
    fun anItemLeavesTheOrderAndStaysAsATask() {
        open("Konzert des Gospelchors")
        tap(row("Wann?, 17:05 – 17:35 Uhr"))
        tap(text("Ganzes Event"))
        tap(text("Speichern"))
        settle()
        assertEquals(listOf("Konzert des Gospelchors"), server.calls("POST", duties).map { it.json().text("roleName") })
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p6"), savedItems().map { it.text("id") })
    }

    /** One of two songs goes to the whole event: it becomes a task of its own there, and the band stays for the other one. The last one takes it along. */
    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun oneOfTwoSongsBecomesATaskOfItsOwn() {
        val stays = "Wer dabei ist, bleibt für „Tochter Zion“ dabei."
        fun names() = said()!!.filter { it in listOf("Macht hoch die Tür", "Tochter Zion", "Lobpreis") }
        open("Macht hoch die Tür")
        keepTheOrder()
        tap(row("Wann?"))
        tap(text("Ganzes Event"))
        assertWhole(text("Wird eine Aufgabe für das ganze Event, ohne Uhrzeit und Tonart. $stays"), text("Speichern"))
        assertEquals(listOf("Tochter Zion", "Macht hoch die Tür"), names())
        draw("plan-entry-song-whole")
        back()
        assertWhole(row("Wann?, Während des ganzen Events, $stays"))
        draw("plan-entry-song-whole-row")
        tap(text("Speichern"))
        settle()
        val added = { server.calls("POST", duties).map { it.json() }.map { it.text("roleName") to it.text("targetUserId") } }
        assertEquals(listOf("Macht hoch die Tür" to null), added())
        assertEquals(listOf("p1", "p3", "p4", "p5", "p6", "p7"), savedItems().map { it.text("id") })

        openAgain("Tochter Zion")
        tap(row("Wann?"))
        tap(text("Ganzes Event"))
        text("Wird eine Aufgabe für das ganze Event, ohne Uhrzeit und Tonart.").assertExists()
        assertEquals(listOf("Lobpreis"), names())
        tap(text("Speichern"))
        settle()
        assertEquals(1, added().size)
        assertEquals(listOf("p1", "p4", "p5", "p6", "p7"), savedItems().map { it.text("id") })
    }

    /** The order has the task of the item elsewhere too, so it cannot be one of the whole event: only this place goes, and the sheet says so. */
    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun anItemWhoseTaskIsElsewhereOnlyLosesItsPlace() {
        val stays = "Wer dabei ist, bleibt für „Ankommen & Punsch“ dabei."
        val order = PROGRAMS.getValue(ADVENT.id)
        server.on("GET", program) { 200 to json.encodeToString(Program.serializer(), order.copy(items = order.items + ProgramItem("p8", "Punschstand", 10, ""))) }
        open("Punschstand")
        tap(row("Wann?"))
        text("Ganzes Event").assertDoesNotExist()
        tap(text("Ohne Platz"))
        assertWhole(text("Bleibt an anderer Stelle im Ablauf, nur dieser Platz fällt weg. $stays"), text("Speichern"))
        draw("plan-entry-elsewhere")
        back()
        assertWhole(row("Wann?, Nur noch an anderer Stelle im Ablauf, $stays"))
        draw("plan-entry-elsewhere-row")
        tap(text("Speichern"))
        settle()
        assertEquals(order.items.map { it.id }, savedItems().map { it.text("id") })
        assertEquals(0, server.calls("POST", duties).size)
    }

    @Test
    fun deletingAsksInTheFooter() {
        open("Andacht")
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("„Andacht“ löschen?").assertExists()
        tap(text("Löschen"))
        settle()
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p7"), savedItems().map { it.text("id") })
    }

    /** Two songs are on the task "Lobpreis" with the band: the one that is deleted goes alone, and the band goes with the last. */
    @Test
    fun deletingTakesOnlyTheEntryThatWasTapped() {
        val band = "/api/events/duties/d4"
        server.on("DELETE", band) { 200 to "{}" }
        open("Macht hoch die Tür")
        keepTheOrder()
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("„Macht hoch die Tür“ löschen?").assertExists()
        text("Wer dabei ist, bleibt für „Tochter Zion“ dabei.").assertExists()
        tap(text("Löschen"))
        settle()
        assertEquals(listOf("p1", "p3", "p4", "p5", "p6", "p7"), savedItems().map { it.text("id") })
        assertEquals(0, server.calls("DELETE", band).size)

        tap(text("Tochter Zion"))
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("„Tochter Zion“ mit allen Anfragen dafür löschen?").assertExists()
        tap(text("Löschen"))
        settle()
        assertEquals(listOf("p1", "p4", "p5", "p6", "p7"), savedItems().map { it.text("id") })
        assertEquals(1, server.calls("DELETE", band).size)
    }

    /** The question names the song at once, also when the songbook the sheet loads for itself does not arrive. */
    @Test
    fun aSongHasItsNameWithoutTheSongbook() {
        showPlan()
        server.on("GET", "/api/songs") { 500 to "{}" }
        openAgain("Macht hoch die Tür")
        text("Macht hoch die Tür · aus dem Liederbuch").assertExists()
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("„Macht hoch die Tür“ löschen?").assertExists()
    }

    /** Someone else takes the tapped song out of the order while its sheet is open: the other song of its task does not take its place there. */
    @Test
    fun anEntryThatIsGoneIsNotTakenForAnother() {
        val band = "/api/events/duties/d4"
        server.on("DELETE", band) { 200 to "{}" }
        open("Macht hoch die Tür")
        val order = PROGRAMS.getValue(ADVENT.id)
        server.on("GET", program) { 200 to json.encodeToString(Program.serializer(), order.copy(items = order.items.filter { it.id != "p2" })) }
        plan { duties -> duties.filter { it.id != "d7" } }
        settle()
        // The plan behind the sheet has only the other song by now
        text("Macht hoch die Tür").assertDoesNotExist()
        text("Macht hoch die Tür · aus dem Liederbuch").assertExists()
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("„Macht hoch die Tür“ löschen?").assertExists()
        tap(text("Löschen"))
        settle()
        assertNull(said())
        assertEquals(0, server.calls("PUT", program).size)
        assertEquals(0, server.calls("DELETE", band).size)
    }

    /** What is saved is in the plan before the sheet is gone: it goes as it was sent, its button busy. When it is not saved it stays. */
    @Test
    fun theSheetClosesAsItWasSent() {
        fun closes(button: String, meanwhile: () -> Unit = {}) {
            val sent = said()!!.map { if (it == button) WAITS else it }
            val film = film(300) {
                text(button).performClick()
                repeat(2) { compose.mainClock.advanceTimeByFrame() }
                meanwhile()
            }
            assertNull(button, said())
            film.dropWhile { button in it }.forEach { assertEquals(sent, it) }
        }
        server.on("PUT", program) { 500 to "{}" }
        open(null)
        type("Begrüßung")
        tap(row("Wann?"))
        tap(text("Im Ablauf"))
        tap(text("Fertig"))
        tap(text("Hinzufügen"))
        settle()
        text("Hinzufügen").assertIsEnabled()
        keepTheOrder()
        closes("Hinzufügen")

        tap(text("Konzert des Gospelchors"))
        tap(row("Wann?"))
        tap(text("Ganzes Event"))
        closes("Speichern")

        tap(text("Andacht"))
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        // While it is deleted, a tap on the rest of the sheet does not take the question back any more
        val tapped = CountDownLatch(1)
        server.on("PUT", program) { tapped.await(10, TimeUnit.SECONDS); 200 to server.calls("PUT", program).last().body }
        row("Wann?").performTouchInput { down(center); cancel() }
        closes("Löschen") { row("Wann?").performClick(); tapped.countDown() }
        assertEquals(listOf("Ankommen & Punsch", "", "", "Krippenspiel der Kinder", "Kaffee & Plätzchen", "Begrüßung"), savedItems().map { it.text("title") })

        tap(text("Macht hoch die Tür"))
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        assertTrue("Wer dabei ist, bleibt für „Tochter Zion“ dabei." in said()!!)
        closes("Löschen")
        assertEquals(listOf("", "s2"), savedItems().take(2).map { it.text("songId") })
    }

    /** On the way from one state of the sheet to the next it says nothing that belongs to neither, and what goes is whole until it is gone. */
    @Test
    fun whatLeavesStaysAsItWas() {
        fun List<String>.part(first: String, last: String) = (indexOf(first) to indexOf(last)).let { (from, to) -> if (from in 0..to) subList(from, to + 1) else null }
        // The names that are offered, the page with the people to pick and the one with those on the entry
        val wholes = listOf("Lied" to "Wer hilft?", "Wer hilft?" to "Frauenkreis", "Wer hilft?" to "Weitere anfragen")
        fun turns(button: String? = null, act: () -> Unit = { text(button!!).performClick() }) {
            val before = said()!!
            val film = film(45, act)
            film.forEach { now -> assertEquals(emptyList<String>(), now.filter { it !in before && it !in film.last() && it != WAITS }) }
            film.dropWhile { WAITS !in it }.forEach { assertFalse(button, button in it) }
            wholes.forEach { (first, last) ->
                val whole = before.part(first, last) ?: return@forEach
                film.mapNotNull { it.part(first, last) }.forEach { assertEquals(whole, it) }
            }
        }
        open(null)
        // A song out of two that are offered, its key once it is written over, and a task that is offered
        type("acht")
        assertEquals(listOf("Lied", "Macht hoch die Tür", "Stille Nacht", "Wer hilft?"), said()!!.part("Lied", "Wer hilft?"))
        turns("Stille Nacht")
        row("Tonart B").assertExists()
        turns { name().performTextInput(" singen") }
        name().performTextReplacement("Schl")
        settle(2)
        turns("Schlüsseldienst")
        // The minutes
        tap(row("Wann?"))
        tap(text("Im Ablauf"))
        turns("Ganzes Event")
        back()
        back()

        // Tim is asked for an item that names its people only as text: it becomes a task that has Tim on it
        keepTheOrder()
        server.on("POST", duties) {
            if (server.calls("POST", duties).last().json().text("targetUserId") == "u-tim")
                plan { it + Duty(id = "d8", event = ADVENT.id, roleName = "Krippenspiel der Kinder", requestedUser = "u-tim", requestedUserName = "Tim Becker", status = "requested") }
            200 to "{}"
        }
        server.on("DELETE", "/api/events/duties/d8") { plan { duties -> duties.filter { it.id != "d8" } }; 200 to "{}" }
        tap(text("Krippenspiel der Kinder"))
        tap(row("Wer hilft?"))
        tap(face("Tim"))
        turns("1 Person anfragen")
        // Back without asking who was picked, and then nobody is on it any more
        tap(text("Weitere anfragen"))
        tap(face("Anna"))
        turns { goBack() }
        tap(compose.onNodeWithContentDescription("Tim Becker entfernen"))
        turns("Entfernen")
        row("Wer hilft?").assertExists()
    }

    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun theSheetGoesOneWayWithTheKeyboard() = goesOneWay(FakeKeyboard(compose, 312.dp))

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-xhdpi")
    fun theSheetGoesOneWayWithTheKeyboardOnASmallPhone() = goesOneWay(FakeKeyboard(compose, 260.dp))

    /** A new entry in and out of the keyboard: whatever a tap moves, the sheet's top edge never turns back on its way, and nothing of it is left under the keyboard. */
    private fun goesOneWay(keyboard: FakeKeyboard) {
        showPlan()
        text("Eintrag hinzufügen").performScrollTo()
        settle()
        compose.mainClock.autoAdvance = false
        fun step(what: String, act: () -> Unit): List<Float> {
            act()
            val tops = List(45) {
                keyboard.frame()
                compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).fetchSemanticsNodes().firstOrNull()?.let { it.boundsInRoot.top / compose.density.density }
            }.filterNotNull()
            val (from, to) = tops.first() to tops.last()
            assertTrue("$what: $tops", tops.zipWithNext().all { (a, b) -> if (to < from) b <= a + 1 else b >= a - 1 })
            // At rest its button stands on the keyboard or the bar: scrolling to what is written does not drag the sheet down
            compose.onAllNodes(hasText("Hinzufügen") or hasText("Fertig")).fetchSemanticsNodes().forEach {
                val end = it.root!!.semanticsOwner.rootSemanticsNode.size.height - keyboard.covered
                assertEquals(what, end - with(compose.density) { 16.dp.toPx() }, it.positionInRoot.y + it.size.height, 1f)
            }
            return tops
        }
        fun tapped(node: SemanticsNodeInteraction) = step(node.toString()) { node.performClick() }

        // It opens for the name, and it is where it stays as soon as the keyboard is
        val opening = step("opens") { text("Eintrag hinzufügen").performClick() }
        name().assertIsFocused()
        assertEquals(opening.last(), opening[25], 2f)
        step("types") { name().performTextInput("Begrüßung") }
        tapped(row("Wer hilft?"))
        assertEquals(0, keyboard.up)
        tapped(compose.onNode(hasSetTextAction()))
        assertTrue(keyboard.up > 0)
        tapped(text("Fertig"))
        assertEquals(0, keyboard.up)
        tapped(name())
        step("types") { name().performTextReplacement("stille") }
        tapped(text("Stille Nacht"))
        assertEquals(0, keyboard.up)
        tapped(name())
        step("writes over the song") { name().performTextReplacement("") }
        tapped(text("Lied"))
        assertTrue(keyboard.up > 0)
        tapped(text("Stille Nacht"))
        tapped(compose.onNodeWithContentDescription("Notiz"))
        tapped(row("Wann?"))
        assertEquals(0, keyboard.up)
        tapped(number())
        assertTrue(keyboard.up > 0)
        step("types") { number().performTextReplacement("45") }
        tapped(text("Fertig"))
        assertEquals(0, keyboard.up)
        tapped(row("Wann?"))
        tapped(text("Ganzes Event"))
        tapped(text("Im Ablauf"))
        tapped(text("Fertig"))
    }

    @Test
    fun backTakesOneStepBack() {
        open("Aufbau")
        tap(row("Wer hilft?"))
        tap(text("Weitere anfragen"))
        face("Anna").assertExists()
        // From the people to pick to those on the task, from there to the entry
        back()
        face("Anna").assertDoesNotExist()
        compose.onNodeWithContentDescription("Jonas Weber entfernen").assertExists()
        back()
        row("Wann?").assertExists()
        // A question is taken back first, then the sheet closes
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("Löschen").assertExists()
        back()
        text("Löschen").assertDoesNotExist()
        row("Wann?").assertExists()
        back()
        row("Wann?").assertDoesNotExist()
    }

    private companion object {
        /** In what the sheet says: a button at work. */
        const val WAITS = "…"
    }
}

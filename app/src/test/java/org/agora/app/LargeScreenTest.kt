package org.agora.app

import android.app.Application
import android.content.Context
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.allowHardware
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import org.agora.app.data.local.ThemeMode
import org.agora.app.ui.AgoraApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The whole app on a phone, a tablet and a desktop window, signed in to [SampleCommunity]: phones keep the header and
 * the bottom bar; from 600dp the navigation is a rail on the left, from 1024dp the sidebar with the community's name,
 * the pages' names and the own profile at its foot, whose menu opens upwards. The navigation stays beside pages, and
 * picking the tab under a page goes back to it. The finances show in two panes on a desktop, mentoring as a messenger
 * (the conversations beside the open chat) on tablets and desktops. With -PscreenshotsOut=<dir> the screens are saved
 * there as pictures.
 */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35])
class LargeScreenTest {
    @get:Rule val compose = createComposeRule()

    private val out = System.getProperty("agora.screenshots.out").orEmpty()
    private val server = FakeServer()
    private lateinit var container: AppContainer

    @Before
    fun start() {
        container = AppContainer(ApplicationProvider.getApplicationContext())
        SampleCommunity.serve(server, container.json)
        // Like AgoraApplication, decoded with BitmapFactory into software bitmaps (Robolectric has no ImageDecoder)
        SingletonImageLoader.setUnsafe { ctx ->
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { container.api.http }))
                add(coil3.decode.BitmapFactoryDecoder.Factory())
            }.allowHardware(false).build()
        }
        runBlocking {
            container.sessionStore.setTheme(ThemeMode.LIGHT)
            container.sessionStore.setBaseUrl(server.base)
            container.sessionStore.setAppName(SampleCommunity.APP_NAME)
            container.sessionStore.setSession("token", SampleCommunity.treasurer)
            container.store.restore()
        }
        compose.setContent { AgoraApp(container, null) }
        settle()
    }

    @After
    fun stop() {
        runBlocking { runCatching { container.sessionStore.clearSession() } }
        server.close()
    }

    /** Lets what loads on its own threads arrive. */
    private fun settle(rounds: Int = 8) = repeat(rounds) {
        Thread.sleep(150)
        compose.waitForIdle()
    }

    private fun draw(name: String) {
        settle(3)
        if (out.isNotBlank()) compose.onRoot().captureRoboImage("$out/$name.png")
    }

    /** The navigation entry [label] (bottom bar, rail or sidebar: a selectable tab). */
    private fun entry(label: String): SemanticsNodeInteraction = compose.onNode(isSelectable() and hasText(label), useUnmergedTree = false)

    /** Home's greeting for [name] at whatever hour the test runs: "Good morning", "Hello" or "Good evening". */
    private fun greeting(name: String): SemanticsMatcher {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return listOf(R.string.home_greeting_morning, R.string.home_greeting_day, R.string.home_greeting_evening)
            .map { hasText("${context.getString(it)}, $name", substring = true) }
            .reduce { a, b -> a or b }
    }

    /** The field to write a message in: the text field furthest right (the conversations' filter is on the left). */
    private fun composer(): SemanticsNodeInteraction {
        val fields = compose.onAllNodes(hasSetTextAction())
        return fields[fields.fetchSemanticsNodes().withIndex().maxBy { it.value.boundsInRoot.left }.index]
    }

    private fun SemanticsNodeInteraction.left(): Dp = getUnclippedBoundsInRoot().left
    private fun SemanticsNodeInteraction.top(): Dp = getUnclippedBoundsInRoot().top

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun messagesOfAChatShowOnceAndAboveItsInput() {
        server.on("POST", "/api/mentoring/threads/th1/messages") { 403 to """{"error":"This chat is closed."}""" }
        entry("Mentoring").performClick()
        settle()
        compose.onNodeWithText("Seeker 4F2A").performClick()
        settle()
        composer().performTextInput("Hello")
        compose.onNode(hasContentDescription("Send")).performClick()
        settle()
        val message = compose.onNodeWithText("This chat is closed.", substring = true).getUnclippedBoundsInRoot()
        assertTrue("it covers the input", message.bottom <= composer().top())
        draw("chat-message")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun desktopHasTheSidebar() {
        // Names one below the other on the left, the community's name above them
        val home = entry("Home")
        val finances = entry("Finances")
        assertTrue("sidebar on the left", home.left() < 248.dp && finances.left() < 248.dp)
        assertTrue("entries one below the other", finances.top() > home.top())
        home.assertIsSelected()
        compose.onAllNodesWithText(SampleCommunity.APP_NAME)[0].assertExists()
        compose.onNodeWithText("Anna Berg", useUnmergedTree = true).assertExists()
        draw("sidebar-home")

        finances.performClick()
        settle()
        finances.assertIsSelected()
        compose.onNodeWithText("CURRENT BALANCE", useUnmergedTree = true).assertExists()
        draw("sidebar-finances")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun profileMenuOpensUpwardsFromTheSidebarFoot() {
        val profile = compose.onNode(hasContentDescription("Profile menu"))
        val foot = profile.getUnclippedBoundsInRoot()
        profile.performClick()
        settle()
        val settings = compose.onNodeWithText("Settings")
        settings.assertExists()
        // Above the profile, in line with it
        assertTrue("menu above the profile", settings.getUnclippedBoundsInRoot().bottom <= foot.top + 8.dp)
        assertTrue("menu starts at the sidebar", settings.left() < 248.dp)
        draw("sidebar-profile-menu")

        // A page opens beside the sidebar, which stays; the tab under it brings the tab back
        settings.performClick()
        settle()
        compose.onNodeWithText("Appearance", substring = true, useUnmergedTree = true).assertExists()
        assertTrue(entry("Home").left() < 248.dp)
        draw("sidebar-settings")
        entry("Home").performClick()
        settle()
        compose.onNodeWithText("Appearance", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNode(greeting("Anna"), useUnmergedTree = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun desktopFinancesInTwoPanes() {
        entry("Finances").performClick()
        settle()
        // The balance and the requests beside the history, which starts at the top
        val history = compose.onNodeWithText("History", useUnmergedTree = true)
        val balance = compose.onNodeWithText("CURRENT BALANCE", useUnmergedTree = true)
        assertTrue("balance beside the history", balance.left() > history.left() + 400.dp)
        assertTrue("requests in the side column", compose.onNodeWithText("Miriam Okafor", useUnmergedTree = true).left() > history.left() + 400.dp)
        draw("finances-overview")

        // The member list beside the chosen member
        compose.onNodeWithText("Member list", useUnmergedTree = true).performClick()
        settle()
        compose.onNodeWithText("Choose a member", useUnmergedTree = true).assertExists()
        draw("finances-members-none")
        compose.onNodeWithText("Jonas Keller", useUnmergedTree = true).performClick()
        settle()
        compose.onNodeWithText("Choose a member", useUnmergedTree = true).assertDoesNotExist()
        // Name in the list and in the pane; the pane has the treasury's actions
        assertEquals(2, compose.onAllNodesWithText("Jonas Keller", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue(compose.onNodeWithText("Record payment", substring = true, useUnmergedTree = true).left() > 500.dp)
        draw("finances-members")
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletFinancesInOnePane() {
        entry("Finances").performClick()
        settle()
        val history = compose.onNodeWithText("History", useUnmergedTree = true)
        val balance = compose.onNodeWithText("CURRENT BALANCE", useUnmergedTree = true)
        assertTrue("balance above the history", balance.top() < history.top())
        draw("rail-finances")
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletHasTheRail() {
        val home = entry("Home")
        val mentoring = entry("Mentoring")
        assertTrue("rail on the left", home.left() < 80.dp && mentoring.left() < 80.dp)
        assertTrue("entries one below the other", mentoring.top() > home.top())
        draw("rail-home")
        mentoring.performClick()
        settle()
        mentoring.assertIsSelected()
        // Room for the messenger beside the rail
        compose.onNodeWithText("No conversation selected", useUnmergedTree = true).assertExists()
        draw("rail-mentoring")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun desktopMentoringIsAMessenger() {
        entry("Mentoring").performClick()
        settle()
        // The conversations on the left of the frame, the chat beside them; none chosen yet
        compose.onNodeWithText("No conversation selected", useUnmergedTree = true).assertExists()
        val seeker = compose.onNodeWithText("Seeker 4F2A")
        val listLeft = seeker.left()
        assertTrue("conversations next to the sidebar", listLeft < 248.dp + 120.dp)
        assertTrue("tabs in the head's row", compose.onNodeWithText("Find mentors", useUnmergedTree = true).top() < seeker.top())
        draw("messenger-none")

        seeker.performClick()
        settle()
        compose.onNodeWithText("No conversation selected", useUnmergedTree = true).assertDoesNotExist()
        val theirs = compose.onNodeWithText("Maybe one concrete thing", substring = true, useUnmergedTree = true)
        val mine = compose.onNodeWithText("Then let's start there", substring = true, useUnmergedTree = true)
        assertTrue("the chat beside the conversations", theirs.left() > listLeft + 300.dp)
        assertTrue("one's own messages on the right", mine.left() > theirs.left() + 100.dp)
        // The days above their messages, the seeker anonymous in the chat's head
        assertTrue("yesterday above today", compose.onNodeWithText("Yesterday", useUnmergedTree = true).top() < compose.onNodeWithText("Today", useUnmergedTree = true).top())
        compose.onNodeWithText("Confidential & anonymous", useUnmergedTree = true).assertExists()
        compose.onNode(hasContentDescription("Options")).assertExists()
        draw("messenger-chat")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun messengerSendsWithEnter() {
        entry("Mentoring").performClick()
        settle()
        compose.onNodeWithText("Jonas Keller").performClick()
        settle()
        compose.onNodeWithText("Start the conversation", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Your confidential mentor", useUnmergedTree = true).assertExists()
        draw("messenger-empty")

        val posted = { server.calls("POST", "/api/mentoring/threads/th2/messages") }
        composer().performTextInput("See you on Sunday")
        // Shift+Enter is the new line, Enter sends (a hardware keyboard)
        composer().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Enter) } }
        settle()
        assertEquals("Shift+Enter does not send", 0, posted().size)
        composer().performKeyInput { pressKey(Key.Enter) }
        settle()
        assertEquals(1, posted().size)
        assertEquals("See you on Sunday", posted().single().json()["text"]?.jsonPrimitive?.content)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun homeMessagesOpenInTheMessenger() {
        // Home's new messages: the conversation opens in the mentoring tab, beside the others
        compose.onNodeWithText("Seeker 4F2A").performClick()
        settle()
        entry("Mentoring").assertIsSelected()
        compose.onNodeWithText("Maybe one concrete thing", substring = true, useUnmergedTree = true).assertExists()
        assertEquals("in the list and in the chat's head", 2, compose.onAllNodesWithText("Seeker 4F2A", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun desktopMentorsSideBySide() {
        entry("Mentoring").performClick()
        settle()
        compose.onNodeWithText("Find mentors", useUnmergedTree = true).performClick()
        settle()
        val jonas = compose.onNodeWithText("Jonas Keller", useUnmergedTree = true)
        val miriam = compose.onNodeWithText("Miriam Okafor", useUnmergedTree = true)
        assertTrue("two in a row", jonas.left() > miriam.left() + 300.dp && miriam.top() > jonas.top())
        draw("messenger-mentors")
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun phoneOpensAConversationAsAPage() {
        entry("Mentoring").performClick()
        settle()
        compose.onNodeWithText("No conversation selected", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Seeker 4F2A").performClick()
        settle()
        // A page of its own over the tab: the messages under their days, no bottom bar
        compose.onNodeWithText("Maybe one concrete thing", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Yesterday", useUnmergedTree = true).assertExists()
        entry("Home").assertDoesNotExist()
        draw("phone-chat")
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun phoneKeepsTheBottomBar() {
        val home = entry("Home")
        val finances = entry("Finances")
        assertTrue("bottom bar at the bottom", home.top() > 700.dp)
        assertEquals("tabs side by side", home.top().value, finances.top().value, 1f)
        assertTrue(finances.left() > home.left())
        draw("phone-home")
    }
}

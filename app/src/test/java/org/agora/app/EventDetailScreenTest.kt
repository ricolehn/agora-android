package org.agora.app

import android.app.Application
import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.allowHardware
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.serialization.json.Json
import org.agora.app.EventSamples.ADVENT
import org.agora.app.EventSamples.BAND
import org.agora.app.EventSamples.LENA
import org.agora.app.EventSamples.MAX
import org.agora.app.EventSamples.SKI
import org.agora.app.data.local.ThemeMode
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.User
import org.agora.app.ui.components.LocalPictureVersions
import org.agora.app.ui.components.ProvideAppLocals
import org.agora.app.ui.events.EventDetailScreen
import org.agora.app.ui.theme.AgoraTheme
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
import java.io.File
import kotlin.math.roundToInt

/**
 * The details of an event (EventDetailScreen) for a highlight with a picture, a plan and a registration seen by its
 * organiser, a Termin with a request to a member, and a weekend away that is booked out and has no plan. With
 * -PscreenshotsOut=<dir> the drawings are saved there as pictures: the first screen, the whole page on a tall screen,
 * the plan's tab, the attendees opened and the tabs pinned under the top.
 */
@OptIn(DelicateCoilApi::class, ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "de-w411dp-h914dp-xhdpi")
class EventDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out = System.getProperty("agora.screenshots.out").orEmpty()
    private val server = FakeServer()
    private val json = Json { encodeDefaults = true }
    private var theme by mutableStateOf(ThemeMode.LIGHT)
    private var shown by mutableStateOf<Pair<AgoraEvent, User>?>(null)
    private var container: AppContainer? = null

    @Before
    fun serve() = EventSamples.serve(server, json)

    @After
    fun stop() = server.close()

    /** Opens the details of [event] as [user] sees them (afresh, when another event was open). */
    private fun show(event: AgoraEvent, user: User) {
        if (container != null) {
            compose.runOnIdle { shown = event to user }
            settle()
            return
        }
        val app = AppContainer(context).apply {
            api.baseUrl = server.base
            api.token = "token"
        }
        container = app
        // Like AgoraApplication, but decoded with BitmapFactory into software bitmaps (Robolectric has no ImageDecoder)
        SingletonImageLoader.setUnsafe { ctx ->
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { app.api.http }))
                add(coil3.decode.BitmapFactoryDecoder.Factory())
            }.allowHardware(false).build()
        }
        app.store.updateData { it.copy(loaded = true, events = EventSamples.EVENTS, groups = EventSamples.GROUPS) }
        shown = event to user
        compose.setContent {
            AgoraTheme(theme) {
                ProvideAppLocals(app, SnackbarHostState()) {
                    // Nobody has a profile picture: initials, as for most members
                    CompositionLocalProvider(LocalPictureVersions provides emptyMap()) {
                        shown?.let { (open, viewer) ->
                            key(open.id, viewer.userId) { EventDetailScreen(open.id, viewer, onBack = {}, onEdit = {}) }
                        }
                    }
                }
            }
        }
        settle()
    }

    /** Lets what loads on its own threads (attendees, plan, cover) arrive. */
    private fun settle(rounds: Int = 8) = repeat(rounds) {
        Thread.sleep(200)
        compose.waitForIdle()
    }

    /** Saves the whole screen as [name] with -PscreenshotsOut. */
    private fun draw(name: String) {
        settle(3)
        if (out.isNotBlank()) captureScreenRoboImage("$out/$name.png")
    }

    private val samples = listOf(Triple("advent", ADVENT, LENA), Triple("band", BAND, MAX), Triple("ski", SKI, MAX))

    /** Every sample in the light and the dark theme, as [prefix]-<sample>[-dark]. */
    private fun drawAll(prefix: String) = samples.forEach { (name, event, user) ->
        compose.runOnIdle { theme = ThemeMode.LIGHT }
        show(event, user)
        draw("$prefix-$name")
        compose.runOnIdle { theme = ThemeMode.DARK }
        settle()
        draw("$prefix-$name-dark")
    }

    /** [name] in the light and then the dark theme. */
    private fun drawBoth(name: String) {
        compose.runOnIdle { theme = ThemeMode.LIGHT }
        draw(name)
        compose.runOnIdle { theme = ThemeMode.DARK }
        draw("$name-dark")
        compose.runOnIdle { theme = ThemeMode.LIGHT }
    }

    @Test
    fun drawsTheFirstScreen() = drawAll("event")

    /** The description starts on the first screen; with -PscreenshotsOut where it starts is written down too. */
    @Test
    fun theDescriptionStartsOnTheFirstScreen() {
        val first = mapOf("advent" to "Zum dritten Advent", "band" to "Wir proben die Lieder", "ski" to "Drei Tage Schnee")
        val tops = samples.map { (name, event, user) ->
            show(event, user)
            val node = compose.onAllNodesWithText(first.getValue(name), substring = true).onFirst().fetchSemanticsNode()
            val top = node.boundsInRoot.top / node.layoutInfo.density.density
            assertTrue("$name: the description starts at ${top.roundToInt()}dp", top < 914 - 40)
            "$name ${top.roundToInt()}"
        }
        if (out.isNotBlank()) File(out, "description-top.txt").writeText(tops.joinToString("\n"))
    }

    /** Max is asked for "Ton & Licht" and says yes right in the plan's row. */
    @Test
    fun theViewerAnswersARequestInThePlan() {
        server.on("POST", "/api/events/duties/b1/respond") { 200 to "{}" }
        show(BAND, MAX)
        compose.onNodeWithText("Zusagen").assertDoesNotExist()
        compose.onNodeWithText("Ablauf").performClick()
        settle(2)
        compose.onNodeWithText("Zusagen").performClick()
        settle(3)
        val answers = server.calls("POST", "/api/events/duties/b1/respond")
        assertEquals(1, answers.size)
        assertEquals("accept", answers.last().json()["action"].toString().trim('"'))
    }

    /**
     * The bar at the foot, the only place to sign up and off: Lena, signed up, signs off; Max joins the waiting list of
     * the booked-out Skifreizeit, which has no plan and so no tabs.
     */
    @Test
    fun theBarAtTheFootSignsUpAndOff() {
        server.on("POST", "/api/events/${ADVENT.id}/register") { 200 to "{}" }
        server.on("POST", "/api/events/${SKI.id}/register") { 200 to "{}" }
        show(ADVENT, LENA)
        compose.onNodeWithText("Du bist dabei").assertExists()
        compose.onNodeWithText("Abmelden").performClick()
        settle(3)
        assertEquals(listOf("cancel"), server.calls("POST", "/api/events/${ADVENT.id}/register").map { it.json()["action"].toString().trim('"') })
        show(SKI, MAX)
        compose.onNodeWithText("Infos").assertDoesNotExist()
        compose.onNodeWithText("Ausgebucht").assertExists()
        compose.onNodeWithText("Warteliste").performClick()
        settle(3)
        assertEquals(listOf("register"), server.calls("POST", "/api/events/${SKI.id}/register").map { it.json()["action"].toString().trim('"') })
    }

    /** The registration card opens its attendees and the waiting list on a tap. */
    @Test
    @Config(qualifiers = "de-w411dp-h2600dp-xhdpi")
    fun theAttendeesOpenInTheCard() {
        show(SKI, MAX)
        compose.onNodeWithText("Pia Wolf", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Teilnehmer").performClick()
        settle(3)
        compose.onNodeWithText("Warteliste · 3", ignoreCase = true).assertExists()
        compose.onAllNodesWithText("Pia", substring = true).onFirst().assertExists()
        drawBoth("event-whole-ski-attendees")
    }

    /** The plan's tab, straight on the page: the order and the tasks of the Adventsfeier, the tasks of the Bandprobe. */
    @Test
    fun drawsThePlanTab() {
        show(ADVENT, LENA)
        compose.onNodeWithText("Ablauf").performClick()
        settle(2)
        compose.onNodeWithText("Dienstplan & Ablauf").assertExists()
        // The tasks without a time under their own heading, after the order of service
        compose.onNodeWithText("Während des Events", ignoreCase = true).assertExists()
        drawBoth("event-advent-plan")
        show(BAND, MAX)
        compose.onNodeWithText("Ablauf").performClick()
        drawBoth("event-band-plan")
    }

    /** Scrolled past the tabs they stay pinned under the top; a tab chosen there opens from its start, the tabs staying where they are. */
    @Test
    fun pinnedTabsFollowTheScroll() {
        show(ADVENT, LENA)
        compose.onNodeWithTag("pinned-tabs").assertDoesNotExist()
        openPinned("Ablauf")
        compose.onNodeWithTag("pinned-tabs").assertExists()
        compose.onNodeWithText("Dienstplan & Ablauf").assertExists()
        drawBoth("event-advent-pinned")
    }

    /** The plans of the Adventsfeier (order and tasks) and the Bandprobe (tasks only, one asked of Max), each whole under the pinned tabs. */
    @Test
    @Config(qualifiers = "de-w411dp-h2600dp-xhdpi")
    fun drawsTheWholeTabs() {
        show(ADVENT, LENA)
        openPinned("Ablauf")
        drawBoth("event-whole-advent-plan")
        show(BAND, MAX)
        openPinned("Ablauf")
        drawBoth("event-whole-band-plan")
    }

    /** Scrolls the page past its tabs (after the cover, the head and when and where) and chooses [tab] in the pinned ones. */
    private fun openPinned(tab: String) {
        scrollPastTheTabs()
        compose.onNode(hasText(tab) and hasAnyAncestor(hasTestTag("pinned-tabs"))).performClick()
        settle(3)
    }

    private fun scrollPastTheTabs() {
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(4)
        settle(2)
    }

    /** On a tablet: the column in the middle under the plain header, and the tabs pinned under it. */
    @Test
    @Config(qualifiers = "de-w840dp-h1200dp-xhdpi")
    fun drawsATablet() {
        show(ADVENT, LENA)
        drawBoth("event-tablet-advent")
        scrollPastTheTabs()
        compose.onNodeWithTag("pinned-tabs").assertExists()
        drawBoth("event-tablet-advent-pinned")
    }

    /** The whole page at once: a screen tall enough for all of it. */
    @Test
    @Config(qualifiers = "de-w411dp-h2600dp-xhdpi")
    fun drawsTheWholePage() = drawAll("event-whole")
}

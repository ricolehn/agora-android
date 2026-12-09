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
import org.agora.app.ui.events.EventDetailStyle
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
 * The details of an event (EventDetailScreen) in every proposed layout, for a highlight with a picture, a plan and a
 * registration seen by its organiser, a Termin with a request to a member, and a weekend away that is booked out. With
 * -PscreenshotsOut=<dir> the drawings are saved there as pictures: the first screen, the whole page on a tall screen,
 * the other tabs and the tabs pinned under the top.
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
    private var style by mutableStateOf(EventDetailStyle.Overview)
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
                            key(open.id, viewer.userId) { EventDetailScreen(open.id, viewer, onBack = {}, onEdit = {}, style = style, onStyle = null) }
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

    /** Every layout with every sample in the light and the dark theme, as [prefix]-<layout>-<sample>[-dark]. */
    private fun drawAll(prefix: String) = EventDetailStyle.entries.forEach { layout ->
        samples.forEach { (name, event, user) ->
            compose.runOnIdle { theme = ThemeMode.LIGHT; style = layout }
            show(event, user)
            draw("$prefix-${layout.letter}-$name")
            compose.runOnIdle { theme = ThemeMode.DARK }
            settle()
            draw("$prefix-${layout.letter}-$name-dark")
        }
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

    /** In every layout the description starts on the first screen; with -PscreenshotsOut where it starts is written down too. */
    @Test
    fun theDescriptionStartsOnTheFirstScreen() {
        val first = mapOf("advent" to "Zum dritten Advent", "band" to "Wir proben die Lieder", "ski" to "Drei Tage Schnee")
        val tops = EventDetailStyle.entries.flatMap { layout ->
            samples.map { (name, event, user) ->
                compose.runOnIdle { style = layout }
                show(event, user)
                val node = compose.onAllNodesWithText(first.getValue(name), substring = true).onFirst().fetchSemanticsNode()
                val top = node.boundsInRoot.top / node.layoutInfo.density.density
                assertTrue("${layout.letter} $name: the description starts at ${top.roundToInt()}dp", top < 914 - 40)
                "${layout.letter} $name ${top.roundToInt()}"
            }
        }
        if (out.isNotBlank()) File(out, "description-top.txt").writeText(tops.joinToString("\n"))
    }

    /** Max is asked for "Ton & Licht": every layout lets him say yes right from the head of the page. */
    @Test
    fun everyLayoutLetsTheViewerAnswerARequest() {
        server.on("POST", "/api/events/duties/b1/respond") { 200 to "{}" }
        EventDetailStyle.entries.forEachIndexed { i, layout ->
            compose.runOnIdle { style = layout }
            show(BAND, MAX)
            compose.onAllNodesWithText("Zusagen").onFirst().performClick()
            settle(3)
            val answers = server.calls("POST", "/api/events/duties/b1/respond")
            assertEquals("${layout.letter}: one answer more", i + 1, answers.size)
            assertEquals("accept", answers.last().json()["action"].toString().trim('"'))
        }
    }

    /** The other tabs: the plan and the people of the Adventsfeier, the people of the Skifreizeit, H's timeline. */
    @Test
    fun drawsTheTabs() {
        compose.runOnIdle { style = EventDetailStyle.Overview }
        show(ADVENT, LENA)
        compose.onAllNodesWithText("Ablauf").onFirst().performClick()
        drawBoth("event-E-advent-plan")
        compose.onAllNodesWithText("Teilnehmer").onFirst().performClick()
        drawBoth("event-E-advent-people")
        show(SKI, MAX)
        compose.onAllNodesWithText("Teilnehmer").onFirst().performClick()
        drawBoth("event-E-ski-people")
        compose.runOnIdle { style = EventDetailStyle.Compact }
        show(ADVENT, LENA)
        compose.onAllNodesWithText("Ablauf").onFirst().performClick()
        drawBoth("event-H-advent-plan")
    }

    /** Scrolled past the tabs they stay pinned under the top; a tab chosen there opens from its start, the tabs staying where they are. */
    @Test
    fun pinnedTabsFollowTheScroll() {
        compose.runOnIdle { style = EventDetailStyle.Overview }
        show(ADVENT, LENA)
        compose.onNodeWithTag("pinned-tabs").assertDoesNotExist()
        openPinned("Teilnehmer")
        compose.onNodeWithTag("pinned-tabs").assertExists()
        compose.onNodeWithText("41 von 60 Plätzen belegt", substring = true).assertExists()
        drawBoth("event-E-advent-pinned")
    }

    /** The plan (as the card in E, as the timeline in H) and the people, each whole under the pinned tabs. */
    @Test
    @Config(qualifiers = "de-w411dp-h2600dp-xhdpi")
    fun drawsTheWholeTabs() {
        listOf(EventDetailStyle.Overview, EventDetailStyle.Compact).forEach { layout ->
            compose.runOnIdle { style = layout }
            show(ADVENT, LENA)
            openPinned("Ablauf")
            drawBoth("event-whole-${layout.letter}-advent-plan")
        }
        compose.runOnIdle { style = EventDetailStyle.Overview }
        show(SKI, MAX)
        openPinned("Teilnehmer")
        drawBoth("event-whole-E-ski-people")
    }

    /** Scrolls the page past its tabs and chooses [tab] in the pinned ones. */
    private fun openPinned(tab: String) {
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(3)
        settle(2)
        compose.onNode(hasText(tab) and hasAnyAncestor(hasTestTag("pinned-tabs"))).performClick()
        settle(3)
    }

    /** On a tablet: the column in the middle under the plain header, and the tabs pinned under it. */
    @Test
    @Config(qualifiers = "de-w840dp-h1200dp-xhdpi")
    fun drawsATablet() {
        compose.runOnIdle { style = EventDetailStyle.Overview }
        show(ADVENT, LENA)
        draw("event-tablet-E-advent")
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(3)
        settle(2)
        compose.onNodeWithTag("pinned-tabs").assertExists()
        draw("event-tablet-E-advent-pinned")
    }

    /** The whole page at once: a screen tall enough for all of it. */
    @Test
    @Config(qualifiers = "de-w411dp-h2600dp-xhdpi")
    fun drawsTheWholePage() = drawAll("event-whole")
}

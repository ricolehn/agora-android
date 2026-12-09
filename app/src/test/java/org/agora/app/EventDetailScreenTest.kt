package org.agora.app

import android.app.Application
import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The details of an event (EventDetailScreen) for a highlight with a picture, a plan and a registration seen by its
 * organiser, a Termin with a request to a member, and a weekend away that is booked out. With -PscreenshotsOut=<dir>
 * the drawings are saved there as pictures: the first screen, and the whole page on a tall screen.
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
    private var style by mutableStateOf(EventDetailStyle.ForYou)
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

    /** Max is asked for "Ton & Licht": every layout lets him say yes from the page (C through "Antworten", which opens the plan). */
    @Test
    fun everyLayoutLetsTheViewerAnswerARequest() {
        server.on("POST", "/api/events/duties/b1/respond") { 200 to "{}" }
        EventDetailStyle.entries.forEachIndexed { i, layout ->
            compose.runOnIdle { style = layout }
            show(BAND, MAX)
            if (layout == EventDetailStyle.Tabs) {
                compose.onNodeWithText("Antworten").performClick()
                settle(2)
            }
            compose.onAllNodesWithText("Zusagen").onFirst().performClick()
            settle(3)
            val answers = server.calls("POST", "/api/events/duties/b1/respond")
            assertEquals("${layout.letter}: one answer more", i + 1, answers.size)
            assertEquals("accept", answers.last().json()["action"].toString().trim('"'))
        }
    }

    /** C's other tabs: the plan of the Adventsfeier, its people, the people of the Skifreizeit, the Bandprobe after "Antworten". */
    @Test
    fun drawsTheTabsOfC() {
        compose.runOnIdle { style = EventDetailStyle.Tabs }
        show(ADVENT, LENA)
        compose.onNodeWithText("Ablauf").performClick()
        drawBoth("event-C-advent-plan")
        show(SKI, MAX)
        compose.onNodeWithText("Leute", substring = true).performClick()
        drawBoth("event-C-ski-people")
        show(BAND, MAX)
        compose.onNodeWithText("Antworten").performClick()
        drawBoth("event-C-band-answer")
    }

    /** The whole page at once: a screen tall enough for all of it. */
    @Test
    @Config(qualifiers = "de-w411dp-h2600dp-xhdpi")
    fun drawsTheWholePage() = drawAll("event-whole")
}

package org.agora.app

import android.app.Application
import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
import org.agora.app.data.PlanSong
import org.agora.app.data.local.ThemeMode
import org.agora.app.data.PlanSongs
import org.agora.app.data.Program
import org.agora.app.data.model.Candidate
import org.agora.app.data.model.Candidates
import org.agora.app.ui.components.LocalPictureVersions
import org.agora.app.ui.components.ProvideAppLocals
import org.agora.app.ui.events.EventDetailScreen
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
 * The entry card of the plan in the Adventsfeier, opened by its organiser: adding (a task with people in the order, a
 * name the plan has, a song with another key) and changing an entry (a duration, asking more, taking someone off,
 * leaving the order, deleting). Checked by what reaches the server. With -PscreenshotsOut=<dir> the card is also saved
 * there as pictures on a phone, light and dark.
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

    /** Opens the Adventsfeier's plan as Lena and taps [row] (an entry of the plan), or "Eintrag hinzufügen" for null. */
    private fun open(row: String?) {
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
        app.store.updateData { it.copy(loaded = true, events = EventSamples.EVENTS, groups = EventSamples.GROUPS) }
        compose.setContent {
            AgoraTheme(theme) {
                ProvideAppLocals(app, SnackbarHostState()) {
                    CompositionLocalProvider(LocalPictureVersions provides emptyMap()) {
                        EventDetailScreen(ADVENT.id, LENA, onBack = {}, onEdit = {})
                    }
                }
            }
        }
        settle()
        compose.onNodeWithText("Ablauf").performClick()
        settle(3)
        compose.onNodeWithText(row ?: "Eintrag hinzufügen").performScrollTo().performClick()
        settle()
    }

    private fun settle(rounds: Int = 6) = repeat(rounds) {
        Thread.sleep(150)
        compose.waitForIdle()
    }

    /** Taps [node], scrolled into sight where it can scroll (the card's head and footer stay put). */
    private fun tap(node: SemanticsNodeInteraction) {
        runCatching { node.performScrollTo() }
        node.performClick()
        settle(3)
    }

    private fun text(text: String) = compose.onNodeWithText(text)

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

    /** A person or group among Wer's chips (their names also stand in the plan behind the card). */
    private fun chip(name: String) = compose.onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))

    /** A duration or key among the round choices. */
    private fun choice(label: String) = compose.onNode(hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

    private fun savedItems() = server.calls("PUT", program).last().json()["items"]!!.jsonArray.map { it.jsonObject }

    /** On a phone the footer stays in sight while the rows unfold: a new task, a song, a task with people, an item. */
    @Test
    @Config(qualifiers = "de-w411dp-h914dp-xhdpi")
    fun drawsTheCardOnAPhone() {
        open(null)
        text("Hinzufügen").assertIsDisplayed()
        draw("plan-entry-new")
        compose.onNode(hasSetTextAction() and hasContentDescription("Name des Eintrags")).performTextInput("Begrüßung")
        settle(2)
        tap(text("Noch offen"))
        tap(chip("Jonas"))
        tap(chip("Mia"))
        tap(chip("Band"))
        text("Hinzufügen & 2 anfragen").assertIsDisplayed()
        draw("plan-entry-who")
        tap(text("Während des ganzen Events"))
        tap(text("Im Ablauf"))
        tap(compose.onNodeWithContentDescription("Hier einfügen, 15:40"))
        text("Hinzufügen & 2 anfragen").assertIsDisplayed()
        draw("plan-entry-when")
        tap(text("Lied"))
        tap(text("Stille Nacht"))
        tap(text("Originaltonart"))
        text("Hinzufügen & 2 anfragen").assertIsDisplayed()
        draw("plan-entry-song")
        tap(text("Abbrechen"))
        settle()

        tap(text("Aufbau"))
        tap(text("Jonas und Mia"))
        text("Fertig").assertIsDisplayed()
        draw("plan-entry-task")
        tap(text("Fertig"))
        settle()

        tap(text("Krippenspiel der Kinder"))
        tap(text("15:40 – 16:05 Uhr"))
        tap(choice("15 Min."))
        text("Speichern").assertIsDisplayed()
        draw("plan-entry-item")
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("Löschen").assertIsDisplayed()
        draw("plan-entry-delete")
    }

    @Test
    fun aNewTaskInTheOrderAsksItsPeopleWithOneButton() {
        open(null)
        compose.onNode(hasSetTextAction() and hasContentDescription("Name des Eintrags")).performTextInput("Begrüßung")
        settle(2)
        tap(text("Noch offen"))
        tap(chip("Jonas"))
        tap(chip("Mia"))
        tap(chip("Band"))
        text("Jonas, Mia und Band").assertExists()
        text("Beim Hinzufügen: 2 Anfragen · Band wird eingeteilt").assertExists()
        text("Hinzufügen & 2 anfragen").assertExists()
        // Wann: into the order after "Tochter Zion", ten minutes by default
        tap(text("Während des ganzen Events"))
        tap(text("Im Ablauf"))
        tap(compose.onNodeWithContentDescription("Hier einfügen, 15:40"))
        text("15:40 – 15:50 Uhr").assertExists()
        text("15:40 – 15:50 · alles danach rückt 10 Min. nach hinten, Ende 17:45 Uhr").assertExists()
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
        compose.onNode(hasSetTextAction() and hasContentDescription("Name des Eintrags")).performTextInput("Aufbau")
        settle(2)
        text("„Aufbau“ gibt es schon unter „Während des Events“ – wer hier dazukommt, wird dort ergänzt.").assertExists()
        tap(text("Noch offen"))
        // Jonas and Mia do the Aufbau already
        chip("Jonas").assertDoesNotExist()
        tap(chip("Anna"))
        tap(text("Hinzufügen & anfragen"))
        settle()

        val asked = server.calls("POST", duties).map { it.json() }
        assertEquals(listOf("Aufbau" to "u-anna"), asked.map { it.text("roleName") to it.text("targetUserId") })
        assertEquals(0, server.calls("PUT", program).size)
    }

    @Test
    fun aNewSongGoesToTheEndOfTheOrderWithItsKey() {
        open(null)
        tap(text("Lied"))
        tap(text("Stille Nacht"))
        text("Franz Xaver Gruber · aus dem Liederbuch").assertExists()
        // A song goes into the order at the end, with five minutes and its original key
        text("17:35 – 17:40 Uhr").assertExists()
        tap(text("Originaltonart"))
        tap(compose.onNodeWithContentDescription("Tonart A"))
        text("Original: B").assertExists()
        tap(text("Hinzufügen"))
        settle()

        assertEquals(0, server.calls("POST", duties).size)
        val song = savedItems().last()
        assertEquals(listOf("", "s3", "A", "5"), listOf(song.text("title"), song.text("songId"), song.text("songKey"), song.text("minutes")))
    }

    @Test
    fun aKeyIsTypedEvenWhereItStartsLikeAChip() {
        open(null)
        tap(text("Lied"))
        tap(text("Stille Nacht"))
        tap(text("Originaltonart"))
        val field = compose.onNode(hasSetTextAction() and hasContentDescription("Tonart"))
        field.performTextInput("F")
        settle(2)
        field.performTextInput("#")
        settle(2)
        text("Original: B").assertExists()
        tap(text("Hinzufügen"))
        settle()
        assertEquals("F#", savedItems().last().text("songKey"))
    }

    @Test
    fun anItemSavesItsNewDurationAndKeepsItsWho() {
        open("Krippenspiel der Kinder")
        text("Punkt im Ablauf").assertExists()
        // Its who is only text: the card says so instead of asking anyone
        text("Nur als Text im Ablauf – ohne Anfrage").assertExists()
        text("Fertig").assertExists()
        tap(text("15:40 – 16:05 Uhr"))
        tap(choice("15 Min."))
        // Ten minutes shorter: what follows starts earlier
        text("15:40 – 15:55 · alles danach rückt 10 Min. nach vorne, Ende 17:25 Uhr").assertExists()
        text("Verwerfen").assertExists()
        tap(text("Speichern"))
        settle()

        assertEquals(0, server.calls("POST", duties).size)
        val item = savedItems().first { it.text("id") == "p4" }
        assertEquals(listOf("15", "Kinderkirche"), listOf(item.text("minutes"), item.text("who")))
    }

    @Test
    fun anExistingTaskAsksRightAway() {
        server.on("POST", "/api/events/duties/d7/assign") { 200 to "{}" }
        open("Abbau")
        text("Aufgabe während des Events").assertExists()
        // Nobody does the Abbau yet: Wer shows the people at once, the first one fills its open place
        tap(text("Noch offen"))
        tap(chip("Tim"))
        tap(text("1 Person anfragen"))
        settle()
        val assigned = server.calls("POST", "/api/events/duties/d7/assign").map { it.json().text("targetUserId") }
        assertEquals(listOf("u-tim"), assigned)
    }

    @Test
    fun moreAreAskedForATaskWithPeople() {
        open("Aufbau")
        text("Jonas und Mia").assertExists()
        text("2 zugesagt").assertExists()
        tap(text("Jonas und Mia"))
        text("Jonas Weber").assertExists()
        tap(text("Weitere anfragen"))
        tap(chip("Anna"))
        tap(text("1 Person anfragen"))
        settle()
        val asked = server.calls("POST", duties).map { it.json() }
        assertEquals(listOf("Aufbau" to "u-anna"), asked.map { it.text("roleName") to it.text("targetUserId") })
    }

    @Test
    fun theLastPersonGoesAndTheTaskStays() {
        server.on("DELETE", "/api/events/duties/d6") { 200 to "{}" }
        open("Technik")
        tap(text("1 angefragt"))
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
        tap(text("17:05 – 17:35 Uhr"))
        tap(text("Während des Events"))
        text("Aufgabe während des Events").assertExists()
        tap(text("Speichern"))
        settle()
        assertEquals(listOf("Konzert des Gospelchors"), server.calls("POST", duties).map { it.json().text("roleName") })
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p6"), savedItems().map { it.text("id") })
    }

    @Test
    fun deletingAsksInTheFooter() {
        open("Andacht")
        tap(compose.onNodeWithContentDescription("Eintrag löschen"))
        text("„Andacht“ mit allen Anfragen dafür löschen?").assertExists()
        tap(text("Löschen"))
        settle()
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p7"), savedItems().map { it.text("id") })
    }
}

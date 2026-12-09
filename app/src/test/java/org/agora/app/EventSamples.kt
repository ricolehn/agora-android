package org.agora.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlinx.serialization.json.Json
import org.agora.app.data.PlanSong
import org.agora.app.data.PlanSongs
import org.agora.app.data.Program
import org.agora.app.data.ProgramItem
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Attendee
import org.agora.app.data.model.Attendees
import org.agora.app.data.model.Duty
import org.agora.app.data.model.Group
import org.agora.app.data.model.Registration
import org.agora.app.data.model.User
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.Random

/**
 * Events for the tests and drawings of the event detail: a highlight with a picture, a plan and a registration, seen
 * by its organiser ([ADVENT], [LENA]); a Termin of the band with a request to a member ([BAND], [MAX]); a weekend away
 * that is booked out, without a picture ([SKI], [MAX]). Their days lie ahead of today.
 */
internal object EventSamples {
    private fun day(plus: Long) = LocalDate.now().plusDays(plus).toString()

    val LENA = User(uid = "u-lena", firstName = "Lena", lastName = "Hoffmann", name = "Lena Hoffmann", admin = true, canManageEvents = true,
        groups = listOf("g-technik"))
    val MAX = User(uid = "u-max", firstName = "Max", lastName = "Mitglied", name = "Max Mitglied", groups = listOf("g-band", "g-jugend"))

    val GROUPS = listOf(Group("g-band", "Band"), Group("g-jugend", "Jugend"), Group("g-technik", "Technik"), Group("g-frauen", "Frauenkreis"))

    const val COVER = "/uploads/events/adventsfeier.png"

    val ADVENT = AgoraEvent(
        id = "ev-advent", title = "Adventsfeier für alle Generationen", date = day(3), startTime = "15:00", endTime = "19:00",
        location = "Gemeindehaus, Lindenstraße 12, Gießen", eventType = "event", isPinned = true,
        description = """
            Zum dritten Advent feiern wir mit allen Generationen: mit Punsch und Plätzchen, einem Krippenspiel der Kinderkirche und dem Gospelchor.

            **Mitbringen:** gute Laune und gern einen Teller Plätzchen fürs Buffet.

            Für die Kleinen gibt es eine Bastelecke. Der Eintritt ist frei; meldet euch bitte an, damit Punsch und Plätzchen für alle reichen.
        """.trimIndent(),
        requiresRegistration = true, minParticipants = 20, maxParticipants = 60, registeredCount = 41,
        createdBy = "u-lena", createdByName = "Lena Hoffmann", imageUrl = COVER,
        duties = listOf(
            Duty(id = "d1", event = "ev-advent", roleName = "Aufbau", assignedUser = "u-jonas", assignedUserName = "Jonas Weber", status = "confirmed"),
            Duty(id = "d2", event = "ev-advent", roleName = "Aufbau", assignedUser = "u-mia", assignedUserName = "Mia Schneider", status = "confirmed"),
            Duty(id = "d3", event = "ev-advent", roleName = "Punschstand", assignedUser = "u-lena", assignedUserName = "Lena Hoffmann", status = "confirmed"),
            Duty(id = "d4", event = "ev-advent", roleName = "Lobpreis", assignedGroup = "g-band", assignedGroupName = "Band", status = "assigned"),
            Duty(id = "d5", event = "ev-advent", roleName = "Kuchenbuffet", assignedGroup = "g-frauen", assignedGroupName = "Frauenkreis", status = "assigned"),
            Duty(id = "d6", event = "ev-advent", roleName = "Technik", requestedUser = "u-tim", requestedUserName = "Tim Becker", requestedBy = "u-lena",
                requestedByName = "Lena Hoffmann", status = "requested"),
            Duty(id = "d7", event = "ev-advent", roleName = "Abbau", status = "open")
        ),
        myRegistration = Registration("r-lena", "registered"), canEdit = true, canAccessDutyPlan = true, isPublic = true, publicToken = "advent"
    )

    val BAND = AgoraEvent(
        id = "ev-band", title = "Bandprobe", date = day(1), startTime = "19:30", endTime = "21:30", location = "Gemeindehaus, Saal 2",
        eventType = "termin", description = "Wir proben die Lieder für die Adventsfeier. Bitte Noten und Kapodaster mitbringen.",
        targetGroups = listOf("g-band"), createdBy = "u-jonas", createdByName = "Jonas Weber",
        duties = listOf(
            Duty(id = "b1", event = "ev-band", roleName = "Ton & Licht", requestedUser = "u-max", requestedUserName = "Max Mitglied", requestedBy = "u-jonas",
                requestedByName = "Jonas Weber", status = "requested"),
            Duty(id = "b2", event = "ev-band", roleName = "Schlüsseldienst", assignedUser = "u-jonas", assignedUserName = "Jonas Weber", status = "confirmed")
        ),
        canAccessDutyPlan = true
    )

    val SKI = AgoraEvent(
        id = "ev-ski", title = "Skifreizeit Winterberg", date = day(30), endDate = day(32), startTime = "18:00", endTime = "14:00",
        location = "Jugendhaus Winterberg, Am Waltenberg 5, Winterberg", eventType = "event",
        description = """
            Drei Tage Schnee, Gemeinschaft und gute Gespräche: Wir fahren mit zwei Kleinbussen ins Jugendhaus nach Winterberg.

            **Im Preis enthalten**
            - Unterkunft mit Vollpension
            - Skipass für zwei Tage
            - Fahrt hin und zurück

            **Kosten:** 189 €, Geschwister 159 €. Skier können vor Ort geliehen werden.

            Abends gibt es Lobpreis, Andacht und einen Spieleabend am Kamin.
        """.trimIndent(),
        requiresRegistration = true, minParticipants = 12, maxParticipants = 24, registeredCount = 24, waitlistCount = 3, isFull = true,
        targetGroups = listOf("g-jugend"), createdBy = "u-mia", createdByName = "Mia Schneider"
    )

    val EVENTS = listOf(ADVENT, BAND, SKI)

    val SONGS = listOf(PlanSong("s1", "Macht hoch die Tür", "", "D"), PlanSong("s2", "Tochter Zion", "", "G"))

    val PROGRAMS = mapOf(
        ADVENT.id to Program(listOf(
            ProgramItem("p1", "Ankommen & Punsch", 30, "Punschstand"),
            ProgramItem("p2", "", 5, "Lobpreis", songId = "s1"),
            ProgramItem("p3", "", 5, "Lobpreis", songId = "s2"),
            ProgramItem("p4", "Krippenspiel der Kinder", 25, "Kinderkirche"),
            ProgramItem("p5", "Kaffee & Plätzchen", 45, "Kuchenbuffet"),
            ProgramItem("p6", "Andacht", 15, "Daniel Krüger"),
            ProgramItem("p7", "Konzert des Gospelchors", 30, "")
        ), canEdit = true)
    )

    private val FIRST = listOf("Anna", "Ben", "Clara", "David", "Emma", "Felix", "Greta", "Hannes", "Ida", "Jakob", "Klara", "Luis", "Marie",
        "Noah", "Olivia", "Paul", "Rosa", "Samuel", "Tilda", "Vincent", "Wilma", "Elias", "Frieda", "Henry", "Johanna", "Karl", "Lotta", "Moritz",
        "Nele", "Oskar", "Pia", "Quentin", "Ronja", "Simon", "Theresa", "Ulrich", "Vera", "Wolfgang", "Yara", "Zoe", "Mats", "Lia", "Jonte")
    private val LAST = listOf("Bauer", "Becker", "Fischer", "Hartmann", "Keller", "Krüger", "Lange", "Meyer", "Neumann", "Richter", "Schmidt",
        "Schulz", "Vogel", "Wagner", "Wolf", "Zimmermann")

    private fun people(count: Int, from: Int) = (0 until count).map { i ->
        val name = "${FIRST[(from + i) % FIRST.size]} ${LAST[(from + i * 7) % LAST.size]}"
        Attendee(id = "a-$from-$i", userId = "u-$from-$i", name = name, status = "registered")
    }

    val ATTENDEES = mapOf(
        ADVENT.id to Attendees(
            registered = listOf(Attendee("a-lena", "u-lena", "Lena Hoffmann", "registered")) + people(38, 0) +
                Attendee("a-g1", "guest:g1", "Familie Sommer", "registered", guest = true, email = "sommer@example.org") +
                Attendee("a-g2", "guest:g2", "Ruth Albrecht", "registered", guest = true, email = "ruth.albrecht@example.org", age = 71),
            maxParticipants = 60
        ),
        SKI.id to Attendees(registered = people(24, 5), waitlist = people(3, 30).map { it.copy(status = "waitlist") }, maxParticipants = 24)
    )

    /** Answers what the details load on their own: the attendees, the order of service and its songs, the cover. */
    fun serve(server: FakeServer, json: Json) {
        EVENTS.forEach { event ->
            server.on("GET", "/api/events/${event.id}/attendees") { 200 to json.encodeToString(Attendees.serializer(), ATTENDEES[event.id] ?: Attendees()) }
            server.on("GET", "/api/events/${event.id}/program") { 200 to json.encodeToString(Program.serializer(), PROGRAMS[event.id] ?: Program()) }
        }
        server.on("GET", "/api/songs") { 200 to json.encodeToString(PlanSongs.serializer(), PlanSongs(SONGS)) }
        server.onBytes("GET", COVER) { "image/png" to coverPicture() }
    }

    /** A cover for the Adventsfeier: an evening sky with blurred fairy lights, a garland and a fir. */
    fun coverPicture(): ByteArray {
        val w = 1600
        val h = 900
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(Color.rgb(22, 27, 58), Color.rgb(68, 40, 86), Color.rgb(190, 104, 58)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        val random = Random(12)
        // Blurred lights: soft warm discs of every size
        repeat(46) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h * 0.85f
            val r = 18f + random.nextFloat() * 80f
            val warm = if (random.nextBoolean()) Color.argb(150, 255, 214, 138) else Color.argb(120, 255, 170, 92)
            paint.shader = RadialGradient(x, y, r, intArrayOf(warm, Color.argb(0, 255, 200, 120)), null, Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y, r, paint)
        }
        paint.shader = null
        // A garland across the top with bright bulbs
        val garland = Path().apply { moveTo(-20f, 120f); quadTo(w * 0.5f, 330f, w + 20f, 110f) }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.argb(160, 30, 22, 30)
        canvas.drawPath(garland, paint)
        paint.style = Paint.Style.FILL
        for (i in 0..18) {
            val t = i / 18f
            val x = (1 - t) * (1 - t) * -20f + 2 * (1 - t) * t * (w * 0.5f) + t * t * (w + 20f)
            val y = (1 - t) * (1 - t) * 120f + 2 * (1 - t) * t * 330f + t * t * 110f
            paint.shader = RadialGradient(x, y + 14f, 34f, intArrayOf(Color.argb(230, 255, 236, 170), Color.argb(0, 255, 200, 120)), null, Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y + 14f, 34f, paint)
            paint.shader = null
            paint.color = Color.rgb(255, 244, 205)
            canvas.drawCircle(x, y + 14f, 7f, paint)
        }
        // A fir on the right, dark against the glow
        paint.color = Color.rgb(16, 30, 28)
        val fir = Path()
        listOf(0f to 1f, 0.28f to 0.8f, 0.52f to 0.62f).forEach { (top, width) ->
            val baseY = h - 40f - top * 520f
            fir.moveTo(1290f - 190f * width, baseY)
            fir.lineTo(1290f, baseY - 300f)
            fir.lineTo(1290f + 190f * width, baseY)
            fir.close()
        }
        canvas.drawPath(fir, paint)
        canvas.drawRect(1275f, h - 60f, 1305f, h.toFloat(), paint)
        // Snow on the ground
        paint.shader = LinearGradient(0f, h - 90f, 0f, h.toFloat(), Color.argb(0, 255, 255, 255), Color.argb(110, 255, 246, 236), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h - 90f, w.toFloat(), h.toFloat(), paint)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}

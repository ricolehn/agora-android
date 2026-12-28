package org.agora.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.agora.app.data.model.User
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * A small community for the tests of whole screens, served by a [FakeServer] through the old API: a treasurer who is
 * also a mentor ([treasurer]), members of whom two are overdue, open requests, a history over a few days, and
 * conversations with messages over two days. Dates count from today, so "Today" and "Yesterday" stay true.
 */
internal object SampleCommunity {
    val treasurer = User(
        uid = "u-anna", email = "anna@example.org", firstName = "Anna", lastName = "Berg", owner = true,
        canManageFinances = true, canViewFinances = true, canManageMentoring = true, isApprovedMentor = true, mentorStatus = "approved"
    )
    const val APP_NAME = "Gemeinde am Markt"

    private val today = LocalDate.now()
    private fun day(daysAgo: Long) = today.minusDays(daysAgo).toString()
    /** The last day of the month [monthsAgo] months back (negative: ahead), as "paid until" reads it. */
    private fun month(monthsAgo: Long) = today.minusMonths(monthsAgo).withDayOfMonth(1).plusMonths(1).minusDays(1).toString()

    /** A moment [daysAgo] days ago at [hour]:[minute] local time, as the server writes it (UTC). */
    fun at(daysAgo: Long, hour: Int, minute: Int): String =
        STAMP.format(LocalDateTime.of(today.minusDays(daysAgo), LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant())

    private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    private fun person(id: String, uid: String, name: String, status: String, paidUntil: String, overdue: Double = 0.0, standingOrder: Boolean = false) =
        buildJsonObject {
            put("id", id)
            put("uid", uid)
            put("name", name)
            put("status", status)
            put("memberSince", "2021-03-01")
            put("pays", true)
            put("_paidUntil", paidUntil)
            put("_overdueAmount", overdue)
            put("_currentBalance", -overdue)
            put("_monthlyFee", if (status == "vollverdiener") 30 else if (status == "geringverdiener") 15 else 5)
            putJsonObject("_statusMeta") {
                put("text", if (overdue > 0) "Zahlung überfällig" else if (standingOrder) "Dauerauftrag läuft" else "Alles in Ordnung")
                put("isOverdue", overdue > 0)
                put("isActiveStandingOrder", standingOrder)
            }
            putJsonArray("payments") {
                add(buildJsonObject { put("id", "$id-1"); put("amount", 60); put("date", day(40)); put("description", "Beitrag") })
                add(buildJsonObject { put("id", "$id-2"); put("amount", 60); put("date", day(100)); put("description", "Beitrag") })
            }
            if (standingOrder) putJsonArray("standingOrders") {
                add(buildJsonObject { put("id", "$id-so"); put("amount", 30); put("startDate", "2025-01-01"); put("note", "Monatlich") })
            }
            putJsonArray("statusHistory") { add(buildJsonObject { put("status", status); put("startDate", "2021-03-01") }) }
        }

    val people: Map<String, JsonObject> = listOf(
        person("p1", "u-anna", "Anna Berg", "vollverdiener", month(-2)),
        person("p2", "u-jonas", "Jonas Keller", "vollverdiener", month(4), overdue = 120.0),
        person("p3", "u-miriam", "Miriam Okafor", "geringverdiener", month(0), standingOrder = true),
        person("p4", "u-lukas", "Lukas Hoffmann", "keinverdiener", month(6), overdue = 60.0),
        person("p5", "u-sofia", "Sofia Romano", "vollverdiener", month(-1)),
        person("p6", "u-david", "David Nguyen", "geringverdiener", month(-3)),
        person("p7", "u-lea", "Lea Schubert", "vollverdiener", month(0))
    ).associateBy { it["id"]!!.jsonPrimitive.content }

    private val requests = buildJsonObject {
        putJsonObject("r1") {
            put("id", "r1"); put("type", "payment"); put("userId", "u-miriam"); put("personId", "p3"); put("personName", "Miriam Okafor")
            putJsonObject("data") { put("amount", "120"); put("date", day(2)); put("note", "Beitrag viertes Quartal") }
            put("status", "pending"); put("timestamp", 1_700_000_000_000)
        }
        putJsonObject("r2") {
            put("id", "r2"); put("type", "expense"); put("userId", "u-david"); put("personId", "p6"); put("personName", "David Nguyen")
            putJsonObject("data") { put("amount", "48.90"); put("date", day(3)); put("description", "Kerzen für den Advent") }
            put("status", "pending"); put("timestamp", 1_699_000_000_000)
        }
    }

    private fun tx(id: String, type: String, who: String, daysAgo: Long, amount: Double, description: String = "", personId: String = "", personUid: String? = null) =
        buildJsonObject {
            put("id", id); put("type", type); put("who", who); put("date", day(daysAgo)); put("amount", amount); put("description", description)
            put("personId", personId); if (personUid != null) put("personUid", personUid)
        }

    private val transactions = buildJsonArray {
        add(tx("t1", "pay", "Sofia Romano", 0, 60.0, "Beitrag Dezember", "p5", "u-sofia"))
        add(tx("t2", "don", "", 0, 250.0, "Kollekte Sonntag"))
        add(tx("t3", "exp", "David Nguyen", 1, 89.5, "Blumen für den Altar"))
        add(tx("t4", "pay", "Lea Schubert", 1, 60.0, "Beitrag", "p7", "u-lea"))
        add(tx("t5", "pay", "Anna Berg", 3, 180.0, "Beitrag bis Februar", "p1", "u-anna"))
        add(tx("t6", "don", "Familie Romano", 3, 100.0, "Für die Jugendarbeit"))
        add(tx("t7", "exp", "Anna Berg", 5, 312.4, "Heizöl Gemeindesaal"))
        add(tx("t8", "pay", "David Nguyen", 6, 30.0, "Beitrag", "p6", "u-david"))
        add(tx("t9", "pay", "Miriam Okafor", 8, 30.0, "Dauerauftrag", "p3", "u-miriam"))
        add(tx("t10", "exp", "Jonas Keller", 9, 45.0, "Druck Gemeindebrief"))
    }

    val threads: JsonArray = buildJsonArray {
        add(buildJsonObject {
            put("id", "th1"); put("mentor", "u-anna"); put("status", "active"); put("myRole", "mentor"); put("menteeAlias", "Seeker 4F2A")
            put("unreadCount", 2); put("created", at(30, 9, 0)); put("updated", at(0, 9, 41))
            putJsonObject("lastMessage") { put("text", "Thank you, that helps me a lot. Can we talk again on Friday?"); put("created", at(0, 9, 41)); put("senderRole", "mentee") }
        })
        add(buildJsonObject {
            put("id", "th2"); put("mentor", "u-jonas"); put("mentee", "u-anna"); put("status", "active"); put("myRole", "mentee"); put("mentorName", "Jonas Keller")
            put("unreadCount", 0); put("created", at(60, 9, 0)); put("updated", at(2, 18, 5))
            putJsonObject("lastMessage") { put("text", "See you on Sunday!"); put("created", at(2, 18, 5)); put("senderRole", "mentee") }
        })
        add(buildJsonObject {
            put("id", "th3"); put("mentor", "u-anna"); put("status", "closed"); put("myRole", "mentor"); put("menteeAlias", "Seeker 91C0")
            put("unreadCount", 0); put("created", at(90, 9, 0)); put("updated", at(20, 11, 0))
            putJsonObject("lastMessage") { put("text", "All the best to you!"); put("created", at(20, 11, 0)); put("senderRole", "mentor") }
        })
    }

    private fun message(id: String, mine: Boolean, text: String, created: String) = buildJsonObject {
        put("id", id); put("thread", "th1"); put("senderRole", if (mine) "mentor" else "mentee"); put("sender", if (mine) "me" else "partner")
        put("text", text); put("read", true); put("created", created)
    }

    val messages: JsonArray = buildJsonArray {
        add(message("m1", false, "Hello, I'm not sure how to begin. Lately everything feels like too much.", at(1, 20, 2)))
        add(message("m2", false, "Work, family, and I barely sleep.", at(1, 20, 3)))
        add(message("m3", true, "Hello, thank you for writing. It's good that you reached out - we can take it one step at a time.", at(1, 20, 15)))
        add(message("m4", true, "What would help you most right now: talking things through, or looking at one concrete situation?", at(1, 20, 16)))
        add(message("m5", false, "Maybe one concrete thing. Evenings are the hardest.", at(0, 9, 30)))
        add(message("m6", true, "Then let's start there. What does a usual evening look like for you?", at(0, 9, 36)))
        add(message("m7", false, "Thank you, that helps me a lot. Can we talk again on Friday?", at(0, 9, 41)))
    }

    val mentors: JsonArray = buildJsonArray {
        fun mentor(id: String, user: String, name: String, bio: String, active: Int, max: Int) = buildJsonObject {
            put("id", id); put("user", user); put("mentorName", name); put("status", "approved"); put("bio", bio)
            put("activeMentees", active); put("maxMentees", max); put("isFull", active >= max); put("isAccepting", true)
        }
        add(mentor("mp1", "u-anna", "Anna Berg", "Listening comes first. I have accompanied young adults through their first years of work and study.", 2, 3))
        add(mentor("mp2", "u-jonas", "Jonas Keller", "Father of three and youth group leader for ten years - happy to talk about faith, family and everyday life.", 1, 4))
        add(mentor("mp3", "u-miriam", "Miriam Okafor", "Nurse and night owl. Grief, illness, or simply a tired heart: you are welcome.", 3, 3))
    }

    /** Answers everything the app asks while it starts and shows the tabs. */
    fun serve(server: FakeServer, json: Json) {
        server.on("GET", "/api/status") { 200 to """{"setupMode":false,"ready":true,"apiVersions":[1]}""" }
        server.on("GET", "/api/auth/me") { 200 to """{"user":${json.encodeToJsonElement(treasurer)}}""" }
        server.on("GET", "/assets/config.js") { 200 to """window.AGORA = { appName: "$APP_NAME" };""" }
        server.on("GET", "/api/db") { query ->
            val path = query["path"].orEmpty()
            when {
                path == "settings" -> 200 to "{}"
                path == "requests" -> 200 to requests.toString()
                path == "people" -> {
                    val uid = query["equalTo"]
                    200 to JsonObject(if (uid == null) people else people.filterValues { it["uid"]?.jsonPrimitive?.content == uid }).toString()
                }
                path.startsWith("people/") -> 200 to (people[path.removePrefix("people/")]?.toString() ?: "null")
                else -> 404 to """{"error":"unknown path $path"}"""
            }
        }
        server.on("GET", "/api/stats") { 200 to """{"totalBalance":18245.5,"totalIncome":24310.0,"totalExpenses":6064.5}""" }
        server.on("GET", "/api/transactions") {
            200 to """{"items":$transactions,"totalItems":${transactions.size},"page":1,"perPage":50,"totalPages":1}"""
        }
        server.on("GET", "/api/events") { 200 to "[]" }
        server.on("GET", "/api/events/my-requests") { 200 to "[]" }
        server.on("GET", "/api/events/settings") { 200 to "{}" }
        server.on("GET", "/api/groups") { 200 to "[]" }
        server.on("GET", "/api/admin/ai-status") { 200 to """{"enabled":false}""" }
        server.on("GET", "/api/profile/pictures") { 200 to "{}" }
        server.on("GET", "/api/mentoring/threads") { 200 to threads.toString() }
        server.on("GET", "/api/mentoring/threads/th1/messages") { 200 to messages.toString() }
        server.on("GET", "/api/mentoring/threads/th2/messages") { 200 to "[]" }
        server.on("GET", "/api/mentoring/threads/th3/messages") { 200 to "[]" }
        server.on("GET", "/api/mentoring/my-profile") { 200 to """{"exists":true,"mentor":{"id":"mp1","status":"approved","bio":"","maxMentees":3}}""" }
        server.on("GET", "/api/mentoring/mentors") { 200 to mentors.toString() }
        server.on("POST", "/api/mentoring/threads/th2/messages") { 200 to """{"id":"m-new"}""" }
    }
}

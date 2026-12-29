package org.agora.app

import org.agora.app.EventSamples.ADVENT
import org.agora.app.EventSamples.BAND
import org.agora.app.EventSamples.PROGRAMS
import org.agora.app.EventSamples.SONGS
import org.agora.app.data.PlanSong
import org.agora.app.data.ProgramItem
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Candidate
import org.agora.app.data.model.Duty
import org.agora.app.ui.events.PlanClash
import org.agora.app.ui.events.PlanCommit
import org.agora.app.ui.events.PlanKey
import org.agora.app.ui.events.PlanSlotItem
import org.agora.app.ui.events.planAndList
import org.agora.app.ui.events.planClash
import org.agora.app.ui.events.planCommit
import org.agora.app.ui.events.planDelete
import org.agora.app.ui.events.planEntryItem
import org.agora.app.ui.events.planHasStart
import org.agora.app.ui.events.planItemTask
import org.agora.app.ui.events.planKey
import org.agora.app.ui.events.planKeys
import org.agora.app.ui.events.planKnown
import org.agora.app.ui.events.planMatchingSongs
import org.agora.app.ui.events.planMatchingSuggestions
import org.agora.app.ui.events.planPlaceOf
import org.agora.app.ui.events.planRankPeople
import org.agora.app.ui.events.planRoleNames
import org.agora.app.ui.events.planShortNames
import org.agora.app.ui.events.planSlot
import org.agora.app.ui.events.planStepMinutes
import org.agora.app.ui.events.planSuggestions
import org.agora.app.ui.events.planWhoName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The entry sheet of the plan apart from its drawing: the order of "Wann", durations and keys, the suggestions, the people, what saving and deleting do. */
class PlanEntryLogicTest {
    private val items = PROGRAMS.getValue(ADVENT.id).items
    private val roles = planRoleNames(ADVENT)
    private val songs = SONGS + PlanSong("s3", "Stille Nacht", "Franz Xaver Gruber", "B")
    private val missing = "Lied (nicht mehr im Liederbuch)"
    private val titles = items.map { it.title.ifBlank { songs.first { song -> song.id == it.songId }.title } }

    @Test
    fun theSlotCountsFromTheStartOfTheEvent() {
        // Ankommen 30, Macht hoch 5, Tochter Zion 5, Krippenspiel 25, Kaffee 45, Andacht 15, Konzert 30 from 15:00
        val slot = planSlot(items, titles, -1, "15:00", position = 3, minutes = 10)
        assertEquals(3, slot.place)
        assertEquals("15:40", slot.start)
        assertEquals("15:50", slot.end)
        assertEquals("17:45", slot.finish)
        assertEquals(10, slot.longer)
        assertEquals("Tochter Zion", slot.after)
        // The items after the entry start later by its minutes
        assertEquals(7, slot.others.size)
        assertEquals(PlanSlotItem("Ankommen & Punsch", "15:00", 1), slot.others[0])
        assertEquals(PlanSlotItem("Tochter Zion", "15:35", 3), slot.others[2])
        assertEquals(PlanSlotItem("Krippenspiel der Kinder", "15:50", 5), slot.others[3])
        assertEquals(PlanSlotItem("Konzert des Gospelchors", "17:15", 8), slot.others[6])
    }

    @Test
    fun theSlotWithoutStartTimeOrDuration() {
        val end = planSlot(items, titles, -1, "", position = Int.MAX_VALUE, minutes = 10)
        assertEquals(7, end.place)
        assertNull(end.start)
        assertNull(end.finish)
        assertEquals("Konzert des Gospelchors", end.after)
        assertEquals(PlanSlotItem("Ankommen & Punsch", null, 1), end.others[0])
        // Without a duration nothing moves, the places after it count on
        val free = planSlot(items, titles, -1, "15:00", position = 0, minutes = 0)
        assertNull(free.after)
        assertEquals(0, free.longer)
        assertEquals(PlanSlotItem("Ankommen & Punsch", "15:00", 2), free.others[0])
        // An item without minutes keeps its place number instead of a time
        val untimed = planSlot(listOf(ProgramItem("x", "Gebet", null)), listOf("Gebet"), -1, "15:00", position = 0, minutes = 5)
        assertEquals(PlanSlotItem("Gebet", null, 2), untimed.others[0])
        assertTrue(planHasStart("9:30"))
        assertFalse(planHasStart("ganztägig"))
        // The first entry of an empty order
        val first = planSlot(emptyList(), emptyList(), -1, "15:00", position = Int.MAX_VALUE, minutes = 5)
        assertEquals(listOf("15:00", "15:05", "15:05"), listOf(first.start, first.end, first.finish))
        assertEquals(5, first.longer)
    }

    @Test
    fun anItemThatChangesMovesTheOthers() {
        // The Krippenspiel (15:40, 25 minutes) shortened to 15: everything after it starts 10 minutes earlier
        val shorter = planSlot(items, titles, 3, "15:00", position = 3, minutes = 15)
        assertEquals(listOf("15:40", "15:55", "17:25"), listOf(shorter.start, shorter.end, shorter.finish))
        assertEquals(-10, shorter.longer)
        assertEquals(PlanSlotItem("Kaffee & Plätzchen", "15:55", 5), shorter.others[3])
        // As it was: the order ends as it did
        val same = planSlot(items, titles, 3, "15:00", position = 3, minutes = 25)
        assertEquals(0, same.longer)
        assertEquals("16:05", same.others[3].time)
        // To the end: what it leaves moves up by its minutes, and nothing comes after it
        val last = planSlot(items, titles, 3, "15:00", position = Int.MAX_VALUE, minutes = 25)
        assertEquals(6, last.place)
        assertEquals(listOf("17:10", "17:35", "17:35"), listOf(last.start, last.end, last.finish))
        assertEquals("Konzert des Gospelchors", last.after)
        assertEquals(listOf("15:00", "15:30", "15:35", "15:40", "16:25", "16:40"), last.others.map { it.time })
    }

    @Test
    fun aTappedItemMakesRoomForTheEntry() {
        // The entry is third (place 2) of five: an item before it moves down, one after it moves up
        assertEquals(0, planPlaceOf(0, place = 2))
        assertEquals(1, planPlaceOf(1, place = 2))
        assertEquals(3, planPlaceOf(2, place = 2))
        assertEquals(4, planPlaceOf(3, place = 2))
    }

    @Test
    fun durationsStepInFives() {
        assertEquals(listOf(5, 10, 10, 600), listOf(0, 5, 7, 598).map { planStepMinutes(it, up = true) })
        assertEquals(listOf(0, 0, 0, 5, 5, 595), listOf(0, 3, 5, 7, 10, 600).map { planStepMinutes(it, up = false) })
        assertEquals(600, planStepMinutes(600, up = true))
    }

    @Test
    fun keysAreNamedAsInTheSongbook() {
        // German songbooks: B is B flat and H is B natural; English ones write Bb
        assertEquals(planKey("B"), planKey("Bb"))
        assertEquals(planKey("C#"), planKey("Db"))
        assertEquals(PlanKey(11, minor = true), planKey(" Hm "))
        assertEquals(listOf(null, null, null, null), listOf("", "Es", "c", "Am7").map { planKey(it) })
        // Every key the sheet offers is one the server takes, each once
        val offered = planKeys(minor = false, emptyList()) + planKeys(minor = true, emptyList())
        assertEquals(24, offered.map { planKey(it) }.distinct().size)
        assertTrue(offered.all { Regex("^[A-H](#|b)?m?$").matches(it) })
        // A key the song has already keeps its spelling
        assertEquals(listOf("C", "Db", "D"), planKeys(minor = false, listOf("Db", "Am")).take(3))
        assertEquals("Bb", planKeys(minor = false, listOf("", "Bb"))[10])
    }

    @Test
    fun songsMatchWhatIsTyped() {
        val book = listOf(PlanSong("a", "Du bist der Weg", "", ""), PlanSong("b", "Der Mond ist aufgegangen", "", ""), PlanSong("c", "Weg des Friedens", "", ""))
        assertEquals(emptyList<String>(), planMatchingSongs(book, "d").map { it.id })
        assertEquals(listOf("b", "a"), planMatchingSongs(book, "der").map { it.id })
        assertEquals(listOf("c", "a"), planMatchingSongs(book, " weg ").map { it.id })
        assertEquals(1, planMatchingSongs(book, "weg", limit = 1).size)
    }

    @Test
    fun suggestionsLeaveOutWhatThePlanHas() {
        val taken = roles + titles
        // The server's usual tasks first, then the tasks of all events; Aufbau is in this plan already
        assertEquals(listOf("Begrüßung", "Ton & Licht", "Schlüsseldienst"),
            planSuggestions(listOf("Begrüßung", "aufbau"), listOf(ADVENT, BAND), taken))
        // The most used first, each once whatever its spelling
        val photos = { id: String, names: List<String> -> AgoraEvent(id = id, duties = names.mapIndexed { i, n -> Duty(id = "$id$i", roleName = n) }) }
        assertEquals(listOf("Fotos", "Deko"), planSuggestions(emptyList(), listOf(photos("a", listOf("Deko", "Fotos", "fotos")), photos("b", listOf("FOTOS"))), emptyList()))
        val pool = listOf("Begrüßung", "Moderation", "Kollekte")
        assertEquals(pool, planMatchingSuggestions(pool, " "))
        assertEquals(listOf("Moderation"), planMatchingSuggestions(pool, "mod"))
        assertEquals(pool, planMatchingSuggestions(pool, "begrüßung"))
    }

    @Test
    fun peopleWhoHelpOftenComeFirst() {
        val people = listOf(Candidate("u-anna", "Anna Bauer"), Candidate("u-tim", "Tim Becker"), Candidate("u-jonas", "Jonas Weber"),
            Candidate("u-mia", "Mia Schneider"), Candidate("u-zoe", "", "zoe@example.org"))
        // Jonas helps at the Adventsfeier and the Bandprobe, Mia and Tim once
        assertEquals(listOf("u-jonas", "u-mia", "u-tim", "u-anna", "u-zoe"), planRankPeople(people, listOf(ADVENT, BAND)).map { it.id })
        assertEquals(listOf("Jonas Weber", "Mia", "Jonas Kraft"), planShortNames(listOf("Jonas Weber", "Mia Schneider", "Jonas Kraft")))
        val and = { a: String, b: String -> "$a und $b" }
        assertEquals("", planAndList(emptyList(), and))
        assertEquals("Mia", planAndList(listOf("Mia"), and))
        assertEquals("Jonas, Mia und Band", planAndList(listOf("Jonas", "Mia", "Band"), and))
        assertEquals("Band", ADVENT.duties.first { it.id == "d4" }.planWhoName())
        assertEquals("Tim Becker", ADVENT.duties.first { it.id == "d6" }.planWhoName())
    }

    @Test
    fun aNameFindsItsTaskAndWhereThatIs() {
        fun find(name: String, items: List<ProgramItem> = this.items) = planKnown(items, roles, songs, missing, name).let { it.task to it.places.map { item -> item.id } }
        assertEquals("Aufbau" to emptyList<String>(), find("aufbau"))
        // The task of two songs, and one of them by its title: whoever joins is there for both
        assertEquals("Lobpreis" to listOf("p2", "p3"), find("Lobpreis"))
        assertEquals("Lobpreis" to listOf("p2", "p3"), find("tochter zion"))
        // In the order without a task so far: an item, and what one has under "who" as text only
        assertEquals(null to listOf("p7"), find("Konzert des Gospelchors"))
        assertEquals(null to listOf("p4"), find("Kinderkirche"))
        // An item that only has the task's name is on another task, and stands for that one where there is no such task
        assertEquals("Aufbau" to emptyList<String>(), find("Aufbau", items + namesake))
        assertEquals("Technik" to listOf("p9"), find("Mikrofone", items + ProgramItem("p9", "Mikrofone", 10, "Technik")))
        assertEquals(null to emptyList<String>(), find("Garderobe"))
        assertEquals(null to emptyList<String>(), find(""))
    }

    @Test
    fun aNameThePlanHasSaysWhatAddingDoes() {
        fun clash(name: String, inProgram: Boolean) = planClash(planKnown(items, roles, songs, missing, name), inProgram)
        assertEquals(PlanClash.JoinsTask, clash("aufbau", false))
        assertEquals(PlanClash.TaskIntoOrder, clash("Aufbau", true))
        listOf("Andacht", "Lobpreis", "Tochter Zion", "Kinderkirche").forEach { name ->
            assertEquals(name, PlanClash.JoinsTask, clash(name, false))
            assertEquals(name, PlanClash.OnceMore, clash(name, true))
        }
        assertEquals(PlanClash.None, clash("Garderobe", true))
        assertEquals(PlanClash.None, clash("", false))
    }

    private fun new(entry: String, inProgram: Boolean, asking: Boolean, position: Int = Int.MAX_VALUE, minutes: Int? = 10, song: PlanSong? = null, key: String = "", note: String = "") =
        planCommit(items, roles, songs, missing, item = null, role = null, editing = false, entry = entry, song = song,
            inProgram = inProgram, position = position, minutes = minutes, key = key, note = note, asking = asking)

    @Test
    fun savingANewEntry() {
        // During the event: a task of its own, empty until someone is asked
        new("Garderobe", inProgram = false, asking = false).let {
            assertEquals("Garderobe", it.roleName)
            assertTrue(it.emptyTask)
            assertNull(it.program)
        }
        assertFalse(new("Garderobe", inProgram = false, asking = true).emptyTask)
        // In the order with people: the item points to its task
        new("Begrüßung", inProgram = true, asking = true, position = 3).let {
            assertFalse(it.emptyTask)
            val added = it.program!![3]
            assertEquals(ProgramItem(title = "Begrüßung", minutes = 10, who = "Begrüßung"), added)
            assertEquals(8, it.program!!.size)
        }
        // In the order without anyone: an item only, no task
        assertEquals("", new("Begrüßung", inProgram = true, asking = false).program!!.last().who)
        // A song: no title of its own, its key
        val song = new("Stille Nacht", inProgram = true, asking = false, minutes = 5, song = songs.last(), key = "A").program!!.last()
        assertEquals(ProgramItem(title = "", minutes = 5, songId = "s3", songKey = "A"), song)
        // A task during the event goes into the order with everyone on it
        new("Aufbau", inProgram = true, asking = false, position = 0).let {
            assertTrue(it.hasTask)
            assertFalse(it.emptyTask)
            assertEquals(ProgramItem(title = "Aufbau", minutes = 10, who = "Aufbau"), it.program!!.first())
        }
    }

    @Test
    fun aNewEntryLeavesTheOrderAsItIs() {
        /** Where the plan shows whoever is asked with the entry. */
        fun PlanCommit.shown() = (program ?: items).filter { planItemTask(it, roles + roleName, songs, missing) == roleName }
        // Everything the plan has a name for: its titles, its tasks and what is under "who" as text only
        val names = (titles + roles + items.map { it.who } + "Garderobe").filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        names.forEach { name ->
            val places = planKnown(items, roles, songs, missing, name).places
            // Without a place nothing in the order changes, and whoever is asked is where the sheet says
            new(name, inProgram = false, asking = true).let {
                assertNull(name, it.program)
                assertEquals(name, places, it.shown())
            }
            // With a place it comes in as one more, and is there for the same people
            new(name, inProgram = true, asking = true, position = 0).let {
                assertEquals(name, items, it.program!!.drop(1))
                assertEquals(name, it.program!!.take(1) + places, it.shown())
            }
            // Nobody asked: an empty task only where the plan has nothing of the name
            new(name, inProgram = false, asking = false).let {
                assertNull(name, it.program)
                assertEquals(name, name == "Garderobe", it.emptyTask)
            }
        }
    }

    @Test
    fun aNameInTheOrderComesInOnceMore() {
        // One more item for the band: the task of the songs, which stay where they are
        val worship = new("lobpreis", inProgram = true, asking = false, position = 3).program!!
        assertEquals(ProgramItem(title = "lobpreis", minutes = 10, who = "Lobpreis"), worship[3])
        assertEquals(items, worship.filterIndexed { i, _ -> i != 3 })
        // The same song again, in another key and with the same people; the first one keeps its own
        val again = new("Tochter Zion", inProgram = true, asking = false, minutes = 5, song = songs[1], key = "A", note = "Alle Strophen").program!!
        assertEquals(items + ProgramItem(title = "", minutes = 5, who = "Lobpreis", songId = "s2", songKey = "A", note = "Alle Strophen"), again)
        // Another song of the same title is a song of its own
        val other = PlanSong("s9", "Tochter Zion", "", "C")
        assertEquals("s9", new("Tochter Zion", inProgram = true, asking = false, minutes = 5, song = other).program!!.last().songId)
        // Without a task so far there is nobody to bring along
        assertEquals(items + ProgramItem(title = "Andacht", minutes = 10), new("Andacht", inProgram = true, asking = false).program)
    }

    private fun edit(id: String?, role: String?, inProgram: Boolean, position: Int, minutes: Int?, key: String = "", note: String = "", items: List<ProgramItem> = this.items): PlanCommit {
        val item = items.firstOrNull { it.id == id }
        val entry = role ?: item!!.title
        return planCommit(items, roles, songs, missing, item = item, role = role, editing = true, entry = entry, song = null,
            inProgram = inProgram, position = position, minutes = minutes, key = key, note = note, asking = false)
    }

    @Test
    fun savingAnExistingEntry() {
        // A longer Krippenspiel: its who (only text) stays, no empty task takes its place
        edit("p4", null, inProgram = true, position = 3, minutes = 15).let {
            assertFalse(it.emptyTask)
            assertEquals(items.map { item -> if (item.id == "p4") item.copy(minutes = 15) else item }, it.program)
        }
        // An item without anyone becomes a task of its own, as before
        assertTrue(edit("p7", null, inProgram = true, position = 6, minutes = 30).emptyTask)
        // Out of the order: the item goes, the task stays
        edit("p7", null, inProgram = false, position = 6, minutes = 30).let {
            assertTrue(it.emptyTask)
            assertEquals(items.dropLast(1), it.program)
        }
        // A task during the event moves into the order
        edit(null, "Abbau", inProgram = true, position = Int.MAX_VALUE, minutes = 10).let {
            assertFalse(it.emptyTask)
            assertEquals(ProgramItem(title = "Abbau", minutes = 10, who = "Abbau"), it.program!!.last())
        }
        // Another key for Tochter Zion, a note
        val song = edit("p3", "Lobpreis", inProgram = true, position = 2, minutes = 5, key = " A ", note = " Zweite Strophe solo ").program!![2]
        assertEquals(items[2].copy(songKey = "A", note = "Zweite Strophe solo"), song)
        // An item that only has the name of a task during the event is on another task: it stays where it is when that one moves into the order
        edit(null, "Aufbau", inProgram = true, position = 0, minutes = 10, items = items + namesake).let {
            assertEquals(listOf(ProgramItem(title = "Aufbau", minutes = 10, who = "Aufbau")) + items + namesake, it.program)
        }
        // Nothing changed: the order stays as it is
        assertNull(edit("p1", "Punschstand", inProgram = true, position = 0, minutes = 30).program)
    }

    /** What goes from the order to the whole event does not get lost, also where other items are on its task or have its name. */
    @Test
    fun whatLeavesTheOrderStaysInThePlan() {
        val order = items + listOf(
            ProgramItem("x1", "Lobpreis", 10, ""), ProgramItem("x2", "", 5, "Lobpreis", songId = "s2"), ProgramItem("x3", "Andacht", 10, ""),
            namesake.copy(id = "x4"), ProgramItem("x5", "Mikrofone", 10, "Technik")
        )
        // The task of the whole event each one is afterwards, null where the order still has its name
        val during = order.associate { item ->
            val saved = edit(item.id, planItemTask(item, roles, songs, missing), inProgram = false, position = 0, minutes = 5, items = order)
            val rest = saved.program!!
            assertEquals(item.id, order - item, rest)
            // The others are on the same tasks as before
            val tasks = roles + listOfNotNull(saved.roleName.takeIf { saved.emptyTask })
            val inOrder = rest.map { planItemTask(it, tasks, songs, missing) }
            assertEquals(item.id, rest.map { planItemTask(it, roles, songs, missing) }, inOrder)
            item.id to saved.roleName.takeIf { it in tasks && it !in inOrder }
        }
        assertEquals(
            mapOf(
                // Alone on its task, or without one so far: that task, or one by its title
                "p1" to "Punschstand", "p5" to "Kuchenbuffet", "p4" to "Krippenspiel der Kinder", "p7" to "Konzert des Gospelchors",
                // The band stays for its other songs: a task of its own, also for a song that is sung twice
                "p2" to "Macht hoch die Tür", "p3" to "Tochter Zion", "x2" to "Tochter Zion", "x5" to "Mikrofone",
                // There is a task of its title during the event already
                "x4" to "Aufbau",
                // The same name twice, and an item called like the task of the songs: only its place goes
                "p6" to null, "x3" to null, "x1" to null
            ),
            during
        )
    }

    /** An item called like the task "Aufbau", which Tim does with the "Technik". */
    private val namesake = ProgramItem("p8", "Aufbau", 10, "Technik")

    @Test
    fun anEntryIsTheOneThatWasTapped() {
        fun entry(id: String?, role: String?, items: List<ProgramItem> = this.items) = planEntryItem(items, roles, songs, missing, id, role)?.id
        assertEquals("p3", entry("p3", "Lobpreis"))
        // Gone meanwhile: the other song of its task is another entry
        assertNull(entry("p2", "Lobpreis", items.filter { it.id != "p2" }))
        // A task during the event has no item until it moves into the order
        assertNull(entry(null, "Aufbau"))
        assertEquals("p9", entry(null, "Aufbau", items + namesake + ProgramItem("p9", "Aufbau", 10, "Aufbau")))
        assertNull(entry(null, "Aufbau", items + namesake))
        assertNull(entry(null, null))
    }

    @Test
    fun deletingAnEntryLeavesTheOthersTheirPeople() {
        fun delete(id: String?, role: String?, items: List<ProgramItem> = this.items) = planDelete(items, roles, songs, missing, items.firstOrNull { it.id == id }, role)
        // One of two songs: the other one stays, and with it whoever is on their task
        val one = delete("p2", "Lobpreis")
        assertEquals(items.filter { it.id != "p2" }, one.program)
        assertEquals(listOf("p3"), one.sharing.map { it.id })
        // The last one takes the task along
        val last = delete("p3", "Lobpreis", one.program!!)
        assertEquals(items.filter { it.id != "p2" && it.id != "p3" }, last.program)
        assertEquals(emptyList<ProgramItem>(), last.sharing)
        // The task's own item goes before the songs that point to it, too
        val own = ProgramItem("p0", "Lobpreis", 20, "")
        assertEquals(listOf("p2", "p3"), delete("p0", "Lobpreis", listOf(own) + items).sharing.map { it.id })
        // An item without a task, and a task without a place in the order
        assertEquals(items.dropLast(1) to emptyList<ProgramItem>(), delete("p7", null).let { it.program to it.sharing })
        assertEquals(null to emptyList<ProgramItem>(), delete(null, "Aufbau").let { it.program to it.sharing })
        // An item that only has the task's name does not go with it, and does not keep it either
        assertEquals(null to emptyList<ProgramItem>(), delete(null, "Aufbau", items + namesake).let { it.program to it.sharing })
        assertEquals(items to emptyList<ProgramItem>(), delete("p8", "Technik", items + namesake).let { it.program to it.sharing })
        // Nor do the songs keep a second task that is only written like theirs
        assertEquals(emptyList<ProgramItem>(), planDelete(items, roles + "lobpreis", songs, missing, null, "lobpreis").sharing)
    }
}

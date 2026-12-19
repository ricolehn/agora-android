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
import org.agora.app.ui.events.PlanSlotLine
import org.agora.app.ui.events.planAndList
import org.agora.app.ui.events.planClash
import org.agora.app.ui.events.planCommit
import org.agora.app.ui.events.planHasStart
import org.agora.app.ui.events.planMatchingSuggestions
import org.agora.app.ui.events.planRankPeople
import org.agora.app.ui.events.planRoleNames
import org.agora.app.ui.events.planShortNames
import org.agora.app.ui.events.planSlot
import org.agora.app.ui.events.planSuggestions
import org.agora.app.ui.events.planWhoName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The entry card of the plan apart from its drawing: the small order of "Wann", the suggestions, the chips, what saving does. */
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
        assertEquals("Tochter Zion", slot.after)
        assertFalse(slot.last)
        assertEquals(10, slot.moves)
        // A gap before every item and one after the last; the items after the entry move by its minutes
        assertEquals(15, slot.lines.size)
        assertEquals(PlanSlotLine.Gap(0, false, "15:00"), slot.lines[0])
        assertEquals(PlanSlotLine.Item("Tochter Zion", "15:35", 3, 0), slot.lines[5])
        assertEquals(PlanSlotLine.Gap(3, true, "15:40"), slot.lines[6])
        assertEquals(PlanSlotLine.Item("Krippenspiel der Kinder", "15:50", 5, 10), slot.lines[7])
        assertEquals(PlanSlotLine.Item("Konzert des Gospelchors", "17:15", 8, 10), slot.lines[13])
        assertEquals(PlanSlotLine.Gap(7, false, "17:35"), slot.lines[14])
    }

    @Test
    fun theSlotWithoutStartTimeOrDuration() {
        val end = planSlot(items, titles, -1, "", position = Int.MAX_VALUE, minutes = 10)
        assertEquals(7, end.place)
        assertTrue(end.last)
        assertNull(end.start)
        assertNull(end.finish)
        assertEquals("Konzert des Gospelchors", end.after)
        assertEquals(PlanSlotLine.Item("Ankommen & Punsch", null, 1, 0), end.lines[1])
        // Without a duration nothing moves, the places after it count on
        val free = planSlot(items, titles, -1, "15:00", position = 0, minutes = 0)
        assertNull(free.after)
        assertEquals(PlanSlotLine.Item("Ankommen & Punsch", "15:00", 2, 0), free.lines[1])
        // An item without minutes keeps its place number instead of a time
        val untimed = planSlot(listOf(ProgramItem("x", "Gebet", null)), listOf("Gebet"), -1, "15:00", position = 0, minutes = 5)
        assertEquals(PlanSlotLine.Item("Gebet", null, 2, 0), untimed.lines[1])
        assertTrue(planHasStart("9:30"))
        assertFalse(planHasStart("ganztägig"))
    }

    @Test
    fun anItemThatChangesMovesTheOthersAgainstNow() {
        // The Krippenspiel (15:40, 25 minutes) shortened to 15: everything after it starts 10 minutes earlier
        val shorter = planSlot(items, titles, 3, "15:00", position = 3, minutes = 15)
        assertEquals(listOf("15:40", "15:55", "17:25"), listOf(shorter.start, shorter.end, shorter.finish))
        assertEquals(-10, shorter.moves)
        assertEquals(PlanSlotLine.Item("Kaffee & Plätzchen", "15:55", 5, -10), shorter.lines[7])
        // As it was: nothing moves
        val same = planSlot(items, titles, 3, "15:00", position = 3, minutes = 25)
        assertEquals(0, same.moves)
        assertTrue(same.lines.filterIsInstance<PlanSlotLine.Item>().all { it.shift == 0 })
        // To the end: what it leaves moves up by its minutes, and nothing comes after it
        val last = planSlot(items, titles, 3, "15:00", position = Int.MAX_VALUE, minutes = 25)
        assertTrue(last.last)
        assertNull(last.moves)
        assertEquals("17:35", last.finish)
        assertEquals("Konzert des Gospelchors", last.after)
        assertEquals(listOf(0, 0, 0, -25, -25, -25), last.lines.filterIsInstance<PlanSlotLine.Item>().map { it.shift })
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
    fun aNameThePlanHasSaysWhatAddingDoes() {
        fun clash(name: String, inProgram: Boolean) = planClash(items, roles, songs, missing, name, inProgram)
        assertEquals(PlanClash.JoinsTask, clash("aufbau", false))
        assertEquals(PlanClash.TaskIntoOrder, clash("Aufbau", true))
        assertEquals(PlanClash.MovesInOrder, clash("Andacht", true))
        assertEquals(PlanClash.LeavesOrder, clash("Andacht", false))
        // Lobpreis is the task of the songs, which stand in the order
        assertEquals(PlanClash.MovesInOrder, clash("Lobpreis", true))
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
    fun aNewEntryMovesTheItemItStandsFor() {
        // "Andacht" stands in the order: it moves to the start with the card's duration and keeps its who
        val moved = new("Andacht", inProgram = true, asking = false, position = 0, minutes = 20).program!!
        assertEquals(7, moved.size)
        assertEquals(items.first { it.id == "p6" }.copy(minutes = 20), moved.first())
        // During the event it leaves the order and stays as a task
        new("Andacht", inProgram = false, asking = false).let {
            assertTrue(it.emptyTask)
            assertEquals(items.filter { item -> item.id != "p6" }, it.program)
        }
    }

    private fun edit(id: String?, role: String?, inProgram: Boolean, position: Int, minutes: Int?, key: String = "", note: String = ""): org.agora.app.ui.events.PlanCommit {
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
        // Nothing changed: the order stays as it is
        assertNull(edit("p1", "Punschstand", inProgram = true, position = 0, minutes = 30).program)
    }
}

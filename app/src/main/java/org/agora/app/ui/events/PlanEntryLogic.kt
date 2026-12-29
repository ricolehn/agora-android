package org.agora.app.ui.events

import org.agora.app.data.PlanSong
import org.agora.app.data.ProgramItem
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Candidate
import org.agora.app.data.model.Duty

// --- The entry sheet of the plan (what it is, then Wer, Wann, Tonart and Notiz): what it offers and what saving it
// does, apart from the drawing so it can be checked on its own.

/** A person or group picked in the sheet: people get a request, groups are assigned straight away. */
internal data class PlanPick(val userId: String?, val groupId: String?, val name: String) {
    val group: Boolean get() = groupId != null
}

internal const val PLAN_NOTE_MAX = 300
internal const val PLAN_MINUTES_MAX = 600

/** A new task starts with this duration once it goes into the order, a song with [PLAN_SONG_MINUTES]. */
internal const val PLAN_TASK_MINUTES = 10
internal const val PLAN_SONG_MINUTES = 5

/** The next duration in steps of five minutes, [up] or down (7 goes up to 10 and down to 5; 0: without a duration). */
internal fun planStepMinutes(minutes: Int, up: Boolean): Int =
    (if (up) (minutes / 5 + 1) * 5 else (minutes + 4) / 5 * 5 - 5).coerceIn(0, PLAN_MINUTES_MAX)

// The twelve keys as German songbooks write them (B is B flat, H is B natural), each in its usual spelling
private val MAJOR_KEYS = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "B", "H")
private val MINOR_KEYS = listOf("Cm", "C#m", "Dm", "Ebm", "Em", "Fm", "F#m", "Gm", "G#m", "Am", "Bm", "Hm")
private val KEY_TEXT = Regex("^([A-H])([#b]?)(m?)$")
private val KEY_NOTES = mapOf("C" to 0, "D" to 2, "E" to 4, "F" to 5, "G" to 7, "A" to 9, "B" to 10, "H" to 11)

/** A key apart from its spelling: its [note] (0: C … 11: H), major or [minor]. */
internal data class PlanKey(val note: Int, val minor: Boolean)

/** The key a text names, null when it names none. Bb is B flat like B, as English songbooks write it. */
internal fun planKey(text: String): PlanKey? {
    val (letter, sign, minor) = KEY_TEXT.find(text.trim())?.destructured ?: return null
    val step = when {
        sign == "#" -> 1
        sign == "b" && letter != "B" -> -1
        else -> 0
    }
    return PlanKey(Math.floorMod(KEY_NOTES.getValue(letter) + step, 12), minor.isNotEmpty())
}

/** The keys to pick from, major or [minor]. One that is [known] already (the song's own, the chosen one) keeps its spelling (Db for C#). */
internal fun planKeys(minor: Boolean, known: List<String>): List<String> =
    (if (minor) MINOR_KEYS else MAJOR_KEYS).mapIndexed { note, name -> known.firstOrNull { planKey(it) == PlanKey(note, minor) }?.trim() ?: name }

/**
 * An item of the order once the entry is in it: its start [time] (null without a duration or a start time of the event,
 * then its [place] in the order is shown).
 */
internal data class PlanSlotItem(val title: String, val time: String?, val place: Int)

/**
 * Where an entry sits in the order: its [place] among the [others] (0: at the start), its time span ([start] null without
 * a start time of the event), the end of the whole order with it ([finish]) and the minutes the order gets [longer] by
 * (less than 0: shorter), and the item before it ([after], null: at the start).
 */
internal data class PlanSlot(
    val place: Int,
    val minutes: Int,
    val start: String?,
    val end: String?,
    val finish: String?,
    val longer: Int,
    val after: String?,
    val others: List<PlanSlotItem>
)

/** The place the entry takes when the other item at [index] is tapped: that item's, which makes room (see [PlanSlot.place]). */
internal fun planPlaceOf(index: Int, place: Int): Int = if (index < place) index else index + 1

private val PLAN_TIME = Regex("^\\d{1,2}:\\d{2}$")

/** Whether the event has a start time the order counts from (15:00). */
internal fun planHasStart(start: String) = PLAN_TIME.matches(start)

/**
 * The entry at [position] among the other items of the order with [minutes]: when it starts and ends, and when the
 * others do with it. [items] is the order as it is ([titles] their titles) and [own] the index of the entry's own item
 * in it (-1 for a new entry, which has no place yet): it leaves its place and goes to [position].
 */
internal fun planSlot(items: List<ProgramItem>, titles: List<String>, own: Int, eventStart: String, position: Int, minutes: Int): PlanSlot {
    val others = items.indices.filter { it != own }
    val place = position.coerceIn(0, others.size)
    val length = minutes.coerceAtLeast(0)
    val timed = planHasStart(eventStart)
    val offsets = others.runningFold(0) { sum, i -> sum + (items[i].minutes ?: 0) }
    fun at(offset: Int) = if (timed) planAddMinutes(eventStart, offset) else null
    fun hasTime(i: Int) = timed && (items[others[i]].minutes ?: 0) > 0
    fun startOf(i: Int) = offsets[i] + if (i >= place) length else 0
    return PlanSlot(
        place = place, minutes = length,
        start = at(offsets[place]), end = at(offsets[place] + length), finish = at(offsets[others.size] + length),
        longer = offsets[others.size] + length - planTotal(items),
        after = others.getOrNull(place - 1)?.let { titles.getOrNull(it) },
        others = others.indices.map { i ->
            PlanSlotItem(
                title = titles.getOrElse(others[i]) { "" },
                time = if (hasTime(i)) at(startOf(i)) else null,
                place = i + 1 + if (i >= place) 1 else 0
            )
        }
    )
}

/**
 * Names to offer while a new entry is named: the server's usual tasks first, then the tasks used most across all
 * events; none that this plan already has ([taken]), each once.
 */
internal fun planSuggestions(defaults: List<String>, events: List<AgoraEvent>, taken: List<String>, limit: Int = 6): List<String> {
    val counts = linkedMapOf<String, Int>()
    val spelling = mutableMapOf<String, String>()
    events.forEach { event ->
        event.duties.map { it.roleName.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.forEach { name ->
            val key = name.lowercase()
            counts[key] = (counts[key] ?: 0) + 1
            spelling.putIfAbsent(key, name)
        }
    }
    val frequent = counts.entries.sortedByDescending { it.value }.map { spelling.getValue(it.key) }
    val used = taken.map { it.trim().lowercase() }.toSet()
    return (defaults.map { it.trim() } + frequent).filter { it.isNotBlank() && it.lowercase() !in used }.distinctBy { it.lowercase() }.take(limit)
}

/** The suggestions for what was typed: all of them while nothing (or exactly one of them) is typed, else those containing it. */
internal fun planMatchingSuggestions(pool: List<String>, typed: String): List<String> {
    val text = typed.trim()
    if (text.isEmpty() || pool.any { planSameName(it, text) }) return pool
    return pool.filter { it.contains(text, ignoreCase = true) }
}

/** Songs of the songbook for what was typed as a name (two letters or more): those starting with it first, then those containing it. */
internal fun planMatchingSongs(songs: List<PlanSong>, typed: String, limit: Int = 4): List<PlanSong> {
    val text = typed.trim()
    if (text.length < 2) return emptyList()
    return songs.filter { it.title.contains(text, ignoreCase = true) }.sortedByDescending { it.title.startsWith(text, ignoreCase = true) }.take(limit)
}

internal fun planCandidateName(candidate: Candidate) = candidate.name.ifBlank { candidate.email }

/** Members to pick from: who helps most often (across all events) first, then by name. */
internal fun planRankPeople(candidates: List<Candidate>, events: List<AgoraEvent>): List<Candidate> {
    val counts = mutableMapOf<String, Int>()
    events.forEach { event ->
        event.duties.flatMap { duty -> listOf(duty.assignedUser, duty.requestedUser).filter { it.isNotBlank() }.distinct() }
            .forEach { counts[it] = (counts[it] ?: 0) + 1 }
    }
    return candidates.sortedWith(compareByDescending<Candidate> { counts[it.id] ?: 0 }.thenBy { planCandidateName(it).lowercase() })
}

/** Members whose name or e-mail contains [query] (all of them for an empty query). */
internal fun planFindPeople(people: List<Candidate>, query: String): List<Candidate> {
    val text = query.trim()
    return if (text.isEmpty()) people else people.filter { it.name.contains(text, ignoreCase = true) || it.email.contains(text, ignoreCase = true) }
}

/** The member a duty is about: the one asked (also once they said no), else the one doing it. */
internal fun Duty.planUserId(): String = if (status == "requested" || status == "declined") requestedUser else assignedUser

/** Who does a duty: the group, or the person asked or doing it (blank when the server sent no name). */
internal fun Duty.planWhoName(): String = when {
    planIsGroup() -> assignedGroupName.ifBlank { assignedGroup }
    status == "requested" || status == "declined" -> requestedUserName
    else -> assignedUserName
}

internal fun planFirstName(name: String): String = name.trim().split(Regex("\\s+")).first()

/** Short names for the faces: the first name, the whole name where another one starts the same. */
internal fun planShortNames(names: List<String>): List<String> {
    val firsts = names.map { planFirstName(it) }
    return names.mapIndexed { i, name -> if (firsts.count { it.equals(firsts[i], ignoreCase = true) } > 1) name.trim() else firsts[i] }
}

/** "Jonas, Mia und Band": [pair] joins the comma list of all but the last with the last. */
internal fun planAndList(names: List<String>, pair: (String, String) -> String): String = when (names.size) {
    0 -> ""
    1 -> names.first()
    else -> pair(names.dropLast(1).joinToString(", "), names.last())
}

/** The items of the order that show the people of the task [name], also as long as nobody is on it. */
internal fun planPlaces(items: List<ProgramItem>, roles: List<String>, songs: List<PlanSong>, missingSong: String, name: String): List<ProgramItem> =
    items.filter { planSameName(planItemTask(it, roles + name, songs, missingSong), name) }

/**
 * What the plan already has under the name of a new entry: the [task] whoever is picked joins (null: none so far) and the
 * [places] of the order where its people are. A song or an item is known by its title too, and stands for the task it is on.
 */
internal data class PlanKnown(val task: String?, val places: List<ProgramItem>)

internal fun planKnown(items: List<ProgramItem>, roles: List<String>, songs: List<PlanSong>, missingSong: String, entry: String): PlanKnown {
    if (entry.isBlank()) return PlanKnown(null, emptyList())
    val task = roles.firstOrNull { planSameName(it, entry) }
        ?: items.filter { planSameName(planItemTitle(it, songs, missingSong), entry) }.firstNotNullOfOrNull { planItemTask(it, roles, songs, missingSong) }
    return PlanKnown(task, planPlaces(items, roles, songs, missingSong, task ?: entry))
}

/** How a new entry meets what the plan already has under its name (the sheet says what adding it does). Nothing in the order moves for it. */
internal enum class PlanClash {
    None,

    /** Whoever is picked joins what has the name, wherever it is. */
    JoinsTask,

    /** A task during the event has the name and the entry goes into the order: the task moves there. */
    TaskIntoOrder,

    /** The order has the name and the entry goes there too: it comes in once more, for the same people. */
    OnceMore
}

internal fun planClash(known: PlanKnown, inProgram: Boolean): PlanClash = when {
    known.places.isNotEmpty() -> if (inProgram) PlanClash.OnceMore else PlanClash.JoinsTask
    known.task != null -> if (inProgram) PlanClash.TaskIntoOrder else PlanClash.JoinsTask
    else -> PlanClash.None
}

/**
 * The item of the order an existing entry is: the one that was tapped ([itemId]) and never another one of its task. A task
 * during the event ([role]) has one only once the plan shows its people there, not where an item just has the same name.
 */
internal fun planEntryItem(items: List<ProgramItem>, roles: List<String>, songs: List<PlanSong>, missingSong: String, itemId: String?, role: String?): ProgramItem? = when {
    itemId != null -> items.firstOrNull { it.id == itemId }
    role != null -> items.firstOrNull { planItemTask(it, roles, songs, missingSong) == role }
    else -> null
}

/**
 * What saving an entry does: the task ([roleName]) the people are asked for, whether an empty task has to be added
 * (a task without people and without a place in the order would vanish otherwise) and the order of service
 * afterwards ([program], null: unchanged).
 */
internal data class PlanCommit(val roleName: String, val hasTask: Boolean, val emptyTask: Boolean, val program: List<ProgramItem>?)

/**
 * The task an [item] of the order becomes for the whole event: the one it is on ([role]) with everyone on it, or one by its
 * title while other items are on that, where everyone stays. null: the order has that name elsewhere too, only the item goes.
 */
internal fun planDuringTask(items: List<ProgramItem>, roles: List<String>, songs: List<PlanSong>, missingSong: String, item: ProgramItem, role: String?): String? {
    val others = items.filter { it.id != item.id }
    return listOfNotNull(role, planItemTitle(item, songs, missingSong)).firstOrNull { it.isNotBlank() && planPlaces(others, roles, songs, missingSong, it).isEmpty() }
}

/**
 * Saving a new entry or an existing one ([editing]: [item] of the order and/or its task [role]). The item of an existing
 * entry is updated and moved to [position], or leaves the order and becomes a task of the event (see [planDuringTask]). A
 * new entry only ever adds: an item of its own at [position], or people to the task it names (see [planKnown]). [asking]:
 * people are asked with it.
 */
internal fun planCommit(
    items: List<ProgramItem>,
    roles: List<String>,
    songs: List<PlanSong>,
    missingSong: String,
    item: ProgramItem?,
    role: String?,
    editing: Boolean,
    entry: String,
    song: PlanSong?,
    inProgram: Boolean,
    position: Int,
    minutes: Int?,
    key: String,
    note: String,
    asking: Boolean
): PlanCommit {
    val known = if (editing) null else planKnown(items, roles, songs, missingSong, entry)
    val during = if (item != null && !inProgram) planDuringTask(items, roles, songs, missingSong, item, role) else null
    val roleName = during ?: role ?: known?.task ?: roles.firstOrNull { planSameName(it, entry) } ?: entry
    val hasTask = roles.any { planSameName(it, roleName) }
    // An item whose "who" is plain text keeps it: an empty task under its title would take the text's place in its row
    val textWho = item != null && role == null && item.who.isNotBlank()
    val open = when {
        known != null -> !inProgram && known.places.isEmpty()
        inProgram -> !textWho
        else -> during != null
    }
    val emptyTask = open && !asking && !hasTask
    val next = items.filter { it.id != item?.id }.toMutableList()
    if (inProgram) {
        val duration = minutes?.coerceIn(0, PLAN_MINUTES_MAX)
        val text = note.trim().take(PLAN_NOTE_MAX)
        val songKey = if (song != null || item?.songId?.isNotBlank() == true) key.trim() else ""
        val placed = item?.copy(minutes = duration, note = text, songKey = songKey) ?: ProgramItem(
            title = if (song != null) "" else entry,
            who = if (asking || hasTask || editing) roleName else "",
            songId = song?.id.orEmpty(), minutes = duration, note = text, songKey = songKey
        )
        next.add(position.coerceIn(0, next.size), placed)
    }
    return PlanCommit(roleName, hasTask, emptyTask, next.takeIf { it != items })
}

/**
 * What deleting an entry does: its own item leaves the order, no other one ([program] afterwards, null: unchanged). Its task
 * goes with everyone who is on it, unless other items of the order are on the same task ([sharing]): then they all stay.
 */
internal data class PlanDeletion(val sharing: List<ProgramItem>, val program: List<ProgramItem>?)

internal fun planDelete(items: List<ProgramItem>, roles: List<String>, songs: List<PlanSong>, missingSong: String, item: ProgramItem?, role: String?): PlanDeletion {
    val rest = items.filter { it.id != item?.id }
    val sharing = if (role == null) emptyList() else rest.filter { planItemTask(it, roles, songs, missingSong) == role }
    return PlanDeletion(sharing, rest.takeIf { it.size != items.size })
}

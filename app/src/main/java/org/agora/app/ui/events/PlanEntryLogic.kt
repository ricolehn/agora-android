package org.agora.app.ui.events

import org.agora.app.data.PlanSong
import org.agora.app.data.ProgramItem
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Candidate
import org.agora.app.data.model.Duty

// --- The entry card of the plan (one card whose rows unfold: Wer, Wann, Tonart, Notiz): what it offers and what
// saving it does, apart from the drawing so it can be checked on its own.

/** A person or group picked in the card: people get a request, groups are assigned straight away. */
internal data class PlanPick(val userId: String?, val groupId: String?, val name: String) {
    val group: Boolean get() = groupId != null
}

/** Durations offered as chips in "Wann" (0: without a duration); any other is typed. */
internal val PLAN_DURATIONS = listOf(0, 5, 10, 15, 20, 30, 45)

/** Keys offered as chips for a song, as the songbook writes them; any other is typed. */
internal val PLAN_KEYS = listOf("C", "D", "E", "F", "G", "A", "H", "B")

internal const val PLAN_NOTE_MAX = 300
internal const val PLAN_MINUTES_MAX = 600
internal const val PLAN_KEY_MAX = 4

/** A new task starts with this duration once it goes into the order, a song with [PLAN_SONG_MINUTES]. */
internal const val PLAN_TASK_MINUTES = 10
internal const val PLAN_SONG_MINUTES = 5

/** One line of the small order in "Wann": an item that is there, or a gap the entry can go into. */
internal sealed interface PlanSlotLine {
    /** The gap before the item at [index] (or after the last); [time] its clock time (null without a start time of the event). */
    data class Gap(val index: Int, val selected: Boolean, val time: String?) : PlanSlotLine

    /**
     * An item of the order once the entry is in: its start [time] (null without a duration or a start time of the event,
     * then its [place] in the order is shown) and the minutes it [shift]s by against the plan as it is (less than 0:
     * earlier).
     */
    data class Item(val title: String, val time: String?, val place: Int, val shift: Int) : PlanSlotLine
}

/**
 * Where an entry sits in the order: its [place] among the others (0: at the start), its time span ([start] null without
 * a start time of the event), the end of the whole order with it ([finish]), the item before it ([after], null: at the
 * start), the minutes every timed item after it [moves] by (null when they move differently or there is none) and the
 * [lines] of the small order with its gaps.
 */
internal data class PlanSlot(
    val place: Int,
    val minutes: Int,
    val start: String?,
    val end: String?,
    val finish: String?,
    val after: String?,
    val last: Boolean,
    val moves: Int?,
    val lines: List<PlanSlotLine>
)

private val PLAN_TIME = Regex("^\\d{1,2}:\\d{2}$")

/** Whether the event has a start time the order counts from (15:00). */
internal fun planHasStart(start: String) = PLAN_TIME.matches(start)

/**
 * The entry at [position] among the other items of the order with [minutes]: when it starts and ends, and how the
 * others move against now. [items] is the order as it is ([titles] their titles) and [own] the index of the entry's
 * own item in it (-1 for a new entry, which has no place yet): it leaves its place and goes to [position].
 */
internal fun planSlot(items: List<ProgramItem>, titles: List<String>, own: Int, eventStart: String, position: Int, minutes: Int): PlanSlot {
    val now = items.runningFold(0) { sum, item -> sum + (item.minutes ?: 0) }
    val others = items.indices.filter { it != own }
    val place = position.coerceIn(0, others.size)
    val length = minutes.coerceAtLeast(0)
    val timed = planHasStart(eventStart)
    val offsets = others.runningFold(0) { sum, i -> sum + (items[i].minutes ?: 0) }
    fun at(offset: Int) = if (timed) planAddMinutes(eventStart, offset) else null
    fun hasTime(i: Int) = timed && (items[others[i]].minutes ?: 0) > 0
    fun startOf(i: Int) = offsets[i] + if (i >= place) length else 0
    val shifts = others.indices.map { i -> if (hasTime(i)) startOf(i) - now[others[i]] else 0 }
    val lines = buildList {
        for (i in 0..others.size) {
            add(PlanSlotLine.Gap(i, i == place, at(offsets[i])))
            if (i < others.size) add(PlanSlotLine.Item(
                title = titles.getOrElse(others[i]) { "" },
                time = if (hasTime(i)) at(startOf(i)) else null,
                place = i + 1 + if (i >= place) 1 else 0,
                shift = shifts[i]
            ))
        }
    }
    return PlanSlot(
        place = place, minutes = length,
        start = at(offsets[place]), end = at(offsets[place] + length), finish = at(offsets[others.size] + length),
        after = others.getOrNull(place - 1)?.let { titles.getOrNull(it) }, last = place == others.size,
        moves = (place until others.size).filter(::hasTime).map { shifts[it] }.distinct().singleOrNull(),
        lines = lines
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

internal fun planCandidateName(candidate: Candidate) = candidate.name.ifBlank { candidate.email }

/** Members for the chips: who helps most often (across all events) first, then by name. */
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

/** Short names for chips: the first name, the whole name where another one starts the same. */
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

/** How a new entry meets what the plan already has under its name (the card says what adding it does). */
internal enum class PlanClash {
    None,

    /** A task during the event has the name: whoever is picked joins it. */
    JoinsTask,

    /** A task during the event has the name and the entry goes into the order: the task moves there. */
    TaskIntoOrder,

    /** An item of the order has the name (or its task): it moves to the chosen place. */
    MovesInOrder,

    /** An item of the order has the name and the entry is during the event: the item leaves the order. */
    LeavesOrder
}

/** The item of the order that a new entry named [entry] stands for (by its task or its title), if there is one. */
internal fun planLinkedItem(items: List<ProgramItem>, roles: List<String>, songs: List<PlanSong>, missingSong: String, entry: String): ProgramItem? {
    if (entry.isBlank()) return null
    val roleName = roles.firstOrNull { planSameName(it, entry) } ?: entry
    return items.firstOrNull { planItemTask(it, listOf(roleName), songs, missingSong) != null }
}

internal fun planClash(items: List<ProgramItem>, roles: List<String>, songs: List<PlanSong>, missingSong: String, entry: String, inProgram: Boolean): PlanClash {
    if (entry.isBlank()) return PlanClash.None
    val linked = planLinkedItem(items, roles, songs, missingSong, entry)
    return when {
        linked != null -> if (inProgram) PlanClash.MovesInOrder else PlanClash.LeavesOrder
        roles.any { planSameName(it, entry) } -> if (inProgram) PlanClash.TaskIntoOrder else PlanClash.JoinsTask
        else -> PlanClash.None
    }
}

/**
 * What saving an entry does: the task ([roleName]) the people are asked for, whether an empty task has to be added
 * (a task without people and without a place in the order would vanish otherwise) and the order of service
 * afterwards ([program], null: unchanged).
 */
internal data class PlanCommit(val roleName: String, val hasTask: Boolean, val emptyTask: Boolean, val program: List<ProgramItem>?)

/**
 * Saving a new entry or an existing one ([editing]: [item] of the order and/or its task [role]), as the plan entry did
 * before the card: the entry is the task of its name, an item already standing for it is updated and moved to
 * [position] (or taken out of the order), a new one is added there. [asking]: people are asked with it.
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
    val roleName = role ?: roles.firstOrNull { planSameName(it, entry) } ?: entry
    val hasTask = roles.any { planSameName(it, roleName) }
    // An item whose "who" is plain text keeps it: an empty task under its title would take the text's place in its row
    val textWho = item != null && role == null && item.who.isNotBlank()
    val emptyTask = !asking && !hasTask && (!inProgram || (editing && !textWho))
    val linked = item ?: items.firstOrNull { planItemTask(it, listOf(roleName), songs, missingSong) != null }
    val duration = minutes?.coerceIn(0, PLAN_MINUTES_MAX)
    var next = items
    if (inProgram) {
        val songKey = when {
            song != null -> key.trim()
            item != null -> if (item.songId.isNotBlank()) key.trim() else ""
            else -> linked?.songKey.orEmpty()
        }
        val text = note.trim().take(PLAN_NOTE_MAX)
        // A new entry that finds its item keeps the item's note unless it brings one
        val updated = linked?.copy(minutes = duration, note = if (item == null && text.isEmpty()) linked.note else text, songKey = songKey) ?: ProgramItem(
            title = if (song != null) "" else entry,
            who = if (asking || hasTask || editing) roleName else "",
            songId = song?.id.orEmpty(), minutes = duration, note = text, songKey = songKey
        )
        val rest = if (linked == null) items else items.filter { it.id != linked.id }
        next = rest.toMutableList().apply { add(position.coerceIn(0, size), updated) }
    } else if (linked != null) next = items.filter { it.id != linked.id }
    return PlanCommit(roleName, hasTask, emptyTask, next.takeIf { it != items })
}

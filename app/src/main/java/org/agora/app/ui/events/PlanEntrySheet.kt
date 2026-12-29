package org.agora.app.ui.events

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.agora.app.R
import org.agora.app.data.PlanSong
import org.agora.app.data.ProgramItem
import org.agora.app.data.addEmptyTask
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Candidates
import org.agora.app.data.model.Duty
import org.agora.app.data.model.User
import org.agora.app.data.planSongs
import org.agora.app.data.saveProgram
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.ButtonProgress
import org.agora.app.ui.components.ClearOfEdges
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.LocalSnackbar
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.SheetCloseButton
import org.agora.app.ui.components.SheetFrame
import org.agora.app.ui.components.fadeEdges
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.components.rememberSheetController
import org.agora.app.ui.theme.Agora

/** What the footer asks before it acts: deleting the entry, or taking someone off it. */
private sealed interface PlanConfirm {
    data object Delete : PlanConfirm
    data class Remove(val duty: Duty) : PlanConfirm
}

/** The one thing at the bottom of the sheet: the button that acts, the way back from a page, a question, or nothing. */
private sealed interface PlanFoot {
    /** How high it is with its margins, null for as high as what it says. */
    val height: Dp? get() = 76.dp

    data object Add : PlanFoot
    data object Save : PlanFoot
    data object Ask : PlanFoot
    data object Done : PlanFoot
    data class Question(val about: PlanConfirm) : PlanFoot {
        override val height = null
    }

    /** Nothing to do for an existing entry as it is: only room under its rows. */
    data object Rest : PlanFoot {
        override val height = 14.dp
    }

    /** A page that goes back by itself once something is picked. */
    data object None : PlanFoot {
        override val height = 0.dp
    }
}

/** The plan an entry stands in: the event with its tasks, the order of service and the songs in it. */
internal data class EntryPlan(val event: AgoraEvent, val items: List<ProgramItem>, val songs: List<PlanSong>)

/** Where an existing entry stood when the sheet opened: "Speichern" shows once it differs from it. */
private data class PlanDraft(val inProgram: Boolean, val position: Int, val minutes: Int, val key: String, val note: String) : java.io.Serializable

/**
 * One entry of the plan in a pull-up sheet (web: #plan-entry-modal): what it is on top (a name to write, with
 * suggestions and the songs that match), then plain rows that show their answer: Wer (people get a request, groups are
 * assigned), Wann (a place in the order and a duration, or during the whole event), Tonart (songs in the order) and
 * Notiz (anything in the order). A row that is tapped gets the sheet to itself and folds back into its answer. A new
 * entry is added with one button that says what happens; an existing one asks and removes people right away and saves
 * Wann, Tonart and Notiz with "Speichern".
 */
@Composable
internal fun PlanEntrySheet(
    plan: EntryPlan,
    user: User,
    target: PlanEntryTarget,
    onItemsChanged: (List<ProgramItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val container = LocalContainer.current
    val resources = LocalResources.current
    val snackbar = LocalSnackbar.current
    val runner = rememberActionRunner()
    val scope = rememberCoroutineScope()
    val sheet = rememberSheetController(onDismiss)
    val keyboard = remember { KeyboardRoom(sheet) }
    val missingSong = stringResource(R.string.plan_song_missing_item)
    val data by container.store.data.collectAsStateWithLifecycle()
    var songs by remember { mutableStateOf<List<PlanSong>?>(null) }
    var candidates by remember { mutableStateOf<Candidates?>(null) }
    LaunchedEffect(Unit) { songs = runCatching { container.repo.planSongs() }.getOrDefault(plan.songs) }
    LaunchedEffect(Unit) { candidates = runCatching { container.repo.candidates() }.getOrDefault(Candidates()) }
    // The songs the plan shows have their names from the start, and also when the songbook does not arrive
    val songList = songs ?: plan.songs
    // What closes the sheet changes the plan before it is gone: it keeps to the plan it was sent from, and its button stays busy
    var closing by remember { mutableStateOf(false) }
    val (event, items) = rememberLast(plan, live = !closing)
    val busy by remember(runner) { derivedStateOf { runner.busy || closing } }

    val editing = !target.new
    val roles = planRoleNames(event)
    // The entry stays what was tapped, also when someone else takes it out of the order meanwhile
    val found = planEntryItem(items, roles, songList, missingSong, target.itemId, target.role)
    val item = rememberLast(found, live = found != null)
    // The task of an existing entry: its own, else the one the item points to
    var role by remember { mutableStateOf(target.role ?: item?.let { planItemTask(it, roles, songList, missingSong) }) }
    var name by rememberSaveable { mutableStateOf("") }
    // A new entry is this song of the songbook as long as its title is not written over
    var songId by rememberSaveable { mutableStateOf("") }
    // A new task runs during the event and a song goes to the end of the order, until "Wann" is set by hand
    var inProgram by rememberSaveable { mutableStateOf(item != null) }
    var position by rememberSaveable { mutableIntStateOf(item?.let { items.indexOf(it) }?.takeIf { it >= 0 } ?: Int.MAX_VALUE) }
    var minutes by rememberSaveable { mutableStateOf(if (item != null) item.minutes else PLAN_TASK_MINUTES) }
    var whenTouched by rememberSaveable { mutableStateOf(false) }
    var key by rememberSaveable { mutableStateOf(item?.songKey.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(item?.note.orEmpty()) }
    var page by rememberSaveable { mutableStateOf(EntryPage.Entry) }
    // The name is being written, and whether the songbook was opened out of that
    var naming by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    val picks = remember { mutableStateListOf<PlanPick>() }
    var confirm by remember { mutableStateOf<PlanConfirm?>(null) }
    val initial = rememberSaveable { PlanDraft(inProgram, position, minutes ?: 0, key.trim(), note.trim()) }

    val song = songList.firstOrNull { it.id == if (editing) item?.songId.orEmpty() else songId }
    val isSong = if (editing) item?.songId?.isNotBlank() == true else songId.isNotEmpty()
    val itemTitle = item?.let { planItemTitle(it, songList, missingSong) }.orEmpty()
    val entryName = if (editing) role ?: itemTitle else song?.title ?: name.trim()
    // What an existing entry is called in the order, where its task has a name of its own ("Lobpreis" for a song)
    val orderName = itemTitle.takeIf { editing && it.isNotBlank() && !planSameName(it, entryName) }
    // What the plan has under the name of a new entry already, and what adding it does there
    val known = planKnown(items, roles, songList, missingSong, if (editing) "" else entryName)
    val clash = planClash(known, inProgram)
    // The entry's own item leaves its place for the one chosen
    val slot = planSlot(items, items.map { planItemTitle(it, songList, missingSong) }, item?.let { items.indexOf(it) } ?: -1,
        event.startTime, position, minutes?.takeIf { inProgram } ?: 0)
    val origKey = song?.key.orEmpty().trim()
    val shownKey = key.trim().ifBlank { origKey }
    val dirty = editing && (inProgram != initial.inProgram || inProgram && (
        slot.place != initial.position || slot.minutes != initial.minutes ||
            shownKey != initial.key.ifBlank { origKey } || note.trim() != initial.note))

    // Who is on the entry's task already: the people of an existing entry, or of the task a new name joins
    val taskName = if (editing) role else known.task
    val people = event.duties.filter { d -> taskName != null && planSameName(d.roleName, taskName) && d.planHasAssignee() }
    // What deleting the entry does: the question says it, and "Löschen" does it
    val deletion = planDelete(items, roles, songList, missingSong, item, role)
    // Who stays all the same when the entry goes or becomes a task of its own: whoever other entries need
    val whoStays = deletion.sharing.takeIf { people.isNotEmpty() && it.isNotEmpty() }?.let {
        if (it.size == 1) stringResource(R.string.plan_delete_stays, planItemTitle(it.single(), songList, missingSong)) else stringResource(R.string.plan_delete_stays_many, it.size)
    }
    // Without a place of its own an entry is a task of the whole event, or where the order has its name already
    val during = item?.let { planDuringTask(items, roles, songList, missingSong, it, role) }
    val others = items.filter { it.id != item?.id }
    val there = when {
        !editing -> known.places
        item != null && during == null -> planPlaces(others, roles, songList, missingSong, entryName)
        else -> emptyList()
    }
    val noPlace = when {
        there.isEmpty() -> if (isSong) NoPlace.Song else NoPlace.Task
        editing -> NoPlace.Elsewhere
        else -> NoPlace.AsItIs
    }
    val textWho = item?.who?.takeIf { editing && role == null && it.isNotBlank() && !planSameName(it, entryName) }
    val persons = picks.count { !it.group }
    val groups = picks.filter { it.group }
    val refresh: suspend () -> Unit = { container.store.refreshAll() }

    // The page a page folds back into (null: the entry itself, the sheet closes)
    val parent = when (page) {
        EntryPage.Entry -> null
        EntryPage.Ask -> if (editing && people.isNotEmpty()) EntryPage.Who else EntryPage.Entry
        else -> EntryPage.Entry
    }

    fun open(next: EntryPage) {
        // The keyboard stays for the songbook's search instead of closing and coming back
        searching = next == EntryPage.Song && naming
        if (!searching) keyboard.close()
        naming = false
        confirm = null
        page = next
    }

    fun back() {
        // Picks not yet sent for an existing entry go when their page closes
        if (editing) picks.clear()
        parent?.let(::open)
    }

    // Where a new entry goes as long as "Wann" was not set by hand
    fun settle(asSong: Boolean) {
        if (whenTouched) return
        inProgram = asSong
        position = Int.MAX_VALUE
        minutes = if (asSong) PLAN_SONG_MINUTES else PLAN_TASK_MINUTES
    }

    fun rename(text: String) {
        name = text
        if (songId.isEmpty()) return
        songId = ""
        key = ""
        settle(asSong = false)
    }

    fun choose(picked: PlanSong) {
        songId = picked.id
        name = picked.title
        key = picked.key
        settle(asSong = true)
        open(EntryPage.Entry)
    }

    fun togglePick(pick: PlanPick) {
        val at = picks.indexOfFirst { (pick.userId != null && it.userId == pick.userId) || (pick.groupId != null && it.groupId == pick.groupId) }
        if (at >= 0) picks.removeAt(at) else picks += pick
    }

    fun sentTexts(persons: Int, groups: List<PlanPick>) = listOfNotNull(
        when {
            persons == 1 -> resources.getString(R.string.plan_sent_one)
            persons > 1 -> resources.getString(R.string.plan_sent_many, persons)
            else -> null
        },
        when {
            groups.size == 1 -> resources.getString(R.string.plan_group_in, groups.first().name)
            groups.size > 1 -> resources.getString(R.string.plan_groups_in, groups.size)
            else -> null
        }
    )

    // Where the order has the name of a new entry, unless it is called the same there: the songs of the band's task
    fun whereItIs(): String? {
        val titles = known.places.map { planItemTitle(it, songList, missingSong) }.distinct()
        if (titles.all { planSameName(it, entryName) }) return null
        if (titles.size > 2) return resources.getString(R.string.plan_when_with_many, known.places.size)
        val names = planAndList(titles.map { resources.getString(R.string.plan_quoted, it) }) { a, b -> resources.getString(R.string.plan_and_list, a, b) }
        return resources.getString(R.string.plan_when_with, names)
    }

    // Existing entry without a task yet: the item's title becomes its task (and the item points to it)
    suspend fun ensureRole(): String? {
        role?.let { return it }
        val current = item ?: return null
        val newRole = planItemTitle(current, songList, missingSong).trim()
        if (!planSameName(current.who, newRole)) {
            val saved = container.repo.saveProgram(event.id, items.map { if (it.id == current.id) it.copy(who = newRole) else it })
            onItemsChanged(saved.items)
        }
        role = newRole
        return newRole
    }

    // An existing entry asks right away: the first fills an open place of its task, the others get one of their own
    fun askNow() {
        val asked = picks.toList()
        if (asked.isEmpty()) return
        runner.run(sentTexts(asked.count { !it.group }, asked.filter { it.group }).joinToString(" · ")) {
            val r = ensureRole() ?: return@run
            var slotOpen = event.duties.firstOrNull { planSameName(it.roleName, r) && it.status == "open" }
            asked.forEach { pick ->
                val free = slotOpen
                if (free != null) {
                    container.repo.assignDuty(free.id, pick.userId, pick.groupId)
                    slotOpen = null
                } else container.repo.addDuty(event.id, r, "", pick.userId, pick.groupId)
            }
            refresh()
            picks.clear()
            open(EntryPage.Who)
        }
    }

    // Sends what closes the sheet, once: it goes when the plan is loaded anew, and stays when something went wrong
    fun send(message: String, change: suspend () -> Unit) {
        if (busy) return
        closing = true
        runner.run(message, onError = { closing = false }) {
            change()
            refresh()
            sheet.dismiss()
        }
    }

    fun add() {
        if (isSong && song == null) { scope.launch { snackbar.showSnackbar(resources.getString(R.string.plan_song_missing)) }; return }
        if (entryName.isBlank()) { scope.launch { snackbar.showSnackbar(resources.getString(R.string.plan_name_missing)) }; return }
        keyboard.close()
        val asked = picks.toList()
        val commit = planCommit(items, roles, songList, missingSong, item = null, role = null, editing = false, entry = entryName, song = song,
            inProgram = inProgram, position = slot.place, minutes = minutes, key = key, note = note, asking = asked.isNotEmpty())
        val head = when {
            clash == PlanClash.JoinsTask && asked.isNotEmpty() -> resources.getString(R.string.plan_added_to, commit.roleName)
            inProgram || known.places.isNotEmpty() -> resources.getString(R.string.plan_added_order, entryName)
            else -> resources.getString(R.string.plan_added_during, entryName)
        }
        send((listOf(head) + sentTexts(asked.count { !it.group }, asked.filter { it.group })).joinToString(" · ")) {
            // People are asked through the duty roster (requests, reminders, apps)
            asked.forEach { container.repo.addDuty(event.id, commit.roleName, "", it.userId, it.groupId) }
            if (commit.emptyTask) container.repo.addEmptyTask(event.id, commit.roleName)
            commit.program?.let { onItemsChanged(container.repo.saveProgram(event.id, it).items) }
        }
    }

    fun saveEdit() {
        keyboard.close()
        val commit = planCommit(items, roles, songList, missingSong, item = item, role = role, editing = true, entry = entryName, song = null,
            inProgram = inProgram, position = slot.place, minutes = minutes, key = key, note = note, asking = false)
        send(resources.getString(R.string.plan_saved)) {
            // A task without a moment always stays on the roster (also when it leaves the order)
            if (commit.emptyTask) container.repo.addEmptyTask(event.id, commit.roleName)
            commit.program?.let { onItemsChanged(container.repo.saveProgram(event.id, it).items) }
        }
    }

    fun confirmed(action: PlanConfirm) = when (action) {
        PlanConfirm.Delete -> send(resources.getString(R.string.plan_deleted)) {
            // Whoever is on the task stays as long as another entry needs them
            if (deletion.sharing.isEmpty()) event.duties.filter { it.roleName.trim() == role }.forEach { container.repo.deleteDuty(it.id) }
            deletion.program?.let { onItemsChanged(container.repo.saveProgram(event.id, it).items) }
        }
        is PlanConfirm.Remove -> runner.run(resources.getString(R.string.plan_person_removed, action.duty.planWhoName().ifBlank { resources.getString(R.string.person) })) {
            val last = people.size == 1
            container.repo.deleteDuty(action.duty.id)
            // The task stays (empty) when its last person goes
            if (event.duties.count { planSameName(it.roleName, action.duty.roleName) } == 1) container.repo.addEmptyTask(event.id, action.duty.roleName)
            refresh()
            if (last) open(EntryPage.Entry) else confirm = null
        }
    }

    val nameFocus = remember { FocusRequester() }
    val asking = confirm

    val behind by animateFloatAsState(if (asking != null) 0.3f else 1f, tween(200), label = "behind")
    SheetFrame(onDismiss, sheet, room = { with(keyboard) { room() } }) {
        // A new entry starts in its name, as soon as the sheet's window can have the keyboard: so that comes up along with it
        val window = LocalWindowInfo.current
        LaunchedEffect(Unit) {
            if (editing || name.isNotEmpty()) return@LaunchedEffect
            withTimeoutOrNull(300) { snapshotFlow { window.isWindowFocused }.first { it } }
            runCatching { nameFocus.requestFocus() }
        }
        // While the sheet asks something, the rest of it steps back: a tap there only takes the question back
        val rest = Modifier.graphicsLayer { alpha = behind }.pointerInput(asking != null) {
            if (asking != null) awaitEachGesture {
                awaitFirstDown(pass = PointerEventPass.Initial).consume()
                val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                up.consume()
                if (!busy) confirm = null
            }
        }
        val foot = when {
            asking != null -> PlanFoot.Question(asking)
            page == EntryPage.Song || page == EntryPage.Key || isTight() -> PlanFoot.None
            page == EntryPage.Entry && !editing -> PlanFoot.Add
            page == EntryPage.Ask && editing && picks.isNotEmpty() -> PlanFoot.Ask
            dirty && (page == EntryPage.Entry || page == EntryPage.When) -> PlanFoot.Save
            page == EntryPage.Entry -> PlanFoot.Rest
            else -> PlanFoot.Done
        }
        PagesOverFoot(foot.height, pages = { EntryPages(page, parent, ::back, rest) { shown ->
            // While people are asked or taken off, and once it turns away, a page with people stays as it is
            val live = page == shown && !busy
            when (shown) {
                EntryPage.Entry -> ClearOfEdges(rememberScrollState()) { scroll ->
                    val title = if (editing) entryName else stringResource(R.string.plan_new_entry)
                    Column(Modifier.fillMaxWidth().semantics { paneTitle = title }.fadeEdges(scroll).verticalScroll(scroll).padding(top = 6.dp)) {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp)) {
                            if (editing) Text(entryName, style = MaterialTheme.typography.headlineMedium, color = Agora.colors.heading, modifier = Modifier.weight(1f).semantics { heading() })
                            else NameField(name, ::rename, nameFocus, { naming = it }, Modifier.weight(1f))
                            if (editing) IconButton(onClick = { keyboard.close(); confirm = PlanConfirm.Delete }, enabled = !busy, modifier = Modifier.padding(start = 8.dp).size(36.dp)) {
                                Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.plan_delete_entry), Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            SheetCloseButton(sheet, Modifier.padding(start = 8.dp)) {
                                sheet.clearFocus()
                                sheet.dismiss()
                            }
                        }
                        // One line under it: that it is a song of the songbook, or what the order calls it
                        val about = if (song != null) orderName ?: song.artist else orderName
                        QuietLine(when {
                            about == null -> null
                            song == null -> stringResource(R.string.plan_order_name, about)
                            about.isNotBlank() -> stringResource(R.string.plan_song_from, about)
                            else -> stringResource(R.string.plan_song_from_book)
                        })
                        QuietLine(when (clash) {
                            PlanClash.None -> null
                            PlanClash.JoinsTask -> stringResource(R.string.plan_merge_join)
                            PlanClash.TaskIntoOrder -> stringResource(R.string.plan_merge_into_order)
                            PlanClash.OnceMore -> stringResource(if (people.isEmpty()) R.string.plan_merge_again else R.string.plan_merge_again_all)
                        })
                        val suggesting = naming || name.isBlank()
                        if (!editing) AnimatedVisibility(suggesting, enter = unfold, exit = foldUp) {
                            val pool = remember(data.eventSettings, data.events, roles, items, songList) {
                                planSuggestions(data.eventSettings.defaultDuties, data.events, roles + items.map { planItemTitle(it, songList, missingSong) })
                            }
                            SuggestionLine(
                                tasks = rememberLast(if (song != null) emptyList() else planMatchingSuggestions(pool, name), suggesting),
                                songs = rememberLast(if (song != null) emptyList() else planMatchingSongs(songList, name), suggesting),
                                onSongbook = { open(EntryPage.Song) }, onTask = { rename(it); keyboard.close() }, onSong = ::choose,
                                modifier = Modifier.padding(top = 14.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))

                        val whoAnswer = when {
                            !editing && picks.isNotEmpty() -> planAndList(picks.map { if (it.group) it.name else planFirstName(it.name) }) { a, b -> resources.getString(R.string.plan_and_list, a, b) }
                            editing && people.isNotEmpty() -> planAndList(people.map { planDutyShortName(it, user) }) { a, b -> resources.getString(R.string.plan_and_list, a, b) }
                            else -> textWho
                        }
                        EntryRow(
                            Icons.Outlined.Group, stringResource(R.string.plan_who_question), whoAnswer,
                            when {
                                editing && people.isNotEmpty() -> planPeopleSummary(people)
                                textWho != null -> stringResource(R.string.plan_who_text_sub)
                                else -> null
                            },
                            onOpen = { open(if (editing && people.isNotEmpty()) EntryPage.Who else EntryPage.Ask) }
                        ) {
                            Faces(if (editing) people.map { Face(it.planUserId(), planDutyName(it, null), it.planIsGroup()) } else picks.map { Face(it.userId, it.name, it.group) })
                        }

                        val timed = slot.minutes > 0 && slot.start != null
                        EntryRow(
                            Icons.Outlined.Schedule, stringResource(R.string.plan_when_question),
                            when {
                                !inProgram -> stringResource(noPlace.answer)
                                timed -> stringResource(R.string.plan_when_range, slot.start.orEmpty(), slot.end.orEmpty())
                                else -> stringResource(R.string.plan_when_place, slot.place + 1)
                            },
                            if (!inProgram) whoStays ?: whereItIs() else listOfNotNull(
                                slot.after?.let { stringResource(R.string.plan_when_after, it) } ?: stringResource(R.string.plan_when_first),
                                when { timed -> null; slot.minutes > 0 -> stringResource(R.string.plan_minutes, slot.minutes); else -> stringResource(R.string.plan_no_duration) }
                            ).joinToString(" · "),
                            onOpen = { open(EntryPage.When) }
                        )

                        val (rowKey, rowOriginal) = rememberLast(shownKey to origKey, live = isSong)
                        AnimatedVisibility(inProgram && isSong, enter = unfold, exit = foldUp) {
                            EntryRow(
                                Icons.Outlined.MusicNote, stringResource(R.string.plan_key), rowKey.takeIf { it.isNotBlank() }?.let { stringResource(R.string.plan_key_chip, it) },
                                rowOriginal.takeIf { it.isNotBlank() && it != rowKey }?.let { stringResource(R.string.plan_key_original_is, it) },
                                onOpen = { open(EntryPage.Key) }
                            )
                        }
                        AnimatedVisibility(inProgram, enter = unfold, exit = foldUp) { NoteRow(note) { note = it } }
                    }
                }
                EntryPage.Song -> SongPage(songs, if (song != null) "" else name.trim(), searching, ::back, ::choose)
                EntryPage.Who -> PeoplePage(rememberLast(people, live), user, enabled = !busy, onBack = ::back, onRemove = { confirm = PlanConfirm.Remove(it) }, onMore = { picks.clear(); open(EntryPage.Ask) })
                EntryPage.Ask -> AskPage(
                    candidates, rememberLast(data.events, live), rememberLast(people, live), rememberLast(picks.toList(), live),
                    rememberLast(textWho, live)?.let { stringResource(R.string.plan_who_text, it) }, ::back, ::togglePick
                )
                EntryPage.When -> WhenPage(
                    slot, ((if (inProgram) null else during) ?: orderName ?: entryName).ifBlank { stringResource(R.string.plan_new_entry) },
                    inProgram, noPlace, whoStays, at = there.map { others.indexOf(it) }.toSet(), ::back,
                    onInProgram = { inProgram = it; whenTouched = true }, onPlace = { position = it; inProgram = true; whenTouched = true },
                    onMinutes = { minutes = it.takeIf { m -> m > 0 }; whenTouched = true }
                )
                EntryPage.Key -> KeyPage(shownKey, origKey, ::back) { key = it; open(EntryPage.Entry) }
            }
        } }, foot = { AnimatedContent(
            foot, contentKey = { if (it is PlanFoot.Question) PlanFoot.Question::class else it },
            transitionSpec = { fadeIn(tween(170, delayMillis = 50)) togetherWith fadeOut(tween(110)) using SizeTransform { _, _ -> tween(TURN, easing = emphasized) } }, label = "foot"
        ) { now ->
            val wide = Modifier.fillMaxWidth().height(50.dp)
            // A button that goes keeps its words, or its spinner
            val live = now == foot
            val waiting = rememberLast(busy, live)
            when (now) {
                PlanFoot.None -> Spacer(Modifier.fillMaxWidth())
                PlanFoot.Rest -> Spacer(Modifier.fillMaxWidth().height(14.dp))
                else -> Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp)) {
                    when (now) {
                        PlanFoot.Add -> PrimaryButton(onClick = { add() }, enabled = !waiting && if (isSong) song != null else name.isNotBlank(), modifier = wide) {
                            if (waiting) ButtonProgress() else ButtonLabel(when {
                                persons > 1 -> stringResource(R.string.plan_add_ask_many, persons)
                                persons == 1 -> stringResource(R.string.plan_add_ask_one)
                                groups.isNotEmpty() -> stringResource(R.string.plan_add_assign)
                                else -> stringResource(R.string.plan_add)
                            })
                        }
                        PlanFoot.Save -> PrimaryButton(onClick = { saveEdit() }, enabled = !waiting, modifier = wide) {
                            if (waiting) ButtonProgress() else ButtonLabel(stringResource(R.string.save))
                        }
                        PlanFoot.Ask -> PrimaryButton(onClick = { askNow() }, enabled = !waiting, modifier = wide) {
                            val label = rememberLast(live = live, value = when {
                                groups.isEmpty() -> if (persons == 1) stringResource(R.string.plan_ask_one) else stringResource(R.string.plan_ask_many, persons)
                                persons == 0 -> if (groups.size == 1) stringResource(R.string.plan_assign_group, groups.first().name) else stringResource(R.string.plan_assign_groups, groups.size)
                                else -> stringResource(R.string.plan_ask_and_assign, persons, groups.size)
                            })
                            if (waiting) ButtonProgress() else ButtonLabel(label)
                        }
                        is PlanFoot.Question -> {
                            // An entry goes by the name it has in the plan, someone is taken off its task
                            val stays = whoStays.takeIf { now.about is PlanConfirm.Delete }
                            Question(
                                when (val about = now.about) {
                                    is PlanConfirm.Remove -> stringResource(R.string.plan_remove_confirm, planDutyName(about.duty, null), entryName)
                                    PlanConfirm.Delete -> stringResource(if (people.isEmpty() || stays != null) R.string.plan_delete_confirm_only else R.string.plan_delete_confirm, orderName ?: entryName)
                                },
                                stays,
                                stringResource(if (now.about is PlanConfirm.Delete) R.string.delete else R.string.remove), waiting,
                                onCancel = { confirm = null }, onConfirm = { confirmed(now.about) }
                            )
                        }
                        else -> QuietButton(stringResource(R.string.plan_done), ::back, wide)
                    }
                }
            }
        } })
        // Back takes a question back before it folds a page or closes the sheet
        BackHandler(enabled = confirm != null && !busy) { confirm = null }
    }
}

/**
 * The pages and under them the foot, which stays where it is while they turn. When it turns too, the pages get the room
 * they will have over its final [height] at once (null: over the foot as it is), so the sheet moves only one way.
 */
@Composable
private fun PagesOverFoot(height: Dp?, pages: @Composable () -> Unit, foot: @Composable () -> Unit) = Layout(listOf(pages, foot)) { (page, end), constraints ->
    val under = end.single().measure(constraints.copy(minHeight = 0))
    val over = page.single().measure(constraints.copy(minHeight = 0, maxHeight = (constraints.maxHeight - (height?.roundToPx() ?: under.height)).coerceAtLeast(0)))
    val total = (over.height + under.height).coerceAtMost(constraints.maxHeight)
    layout(constraints.maxWidth, total) {
        over.place(0, 0)
        under.place(0, total - under.height)
    }
}

/** What "Wann" says of an entry without a place of its own in the order: the [tab] for it, the [answer] in its row and the [text] of the page. */
private enum class NoPlace(@StringRes val tab: Int, @StringRes val answer: Int, @StringRes val text: Int) {
    /** During the whole event. */
    Task(R.string.plan_whole_event, R.string.plan_when_whole, R.string.plan_during_text),
    Song(R.string.plan_whole_event, R.string.plan_when_whole, R.string.plan_during_song),

    /** A new entry whose name the order has already: whoever is picked helps there. */
    AsItIs(R.string.plan_as_is, R.string.plan_when_as_is, R.string.plan_during_known),

    /** An item whose name the order has elsewhere too: it cannot be a task of the event, only this place goes. */
    Elsewhere(R.string.plan_no_place, R.string.plan_when_elsewhere, R.string.plan_during_elsewhere)
}

/**
 * "Wann": in the order, at the place and with the duration set right there, or without a place of its own, for the whole
 * event or [at] the lines that have its name already ([PlanOrder] shows both). [stays]: who stays for other entries then.
 */
@Composable
private fun WhenPage(
    slot: PlanSlot, title: String, inProgram: Boolean, noPlace: NoPlace, stays: String?, at: Set<Int>,
    onBack: () -> Unit, onInProgram: (Boolean) -> Unit, onPlace: (Int) -> Unit, onMinutes: (Int) -> Unit
) {
    val question = stringResource(R.string.plan_when_question)
    Column(Modifier.fillMaxWidth().semantics { paneTitle = question }) {
        PageHead(question, onBack)
        AnimatedVisibility(!isTight(), enter = unfold, exit = foldUp) {
            PillTabs(
                listOf(stringResource(R.string.plan_in_program) to null, stringResource(noPlace.tab) to null),
                selected = if (inProgram) 0 else 1, onSelect = { onInProgram(it == 0) }, modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        PlanOrder(slot, title, whole = !inProgram, listOfNotNull(stringResource(noPlace.text), stays).joinToString(" "), at, onPlace, onMinutes, Modifier.weight(1f, fill = false))
    }
}

/** What the sheet asks before something is gone for good, in the place of its button, and under it who stays all the same. */
@Composable
private fun Question(text: String, stays: String?, action: String, busy: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Column {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Agora.colors.heading)
        if (stays != null) Text(stays, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(onClick = onCancel, enabled = !busy, modifier = Modifier.weight(1f).height(50.dp)) { ButtonLabel(stringResource(R.string.cancel)) }
            PrimaryButton(onClick = onConfirm, enabled = !busy, danger = true, modifier = Modifier.weight(1f).height(50.dp)) {
                if (busy) ButtonProgress() else ButtonLabel(action)
            }
        }
    }
}

/** A button that only leads back: without colour, so the one that acts stays the only bright one. */
@Composable
private fun QuietButton(label: String, onClick: () -> Unit, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Agora.colors.surfaceAlt).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Agora.colors.heading)
    }
}

/** First names (groups whole) for the row: "Jonas, Mia und Band". */
@Composable
private fun planDutyShortName(duty: Duty, user: User): String {
    val name = planDutyName(duty, user)
    return if (duty.planIsGroup()) name else planFirstName(name)
}

/** "2 zugesagt · 1 angefragt · Band eingeteilt"; a single one without the number ("zugesagt"). */
@Composable
private fun planPeopleSummary(people: List<Duty>): String {
    people.singleOrNull()?.let { return stringResource(planStateText(it)) }
    val persons = people.filter { !it.planIsGroup() }
    val groups = people.filter { it.planIsGroup() }
    return listOfNotNull(
        persons.count { it.status == "confirmed" }.takeIf { it > 0 }?.let { stringResource(R.string.plan_count_confirmed, it) },
        persons.count { it.status == "requested" }.takeIf { it > 0 }?.let { stringResource(R.string.plan_count_requested, it) },
        persons.count { it.status == "declined" }.takeIf { it > 0 }?.let { stringResource(R.string.plan_count_declined, it) },
        when {
            groups.size == 1 -> stringResource(R.string.plan_group_in, groups.first().assignedGroupName.ifBlank { groups.first().assignedGroup })
            groups.size > 1 -> stringResource(R.string.plan_groups_in, groups.size)
            else -> null
        }
    ).joinToString(" · ")
}

package org.agora.app.ui.events

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.agora.app.R
import org.agora.app.data.CalendarLimits
import org.agora.app.data.PlanSong
import org.agora.app.data.ProgramItem
import org.agora.app.data.addEmptyTask
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Candidate
import org.agora.app.data.model.Candidates
import org.agora.app.data.model.Duty
import org.agora.app.data.model.Group
import org.agora.app.data.model.User
import org.agora.app.data.planSongs
import org.agora.app.data.saveProgram
import org.agora.app.ui.components.AgoraSheet
import org.agora.app.ui.components.AgoraTextField
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.ButtonProgress
import org.agora.app.ui.components.CapsLabel
import org.agora.app.ui.components.IconTile
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.LocalSnackbar
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SearchField
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.UserAvatar
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.components.rememberSheetController
import org.agora.app.ui.theme.Agora

/** The rows of the card; one is open at a time. */
private enum class CardRow { Who, When, Key, Note }

/** What the footer asks before it acts: deleting the entry, or taking someone off it. */
private sealed interface PlanConfirm {
    data object Delete : PlanConfirm
    data class Remove(val duty: Duty) : PlanConfirm
}

/** Where an existing entry stood when the card opened: "Speichern" shows once the card differs from it. */
private data class PlanDraft(val inProgram: Boolean, val position: Int, val minutes: Int, val key: String, val note: String) : java.io.Serializable

/** People shown as chips while nothing is searched; the others are found by name. */
private const val PEOPLE_SHOWN = 12
private const val PEOPLE_FOUND = 40

/**
 * One entry of the plan as one card in a pull-up sheet (web: #plan-entry-modal): what it is on top (a name with
 * suggestions, or a song from the songbook), then rows that show their answer and unfold in place: Wer (people get a
 * request, groups are assigned), Wann (a gap in the order and a duration, or during the whole event), Tonart (songs
 * in the order) and Notiz (anything in the order). A new entry is added with one button that says what happens; an
 * existing one asks and removes people right away and saves Wann, Tonart and Notiz with "Speichern".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanEntrySheet(
    event: AgoraEvent,
    user: User,
    items: List<ProgramItem>,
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
    val focusManager = LocalFocusManager.current
    val missingSong = stringResource(R.string.plan_song_missing_item)
    val data by container.store.data.collectAsStateWithLifecycle()
    var songs by remember { mutableStateOf<List<PlanSong>?>(null) }
    var candidates by remember { mutableStateOf<Candidates?>(null) }
    LaunchedEffect(Unit) { songs = runCatching { container.repo.planSongs() }.getOrDefault(emptyList()) }
    LaunchedEffect(Unit) { candidates = runCatching { container.repo.candidates() }.getOrDefault(Candidates()) }
    val songList = songs.orEmpty()

    val editing = !target.new
    val item = target.itemId?.let { id -> items.firstOrNull { it.id == id } }
        ?: target.role?.let { role -> items.firstOrNull { planItemTask(it, listOf(role), songList, missingSong) != null } }
    // The task of an existing entry: its own, else the one the item points to
    var role by remember { mutableStateOf(target.role ?: item?.let { planItemTask(it, planRoleNames(event), songList, missingSong) }) }
    var kind by rememberSaveable { mutableStateOf(if (item?.songId?.isNotBlank() == true) "song" else "task") }
    var name by rememberSaveable { mutableStateOf("") }
    var songId by rememberSaveable { mutableStateOf("") }
    var songQuery by rememberSaveable { mutableStateOf("") }
    // A new task runs during the event and a song goes to the end of the order, until "Wann" is set by hand
    var inProgram by rememberSaveable { mutableStateOf(item != null) }
    var position by rememberSaveable { mutableIntStateOf(item?.let { items.indexOf(it) }?.takeIf { it >= 0 } ?: Int.MAX_VALUE) }
    var minutes by rememberSaveable { mutableStateOf(if (item != null) item.minutes else PLAN_TASK_MINUTES) }
    var whenTouched by rememberSaveable { mutableStateOf(false) }
    var key by rememberSaveable { mutableStateOf(item?.songKey.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(item?.note.orEmpty()) }
    var open by rememberSaveable { mutableStateOf<CardRow?>(null) }
    var pickQuery by rememberSaveable { mutableStateOf("") }
    var askOpen by rememberSaveable { mutableStateOf(false) }
    val picks = remember { mutableStateListOf<PlanPick>() }
    var confirm by remember { mutableStateOf<PlanConfirm?>(null) }
    val initial = rememberSaveable { PlanDraft(inProgram, position, minutes ?: 0, key.trim(), note.trim()) }

    val roles = planRoleNames(event)
    val isSong = if (editing) item?.songId?.isNotBlank() == true else kind == "song"
    val song = if (!editing && kind == "song") songList.firstOrNull { it.id == songId } else null
    val entryName = if (editing) role ?: item?.let { planItemTitle(it, songList, missingSong) }.orEmpty() else song?.title ?: name.trim()
    val clash = if (editing) PlanClash.None else planClash(items, roles, songList, missingSong, entryName, inProgram)
    // The entry's own item leaves its place for the one chosen (also the item a new entry stands for)
    val moving = item ?: if (editing) null else planLinkedItem(items, roles, songList, missingSong, entryName)
    val slot = planSlot(items, items.map { planItemTitle(it, songList, missingSong) }, moving?.let { items.indexOf(it) } ?: -1,
        event.startTime, position, minutes ?: 0)
    val origKey = (if (editing) songList.firstOrNull { it.id == item?.songId } else song)?.key.orEmpty()
    val shownKey = key.trim().ifBlank { origKey }
    val showKey = isSong && inProgram && (editing || song != null)
    val showNote = inProgram
    val shownOpen = open?.takeIf { (it != CardRow.Key || showKey) && (it != CardRow.Note || showNote) }
    val dirty = editing && (inProgram != initial.inProgram || inProgram && (
        slot.place != initial.position || slot.minutes != initial.minutes ||
            shownKey != initial.key.ifBlank { origKey } || note.trim() != initial.note))

    // Who is on the entry's task already: the people of an existing entry, or of the task a new name joins
    val taskName = if (editing) role else roles.firstOrNull { planSameName(it, entryName) }
    val people = event.duties.filter { d -> taskName != null && planSameName(d.roleName, taskName) && d.planHasAssignee() }
    val textWho = item?.who?.takeIf { editing && role == null && it.isNotBlank() && !planSameName(it, entryName) }
    val persons = picks.count { !it.group }
    val groups = picks.filter { it.group }
    val refresh: suspend () -> Unit = { container.store.refreshAll() }

    fun toggle(row: CardRow) {
        focusManager.clearFocus()
        open = if (shownOpen == row) null else row
        askOpen = false
        confirm = null
        pickQuery = ""
        // Picks not yet sent for an existing entry go when its row closes
        if (editing) picks.clear()
    }

    fun setKind(toSong: Boolean) {
        val next = if (toSong) "song" else "task"
        if (kind == next) return
        kind = next
        if (!whenTouched) {
            inProgram = toSong
            position = Int.MAX_VALUE
            minutes = if (toSong) PLAN_SONG_MINUTES else PLAN_TASK_MINUTES
        }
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
            pickQuery = ""
            askOpen = false
        }
    }

    fun add() {
        if (kind == "song" && song == null) { scope.launch { snackbar.showSnackbar(resources.getString(R.string.plan_song_missing)) }; return }
        if (entryName.isBlank()) { scope.launch { snackbar.showSnackbar(resources.getString(R.string.plan_name_missing)) }; return }
        val asked = picks.toList()
        val commit = planCommit(items, roles, songList, missingSong, item = null, role = null, editing = false, entry = entryName, song = song,
            inProgram = inProgram, position = slot.place, minutes = minutes, key = key, note = note, asking = asked.isNotEmpty())
        val head = when {
            clash == PlanClash.JoinsTask -> resources.getString(R.string.plan_added_to, commit.roleName)
            inProgram -> resources.getString(R.string.plan_added_order, entryName)
            else -> resources.getString(R.string.plan_added_during, entryName)
        }
        runner.run((listOf(head) + sentTexts(asked.count { !it.group }, asked.filter { it.group })).joinToString(" · ")) {
            // People are asked through the duty roster (requests, reminders, apps)
            asked.forEach { container.repo.addDuty(event.id, commit.roleName, "", it.userId, it.groupId) }
            if (commit.emptyTask) container.repo.addEmptyTask(event.id, commit.roleName)
            commit.program?.let { onItemsChanged(container.repo.saveProgram(event.id, it).items) }
            refresh()
            sheet.dismiss()
        }
    }

    fun saveEdit() {
        val commit = planCommit(items, roles, songList, missingSong, item = item, role = role, editing = true, entry = entryName, song = null,
            inProgram = inProgram, position = slot.place, minutes = minutes, key = key, note = note, asking = false)
        runner.run(resources.getString(R.string.plan_saved)) {
            // A task without a moment always stays on the roster (also when it leaves the order)
            if (commit.emptyTask) container.repo.addEmptyTask(event.id, commit.roleName)
            commit.program?.let { onItemsChanged(container.repo.saveProgram(event.id, it).items) }
            refresh()
            sheet.dismiss()
        }
    }

    fun confirmed(action: PlanConfirm) = when (action) {
        PlanConfirm.Delete -> runner.run(resources.getString(R.string.plan_deleted)) {
            val r = role
            event.duties.filter { r != null && planSameName(it.roleName, r) }.forEach { container.repo.deleteDuty(it.id) }
            val next = items.filter { it.id != item?.id && !(r != null && planItemTask(it, listOf(r), songList, missingSong) != null) }
            if (next.size != items.size) onItemsChanged(container.repo.saveProgram(event.id, next).items)
            refresh()
            sheet.dismiss()
        }
        is PlanConfirm.Remove -> runner.run(resources.getString(R.string.plan_person_removed, action.duty.planWhoName().ifBlank { resources.getString(R.string.person) })) {
            container.repo.deleteDuty(action.duty.id)
            // The task stays (empty) when its last person goes
            if (event.duties.count { planSameName(it.roleName, action.duty.roleName) } == 1) container.repo.addEmptyTask(event.id, action.duty.roleName)
            refresh()
            confirm = null
        }
    }

    // A new task starts in its name, a new song in the songbook's search
    val nameFocus = remember { FocusRequester() }
    val songFocus = remember { FocusRequester() }
    LaunchedEffect(kind, song == null) {
        if (editing) return@LaunchedEffect
        delay(120)
        runCatching { if (kind == "task") nameFocus.requestFocus() else if (song == null) songFocus.requestFocus() }
    }
    // A row that unfolds comes into sight in full
    val requesters = remember { CardRow.entries.associateWith { BringIntoViewRequester() } }
    LaunchedEffect(shownOpen) {
        val row = shownOpen ?: return@LaunchedEffect
        delay(260)
        requesters.getValue(row).bringIntoView()
    }

    AgoraSheet(
        title = if (editing) entryName else stringResource(R.string.plan_new_entry),
        onDismiss = onDismiss,
        controller = sheet,
        head = {
            if (!editing) PillTabs(
                listOf(stringResource(R.string.plan_kind_task) to Icons.Outlined.Handyman, stringResource(R.string.plan_kind_song) to Icons.Outlined.MusicNote),
                selected = if (kind == "song") 1 else 0, onSelect = { setKind(it == 1) }, modifier = Modifier.weight(1f)
            ) else {
                val songInOrder = isSong && inProgram
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(if (songInOrder) Icons.Outlined.MusicNote else Icons.Outlined.Handyman,
                        if (songInOrder) MaterialTheme.colorScheme.primary else Agora.colors.duty, size = 32.dp)
                    Text(
                        stringResource(when { songInOrder -> R.string.plan_kind_song_item; inProgram -> R.string.plan_kind_item; else -> R.string.plan_kind_during }),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp)
                    )
                }
                IconButton(onClick = { focusManager.clearFocus(); confirm = PlanConfirm.Delete }, enabled = !runner.busy, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.plan_delete_entry), Modifier.size(20.dp), tint = Agora.colors.danger)
                }
            }
        },
        actions = {
            val asking = confirm
            when {
                asking != null -> Column(Modifier.weight(1f)) {
                    Text(
                        when (asking) {
                            PlanConfirm.Delete -> stringResource(R.string.plan_delete_confirm, entryName)
                            is PlanConfirm.Remove -> stringResource(R.string.plan_remove_confirm, planDutyName(asking.duty, null), entryName)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp), color = Agora.colors.heading,
                        modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(onClick = { confirm = null }, enabled = !runner.busy, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.cancel)) }
                        PrimaryButton(onClick = { confirmed(asking) }, enabled = !runner.busy, danger = true, modifier = Modifier.weight(1f).height(46.dp)) {
                            if (runner.busy) ButtonProgress()
                            else ButtonLabel(stringResource(if (asking is PlanConfirm.Delete) R.string.delete else R.string.remove))
                        }
                    }
                }
                !editing -> {
                    SecondaryButton(onClick = { sheet.dismiss() }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.cancel)) }
                    val ready = if (kind == "song") song != null else name.isNotBlank()
                    PrimaryButton(onClick = { add() }, enabled = ready && !runner.busy, modifier = Modifier.weight(1f).height(46.dp)) {
                        if (runner.busy) ButtonProgress()
                        else ButtonLabel(when {
                            persons > 1 -> stringResource(R.string.plan_add_ask_many, persons)
                            persons == 1 -> stringResource(R.string.plan_add_ask_one)
                            groups.isNotEmpty() -> stringResource(R.string.plan_add_assign)
                            else -> stringResource(R.string.plan_add)
                        })
                    }
                }
                dirty -> {
                    SecondaryButton(onClick = { sheet.dismiss() }, enabled = !runner.busy, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.plan_discard)) }
                    PrimaryButton(onClick = { saveEdit() }, enabled = !runner.busy, modifier = Modifier.weight(1f).height(46.dp)) {
                        if (runner.busy) ButtonProgress() else ButtonLabel(stringResource(R.string.save))
                    }
                }
                else -> PrimaryButton(onClick = { sheet.dismiss() }, enabled = !runner.busy, modifier = Modifier.weight(1f).height(46.dp)) {
                    ButtonLabel(stringResource(R.string.plan_done))
                }
            }
        }
    ) {
        // What it is: a name with suggestions, a song from the songbook, or the title of the entry being edited
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                editing -> Text(entryName, style = MaterialTheme.typography.headlineMedium, color = Agora.colors.heading)
                kind == "task" -> {
                    NameField(name, { name = it }, nameFocus)
                    val pool = remember(data.eventSettings, data.events, roles, items, songList) {
                        planSuggestions(data.eventSettings.defaultDuties, data.events, roles + items.map { planItemTitle(it, songList, missingSong) })
                    }
                    val suggestions = planMatchingSuggestions(pool, name)
                    if (shownOpen == null && suggestions.isNotEmpty()) FlowRow(
                        Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { suggestion -> ChoiceChip(suggestion, planSameName(suggestion, name), { name = suggestion }) }
                    }
                }
                song != null -> SongChosen(song) { songId = ""; songQuery = "" }
                else -> SongSearch(songs, songQuery, { songQuery = it }, songFocus) { picked ->
                    songId = picked.id
                    key = picked.key
                    songQuery = ""
                    focusManager.clearFocus()
                }
            }
            if (clash != PlanClash.None) Hint(stringResource(when (clash) {
                PlanClash.JoinsTask -> R.string.plan_merge_during
                PlanClash.TaskIntoOrder -> R.string.plan_merge_into_order
                PlanClash.MovesInOrder -> R.string.plan_merge_move
                else -> R.string.plan_merge_out
            }, entryName))
        }

        Column(
            Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(18.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
        ) {
            // Wer
            val whoValue: String
            val whoSub: String
            var whoSet = true
            when {
                !editing && picks.isNotEmpty() -> {
                    whoValue = planAndList(picks.map { if (it.group) it.name else planFirstName(it.name) }) { a, b -> resources.getString(R.string.plan_and_list, a, b) }
                    val parts = listOfNotNull(
                        when { persons == 1 -> stringResource(R.string.plan_requests_one); persons > 1 -> stringResource(R.string.plan_requests_many, persons); else -> null },
                        when { groups.size == 1 -> stringResource(R.string.plan_group_to_assign, groups.first().name); groups.size > 1 -> stringResource(R.string.plan_groups_to_assign, groups.size); else -> null }
                    )
                    whoSub = stringResource(R.string.plan_on_add, parts.joinToString(" · "))
                }
                editing && people.isNotEmpty() -> {
                    val names = people.map { planDutyShortName(it, user) }
                    whoValue = planAndList(names) { a, b -> resources.getString(R.string.plan_and_list, a, b) }
                    whoSub = planPeopleSummary(people)
                }
                textWho != null -> {
                    whoValue = textWho
                    whoSub = stringResource(R.string.plan_who_text_sub)
                }
                else -> {
                    whoValue = stringResource(R.string.plan_open)
                    whoSub = stringResource(if (editing) R.string.plan_who_tap else R.string.plan_open_later)
                    whoSet = false
                }
            }
            CardSection(Icons.Outlined.Groups, Agora.colors.duty, stringResource(R.string.plan_who), whoValue, whoSub, shownOpen == CardRow.Who,
                { toggle(CardRow.Who) }, requesters.getValue(CardRow.Who), divider = false, muted = !whoSet) {
                if (editing) people.forEach { duty ->
                    PersonLine(duty, user, enabled = !runner.busy) { focusManager.clearFocus(); confirm = PlanConfirm.Remove(duty) }
                }
                if (textWho != null) Text(stringResource(R.string.plan_who_text, textWho), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val showPicker = !editing || askOpen || (people.isEmpty() && textWho == null)
                if (!showPicker) Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { askOpen = true; picks.clear(); pickQuery = "" }
                        .heightIn(min = 40.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.PersonAdd, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(if (people.isNotEmpty()) R.string.plan_ask_more else R.string.plan_ask_person),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 6.dp))
                } else {
                    Picker(candidates, data.events, people, picks, pickQuery, { pickQuery = it }, ::togglePick)
                    if (editing && picks.isNotEmpty()) PrimaryButton(onClick = { askNow() }, enabled = !runner.busy, modifier = Modifier.fillMaxWidth().height(42.dp)) {
                        if (runner.busy) ButtonProgress()
                        else ButtonLabel(when {
                            groups.isEmpty() -> if (persons == 1) stringResource(R.string.plan_ask_one) else stringResource(R.string.plan_ask_many, persons)
                            persons == 0 -> if (groups.size == 1) stringResource(R.string.plan_assign_group, groups.first().name) else stringResource(R.string.plan_assign_groups, groups.size)
                            else -> stringResource(R.string.plan_ask_and_assign, persons, groups.size)
                        })
                    }
                }
            }

            // Wann
            val timed = slot.minutes > 0 && slot.start != null
            val whenValue = when {
                !inProgram -> stringResource(R.string.plan_when_whole)
                timed -> stringResource(R.string.plan_when_range, slot.start.orEmpty(), slot.end.orEmpty())
                else -> stringResource(R.string.plan_when_place, slot.place + 1)
            }
            val whenSub = if (!inProgram) stringResource(R.string.plan_when_free) else listOf(
                slot.after?.let { stringResource(R.string.plan_when_after, it) } ?: stringResource(R.string.plan_when_first),
                if (slot.minutes > 0) stringResource(R.string.plan_minutes, slot.minutes) else stringResource(R.string.plan_no_duration)
            ).joinToString(" · ")
            CardSection(Icons.Outlined.Schedule, planSky(), stringResource(R.string.plan_when), whenValue, whenSub, shownOpen == CardRow.When,
                { toggle(CardRow.When) }, requesters.getValue(CardRow.When)) {
                PillTabs(
                    listOf(stringResource(R.string.plan_in_program) to null, stringResource(R.string.event_detail_during) to null),
                    selected = if (inProgram) 0 else 1, onSelect = { inProgram = it == 0; whenTouched = true }
                )
                if (inProgram) {
                    CapsLabel(stringResource(R.string.plan_slot_caption))
                    SlotTimeline(slot, entryName.ifBlank { stringResource(R.string.plan_new_entry) }) { position = it; whenTouched = true }
                    CapsLabel(stringResource(R.string.plan_duration), Modifier.padding(top = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PLAN_DURATIONS.forEach { m ->
                            ChoiceChip(if (m == 0) stringResource(R.string.plan_duration_none) else stringResource(R.string.plan_minutes, m), slot.minutes == m,
                                { minutes = m.takeIf { it > 0 }; whenTouched = true })
                        }
                        MinutesField(slot.minutes) { minutes = it; whenTouched = true }
                    }
                    val moves = slot.moves ?: 0
                    SlotInfo(when {
                        slot.minutes == 0 -> stringResource(R.string.plan_order_only)
                        slot.start == null -> stringResource(R.string.plan_slot_no_start)
                        slot.last -> stringResource(R.string.plan_slot_last, slot.start, slot.end.orEmpty(), slot.finish.orEmpty())
                        moves > 0 -> stringResource(R.string.plan_slot_moves, slot.start, slot.end.orEmpty(), moves, slot.finish.orEmpty())
                        moves < 0 -> stringResource(R.string.plan_slot_moves_up, slot.start, slot.end.orEmpty(), -moves, slot.finish.orEmpty())
                        else -> stringResource(R.string.plan_slot_end, slot.start, slot.end.orEmpty(), slot.finish.orEmpty())
                    })
                } else Text(
                    when {
                        !isSong -> stringResource(R.string.plan_during_text)
                        entryName.isNotBlank() -> stringResource(R.string.plan_during_song, entryName)
                        else -> stringResource(R.string.plan_during_song_any)
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }

            // Tonart: a song in the order
            if (showKey) CardSection(
                Icons.Outlined.Tag, MaterialTheme.colorScheme.primary, stringResource(R.string.plan_key), shownKey.ifBlank { "–" },
                when {
                    origKey.isBlank() -> stringResource(R.string.plan_key_for_band)
                    shownKey == origKey -> stringResource(R.string.plan_key_original)
                    else -> stringResource(R.string.plan_key_original_is, origKey)
                },
                shownOpen == CardRow.Key, { toggle(CardRow.Key) }, requesters.getValue(CardRow.Key)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PLAN_KEYS.forEach { k ->
                        ChoiceChip(k, shownKey == k, { key = k }, a11y = stringResource(R.string.plan_key_chip, k))
                    }
                    KeyField(key) { key = it }
                }
            }

            // Notiz: anything in the order
            if (showNote) CardSection(
                Icons.Outlined.EditNote, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.plan_note),
                note.trim().ifBlank { stringResource(R.string.plan_note_none) }, null, shownOpen == CardRow.Note, { toggle(CardRow.Note) },
                requesters.getValue(CardRow.Note), muted = note.isBlank(), italic = note.isNotBlank()
            ) {
                AgoraTextField(note, { note = it.take(PLAN_NOTE_MAX) }, placeholder = { Text(stringResource(R.string.plan_note_ph)) },
                    minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.plan_note_count, note.length, PLAN_NOTE_MAX), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** The big name of a new task, underlined in the brand colour. */
@Composable
private fun NameField(value: String, onChange: (String) -> Unit, focus: FocusRequester) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val label = stringResource(R.string.plan_name)
    val style = MaterialTheme.typography.headlineMedium
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(CalendarLimits.PLAN_NAME)) },
        singleLine = true,
        textStyle = style.copy(color = Agora.colors.heading),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
        decorationBox = { inner ->
            Column {
                Box(Modifier.padding(top = 2.dp, bottom = 8.dp)) {
                    if (value.isEmpty()) Text(stringResource(R.string.plan_name_ph), style = style, color = scheme.onSurfaceVariant.copy(alpha = 0.55f), maxLines = 1)
                    inner()
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(scheme.primary))
            }
        }
    )
}

/** The songbook's search for a new song: results with their artist and key, one tap picks. */
@Composable
private fun SongSearch(songs: List<PlanSong>?, query: String, onQuery: (String) -> Unit, focus: FocusRequester, onPick: (PlanSong) -> Unit) {
    SearchField(query, onQuery, stringResource(R.string.plan_song_search), Modifier.focusRequester(focus).padding(bottom = 4.dp))
    if (songs == null) return LoadingBox()
    val text = query.trim()
    val found = songs.filter { text.isEmpty() || it.title.contains(text, ignoreCase = true) || it.artist.contains(text, ignoreCase = true) }.take(30)
    if (found.isEmpty()) Text(stringResource(R.string.plan_song_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp))
    found.forEach { song ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { onPick(song) }.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.MusicNote, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(song.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp), color = Agora.colors.heading)
                val meta = listOf(song.artist, song.key).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The picked song in big, where it comes from and a way back to the search. */
@Composable
private fun SongChosen(song: PlanSong, onOther: () -> Unit) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().drawBehind { drawLine(line, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.headlineMedium, color = Agora.colors.heading)
            Text(if (song.artist.isNotBlank()) stringResource(R.string.plan_song_from, song.artist) else stringResource(R.string.plan_song_from_book),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            stringResource(R.string.plan_song_other), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onOther).padding(horizontal = 6.dp, vertical = 9.dp)
        )
    }
}

/** A short note in indigo with an info sign: what adding does when the plan already has the name. */
@Composable
private fun Hint(text: String) {
    val color = planIndigo()
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.Info, null, Modifier.padding(top = 2.dp).size(15.dp), tint = color)
        Text(text, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp), color = color, modifier = Modifier.padding(start = 8.dp))
    }
}

/**
 * One row of the card: its sign, its name in capitals, its answer and a line under it; a tap unfolds what is set
 * there, in place.
 */
@Composable
private fun CardSection(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    sub: String?,
    open: Boolean,
    onToggle: () -> Unit,
    requester: BringIntoViewRequester,
    divider: Boolean = true,
    muted: Boolean = false,
    italic: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    if (divider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester).background(if (open) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(icon, tint, size = 36.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                CapsLabel(label)
                Text(
                    value,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, fontFeatureSettings = "tnum"),
                    color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else Agora.colors.heading,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val turn by animateFloatAsState(if (open) 180f else 0f, tween(200), label = "chevron")
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp).rotate(turn), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(220)) + fadeIn(tween(220)), exit = shrinkVertically(tween(180)) + fadeOut(tween(120))) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

/** A round choice (a suggested name, a duration, a key): filled in the brand colour once chosen. */
@Composable
private fun ChoiceChip(label: String, chosen: Boolean, onClick: () -> Unit, a11y: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.height(36.dp).defaultMinSize(minWidth = 40.dp).clip(CircleShape)
            .background(if (chosen) scheme.primaryContainer else scheme.surface)
            .border(1.dp, if (chosen) scheme.primary else scheme.outline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = chosen; if (a11y != null) contentDescription = a11y }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp), color = if (chosen) scheme.onPrimaryContainer else Agora.colors.heading, maxLines = 1)
    }
}

/** The duration typed in minutes, as a chip among the others. */
@Composable
private fun MinutesField(minutes: Int, onChange: (Int?) -> Unit) {
    val label = stringResource(R.string.plan_duration_field)
    ChipField(
        value = minutes.takeIf { it > 0 }?.toString().orEmpty(), width = 34.dp, keyboard = KeyboardType.Number, label = label,
        suffix = stringResource(R.string.plan_minutes_unit), placeholder = null
    ) { typed -> onChange(typed.filter { it.isDigit() }.take(3).toIntOrNull()?.coerceIn(0, PLAN_MINUTES_MAX)?.takeIf { it > 0 }) }
}

/**
 * Any other [key] than the chips, typed (Es, F#, Am …; blank: the song's own). What is typed stays while it is typed,
 * also where it starts like a chip (F on the way to F#); a chip tapped empties it.
 */
@Composable
private fun KeyField(key: String, onChange: (String) -> Unit) {
    fun own(k: String) = k.trim().takeIf { it !in PLAN_KEYS }.orEmpty()
    var typed by remember { mutableStateOf(own(key)) }
    LaunchedEffect(key) { if (key.trim() != typed.trim()) typed = own(key) }
    ChipField(
        value = typed, width = 44.dp, keyboard = KeyboardType.Text, label = stringResource(R.string.plan_key),
        suffix = null, placeholder = stringResource(R.string.plan_key_other)
    ) {
        typed = it.take(PLAN_KEY_MAX)
        onChange(typed.trim())
    }
}

@Composable
private fun ChipField(value: String, width: Dp, keyboard: KeyboardType, label: String, suffix: String?, placeholder: String?, onChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Agora.colors.heading, textAlign = TextAlign.End)
    val placeholderStyle = style.copy(color = scheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
    // As wide as its placeholder needs ("Andere"), at least [width]
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fit = remember(placeholder, placeholderStyle, density) {
        placeholder?.let { with(density) { measurer.measure(it, placeholderStyle, maxLines = 1).size.width.toDp() + 2.dp } } ?: 0.dp
    }
    Row(
        Modifier.height(36.dp).clip(CircleShape).background(scheme.surface).border(1.dp, scheme.outline, CircleShape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true, textStyle = style, cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.width(maxOf(width, fit)).semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty() && placeholder != null) Text(placeholder, style = placeholderStyle, maxLines = 1)
                    inner()
                }
            }
        )
        if (suffix != null) Text(suffix, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
    }
}

/** The small order of "Wann": its items with their times and the gaps between them; the chosen gap shows the entry. */
@Composable
private fun SlotTimeline(slot: PlanSlot, title: String, onPick: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val sky = planSky()
    val timeStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(14.dp)).padding(vertical = 6.dp)
    ) {
        slot.lines.forEach { line ->
            when (line) {
                is PlanSlotLine.Item -> Row(Modifier.fillMaxWidth().heightIn(min = 28.dp).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(line.time ?: "${line.place}.", style = timeStyle, color = if (line.time != null) sky else scheme.onSurfaceVariant, modifier = Modifier.width(52.dp))
                    Text(line.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (line.shift != 0) Text(
                        if (line.shift > 0) stringResource(R.string.plan_shift, line.shift) else stringResource(R.string.plan_shift_up, -line.shift), style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                        color = planSkyText(), maxLines = 1,
                        modifier = Modifier.padding(start = 6.dp).clip(CircleShape).background(sky.copy(alpha = 0.10f)).padding(horizontal = 7.dp, vertical = 1.dp)
                    )
                }
                is PlanSlotLine.Gap -> if (line.selected) Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                        .border(2.dp, scheme.primary, RoundedCornerShape(12.dp)).background(scheme.primary.copy(alpha = 0.07f))
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (slot.minutes > 0 && slot.start != null) slot.start else "${slot.place + 1}.", style = timeStyle, color = scheme.primary, modifier = Modifier.width(52.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                slot.minutes > 0 && slot.start != null -> stringResource(R.string.plan_slot_range, slot.start, slot.end.orEmpty(), slot.minutes)
                                slot.minutes > 0 -> stringResource(R.string.plan_minutes, slot.minutes)
                                else -> stringResource(R.string.plan_slot_no_duration)
                            },
                            style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer
                        )
                    }
                } else {
                    val here = stringResource(R.string.plan_slot_here, line.time ?: "${line.index + 1}.")
                    val dash = scheme.outline
                    Row(
                        Modifier.fillMaxWidth().height(32.dp).clickable(role = Role.Button) { onPick(line.index) }.semantics { contentDescription = here }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(52.dp)) {
                            Box(
                                Modifier.size(20.dp).clip(CircleShape).background(scheme.surface).border(1.5.dp, dash, CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Outlined.Add, null, Modifier.size(12.dp), tint = scheme.onSurfaceVariant) }
                        }
                        Box(Modifier.weight(1f).height(2.dp).drawBehind {
                            drawLine(dash, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                        })
                    }
                }
            }
        }
    }
}

/** What the chosen place means for the order, under the timeline. */
@Composable
private fun SlotInfo(text: String) {
    val sky = planSky()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(sky.copy(alpha = 0.07f)).padding(12.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.Schedule, null, Modifier.padding(top = 1.dp).size(16.dp), tint = sky)
        Text(text, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp), color = planSkyText(), modifier = Modifier.padding(start = 10.dp))
    }
}

/**
 * Wer's search over people and groups: members as chips (who helps most often first; more by name), groups below
 * them. Those already on the task are left out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Picker(
    candidates: Candidates?,
    events: List<AgoraEvent>,
    onTask: List<Duty>,
    picks: List<PlanPick>,
    query: String,
    onQuery: (String) -> Unit,
    onToggle: (PlanPick) -> Unit
) {
    SearchField(query, onQuery, stringResource(R.string.plan_search_people))
    if (candidates == null) return LoadingBox()
    val taken = onTask.flatMap { listOf(it.assignedUser, it.requestedUser, it.assignedGroup) }.filter { it.isNotBlank() }.toSet()
    val ranked = remember(candidates, events) { planRankPeople(candidates.candidates, events) }
    val short = remember(ranked) { ranked.map { it.id }.zip(planShortNames(ranked.map(::planCandidateName))).toMap() }
    val found = planFindPeople(ranked.filter { it.id !in taken }, query)
    val limit = if (query.isBlank()) PEOPLE_SHOWN else PEOPLE_FOUND
    val shown = (found.take(limit) + found.filter { p -> picks.any { it.userId == p.id } }).distinct()
    val groups = candidates.groups.filter { it.id !in taken && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) }
    if (shown.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CapsLabel(stringResource(R.string.plan_people_caption))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEach { person -> PersonChip(person, short[person.id] ?: planCandidateName(person), picks.any { it.userId == person.id }, onToggle) }
        }
        if (found.size > shown.size) Text(stringResource(R.string.plan_people_more, found.size - shown.size), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (groups.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CapsLabel(stringResource(R.string.plan_groups_caption))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            groups.forEach { group -> GroupChip(group, picks.any { it.groupId == group.id }, onToggle) }
        }
    }
    if (shown.isEmpty() && groups.isEmpty()) Text(
        stringResource(if (query.isNotBlank()) R.string.plan_nobody_found else R.string.plan_everyone_on),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PersonChip(person: Candidate, label: String, chosen: Boolean, onToggle: (PlanPick) -> Unit) =
    PickChip(label, chosen, { onToggle(PlanPick(person.id, null, planCandidateName(person))) }) {
        UserAvatar(person.id, planCandidateName(person), 26.dp, glow = false)
    }

@Composable
private fun GroupChip(group: Group, chosen: Boolean, onToggle: (PlanPick) -> Unit) =
    PickChip(group.name, chosen, { onToggle(PlanPick(null, group.id, group.name)) }) { GroupSign(26.dp) }

/** A person or group to pick: its picture (a tick once picked) and its name. */
@Composable
private fun PickChip(label: String, chosen: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.height(36.dp).clip(CircleShape)
            .background(if (chosen) scheme.primaryContainer else scheme.surface)
            .border(1.dp, if (chosen) scheme.primary else scheme.outline, CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { selected = chosen }
            .padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (chosen) Box(Modifier.size(26.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = scheme.onPrimary)
        } else picture()
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp), color = if (chosen) scheme.onPrimaryContainer else Agora.colors.heading,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun GroupSign(size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Agora.colors.duty.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Groups, null, Modifier.size(size * 0.54f), tint = Agora.colors.duty)
    }
}

/** Someone on an existing entry: picture, name, how they answered, and a way to take them off. */
@Composable
private fun PersonLine(duty: Duty, user: User, enabled: Boolean, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val group = duty.planIsGroup()
    val declined = duty.status == "declined"
    val uid = duty.planUserId()
    val name = planDutyName(duty, user)
    val (state, color) = when {
        group -> stringResource(R.string.plan_state_assigned) to planIndigo()
        duty.status == "confirmed" -> stringResource(R.string.plan_state_confirmed) to scheme.primary
        duty.status == "requested" -> stringResource(R.string.plan_state_requested) to planAmber()
        declined -> stringResource(R.string.plan_state_declined) to Agora.colors.danger
        else -> stringResource(R.string.plan_state_assigned) to planIndigo()
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(scheme.surface).border(1.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(start = 8.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (group) GroupSign(26.dp) else UserAvatar(uid, name, 26.dp, glow = false)
        Text(name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = if (declined) scheme.onSurfaceVariant else Agora.colors.heading,
            textDecoration = if (declined) TextDecoration.LineThrough else null, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false))
        Text(state, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
        Box(Modifier.weight(1f))
        IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Close, stringResource(R.string.plan_remove_label, planDutyName(duty, null)), Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
        }
    }
}

/** The whole name of whoever does a duty ("Du" for the viewer when [user] is given). */
@Composable
private fun planDutyName(duty: Duty, user: User?): String = when {
    !duty.planIsGroup() && user != null && duty.planUserId() == user.userId -> stringResource(R.string.you)
    else -> duty.planWhoName().ifBlank { stringResource(R.string.person) }
}

/** First names (groups whole) for the closed Wer row: "Jonas, Mia und Band". */
@Composable
private fun planDutyShortName(duty: Duty, user: User): String {
    val name = planDutyName(duty, user)
    return if (duty.planIsGroup()) name else planFirstName(name)
}

/** "1 zugesagt · 1 angefragt · 1 abgelehnt · Band eingeteilt" */
@Composable
private fun planPeopleSummary(people: List<Duty>): String {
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

// Indigo for groups and hints, deeper than the duty colour on light backgrounds so small text stays readable
@Composable
private fun planIndigo(): Color = if (isDark()) Agora.colors.duty else Color(0xFF4F46E5)

// Text on the sky-blue notes of "Wann"
@Composable
private fun planSkyText(): Color = if (isDark()) planSky() else Color(0xFF035783)

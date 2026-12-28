package org.agora.app.ui.events

import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.agora.app.R
import org.agora.app.data.CalendarLimits
import org.agora.app.data.PlanSong
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Candidates
import org.agora.app.data.model.Duty
import org.agora.app.data.model.User
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.SearchField
import org.agora.app.ui.components.SheetController
import org.agora.app.ui.components.UserAvatar
import org.agora.app.ui.components.fadeEdges
import org.agora.app.ui.theme.Agora

// --- The pages of the plan's entry sheet. The entry itself is one line to write on with plain rows under it; a row that
// is tapped gets the sheet to itself, so there is only ever one thing to set.

/** What the sheet shows: the entry, or what one of its rows opens ([Who]: those on it, [Ask]: people to pick), and how deep that is. */
internal enum class EntryPage(val depth: Int) { Entry(0), Song(1), Who(1), When(1), Key(1), Ask(2) }

internal const val TURN = 320
internal val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Room every page with a search keeps, so the sheet stays where it is while less is found. */
private val PAGE_HEIGHT = 384.dp

/** People shown while nothing is searched; the others are found by name. */
private const val PEOPLE_SHOWN = 12
private const val PEOPLE_FOUND = 40

/**
 * One [page] at a time, turned sideways like the app's other sub-pages, only softer: the old one is all but gone when the
 * new one comes, so nothing crosses. The sheet grows or shrinks along with it. The back gesture leads to [parent] (null:
 * it closes the sheet) and can be followed with the finger from Android 14 on.
 */
@Composable
internal fun EntryPages(page: EntryPage, parent: EntryPage?, onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable (EntryPage) -> Unit) {
    val turn = remember { SeekableTransitionState(page) }
    var stayed by remember { mutableIntStateOf(0) }
    LaunchedEffect(page, stayed) {
        if (turn.currentState != page) turn.animateTo(page)
        else if (turn.targetState != page) {
            // The gesture was let go before its end: the page comes back to where it was
            animate(turn.fraction, 0f, animationSpec = tween((TURN * turn.fraction).toInt())) { value, _ -> launch { turn.seekTo(value) } }
            turn.snapTo(page)
        }
    }
    PredictiveBackHandler(enabled = parent != null) { gesture ->
        try {
            gesture.collect { if (parent != null) turn.seekTo(it.progress, parent) }
            onBack()
        } catch (_: CancellationException) {
            stayed++
        }
    }
    rememberTransition(turn, label = "entry page").AnimatedContent(
        modifier,
        transitionSpec = {
            val way = if (targetState.depth > initialState.depth) 1 else -1
            (slideInHorizontally(tween(TURN, easing = emphasized)) { way * it / 10 } + fadeIn(tween(220, delayMillis = 75, easing = LinearOutSlowInEasing))) togetherWith
                (slideOutHorizontally(tween(TURN, easing = emphasized)) { -way * it / 10 } + fadeOut(tween(85))) using SizeTransform { _, _ -> tween(TURN, easing = emphasized) }
        }
    ) { content(it) }
}

/**
 * The room under the content of the [sheet] for the keyboard or, without one, the navigation bar. It follows the keyboard,
 * except where that would make the sheet jump or stand still:
 * - When something opens out of a text, the keyboard goes, but the system starts that a moment later: the sheet would
 *   shoot up with what opens and sink again. After [close] the room goes at the pace of the pages instead, and the
 *   keyboard slides away over what is there already.
 * - While the sheet itself comes or goes, a height that changes in every frame stops it. Coming, it makes all of the
 *   room at once as soon as the keyboard starts; going, it keeps its height.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Stable
internal class KeyboardRoom(private val sheet: SheetController) {
    private var height = 0
    private var total = 0

    /** The keyboard was closed ([times] over) and is not gone yet: the room is the one without it. */
    private var closing by mutableStateOf(false)
    private var times by mutableIntStateOf(0)

    /** The room is there already for a keyboard that is still on its way. */
    private var ahead = false

    /** How much of the way from [start] the room still has to go (1 to 0). */
    private var share by mutableFloatStateOf(0f)
    private var start = 0

    /** Ends writing in the sheet. */
    fun close() {
        sheet.clearFocus()
        startHere()
        closing = true
        times++
    }

    private fun startHere() {
        start = height
        share = 1f
    }

    private suspend fun glide() = animate(1f, 0f, animationSpec = tween(TURN, easing = emphasized)) { value, _ -> share = value }

    @Composable
    fun Modifier.room(): Modifier {
        val density = LocalDensity.current
        val keyboard = WindowInsets.ime
        val coming = WindowInsets.imeAnimationTarget
        val bar = WindowInsets.systemBars
        LaunchedEffect(times) {
            if (!closing) return@LaunchedEffect
            glide()
            // It follows the keyboard again once that is gone. Should it stay or come back, the sheet goes up to it from here
            withTimeoutOrNull(500) { snapshotFlow { keyboard.getBottom(density) }.first { it <= bar.getBottom(density) } }
            startHere()
            closing = false
            glide()
        }
        return layout { measurable, constraints ->
            val rest = bar.getBottom(this)
            val now = maxOf(rest, keyboard.getBottom(this))
            val soon = maxOf(rest, coming.getBottom(this))
            ahead = sheet.state.isAnimationRunning || ahead && now != soon
            height = lerp(if (closing) rest else if (ahead) soon else now, start, share)
            // What opens gets the whole height at once, also what the keyboard still covers
            val content = measurable.measure(constraints.offset(vertical = -if (closing) rest else height))
            if (total == 0 || sheet.state.targetValue != SheetValue.Hidden) total = (content.height + height).coerceAtMost(constraints.maxHeight)
            layout(content.width, total) { content.place(0, 0) }
        }
    }
}

/**
 * Whether the keyboard leaves hardly any height, as on a phone held sideways. The head of a page and the button at the
 * bottom then go out of the way of what is being written, until the keyboard closes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun isTight(): Boolean {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current
    val keyboard = WindowInsets.imeAnimationTarget
    val tight by remember(density, window, keyboard) {
        derivedStateOf { keyboard.getBottom(density).let { it > 0 && window.containerSize.height - it < with(density) { 300.dp.roundToPx() } } }
    }
    return tight
}

/** How something that comes or goes on a page unfolds there: at the pace of the pages and of the [KeyboardRoom], so the sheet moves only one way. */
internal val unfold = expandVertically(tween(TURN, easing = emphasized)) + fadeIn(tween(220, delayMillis = 75, easing = LinearOutSlowInEasing))
internal val foldUp = shrinkVertically(tween(TURN, easing = emphasized)) + fadeOut(tween(85))

/** The head of a page: back to the entry, what is set here, and at most a word beside it. In line with the entry's rows. */
@Composable
internal fun PageHead(title: String, onBack: () -> Unit, aside: String? = null) = AnimatedVisibility(!isTight(), enter = unfold, exit = foldUp) {
    Row(Modifier.fillMaxWidth().padding(start = 11.dp, end = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), Modifier.size(22.dp), tint = Agora.colors.heading)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 7.dp).semantics { heading() })
        if (aside != null) Text(aside, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// ---------- the entry ----------

/** The name of a new entry in big, the one line to write on. A long one takes as many lines as it needs. */
@Composable
internal fun NameField(value: String, onChange: (String) -> Unit, focus: FocusRequester, onFocus: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val label = stringResource(R.string.plan_name)
    val style = MaterialTheme.typography.headlineMedium
    // A name that was tapped instead of typed is written on at its end
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        value = shown,
        onValueChange = { next ->
            val text = next.text.replace('\n', ' ').take(CalendarLimits.PLAN_NAME)
            field = if (text == next.text) next else TextFieldValue(text, TextRange(text.length))
            if (text != value) onChange(text)
        },
        textStyle = style.copy(color = Agora.colors.heading),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier.focusRequester(focus).onFocusChanged { onFocus(it.isFocused) }.semantics { contentDescription = label },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(stringResource(R.string.plan_name_ph), style = style, color = scheme.onSurfaceVariant.copy(alpha = 0.5f), maxLines = 1)
                inner()
            }
        }
    )
}

/** One line of names to tap: the songbook, then the usual tasks and, once something is typed, the songs that match. It scrolls to the side. */
@Composable
internal fun SuggestionLine(tasks: List<String>, songs: List<PlanSong>, onSongbook: () -> Unit, onTask: (String) -> Unit, onSong: (PlanSong) -> Unit, modifier: Modifier = Modifier) {
    val line = rememberLazyListState()
    LaunchedEffect(tasks, songs) { line.scrollToItem(0) }
    LazyRow(modifier.fillMaxWidth(), line, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "songbook") { Suggestion(stringResource(R.string.plan_kind_song), Icons.Outlined.MusicNote, Modifier.animateItem(), onSongbook) }
        items(tasks, key = { "task $it" }) { name -> Suggestion(name, null, Modifier.animateItem()) { onTask(name) } }
        items(songs, key = { "song ${it.id}" }) { song -> Suggestion(song.title, Icons.Outlined.MusicNote, Modifier.animateItem()) { onSong(song) } }
    }
}

@Composable
private fun Suggestion(label: String, icon: ImageVector?, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 38.dp).clip(CircleShape).background(Agora.colors.surfaceAlt).clickable(role = Role.Button, onClick = onClick)
            .padding(start = if (icon != null) 12.dp else 15.dp, end = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 6.dp).size(17.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium), color = Agora.colors.heading, maxLines = 1)
    }
}

/** A row of the entry: its sign and its answer, or the question while there is none. A tap opens its page. */
@Composable
internal fun EntryRow(icon: ImageVector, question: String, answer: String?, sub: String?, onOpen: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = listOfNotNull(question, answer, sub).joinToString(", ")
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).semantics { contentDescription = spoken }
            .heightIn(min = 56.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = quiet)
        Column(Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, bottom = 8.dp)) {
            Text(
                answer ?: question, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (answer != null) FontWeight.Medium else FontWeight.Normal, fontFeatureSettings = "tnum"),
                color = if (answer != null) Agora.colors.heading else quiet
            )
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp), color = quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** The note, written right in its row. How much room is left shows once it gets short. */
@Composable
internal fun NoteRow(note: String, onChange: (String) -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val label = stringResource(R.string.plan_note)
    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal)
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.AutoMirrored.Outlined.Notes, null, Modifier.padding(top = 17.dp).size(22.dp), tint = quiet)
        BasicTextField(
            value = note, onValueChange = { onChange(it.take(PLAN_NOTE_MAX)) }, textStyle = style.copy(color = Agora.colors.heading),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            decorationBox = { inner ->
                Column(Modifier.heightIn(min = 56.dp).padding(start = 16.dp, top = 17.dp, bottom = 12.dp)) {
                    Box {
                        if (note.isEmpty()) Text(stringResource(R.string.plan_note_ph), style = style, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                    if (note.length > PLAN_NOTE_MAX - 60) Text(stringResource(R.string.plan_note_count, note.length, PLAN_NOTE_MAX),
                        style = MaterialTheme.typography.bodySmall, color = quiet, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                }
            }
        )
    }
}

/** Someone as a small picture: a member ([uid]) or a group. */
internal data class Face(val uid: String?, val name: String, val group: Boolean)

/** Up to three pictures of those on the entry, one over the other, at the end of its row. */
@Composable
internal fun Faces(faces: List<Face>) {
    if (faces.isEmpty()) return
    val surface = MaterialTheme.colorScheme.surface
    Row(Modifier.padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
        faces.take(3).forEach { face ->
            Box(Modifier.size(32.dp).clip(CircleShape).background(surface).padding(2.dp)) { Picture(face, 28.dp) }
        }
    }
}

@Composable
private fun Picture(face: Face, size: Dp) {
    if (face.group) Box(Modifier.size(size).clip(CircleShape).background(Agora.colors.duty.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Groups, null, Modifier.size(size * 0.52f), tint = Agora.colors.duty)
    } else UserAvatar(face.uid, face.name, size, glow = false)
}

// ---------- the song ----------

/**
 * The songbook: a search and its songs, one tap picks. It starts with what was [typed] as a name; its search takes the
 * keyboard over where that is open ([typing]), else the songs have all of the page.
 */
@Composable
internal fun SongPage(songs: List<PlanSong>?, typed: String, typing: Boolean, onBack: () -> Unit, onPick: (PlanSong) -> Unit) {
    var query by rememberSaveable { mutableStateOf(typed) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (typing) runCatching { focus.requestFocus() } }
    val title = stringResource(R.string.plan_song_choose)
    Column(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
        PageHead(title, onBack)
        SearchField(query, { query = it }, stringResource(R.string.plan_song_search), Modifier.padding(horizontal = 20.dp).focusRequester(focus))
        val text = query.trim()
        val found = remember(songs, text) { songs.orEmpty().filter { text.isEmpty() || it.title.contains(text, ignoreCase = true) || it.artist.contains(text, ignoreCase = true) } }
        val list = rememberLazyListState()
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(min = PAGE_HEIGHT).fillMaxWidth().fadeEdges(list), list, contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
            when {
                songs == null -> item { LoadingBox() }
                found.isEmpty() -> item { Quiet(stringResource(R.string.plan_song_none), Modifier.padding(top = 8.dp)) }
                else -> items(found, key = { it.id }) { song ->
                    Column(Modifier.fillMaxWidth().animateItem().clickable(role = Role.Button) { onPick(song) }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                        Text(song.title, style = MaterialTheme.typography.titleMedium, color = Agora.colors.heading)
                        val meta = listOf(song.artist, song.key).filter { it.isNotBlank() }.joinToString(" · ")
                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** A quiet sentence that unfolds as soon as there is one to say (not null). */
@Composable
internal fun QuietLine(text: String?) = AnimatedContent(
    text, Modifier.fillMaxWidth(), label = "line",
    transitionSpec = { fadeIn(tween(220, delayMillis = 75, easing = LinearOutSlowInEasing)) togetherWith fadeOut(tween(85)) using SizeTransform { _, _ -> tween(TURN, easing = emphasized) } }
) { if (it != null) Quiet(it) else Box(Modifier.fillMaxWidth()) }

/** [value] while it is [live], and what it was last from then on: something that leaves does not change on its way out. */
@Composable
internal fun <T> rememberLast(value: T, live: Boolean): T = remember { mutableStateOf(value) }.also { if (live) it.value = value }.value

/** A quiet sentence. */
@Composable
internal fun Quiet(text: String, modifier: Modifier = Modifier) = Text(
    text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
)

// ---------- the people ----------

/** Those on an existing entry, how they answered, and a way to take them off or ask more. */
@Composable
internal fun PeoplePage(people: List<Duty>, user: User, enabled: Boolean, onBack: () -> Unit, onRemove: (Duty) -> Unit, onMore: () -> Unit) {
    val title = stringResource(R.string.plan_who_question)
    Column(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
        PageHead(title, onBack)
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f, fill = false).fadeEdges(scroll).verticalScroll(scroll).padding(bottom = 8.dp)) {
            people.forEach { PersonLine(it, user, enabled) { onRemove(it) } }
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onMore).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Agora.colors.surfaceAlt), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Text(stringResource(R.string.plan_ask_more), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 14.dp))
            }
        }
    }
}

@Composable
private fun PersonLine(duty: Duty, user: User, enabled: Boolean, onRemove: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val group = duty.planIsGroup()
    val declined = duty.status == "declined"
    val name = planDutyName(duty, user)
    val color = when {
        group -> quiet
        duty.status == "confirmed" -> MaterialTheme.colorScheme.primary
        duty.status == "requested" -> planAmber()
        declined -> Agora.colors.danger
        else -> quiet
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Picture(Face(duty.planUserId(), name, group), 40.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = if (declined) quiet else Agora.colors.heading,
                textDecoration = if (declined) TextDecoration.LineThrough else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(planStateText(duty)), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp), color = color)
        }
        IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Outlined.Close, stringResource(R.string.plan_remove_label, planDutyName(duty, null)), Modifier.size(19.dp), tint = quiet)
        }
    }
}

/**
 * People and groups to pick, as faces: who helps most often first, the others by name. People get a request, groups
 * are assigned. Those on the task already ([onTask]) are left out. [hint]: what to know before picking.
 */
@Composable
internal fun AskPage(
    candidates: Candidates?, events: List<AgoraEvent>, onTask: List<Duty>, picks: List<PlanPick>, hint: String?, onBack: () -> Unit, onToggle: (PlanPick) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val title = stringResource(R.string.plan_who_question)
    val wide = minOf(LocalDensity.current.fontScale, 1.4f)
    Column(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
        PageHead(title, onBack)
        if (hint != null) Quiet(hint, Modifier.padding(bottom = 10.dp))
        SearchField(query, { query = it }, stringResource(R.string.plan_search_people), Modifier.padding(horizontal = 20.dp))
        val page = Modifier.weight(1f, fill = false).heightIn(min = PAGE_HEIGHT).fillMaxWidth()
        if (candidates == null) return@Column Box(page) { LoadingBox() }
        val taken = remember(onTask) { onTask.flatMap { listOf(it.assignedUser, it.requestedUser, it.assignedGroup) }.filter { it.isNotBlank() }.toSet() }
        val ranked = remember(candidates, events) { planRankPeople(candidates.candidates, events) }
        val short = remember(ranked) { ranked.map { it.id }.zip(planShortNames(ranked.map(::planCandidateName))).toMap() }
        val found = planFindPeople(ranked.filter { it.id !in taken }, query)
        val limit = if (query.isBlank()) PEOPLE_SHOWN else PEOPLE_FOUND
        val people = (found.take(limit) + found.filter { p -> picks.any { it.userId == p.id } }).distinct()
        val groups = candidates.groups.filter { it.id !in taken && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) }
        val grid = rememberLazyGridState()
        LazyVerticalGrid(GridCells.Adaptive(82.dp * wide), page.fadeEdges(grid), grid, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 12.dp)) {
            items(people, key = { "person ${it.id}" }) { person ->
                val name = planCandidateName(person)
                FaceCell(Face(person.id, name, false), short[person.id] ?: name, picks.any { it.userId == person.id }, Modifier.animateItem()) { onToggle(PlanPick(person.id, null, name)) }
            }
            if (found.size > people.size) wholeLine("more") { GridNote(stringResource(R.string.plan_people_more, found.size - people.size)) }
            if (groups.isNotEmpty()) wholeLine("groups") { GridNote(stringResource(R.string.plan_groups_caption)) }
            items(groups, key = { "group ${it.id}" }) { group ->
                FaceCell(Face(null, group.name, true), group.name, picks.any { it.groupId == group.id }, Modifier.animateItem()) { onToggle(PlanPick(null, group.id, group.name)) }
            }
            if (people.isEmpty() && groups.isEmpty()) wholeLine("nobody") {
                GridNote(stringResource(if (query.isNotBlank()) R.string.plan_nobody_found else R.string.plan_everyone_on))
            }
        }
    }
}

private fun LazyGridScope.wholeLine(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** A small line between the faces, in line with the rest of the page. */
@Composable
private fun GridNote(text: String) = Text(
    text, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
)

/** Someone to pick: the picture, ringed and ticked once picked, and the name under it. */
@Composable
private fun FaceCell(face: Face, label: String, chosen: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val mark by animateFloatAsState(if (chosen) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "mark")
    val ring by animateColorAsState(if (chosen) scheme.primary else Color.Transparent, label = "ring")
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .toggleable(chosen, role = Role.Checkbox) {
                haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onToggle()
            }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(58.dp)) {
            Box(Modifier.size(58.dp).border(2.5.dp, ring, CircleShape), contentAlignment = Alignment.Center) { Picture(face, 50.dp) }
            if (mark > 0.01f) Box(
                Modifier.align(Alignment.BottomEnd).size(22.dp).scale(mark).clip(CircleShape).background(scheme.surface).padding(2.dp).clip(CircleShape).background(scheme.primary),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.Check, null, Modifier.size(13.dp), tint = scheme.onPrimary) }
        }
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal),
            color = if (chosen) scheme.primary else Agora.colors.heading, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
    }
}

// ---------- the key ----------

/** The key of a song: major or minor, then one tap. [original]: the song's own (blank: unknown). */
@Composable
internal fun KeyPage(chosen: String, original: String, onBack: () -> Unit, onPick: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val current = planKey(chosen)
    var minor by rememberSaveable { mutableStateOf((current ?: planKey(original))?.minor == true) }
    val title = stringResource(R.string.plan_key)
    Column(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
        PageHead(title, onBack, aside = original.takeIf { it.isNotBlank() }?.let { stringResource(R.string.plan_key_original_is, it) })
        PillTabs(
            listOf(stringResource(R.string.plan_key_major) to null, stringResource(R.string.plan_key_minor) to null),
            selected = if (minor) 1 else 0, onSelect = { minor = it == 1 }, modifier = Modifier.padding(horizontal = 20.dp)
        )
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            planKeys(minor, listOf(chosen, original)).chunked(4).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { name ->
                        val here = planKey(name) == current
                        val spoken = stringResource(R.string.plan_key_chip, name)
                        Box(
                            Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(14.dp)).background(if (here) scheme.primary else Agora.colors.surfaceAlt)
                                .clickable(role = Role.Button) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onPick(name)
                                }
                                .semantics { selected = here; contentDescription = spoken },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (here) FontWeight.Bold else FontWeight.Medium),
                                color = if (here) scheme.onPrimary else Agora.colors.heading, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** How someone answered, or that a group is assigned. */
@StringRes
internal fun planStateText(duty: Duty): Int = when {
    duty.planIsGroup() -> R.string.plan_state_assigned
    duty.status == "confirmed" -> R.string.plan_state_confirmed
    duty.status == "requested" -> R.string.plan_state_requested
    duty.status == "declined" -> R.string.plan_state_declined
    else -> R.string.plan_state_assigned
}

/** The whole name of whoever does a duty ("Du" for the viewer when [user] is given). */
@Composable
internal fun planDutyName(duty: Duty, user: User?): String = when {
    !duty.planIsGroup() && user != null && duty.planUserId() == user.userId -> stringResource(R.string.you)
    else -> duty.planWhoName().ifBlank { stringResource(R.string.person) }
}

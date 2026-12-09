package org.agora.app.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.agora.app.R
import org.agora.app.data.model.Duty
import org.agora.app.data.model.User
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.Pill
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.frosted
import org.agora.app.ui.components.fullBleed
import org.agora.app.ui.components.readingPadding
import org.agora.app.ui.theme.Agora

/** The picture (or the spheres) at the head of a page: up under the status bar on phones, rounded inside the column on tablets. */
@Composable
internal fun PageCover(
    facts: EventFacts, immersive: Boolean, bandHeight: Dp, modifier: Modifier = Modifier, aspect: Float = 16f / 9f, badges: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val frame = if (immersive) Modifier.fullBleed(20.dp) else Modifier.clip(RoundedCornerShape(20.dp))
    val size = if (facts.picture != null) Modifier.aspectRatio(aspect) else Modifier.height(bandHeight + if (immersive) statusBar else 0.dp)
    EventPicture(facts, modifier.then(frame).fillMaxWidth().then(size)) {
        if (immersive) {
            if (facts.picture != null) PictureFades()
            else Box(Modifier.fillMaxWidth().fillMaxHeight(0.4f).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
            if (badges) HeadBadges(facts)
        }
        content()
    }
}

/** A little less than the tabs are high: what the content below them must at least fill so they can always be pinned. */
private val TABS_HEIGHT = 30.dp

/**
 * The page every layout builds on: the [cover], the [head], the tabs, the content of the tab shown. Infos holds the
 * description ([description]) and the [details], Ablauf the plan (as a [timeline] or the plan's card), Teilnehmer the people.
 */
@Composable
private fun EventPage(
    facts: EventFacts, actions: EventActions, user: User, tabs: EventTabsState, state: LazyListState, padding: PaddingValues, immersive: Boolean,
    description: Boolean, details: InfoDetails, timeline: Boolean = false,
    cover: @Composable () -> Unit, head: @Composable ColumnScope.() -> Unit
) {
    var entry by remember { mutableStateOf<PlanEntryTarget?>(null) }
    var viewport by remember { mutableIntStateOf(0) }
    val bottom = padding.calculateBottomPadding() + 96.dp
    // Every tab reaches at least to the foot of the screen: switching to a short one keeps the tabs pinned where they are
    val least = with(LocalDensity.current) { viewport.toDp() } - pinnedTop(padding, immersive) - TABS_HEIGHT - 16.dp - bottom
    val fill = if (tabs.shown) Modifier.heightIn(min = least.coerceAtLeast(0.dp)) else Modifier
    LazyColumn(
        Modifier.fillMaxSize().onSizeChanged { viewport = it.height }, state = state,
        contentPadding = readingPadding(listTop(padding, immersive), bottom), verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "cover") { cover() }
        item(key = "head") { Column(verticalArrangement = Arrangement.spacedBy(16.dp), content = head) }
        // Exactly where the pinned copy stands, so nothing moves when it takes over; hidden from screen readers meanwhile
        if (tabs.shown) item(key = "tabs") { EventTabsRow(tabs, if (tabs.pinned) Modifier.clearAndSetSemantics {} else Modifier) }
        item(key = tabs.tab.name) {
            when (tabs.tab) {
                EventTab.Info -> InfoTabContent(facts, actions, fill, description = description, details = details)
                EventTab.Plan -> if (timeline) DayTimeline(facts, actions, user, fill, onEntry = { entry = it })
                else Box(fill) { PlanCard(facts.event, user, inTab = true) }
                EventTab.People -> AttendeesTab(facts.event, fill)
            }
        }
    }
    entry?.let { target ->
        PlanEntrySheet(event = facts.event, user = user, items = facts.program, target = target, onItemsChanged = {}, onDismiss = { entry = null; facts.reloadPlan() })
    }
}

// ======================================================================================================
// E · "Übersicht": picture, title, when and where and by whom, the round actions, what it means for the viewer;
// then the tabs, Infos opening with the description
// ======================================================================================================

@Composable
internal fun OverviewLayout(
    facts: EventFacts, actions: EventActions, user: User, tabs: EventTabsState, state: LazyListState, padding: PaddingValues, immersive: Boolean
) = EventPage(
    facts, actions, user, tabs, state, padding, immersive, description = true, details = InfoDetails.None,
    cover = { PageCover(facts, immersive, bandHeight = 112.dp) }
) {
    TitleBlock(facts)
    HeadFacts(facts, actions, organiser = true)
    EventQuickActions(facts, actions)
    ForYouBlock(facts, actions)
}

// ======================================================================================================
// F · "Erst lesen": the description right under the title and a short line of when and where, clipped until
// "Mehr anzeigen"; then the round actions, the viewer's part and the tabs, Infos holding all the details
// ======================================================================================================

@Composable
internal fun ReadFirstLayout(
    facts: EventFacts, actions: EventActions, user: User, tabs: EventTabsState, state: LazyListState, padding: PaddingValues, immersive: Boolean
) = EventPage(
    facts, actions, user, tabs, state, padding, immersive, description = false, details = InfoDetails.All,
    cover = { PageCover(facts, immersive, bandHeight = 112.dp) }
) {
    Column {
        TitleBlock(facts)
        ShortFacts(facts, actions, Modifier.padding(top = 10.dp))
    }
    if (facts.event.description.isNotBlank()) EventDescription(facts.event, framed = false, collapsedMax = 150.dp)
    EventQuickActions(facts, actions)
    ForYouBlock(facts, actions)
}

/** "Sa., 12. Dez. · 15:00 – 19:00 Uhr" and the place (opening the directions), each with its small sign. */
@Composable
private fun ShortFacts(facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ShortFact(Icons.Outlined.CalendarMonth, Color(0xFF8B5CF6), "${facts.dayShort} · ${facts.time}")
        if (facts.location.isNotBlank()) ShortFact(Icons.Outlined.Place, Agora.colors.success, facts.location, actions.route)
    }
}

@Composable
private fun ShortFact(icon: ImageVector, tint: Color, text: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = tint)
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading,
            modifier = Modifier.padding(start = 8.dp))
    }
}

// ======================================================================================================
// G · "Anmeldung unten": the head as in E but without the sign-up, which stands in a bar at the foot of the
// screen the whole time; the description comes sooner
// ======================================================================================================

@Composable
internal fun SignUpBarLayout(
    facts: EventFacts, actions: EventActions, user: User, tabs: EventTabsState, state: LazyListState, padding: PaddingValues, immersive: Boolean
) = EventPage(
    facts, actions, user, tabs, state, padding, immersive, description = true, details = InfoDetails.People,
    cover = { PageCover(facts, immersive, bandHeight = 112.dp) }
) {
    TitleBlock(facts)
    HeadFacts(facts, actions)
    EventQuickActions(facts, actions)
    // The sign-up is in the bar; once the event is over (no bar) its state stays here
    ForYouBlock(facts, actions, registration = facts.past)
}

/** G's bar at the foot: the viewer's state or the places left on the left, the one thing to do on the right. */
@Composable
internal fun SignUpBar(facts: EventFacts, actions: EventActions) {
    val event = facts.event
    Column(Modifier.fillMaxWidth().frosted().navigationBarsPadding()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val (title, color) = when {
                    event.isRegistered -> stringResource(R.string.event_detail_signed_up) to Agora.colors.success
                    event.isWaitlisted -> stringResource(R.string.event_waitlist) to Agora.colors.warning
                    event.isFull -> stringResource(R.string.event_full) to Agora.colors.danger
                    event.maxParticipants > 0 -> pluralStringResource(R.plurals.event_detail_places_free, facts.free, facts.free) to Agora.colors.heading
                    else -> stringResource(R.string.reg_count, event.registeredCount) to Agora.colors.heading
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (event.isRegistered) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp).padding(end = 4.dp), tint = Agora.colors.success)
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // How full it is while one can still sign up; once in, when it is
                if (event.maxParticipants > 0 && !event.isRegistered && !event.isWaitlisted) PlacesBar(event, Modifier.padding(top = 7.dp).width(150.dp))
                else Text(listOf(facts.dayShort, facts.time).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            val size = Modifier.heightIn(min = 48.dp)
            when {
                event.isRegistered -> SecondaryButton(onClick = actions.leave, enabled = !actions.busy, modifier = size) { ButtonLabel(stringResource(R.string.reg_leave)) }
                event.isWaitlisted -> SecondaryButton(onClick = actions.leave, enabled = !actions.busy, modifier = size) {
                    ButtonLabel(stringResource(R.string.reg_waitlist_leave))
                }
                event.isFull -> SecondaryButton(onClick = actions.register, enabled = !actions.busy, modifier = size) {
                    ButtonLabel(stringResource(R.string.event_detail_waitlist_short), Icons.Outlined.Schedule)
                }
                else -> PrimaryButton(onClick = actions.register, enabled = !actions.busy, modifier = size) {
                    ButtonLabel(stringResource(R.string.event_detail_sign_up), Icons.Outlined.Check)
                }
            }
        }
    }
}

// ======================================================================================================
// H · "Kompakt": a slim picture, the calendar leaf with title, time and place beside it, the round actions and the
// viewer's part; the description follows the tabs right away, Ablauf tells the event as a timeline
// ======================================================================================================

@Composable
internal fun CompactLayout(
    facts: EventFacts, actions: EventActions, user: User, tabs: EventTabsState, state: LazyListState, padding: PaddingValues, immersive: Boolean
) = EventPage(
    facts, actions, user, tabs, state, padding, immersive, description = true, details = InfoDetails.People, timeline = true,
    cover = { PageCover(facts, immersive, bandHeight = 60.dp, aspect = 2.4f) }
) {
    CompactHead(facts)
    EventQuickActions(facts, actions)
    ForYouBlock(facts, actions)
}

@Composable
private fun CompactHead(facts: EventFacts) {
    val event = facts.event
    Row(verticalAlignment = Alignment.Top) {
        DateBox(event, floating = true)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            KindLine(facts)
            Text(event.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = Agora.colors.heading,
                modifier = Modifier.padding(top = 2.dp))
            Text(facts.time, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading,
                modifier = Modifier.padding(top = 4.dp))
            if (facts.location.isNotBlank()) Text(facts.location, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------- H's timeline: the event told in order - start and place, the order of service with the people of every
// item, the tasks during the whole event, the end ----------

private enum class Mark { Milestone, Item, Mine }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayTimeline(facts: EventFacts, actions: EventActions, user: User, modifier: Modifier = Modifier, onEntry: (PlanEntryTarget) -> Unit) {
    val event = facts.event
    val missingSong = stringResource(R.string.plan_song_missing_item)
    val roles = planRoleNames(event)
    val grouped = event.duties.groupBy { it.roleName.trim() }.filterKeys { it.isNotBlank() }
    val items = facts.program
    val times = planTimes(items, event.startTime)
    val itemRoles = items.map { planItemTask(it, roles, facts.songs, missingSong) }
    val tasks = if (event.canAccessDutyPlan) grouped.filterKeys { it !in itemRoles } else emptyMap()
    val mine = facts.myDuty?.roleName?.trim()
    val ask: (String?) -> Duty? = { role -> role?.let { r -> grouped[r]?.firstOrNull { it.status == "requested" && it.requestedUser == user.userId } } }
    val editor = event.canEdit && event.canAccessDutyPlan
    val showTasks = tasks.isNotEmpty() || editor
    val hasEnd = facts.endLabel.isNotBlank()
    Column(modifier) {
        TimelineNode(facts.startLabel, Icons.Outlined.Place, Agora.colors.success, top = false, bottom = items.isNotEmpty() || showTasks || hasEnd) {
            NodeTitle(if (event.startTime.isBlank()) stringResource(R.string.all_day) else stringResource(R.string.event_detail_start))
            Text(facts.day, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (facts.location.isNotBlank()) Text(facts.location, style = MaterialTheme.typography.bodyMedium, color = Agora.colors.heading)
            actions.route?.let { route ->
                Row(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = route).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Directions, null, Modifier.size(18.dp), tint = Agora.colors.success)
                    Text(stringResource(R.string.event_detail_route), style = MaterialTheme.typography.labelLarge, color = Agora.colors.success,
                        modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        items.forEachIndexed { i, item ->
            val role = itemRoles[i]
            val isMine = role != null && role == mine
            val minutes = item.minutes ?: 0
            TimelineNode(
                if (minutes > 0 && times[i].isNotBlank()) times[i] else "${i + 1}.", null, if (isMine) Agora.colors.duty else planSky(),
                top = true, bottom = i < items.lastIndex || showTasks || hasEnd, mark = if (isMine) Mark.Mine else Mark.Item,
                onClick = if (editor) ({ onEntry(PlanEntryTarget(itemId = item.id, role = role)) }) else null
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(planItemTitle(item, facts.songs, missingSong), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Agora.colors.heading, modifier = Modifier.weight(1f, fill = false))
                    val key = item.songKey.ifBlank { facts.songs.firstOrNull { it.id == item.songId }?.key.orEmpty() }
                    if (item.songId.isNotBlank() && key.isNotBlank()) PlanKeyChip(key, Modifier.padding(start = 6.dp))
                    if (minutes > 0) Text(stringResource(R.string.plan_minutes, minutes), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                }
                if (isMine) Pill(stringResource(R.string.event_detail_your_task), Agora.colors.duty, Modifier.padding(top = 4.dp), icon = Icons.Outlined.Handyman)
                when {
                    role != null -> PeopleOf(grouped[role].orEmpty(), user)
                    item.who.isNotBlank() && !planSameName(item.who, planItemTitle(item, facts.songs, missingSong)) ->
                        Text(item.who, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.note.isNotBlank()) Text(item.note, style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                ask(role)?.let { PlanAnswer(it, actions.busy, actions.respond) }
            }
        }
        if (showTasks) TimelineNode(null, Icons.Outlined.Handyman, Agora.colors.duty, top = true, bottom = hasEnd) {
            NodeTitle(stringResource(if (items.isEmpty()) R.string.event_detail_whole_event else R.string.event_detail_during))
            tasks.entries.forEachIndexed { index, (role, duties) ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .then(if (editor) Modifier.clickable { onEntry(PlanEntryTarget(itemId = null, role = role)) } else Modifier)
                        .padding(vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(role, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading,
                            modifier = Modifier.weight(1f, fill = false))
                        if (role == mine) Pill(stringResource(R.string.event_detail_your_task), Agora.colors.duty, Modifier.padding(start = 8.dp), icon = Icons.Outlined.Handyman)
                    }
                    PeopleOf(duties, user)
                    ask(role)?.let { PlanAnswer(it, actions.busy, actions.respond) }
                }
            }
            if (editor) PlanAddButton(onClick = { onEntry(PlanEntryTarget(itemId = null, role = null, new = true)) }, modifier = Modifier.padding(top = 8.dp))
        }
        if (hasEnd) TimelineNode(facts.endLabel, Icons.Outlined.Flag, Color(0xFF78716C), top = true, bottom = false) {
            NodeTitle(stringResource(R.string.event_detail_end))
        }
    }
}

@Composable
private fun NodeTitle(text: String) = Text(text, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = Agora.colors.heading)

/** The people of a task: picture, first name and their state, wrapping; "offen" while nobody is asked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeopleOf(duties: List<Duty>, user: User) {
    val people = duties.filter { it.planHasAssignee() }
    if (people.isEmpty()) return Text(stringResource(R.string.plan_open), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.padding(top = 2.dp))
    FlowRow(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp),
        itemVerticalAlignment = Alignment.CenterVertically) {
        people.forEach { PlanName(it, user, short = true) }
    }
}

/**
 * One stop of the timeline: its time on the left, a dot on the line (a round sign for the milestones, a ring for the
 * items, filled for the viewer's own task), what happens on the right. [top]/[bottom]: whether the line runs on.
 */
@Composable
private fun TimelineNode(
    time: String?, icon: ImageVector?, tint: Color, top: Boolean, bottom: Boolean, mark: Mark = Mark.Milestone,
    onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit
) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val page = MaterialTheme.colorScheme.background
    val timeWidth = 54.dp
    val rail = 30.dp
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                val x = (timeWidth + rail / 2).toPx()
                val dot = 15.dp.toPx()
                if (top) drawLine(line, Offset(x, 0f), Offset(x, dot), 2.dp.toPx())
                if (bottom) drawLine(line, Offset(x, dot), Offset(x, size.height), 2.dp.toPx())
            }
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(bottom = if (bottom) 18.dp else 0.dp)
    ) {
        // "Fr. 18:00": the day small above the time
        val parts = time.orEmpty().split(" ", limit = 2)
        Column(Modifier.width(timeWidth).padding(top = 5.dp), horizontalAlignment = Alignment.End) {
            if (parts.size == 2) Text(parts[0], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(parts.last(), textAlign = TextAlign.End, color = if (time.orEmpty().contains(':')) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"))
        }
        Box(Modifier.width(rail).height(30.dp), contentAlignment = Alignment.Center) {
            when (mark) {
                Mark.Milestone -> Box(Modifier.size(28.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
                    if (icon != null) Icon(icon, null, Modifier.size(15.dp), tint = Color.White)
                }
                Mark.Item -> Box(Modifier.size(13.dp).clip(CircleShape).background(page).border(2.5.dp, tint, CircleShape))
                Mark.Mine -> Box(Modifier.size(18.dp).clip(CircleShape).background(tint).border(4.dp, tint.copy(alpha = 0.3f).compositeOver(page), CircleShape))
            }
        }
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 4.dp), content = content)
    }
}

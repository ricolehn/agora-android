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
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.agora.app.R
import org.agora.app.data.model.Duty
import org.agora.app.data.model.User
import org.agora.app.ui.components.AgoraCard
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.CapsLabel
import org.agora.app.ui.components.GlassChip
import org.agora.app.ui.components.IconTile
import org.agora.app.ui.components.Pill
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.UserAvatar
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

private fun pagePadding(padding: PaddingValues, immersive: Boolean, bottom: Dp = 32.dp) =
    Pair(if (immersive) 0.dp else padding.calculateTopPadding() + 4.dp, padding.calculateBottomPadding() + bottom)

// ======================================================================================================
// A · "Für dich": the viewer's own state first - sign-up, their task, a request to answer - then the facts
// ======================================================================================================

@Composable
internal fun ForYouLayout(facts: EventFacts, actions: EventActions, user: User, state: LazyListState, padding: PaddingValues, immersive: Boolean) {
    val event = facts.event
    val (top, bottom) = pagePadding(padding, immersive, 96.dp)
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = readingPadding(top, bottom), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageCover(facts, immersive, bandHeight = 112.dp) }
        item {
            Column {
                KindLine(facts)
                Text(event.title, style = MaterialTheme.typography.headlineMedium, color = Agora.colors.heading, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item { ForYouCard(facts, actions) }
        item { EventQuickActions(facts, actions) }
        item { EventFactsGroup(facts, actions) }
        if (event.description.isNotBlank()) item { EventDescription(event) }
        if (event.requiresRegistration) item { AttendeesCard(event) }
        if (event.canAccessDutyPlan) item { PlanCard(event, user) }
        if (actions.delete != null) item { DeleteEventButton(actions, Modifier.padding(top = 4.dp)) }
    }
}

@Composable
private fun ForYouCard(facts: EventFacts, actions: EventActions) {
    val event = facts.event
    AgoraCard(contentPadding = PaddingValues(16.dp)) {
        CapsLabel(stringResource(R.string.event_detail_for_you), color = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            facts.myRequest?.let { RequestNotice(it, actions) }
            if (facts.myDuty != null) DutyLine(facts)
            when {
                event.requiresRegistration -> {
                    if (!event.isRegistered && !event.isWaitlisted && !facts.past) Column {
                        Text(
                            when {
                                event.isFull -> stringResource(R.string.event_full)
                                event.maxParticipants > 0 -> pluralStringResource(R.plurals.event_detail_places_free, facts.free, facts.free)
                                else -> stringResource(R.string.registration)
                            },
                            style = MaterialTheme.typography.titleMedium, color = if (event.isFull) Agora.colors.danger else Agora.colors.heading
                        )
                        Text(registrationMeta(event), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PlacesBar(event, Modifier.padding(top = 10.dp))
                    }
                    RegistrationState(facts, actions)
                }
                facts.past -> StatusBand(Color(0xFF94A3B8), Icons.Outlined.Schedule, stringResource(R.string.event_detail_over), stringResource(R.string.reg_status_past_sub))
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Agora.colors.success), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(17.dp), tint = Color.White)
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(stringResource(R.string.event_detail_no_registration), style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
                        Text(stringResource(R.string.event_detail_no_registration_sub), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ======================================================================================================
// B · "Plakat": a large picture with title and date on it, three facts as tiles, the sign-up pinned below
// ======================================================================================================

@Composable
internal fun PosterLayout(facts: EventFacts, actions: EventActions, user: User, state: LazyListState, padding: PaddingValues, immersive: Boolean) {
    val event = facts.event
    val (top, bottom) = pagePadding(padding, immersive, 88.dp)
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = readingPadding(top, bottom), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Poster(facts, immersive) }
        item { PosterFacts(facts, actions) }
        facts.myRequest?.let { request -> item { RequestNotice(request, actions) } }
        if (facts.myDuty != null) item {
            DutyLine(facts, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Agora.colors.duty.copy(alpha = 0.08f))
                .border(1.dp, Agora.colors.duty.copy(alpha = 0.25f), RoundedCornerShape(16.dp)).padding(12.dp))
        }
        if (event.description.isNotBlank()) item {
            Column {
                SectionTitle(stringResource(if (event.isTermin) R.string.about_termin else R.string.about_event))
                EventDescription(event, framed = false, collapsedMax = 190.dp)
            }
        }
        if (event.requiresRegistration) item { AttendeesCard(event) }
        if (event.canAccessDutyPlan) item { PlanCard(event, user) }
        if (facts.organiser.isNotBlank()) item { OrganiserRow(facts) }
        if (actions.delete != null) item { DeleteEventButton(actions) }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = Agora.colors.heading, modifier = Modifier.padding(bottom = 8.dp))

@Composable
private fun Poster(facts: EventFacts, immersive: Boolean) {
    val event = facts.event
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val onPicture = facts.picture != null
    val frame = if (immersive) Modifier.fullBleed(20.dp) else Modifier.clip(RoundedCornerShape(24.dp))
    EventPicture(facts, frame.fillMaxWidth().height(if (onPicture) 470.dp else 330.dp + if (immersive) statusBar else 0.dp)) {
        if (onPicture) Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.45f), 0.22f to Color.Transparent, 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.84f))))
        else Box(Modifier.fillMaxWidth().fillMaxHeight(0.45f).align(Alignment.BottomCenter)
            .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (facts.relative.isNotBlank()) GlassChip(facts.relative, icon = Icons.Outlined.Schedule)
                if (event.isPinned) GlassChip(facts.kind, icon = Icons.Outlined.StarOutline, highlight = true)
                if (facts.cancelled) GlassChip(stringResource(R.string.event_cancelled))
            }
            Text(
                event.title, color = if (onPicture) Color.White else Agora.colors.heading,
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 33.sp, lineHeight = 37.sp, letterSpacing = (-0.5).sp),
                modifier = Modifier.padding(top = 12.dp)
            )
            Text(
                "${facts.dayShort} · ${facts.time}", color = if (onPicture) Color.White.copy(alpha = 0.9f) else Agora.colors.heading.copy(alpha = 0.75f),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/**
 * When and where as two tiles side by side (who organises it in place of the where, when there is no place); a tap
 * saves the event in the calendar or opens the directions, the small sign in their corner says so. The places are
 * in the bar below.
 */
@Composable
private fun PosterFacts(facts: EventFacts, actions: EventActions) {
    val place = facts.location.split(",", limit = 2).map { it.trim() }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FactTile(Icons.Outlined.CalendarMonth, Color(0xFF8B5CF6), stringResource(R.string.event_detail_when), facts.dayShort, facts.time,
            if (facts.past) null else actions.calendar, Icons.Outlined.EventAvailable)
        when {
            facts.location.isNotBlank() -> FactTile(Icons.Outlined.Place, Agora.colors.success, stringResource(R.string.event_detail_where), place.first(),
                place.getOrNull(1), actions.route, Icons.Outlined.Directions)
            facts.organiser.isNotBlank() -> FactTile(Icons.Outlined.Person, Agora.colors.warning, stringResource(R.string.event_detail_organiser), facts.organiser,
                facts.groups, null, null)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.FactTile(
    icon: ImageVector, tint: Color, label: String, value: String, sub: String?, onClick: (() -> Unit)?, hint: ImageVector?
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(Agora.colors.surfaceAlt).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, tint, size = 34.dp)
            Spacer(Modifier.weight(1f))
            if (onClick != null && hint != null) Icon(hint, null, Modifier.size(18.dp), tint = tint)
        }
        CapsLabel(label, Modifier.padding(top = 10.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp))
        if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun OrganiserRow(facts: EventFacts) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(facts.event.createdBy, facts.organiser, 42.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(R.string.event_detail_organised_by), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(facts.organiser, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
            facts.groups?.let {
                Text("${stringResource(R.string.event_detail_for)} $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The poster's pinned bar: the own state or the places left on the left, the one thing to do on the right. */
@Composable
internal fun PosterBar(facts: EventFacts, actions: EventActions) {
    val event = facts.event
    Column(Modifier.fillMaxWidth().frosted().navigationBarsPadding()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val (title, color) = when {
                    facts.past -> stringResource(R.string.event_detail_over) to MaterialTheme.colorScheme.onSurfaceVariant
                    !event.requiresRegistration -> stringResource(R.string.event_detail_no_registration) to Agora.colors.heading
                    event.isRegistered -> stringResource(R.string.event_detail_signed_up) to Agora.colors.success
                    event.isWaitlisted -> stringResource(R.string.event_waitlist) to Agora.colors.warning
                    event.isFull -> stringResource(R.string.event_full) to Agora.colors.danger
                    event.maxParticipants > 0 -> pluralStringResource(R.plurals.event_detail_places_free, facts.free, facts.free) to Agora.colors.heading
                    else -> stringResource(R.string.reg_count, event.registeredCount) to Agora.colors.heading
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (event.isRegistered && !facts.past) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp).padding(end = 4.dp), tint = Agora.colors.success)
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // How full it is while one can still sign up; once in, when it is
                if (event.requiresRegistration && event.maxParticipants > 0 && !facts.past && !event.isRegistered && !event.isWaitlisted)
                    PlacesBar(event, Modifier.padding(top = 7.dp).width(150.dp))
                else Text(listOf(facts.dayShort, facts.time).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            val size = Modifier.heightIn(min = 48.dp)
            when {
                facts.past -> Unit
                !event.requiresRegistration -> PrimaryButton(onClick = actions.calendar, modifier = size) {
                    ButtonLabel(stringResource(R.string.event_detail_calendar), Icons.Outlined.EventAvailable)
                }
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
// C · "Reiter": a compact head with the calendar leaf, the one action, then info, plan and people in tabs
// ======================================================================================================

private enum class EventTab { Info, Plan, People }

@Composable
internal fun TabsLayout(facts: EventFacts, actions: EventActions, user: User, state: LazyListState, padding: PaddingValues, immersive: Boolean) {
    val event = facts.event
    val tabs = buildList {
        add(EventTab.Info)
        if (event.canAccessDutyPlan) add(EventTab.Plan)
        if (event.requiresRegistration) add(EventTab.People)
    }
    var selected by rememberSaveable(event.id) { mutableIntStateOf(0) }
    val tab = tabs.getOrElse(selected) { EventTab.Info }
    val (top, bottom) = pagePadding(padding, immersive, 96.dp)
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = readingPadding(top, bottom), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (facts.picture != null) item { PageCover(facts, immersive, bandHeight = 0.dp, aspect = 2.3f) }
        item { TabsHead(facts) }
        facts.myRequest?.let { request ->
            item {
                RequestBanner(request, onAnswer = if (EventTab.Plan in tabs) ({ selected = tabs.indexOf(EventTab.Plan) }) else null, actions = actions)
            }
        }
        if (facts.myDuty != null) item { DutyLine(facts) }
        if (event.requiresRegistration) item {
            Column {
                if (!event.isRegistered && !event.isWaitlisted && !facts.past) Text(registrationMeta(event), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                RegistrationState(facts, actions)
            }
        }
        if (tabs.size > 1) item {
            PillTabs(
                tabs.map { t ->
                    when (t) {
                        EventTab.Info -> stringResource(R.string.event_detail_tab_info) to Icons.Outlined.Info
                        EventTab.Plan -> stringResource(R.string.event_detail_tab_plan) to Icons.Outlined.Schedule
                        EventTab.People -> "${stringResource(R.string.event_detail_tab_people)} ${event.registeredCount}" to Icons.Outlined.Groups
                    }
                },
                selected, { selected = it }, Modifier.padding(top = 2.dp)
            )
        }
        when (tab) {
            EventTab.Info -> {
                item { EventFactsGroup(facts, actions, organiser = true) }
                item { EventQuickActions(facts, actions) }
                if (event.description.isNotBlank()) item { EventDescription(event) }
                if (actions.delete != null) item { DeleteEventButton(actions) }
            }
            EventTab.Plan -> item { PlanCard(event, user, startExpanded = true) }
            EventTab.People -> item { AttendeesCard(event, startExpanded = true) }
        }
    }
}

@Composable
private fun TabsHead(facts: EventFacts) {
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
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A request to the viewer as a slim band; "Antworten" leads to the plan, where the answer stays next to the task. */
@Composable
private fun RequestBanner(request: Duty, onAnswer: (() -> Unit)?, actions: EventActions) {
    if (onAnswer == null) return RequestNotice(request, actions)
    val amber = if (isDark()) Agora.colors.warning else Color(0xFFB45309)
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(amber.copy(alpha = 0.08f).compositeOver(MaterialTheme.colorScheme.surface))
            .border(1.dp, amber.copy(alpha = 0.35f), shape).padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Handyman, null, Modifier.size(20.dp), tint = amber)
        Text(
            if (request.requestedByName.isNotBlank()) stringResource(R.string.event_detail_asked_by, request.requestedByName, request.roleName)
            else stringResource(R.string.event_detail_asked, request.roleName),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
        )
        PrimaryButton(onClick = onAnswer, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            Text(stringResource(R.string.event_detail_to_plan), maxLines = 1)
        }
    }
}

// ======================================================================================================
// D · "Zeitleiste": the event told in order - sign-up, start and place, the order of service with the people of
// every item, the tasks during the whole event, the end
// ======================================================================================================

@Composable
internal fun TimelineLayout(facts: EventFacts, actions: EventActions, user: User, state: LazyListState, padding: PaddingValues, immersive: Boolean) {
    val event = facts.event
    var entry by remember { mutableStateOf<PlanEntryTarget?>(null) }
    val (top, bottom) = pagePadding(padding, immersive, 96.dp)
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = readingPadding(top, bottom), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            PageCover(facts, immersive, bandHeight = 120.dp) {
                // The countdown on the picture's foot
                if (facts.relative.isNotBlank()) Column(
                    Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 14.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color(0xB30F172A)).padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(facts.relative.uppercase(), color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp))
                    Text(facts.dayShort, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        item {
            Column {
                CapsLabel(facts.kind, color = facts.tint)
                Text(event.title, style = MaterialTheme.typography.headlineMedium, color = Agora.colors.heading, modifier = Modifier.padding(top = 4.dp))
                if (facts.organiser.isNotBlank()) Text(
                    listOfNotNull("${stringResource(R.string.event_detail_organised_by)} ${facts.organiser}", facts.groups?.let { "${stringResource(R.string.event_detail_for)} $it" })
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        item { EventQuickActions(facts, actions) }
        item { DayTimeline(facts, actions, user, onEntry = { entry = it }) }
        if (event.description.isNotBlank()) item { EventDescription(event) }
        if (event.requiresRegistration) item { AttendeesCard(event) }
        if (actions.delete != null) item { DeleteEventButton(actions) }
    }
    entry?.let { target ->
        PlanEntrySheet(event = event, user = user, items = facts.program, target = target, onItemsChanged = {}, onDismiss = { entry = null; facts.reloadPlan() })
    }
}

private enum class Mark { Milestone, Item, Mine }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayTimeline(facts: EventFacts, actions: EventActions, user: User, onEntry: (PlanEntryTarget) -> Unit) {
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
    Column {
        if (event.requiresRegistration) TimelineNode(null, Icons.Outlined.Groups, MaterialTheme.colorScheme.primary, top = false, bottom = true) {
            NodeTitle(stringResource(R.string.registration))
            Text(registrationMeta(event), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlacesBar(event, Modifier.padding(top = 8.dp))
            CompactRegistration(facts, actions, Modifier.padding(top = 8.dp))
        }
        TimelineNode(facts.startLabel, Icons.Outlined.Place, Agora.colors.success, top = event.requiresRegistration, bottom = items.isNotEmpty() || showTasks || hasEnd) {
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

/** The viewer's registration in one line, for the narrow column of the timeline: their state with its way out, else the button. */
@Composable
private fun CompactRegistration(facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier) {
    val event = facts.event
    val grey = Color(0xFF94A3B8)
    val state: Triple<Color, ImageVector, String>? = when {
        facts.past -> Triple(grey, if (event.isRegistered) Icons.Outlined.Check else Icons.Outlined.Schedule,
            stringResource(if (event.isRegistered) R.string.reg_status_past_registered else R.string.reg_status_past))
        event.isRegistered -> Triple(Agora.colors.success, Icons.Outlined.Check, stringResource(R.string.reg_status_registered))
        event.isWaitlisted -> Triple(Agora.colors.warning, Icons.Outlined.Schedule, stringResource(R.string.reg_status_waitlist))
        else -> null
    }
    if (state == null) return RegistrationState(facts, actions, modifier)
    val (color, icon, text) = state
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(14.dp), tint = Color.White)
        }
        Text(text, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading, modifier = Modifier.weight(1f).padding(start = 10.dp))
        if (!facts.past) TextButton(onClick = actions.leave, enabled = !actions.busy) {
            Text(stringResource(if (event.isRegistered) R.string.reg_leave else R.string.reg_waitlist_leave), color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold)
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

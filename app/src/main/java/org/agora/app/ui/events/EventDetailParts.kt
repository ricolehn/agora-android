package org.agora.app.ui.events

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.agora.app.R
import org.agora.app.data.PlanSong
import org.agora.app.data.ProgramItem
import org.agora.app.data.model.AgoraEvent
import org.agora.app.data.model.Attendee
import org.agora.app.data.model.Attendees
import org.agora.app.data.model.Duty
import org.agora.app.data.model.Group
import org.agora.app.data.model.User
import org.agora.app.data.planSongs
import org.agora.app.data.program
import org.agora.app.ui.components.AgoraCard
import org.agora.app.ui.components.AgoraMarkdown
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.CapsLabel
import org.agora.app.ui.components.GlassChip
import org.agora.app.ui.components.GlassSpheres
import org.agora.app.ui.components.IconTile
import org.agora.app.ui.components.InfoGroup
import org.agora.app.ui.components.InfoTile
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.Pill
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.SecondaryStyle
import org.agora.app.ui.components.UserAvatar
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The proposed layouts of an event's details, compared on the page itself until one is chosen. All have the round
 * actions and the tabs Infos, Ablauf and Teilnehmer: E "Übersicht", F "Erst lesen", G "Anmeldung unten", H "Kompakt".
 */
enum class EventDetailStyle(val letter: String) { Overview("E"), ReadFirst("F"), SignUpBar("G"), Compact("H") }

internal val ONLINE_HINTS = listOf("online", "zoom", "teams", "meet.google", "http://", "https://", "discord", "jitsi")

/** What every layout shows of an event, worked out once: the when and where, its kind, and what it means for the viewer. */
internal class EventFacts(
    val event: AgoraEvent,
    /** "Großevent", "Event", "Termin" */
    val kind: String,
    /** Colour of the kind (indigo for highlights, lagoon for events, stone for Termine) and the wash of a page without a picture */
    val tint: Color,
    val wash: Color,
    val picture: String?,
    val past: Boolean,
    val cancelled: Boolean,
    /** "In 3 Tagen", "Morgen", "Heute", "Läuft gerade", "Vorbei" */
    val relative: String,
    /** "Samstag, 12. Dezember 2026" or "Fr., 8. – So., 10. Januar 2027" */
    val day: String,
    /** "Sa., 12. Dez." for tight places */
    val dayShort: String,
    /** "15:00 – 19:00 Uhr", "Fr. 18:00 – So. 14:00 Uhr", "Ganztägig" */
    val time: String,
    /** Start and end as the timeline names them: "15:00" / "19:00", "Fr. 18:00" / "So. 14:00" */
    val startLabel: String,
    val endLabel: String,
    val location: String,
    val canRoute: Boolean,
    val organiser: String,
    /** "Band", "Jugend und Technik"; null: for every member */
    val groups: String?,
    /** "Termin für die Gruppe „Band“"; null: for every member */
    val audience: String?,
    val myDuty: Duty?,
    /** When the viewer's task starts in the order of service ("15:00"), if it has a place there */
    val myDutyTime: String?,
    val myRequest: Duty?,
    val program: List<ProgramItem>,
    val songs: List<PlanSong>,
    /** Loads the order of service afresh (after an entry of the plan was changed) */
    val reloadPlan: () -> Unit
) {
    val free: Int get() = (event.maxParticipants - event.registeredCount).coerceAtLeast(0)
}

@Composable
internal fun rememberEventFacts(event: AgoraEvent, user: User, groups: List<Group>): EventFacts {
    val container = LocalContainer.current
    val context = LocalContext.current
    val locale = Dates.locale(context)
    var program by remember(event.id) { mutableStateOf<List<ProgramItem>>(emptyList()) }
    var songs by remember { mutableStateOf<List<PlanSong>>(emptyList()) }
    var planVersion by remember { mutableIntStateOf(0) }
    // The order of service comes on its own (only for those who see the plan); a live update of the duties brings it afresh
    if (event.canAccessDutyPlan) LaunchedEffect(event.id, event.duties, planVersion) {
        val loaded = runCatching { container.repo.program(event.id) }.getOrNull() ?: return@LaunchedEffect
        program = loaded.items
        if (loaded.items.any { it.songId.isNotBlank() } && songs.isEmpty()) songs = runCatching { container.repo.planSongs() }.getOrDefault(emptyList())
    }
    val start = Dates.parse(event.date)
    val end = Dates.parse(event.lastDay) ?: start
    val today = LocalDate.now()
    val relative = when {
        start == null -> ""
        end != null && end < today -> stringResource(R.string.event_detail_over)
        start <= today -> stringResource(if (event.isMultiDay) R.string.event_detail_running else R.string.today)
        else -> ChronoUnit.DAYS.between(today, start).toInt().let { days ->
            when {
                days == 1 -> stringResource(R.string.event_detail_tomorrow)
                days < 14 -> pluralStringResource(R.plurals.event_detail_in_days, days, days)
                days < 60 -> pluralStringResource(R.plurals.event_detail_in_weeks, days / 7, days / 7)
                else -> pluralStringResource(R.plurals.event_detail_in_months, days / 30, days / 30)
            }
        }
    }
    val multi = event.isMultiDay && start != null && end != null && end != start
    val suffix = stringResource(R.string.time_suffix)
    val time = when {
        event.startTime.isBlank() -> stringResource(R.string.all_day)
        multi -> "${weekday(start!!, locale)} ${event.startTime} – ${weekday(end!!, locale)} ${event.endTime} $suffix"
        else -> "${Dates.timeRange(event.startTime, event.endTime)} $suffix"
    }.replace("  ", " ").trim()
    val missingSong = stringResource(R.string.plan_song_missing_item)
    val myDuty = event.myConfirmedDuty(user) ?: event.myGroupDuty(user)
    val myDutyTime = myDuty?.let { duty ->
        val roles = planRoleNames(event)
        val times = planTimes(program, event.startTime)
        program.indexOfFirst { planItemTask(it, roles, songs, missingSong) == duty.roleName.trim() }.takeIf { it >= 0 }?.let { times[it] }?.takeIf { it.isNotBlank() }
    }
    val groupNames = event.targetGroupNames(groups)
    val and = stringResource(R.string.detail_groups_and)
    val quoted = groupNames.map { "„$it“" }
    val audience = quoted.takeIf { it.isNotEmpty() }?.let { names ->
        stringResource(
            when {
                event.isTermin && names.size == 1 -> R.string.detail_groups_termin_one
                event.isTermin -> R.string.detail_groups_termin_many
                names.size == 1 -> R.string.detail_groups_event_one
                else -> R.string.detail_groups_event_many
            },
            if (names.size > 1) names.dropLast(1).joinToString(", ") + " $and " + names.last() else names.first()
        )
    }
    return EventFacts(
        event = event,
        kind = stringResource(when {
            event.isPinned -> R.string.event_label_highlight
            event.isTermin -> R.string.event_badge_termin
            else -> R.string.event_label_event
        }),
        tint = categoryColor(event),
        wash = if (event.isPinned) highlightIndigo() else Agora.colors.brand,
        picture = event.imageUrl.takeIf { it.isNotBlank() }?.let { container.api.absolute(it) },
        past = event.isPast(),
        cancelled = event.status == "cancelled",
        relative = relative,
        day = when {
            start == null -> event.date
            multi -> spanWithWeekdays(start, end!!, locale)
            else -> Dates.long(start, locale)
        },
        dayShort = when {
            start == null -> event.date
            multi -> Dates.spanShort(event.date, event.lastDay, locale)
            else -> start.format(DateTimeFormatter.ofPattern(if (locale.language == "de") "EEE, d. MMM" else "EEE, MMM d", locale))
        },
        time = time,
        startLabel = if (multi) "${weekday(start!!, locale)} ${event.startTime}".trim() else event.startTime,
        endLabel = if (multi) "${weekday(end!!, locale)} ${event.endTime}".trim() else event.endTime,
        location = event.location.trim(),
        canRoute = event.location.isNotBlank() && ONLINE_HINTS.none { event.location.lowercase().contains(it) },
        organiser = event.createdByName.trim(),
        groups = groupNames.takeIf { it.isNotEmpty() }?.let { names ->
            if (names.size > 1) names.dropLast(1).joinToString(", ") + " $and " + names.last() else names.first()
        },
        audience = audience,
        myDuty = myDuty,
        myDutyTime = myDutyTime,
        myRequest = event.myOpenRequest(user),
        program = program,
        songs = songs,
        reloadPlan = { planVersion++ }
    )
}

/** "Fr." / "Fri" */
private fun weekday(date: LocalDate, locale: Locale) = Dates.weekdayShort(date, locale) + if (locale.language == "de") "." else ""

/** "Fr., 8. – So., 10. Januar 2027", "Mi., 30. Sept. – Fr., 2. Okt. 2026" */
internal fun spanWithWeekdays(start: LocalDate, end: LocalDate, locale: Locale): String {
    val de = locale.language == "de"
    val month = DateTimeFormatter.ofPattern(if (start.month == end.month) "MMMM" else "MMM", locale)
    return when {
        start.year != end.year -> "${Dates.compact(start, locale)} – ${Dates.compact(end, locale)}"
        de && start.month == end.month -> "${weekday(start, locale)}, ${start.dayOfMonth}. – ${weekday(end, locale)}, ${end.dayOfMonth}. ${end.format(month)} ${end.year}"
        de -> "${weekday(start, locale)}, ${start.dayOfMonth}. ${start.format(month)} – ${weekday(end, locale)}, ${end.dayOfMonth}. ${end.format(month)} ${end.year}"
        else -> "${weekday(start, locale)}, ${start.format(month)} ${start.dayOfMonth} – ${weekday(end, locale)}, ${end.format(month)} ${end.dayOfMonth}, ${end.year}"
    }
}

/** What can be done with an event from its details. Edit and delete only for its editors. */
internal class EventActions(
    val busy: Boolean,
    val register: () -> Unit,
    val leave: () -> Unit,
    val calendar: () -> Unit,
    val route: (() -> Unit)?,
    val share: () -> Unit,
    val edit: (() -> Unit)?,
    val delete: (() -> Unit)?,
    val respond: (Duty, Boolean) -> Unit
)

@Composable
internal fun rememberEventActions(facts: EventFacts, onShare: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit): EventActions {
    val container = LocalContainer.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val runner = rememberActionRunner()
    val event = facts.event
    return EventActions(
        busy = runner.busy,
        register = {
            runner.run(resources.getString(if (event.isFull) R.string.events_waitlist_success else R.string.events_registered_success)) {
                container.repo.register(event.id, true)
                container.store.refreshAll()
            }
        },
        leave = {
            runner.run(resources.getString(R.string.events_unregistered_success)) {
                container.repo.register(event.id, false)
                container.store.refreshAll()
            }
        },
        calendar = { addToCalendar(context, event) },
        route = if (facts.canRoute) ({ openRoute(context, event.location) }) else null,
        share = onShare,
        edit = if (event.canEdit) onEdit else null,
        delete = if (event.canEdit) onDelete else null,
        respond = { duty, accept ->
            runner.run(resources.getString(if (accept) R.string.duty_accepted else R.string.duty_declined)) {
                container.repo.respondToDuty(duty.id, accept)
                container.store.refreshAll()
            }
        }
    )
}

/** Hands the event to the phone's calendar app to save it there (title, time, place and description filled in). */
internal fun addToCalendar(context: Context, event: AgoraEvent) {
    val first = Dates.parse(event.date) ?: return
    val last = Dates.parse(event.lastDay) ?: first
    fun at(day: LocalDate, hhmm: String) = runCatching { day.atTime(LocalTime.parse(hhmm.padStart(5, '0'))).atZone(ZoneId.systemDefault()) }.getOrNull()
    val allDay = event.startTime.isBlank()
    val begin = if (allDay) first.atStartOfDay(ZoneOffset.UTC) else at(first, event.startTime) ?: first.atStartOfDay(ZoneOffset.UTC)
    val end = when {
        allDay -> last.plusDays(1).atStartOfDay(ZoneOffset.UTC)
        event.endTime.isNotBlank() -> at(last, event.endTime) ?: begin.plusHours(2)
        else -> begin.plusHours(2)
    }
    val insert = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, event.title)
        .putExtra(CalendarContract.Events.EVENT_LOCATION, event.location)
        .putExtra(CalendarContract.Events.DESCRIPTION, event.description)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin.toInstant().toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end.toInstant().toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
    // No calendar app installed: nothing to open
    runCatching { context.startActivity(insert) }
}

internal fun openRoute(context: Context, location: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(location)))) }
}

// ---------- shared pieces of the layouts ----------

/** The picture of the event, or the glass spheres in the colour of its kind where it has none. */
@Composable
internal fun EventPicture(facts: EventFacts, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    if (facts.picture != null) Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
        AsyncImage(model = facts.picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        content()
    } else GlassSpheres(modifier, wash = facts.wash, content = content)
}

/** Darker top behind the floating buttons, then the picture runs softly into the page. */
@Composable
internal fun BoxScope.PictureFades(bottomTo: Color = MaterialTheme.colorScheme.background) {
    Box(Modifier.fillMaxWidth().height(90.dp).background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.55f to Color.Black.copy(alpha = 0.18f), 1f to Color.Transparent)))
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.34f).align(Alignment.BottomCenter).background(Brush.verticalGradient(
        0f to Color.Transparent, 0.7f to bottomTo.copy(alpha = 0.7f), 1f to bottomTo)))
}

/** Badges in the top corner of the picture, on the row of the floating back button: highlight, cancelled. */
@Composable
internal fun BoxScope.HeadBadges(facts: EventFacts) {
    if (!facts.event.isPinned && !facts.cancelled) return
    Row(
        Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(start = 14.dp, end = 14.dp, top = 10.dp).height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        if (facts.event.isPinned) GlassChip(stringResource(R.string.event_badge_highlight), icon = Icons.Outlined.StarOutline, highlight = true)
        if (facts.cancelled) GlassChip(stringResource(R.string.event_cancelled))
    }
}

/** "GROSSEVENT · IN 3 TAGEN" above the title, in the colour of the kind. */
@Composable
internal fun KindLine(facts: EventFacts, modifier: Modifier = Modifier) {
    CapsLabel(listOf(facts.kind, facts.relative).filter { it.isNotBlank() }.joinToString(" · "), modifier, color = facts.tint)
}

/** Round actions in a row: calendar, directions, share and, for its editors, edit. */
@Composable
internal fun EventQuickActions(facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        RoundAction(Icons.Outlined.EventAvailable, stringResource(R.string.event_detail_calendar), MaterialTheme.colorScheme.primary, !facts.past, actions.calendar)
        actions.route?.let { RoundAction(Icons.Outlined.Directions, stringResource(R.string.event_detail_route), Agora.colors.success, true, it) }
        RoundAction(Icons.Outlined.Share, stringResource(R.string.event_detail_share), highlightIndigo(), true, actions.share)
        actions.edit?.let { RoundAction(Icons.Outlined.Edit, stringResource(R.string.edit), Agora.colors.warning, true, it) }
    }
}

@Composable
internal fun RowScope.RoundAction(icon: ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(tint.copy(alpha = 0.11f).compositeOver(surface)).border(1.dp, tint.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(22.dp), tint = tint.copy(alpha = if (enabled) 1f else 0.4f)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * The event's details as rows in one card: who organises it and for whom; with [all] also when and where (the place
 * opens the directions) and the registration's terms. Nothing when there is nothing to show.
 */
@Composable
internal fun EventFactsGroup(facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier, all: Boolean = true) {
    val event = facts.event
    val rows = buildList<@Composable () -> Unit> {
        if (all) add { InfoTile(Icons.Outlined.CalendarMonth, Color(0xFF8B5CF6), stringResource(R.string.event_detail_when), "${facts.day}\n${facts.time}", grouped = true) }
        if (all && facts.location.isNotBlank()) add {
            InfoTile(Icons.Outlined.Place, Agora.colors.success, stringResource(R.string.event_detail_where), facts.location, onClick = actions.route, grouped = true) {
                if (actions.route != null) Icon(Icons.Outlined.Directions, stringResource(R.string.event_detail_route), Modifier.padding(start = 10.dp).size(22.dp),
                    tint = Agora.colors.success)
            }
        }
        if (facts.organiser.isNotBlank()) add {
            InfoTile(Icons.Outlined.Person, Agora.colors.warning, stringResource(R.string.event_detail_organiser), facts.organiser, grouped = true)
        }
        if (facts.groups != null) add { InfoTile(Icons.Outlined.Group, highlightIndigo(), stringResource(R.string.event_detail_for), facts.groups, grouped = true) }
        if (all && event.requiresRegistration) add {
            InfoTile(Icons.Outlined.Groups, MaterialTheme.colorScheme.primary, stringResource(R.string.registration), registrationMeta(event), grouped = true)
        }
    }
    if (rows.isEmpty()) return
    InfoGroup(modifier) {
        rows.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            row()
        }
    }
}

/** The description in Markdown like the web; long texts are clipped until "Mehr anzeigen". [framed]: in its own card. */
@Composable
internal fun EventDescription(event: AgoraEvent, modifier: Modifier = Modifier, framed: Boolean = true, collapsedMax: Dp = 106.dp) {
    var expanded by rememberSaveable(event.id) { mutableStateOf(false) }
    val body: @Composable () -> Unit = {
        var fullHeight by remember(event.description) { mutableIntStateOf(0) }
        val overflows = fullHeight > with(LocalDensity.current) { collapsedMax.roundToPx() }
        val fade = if (framed) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background
        Box(Modifier.animateContentSize().then(if (expanded) Modifier else Modifier.heightIn(max = collapsedMax).clipToBounds())) {
            // Measured without the height limit so we know whether "show more" is needed; placed from the top
            AgoraMarkdown(event.description, Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                fullHeight = placeable.height
                layout(placeable.width, minOf(placeable.height, constraints.maxHeight)) { placeable.place(0, 0) }
            })
            if (!expanded && overflows) Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.62f to Color.Transparent, 1f to fade)))
        }
        if (!expanded && overflows) Row(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable { expanded = true }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.show_more), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
    if (framed) AgoraCard(modifier, elevation = 0.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.Notes, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            CapsLabel(stringResource(if (event.isTermin) R.string.about_termin else R.string.about_event), Modifier.padding(start = 10.dp))
        }
        Spacer(Modifier.height(12.dp))
        body()
    } else Column(modifier) { body() }
}

/** Places taken and what is still free or needed: "41 von 60 Plätzen belegt · 19 frei · Mindestzahl 20 erreicht" ([free]: with "19 frei"). */
@Composable
internal fun registrationMeta(event: AgoraEvent, free: Boolean = true): String {
    val max = event.maxParticipants
    val count = event.registeredCount
    val left = (max - count).coerceAtLeast(0)
    return listOfNotNull(
        if (max > 0) stringResource(R.string.reg_places_taken, count, max) else stringResource(R.string.reg_count, count),
        if (max > 0 && free) (if (left > 0) stringResource(R.string.reg_places_free, left) else stringResource(R.string.reg_booked_out)) else null,
        if (event.minParticipants <= 0) null
        else if (count >= event.minParticipants) stringResource(R.string.reg_min_reached, event.minParticipants)
        else stringResource(R.string.reg_min_missing, event.minParticipants - count, event.minParticipants)
    ).joinToString(" · ")
}

/** The viewer's own registration: the band of their state with its way out, or the button to sign up (waiting list when full). */
@Composable
internal fun RegistrationState(facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier) {
    val event = facts.event
    Column(modifier) {
        when {
            facts.past -> StatusBand(Color(0xFF94A3B8), if (event.isRegistered) Icons.Outlined.Check else Icons.Outlined.Schedule,
                stringResource(if (event.isRegistered) R.string.reg_status_past_registered else R.string.reg_status_past), stringResource(R.string.reg_status_past_sub))
            event.isRegistered -> StatusBand(Agora.colors.success, Icons.Outlined.Check, stringResource(R.string.reg_status_registered),
                stringResource(R.string.reg_status_registered_sub), stringResource(R.string.reg_leave), !actions.busy, actions.leave)
            event.isWaitlisted -> StatusBand(Agora.colors.warning, Icons.Outlined.Schedule, stringResource(R.string.reg_status_waitlist),
                stringResource(R.string.reg_status_waitlist_sub), stringResource(R.string.reg_waitlist_leave), !actions.busy, actions.leave)
            event.isFull -> SecondaryButton(onClick = actions.register, enabled = !actions.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                ButtonLabel(stringResource(R.string.event_join_waitlist), Icons.Outlined.Schedule)
            }
            else -> PrimaryButton(onClick = actions.register, enabled = !actions.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                ButtonLabel(stringResource(R.string.event_register), Icons.Outlined.Check)
            }
        }
    }
}

/** Tinted band with a round status icon, e.g. "Du bist angemeldet · Abmelden". */
@Composable
internal fun StatusBand(color: Color, icon: ImageVector, title: String, sub: String, action: String? = null, enabled: Boolean = true, onAction: () -> Unit = {}) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(color.copy(alpha = 0.08f)).border(1.dp, color.copy(alpha = 0.3f), shape)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(17.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) TextButton(onClick = onAction, enabled = enabled) {
            Text(action, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        }
    }
}

/** Thin rounded bar of the places taken: lagoon, amber to red once booked out. */
@Composable
internal fun PlacesBar(event: AgoraEvent, modifier: Modifier = Modifier) {
    if (event.maxParticipants <= 0) return
    val full = event.registeredCount >= event.maxParticipants
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Agora.colors.surfaceAlt).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    ) {
        Box(Modifier.fillMaxWidth((event.registeredCount.toFloat() / event.maxParticipants).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape)
            .background(if (full) Brush.horizontalGradient(listOf(Agora.colors.warning, Agora.colors.danger)) else Agora.colors.brandGradient))
    }
}

/** A request to the viewer: who asks for which task, and the answer right here. */
@Composable
internal fun RequestNotice(request: Duty, actions: EventActions, modifier: Modifier = Modifier, framed: Boolean = true) {
    val amber = if (isDark()) Agora.colors.warning else Color(0xFFB45309)
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Outlined.Handyman, amber, size = 36.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(R.string.duty_feedback_requested), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = amber)
                Text(
                    if (request.requestedByName.isNotBlank()) stringResource(R.string.event_detail_asked_by, request.requestedByName, request.roleName)
                    else stringResource(R.string.event_detail_asked, request.roleName),
                    style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading
                )
            }
        }
        if (request.notes.isNotBlank()) Text(request.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(onClick = { actions.respond(request, true) }, enabled = !actions.busy, style = SecondaryStyle.Success, modifier = Modifier.weight(1f)) {
                ButtonLabel(stringResource(R.string.duty_accept), Icons.Outlined.Check)
            }
            SecondaryButton(onClick = { actions.respond(request, false) }, enabled = !actions.busy, style = SecondaryStyle.Danger, modifier = Modifier.weight(1f)) {
                ButtonLabel(stringResource(R.string.duty_decline), Icons.Outlined.Close)
            }
        }
    }
    if (framed) Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(amber.copy(alpha = 0.07f).compositeOver(MaterialTheme.colorScheme.surface))
            .border(1.5.dp, amber.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(14.dp)
    ) { content() } else Column(modifier) { content() }
}

/** The viewer's own task: "Deine Aufgabe · Punschstand · ab 15:00 Uhr". */
@Composable
internal fun DutyLine(facts: EventFacts, modifier: Modifier = Modifier) {
    val duty = facts.myDuty ?: return
    val tint = Agora.colors.duty
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Handyman, null, Modifier.size(16.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(stringResource(R.string.event_detail_your_task), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(listOfNotNull(duty.roleName, facts.myDutyTime?.let { stringResource(R.string.event_detail_from, it) }).joinToString(" · "),
                style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
        }
    }
}

/** The attendees and the waiting list, loaded with the event; editors see how to reach guests and can remove people. */
@Composable
internal fun rememberAttendees(event: AgoraEvent): Pair<Attendees?, () -> Unit> {
    val container = LocalContainer.current
    var attendees by remember(event.id) { mutableStateOf<Attendees?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(event.id, reload, event.registeredCount, event.waitlistCount) {
        attendees = runCatching { container.repo.attendees(event.id) }.getOrNull()
    }
    return attendees to { reload++ }
}

/** The Teilnehmer tab: the places taken and still free, everyone signed up, the waiting list; editors can remove people. */
@Composable
internal fun AttendeesTab(event: AgoraEvent, modifier: Modifier = Modifier) {
    val (attendees, reload) = rememberAttendees(event)
    val registered = attendees?.registered.orEmpty()
    val waitlist = attendees?.waitlist.orEmpty()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(registrationMeta(event), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlacesBar(event, Modifier.padding(top = 8.dp))
        }
        when {
            attendees == null -> LoadingBox()
            registered.isEmpty() && waitlist.isEmpty() -> Text(stringResource(R.string.reg_attendees_empty), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                if (registered.isNotEmpty()) PeopleCard { registered.forEach { AttendeeRow(event, it, false, reload) } }
                if (waitlist.isNotEmpty()) {
                    CapsLabel(stringResource(R.string.reg_waitlist_header, waitlist.size), Modifier.padding(top = 4.dp), color = Agora.colors.warning)
                    PeopleCard { waitlist.forEach { AttendeeRow(event, it, true, reload) } }
                }
            }
        }
    }
}

@Composable
private fun PeopleCard(content: @Composable ColumnScope.() -> Unit) =
    AgoraCard(elevation = 0.dp, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), content = content)

// Guests (signed up without an account through the shared link) are marked; editors see how to reach them
@Composable
internal fun AttendeeRow(event: AgoraEvent, attendee: Attendee, waitlist: Boolean, onRemoved: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val runner = rememberActionRunner()
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(attendee.userId.takeUnless { attendee.guest }, attendee.name, 32.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(attendee.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = if (waitlist) MaterialTheme.colorScheme.onSurfaceVariant else Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (attendee.guest) Pill(stringResource(R.string.attendee_guest), MaterialTheme.colorScheme.primary, Modifier.padding(start = 6.dp), caps = true)
            }
            if (attendee.guest && attendee.email.isNotBlank()) Text(
                listOfNotNull(attendee.email, attendee.age?.let { stringResource(R.string.attendee_age, it) }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + attendee.email))) } }
            )
        }
        if (event.canEdit) IconButton(onClick = {
            runner.run { container.repo.removeAttendee(event.id, attendee.userId); container.store.refreshAll(); onRemoved() }
        }, enabled = !runner.busy, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Close, stringResource(R.string.remove), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Delete for the event's editors as a quiet button at the end of the page. */
@Composable
internal fun DeleteEventButton(actions: EventActions, modifier: Modifier = Modifier) {
    val delete = actions.delete ?: return
    SecondaryButton(onClick = delete, style = SecondaryStyle.Danger, modifier = modifier.fillMaxWidth()) {
        ButtonLabel(stringResource(R.string.delete_event), Icons.Outlined.Delete)
    }
}

// ---------- the head and the tabs shared by the layouts ----------

/** Kind and when ("GROSSEVENT · IN 3 TAGEN"), then the title. */
@Composable
internal fun TitleBlock(facts: EventFacts, modifier: Modifier = Modifier) {
    Column(modifier) {
        KindLine(facts)
        Text(facts.event.title, style = MaterialTheme.typography.headlineMedium, color = Agora.colors.heading, modifier = Modifier.padding(top = 6.dp))
    }
}

/** When, where and - with [organiser] - who organises it for whom, as rows with their sign; the place opens the directions. */
@Composable
internal fun HeadFacts(facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier, organiser: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FactRow(Icons.Outlined.CalendarMonth, Color(0xFF8B5CF6), facts.day, facts.time)
        if (facts.location.isNotBlank()) FactRow(Icons.Outlined.Place, Agora.colors.success, facts.location, null, actions.route)
        if (organiser && facts.organiser.isNotBlank()) FactRow(
            Icons.Outlined.Person, Agora.colors.warning, "${stringResource(R.string.event_detail_organised_by)} ${facts.organiser}", facts.audience
        )
    }
}

@Composable
private fun FactRow(icon: ImageVector, tint: Color, title: String, sub: String?, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tint, size = 34.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Agora.colors.heading)
            if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What the event asks of the viewer: a request to answer, their task and - with [registration] - their sign-up. Nothing when there is none of it. */
@Composable
internal fun ForYouBlock(facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier, registration: Boolean = true) {
    val event = facts.event
    val request = facts.myRequest
    val signUp = registration && event.requiresRegistration
    if (request == null && facts.myDuty == null && !signUp) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        request?.let { RequestNotice(it, actions) }
        if (facts.myDuty != null) DutyBand(facts)
        if (signUp) {
            if (!event.isRegistered && !event.isWaitlisted && !facts.past) PlacesSummary(facts)
            RegistrationState(facts, actions)
        }
    }
}

/** "Noch 19 Plätze frei" (or "Ausgebucht"), what is taken and needed, the bar. */
@Composable
internal fun PlacesSummary(facts: EventFacts, modifier: Modifier = Modifier) {
    val event = facts.event
    Column(modifier) {
        Text(
            when {
                event.isFull -> stringResource(R.string.event_full)
                event.maxParticipants > 0 -> pluralStringResource(R.plurals.event_detail_places_free, facts.free, facts.free)
                else -> stringResource(R.string.registration)
            },
            style = MaterialTheme.typography.titleSmall, color = if (event.isFull) Agora.colors.danger else Agora.colors.heading
        )
        Text(registrationMeta(event, free = false), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PlacesBar(event, Modifier.padding(top = 8.dp))
    }
}

/** The viewer's own task on a softly tinted band. */
@Composable
internal fun DutyBand(facts: EventFacts, modifier: Modifier = Modifier) {
    val tint = Agora.colors.duty
    val shape = RoundedCornerShape(14.dp)
    DutyLine(facts, modifier.fillMaxWidth().clip(shape).background(tint.copy(alpha = 0.08f)).border(1.dp, tint.copy(alpha = 0.25f), shape).padding(12.dp))
}

/** Which details the Infos tab shows below the description: none, who organises it for whom, or all of them. */
internal enum class InfoDetails { None, People, All }

/** The Infos tab: the description first ([description]), then the [details], delete for the editors at the end. */
@Composable
internal fun InfoTabContent(
    facts: EventFacts, actions: EventActions, modifier: Modifier = Modifier, description: Boolean = true, details: InfoDetails = InfoDetails.None
) {
    val event = facts.event
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (description) Column {
            Text(
                stringResource(if (event.isTermin) R.string.about_termin else R.string.about_event),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = Agora.colors.heading,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            if (event.description.isNotBlank()) AgoraMarkdown(event.description)
            else Text(stringResource(R.string.event_detail_no_description), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (details) {
            InfoDetails.None -> Unit
            InfoDetails.People -> EventFactsGroup(facts, actions, all = false)
            InfoDetails.All -> EventFactsGroup(facts, actions, all = true)
        }
        DeleteEventButton(actions)
    }
}

internal enum class EventTab { Info, Plan, People }

/** The tabs of an event's page: those it has, the one shown, and whether they stand pinned under the top while the page runs on beneath. */
@Stable
internal class EventTabsState(val options: List<EventTab>, private val chosen: MutableIntState) {
    var selected: Int
        get() = chosen.intValue.coerceIn(0, options.lastIndex)
        set(value) {
            chosen.intValue = value
        }
    var pinned by mutableStateOf(false)
    val tab: EventTab get() = options[selected]
    /** Tabs only where there is more than the Infos */
    val shown: Boolean get() = options.size > 1
}

@Composable
internal fun rememberEventTabs(event: AgoraEvent): EventTabsState {
    val options = buildList {
        add(EventTab.Info)
        if (event.canAccessDutyPlan) add(EventTab.Plan)
        if (event.requiresRegistration) add(EventTab.People)
    }
    val chosen = rememberSaveable(event.id) { mutableIntStateOf(0) }
    return remember(options, chosen) { EventTabsState(options, chosen) }
}

@Composable
internal fun EventTabsRow(tabs: EventTabsState, modifier: Modifier = Modifier, onSelect: (Int) -> Unit = { tabs.selected = it }) {
    PillTabs(
        tabs.options.map { tab ->
            when (tab) {
                EventTab.Info -> stringResource(R.string.event_detail_tab_info) to Icons.Outlined.Info
                EventTab.Plan -> stringResource(R.string.event_detail_tab_plan) to Icons.Outlined.Schedule
                EventTab.People -> stringResource(R.string.event_detail_tab_people) to Icons.Outlined.Groups
            }
        },
        tabs.selected, onSelect, modifier
    )
}

/** Where the tabs stand in every layout's list: after the cover and the head. */
internal const val TABS_INDEX = 2

/** On phones the pinned tabs sit under a row as high as the floating back button's, with the event's title in it. */
internal val PINNED_TITLE_ROW = 60.dp
internal val PINNED_GAP = 8.dp

/** Where a layout's list starts: right at the top on phones (the cover runs up under the status bar), under the header elsewhere. */
internal fun listTop(padding: PaddingValues, immersive: Boolean): Dp = if (immersive) 0.dp else padding.calculateTopPadding() + 4.dp

/** Where the pinned tabs stand, from the top of the screen. */
internal fun pinnedTop(padding: PaddingValues, immersive: Boolean): Dp =
    padding.calculateTopPadding() + (if (immersive) PINNED_TITLE_ROW else 0.dp) + PINNED_GAP

/** Pins the tabs once scrolling brings them up to [top], and lets them go when they come back below it. */
@Composable
internal fun TrackPinnedTabs(state: LazyListState, tabs: EventTabsState, top: Dp) {
    val topPx = with(LocalDensity.current) { top.roundToPx() }
    val shown = tabs.shown
    LaunchedEffect(state, tabs, topPx, shown) {
        if (!shown) {
            tabs.pinned = false
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = state.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == TABS_INDEX }
            // The item's offset counts from below the list's top padding; the viewport begins above it by that much
            if (item != null) item.offset - info.viewportStartOffset <= topPx else state.firstVisibleItemIndex > TABS_INDEX
        }.collect { tabs.pinned = it }
    }
}

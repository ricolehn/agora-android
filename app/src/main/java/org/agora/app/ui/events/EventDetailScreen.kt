package org.agora.app.ui.events

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.agora.app.R
import org.agora.app.data.model.User
import org.agora.app.ui.components.AgoraSnackbar
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.EmptyState
import org.agora.app.ui.components.FrostScaffold
import org.agora.app.ui.components.GlassBackButton
import org.agora.app.ui.components.ImmersiveStatusBar
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.LocalSnackbar
import org.agora.app.ui.components.PrimaryButton
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.SubPageHeader
import org.agora.app.ui.components.frosted
import org.agora.app.ui.components.fullBleed
import org.agora.app.ui.components.isTablet
import org.agora.app.ui.components.readingPadding
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.theme.Agora

/**
 * The details of an event: the picture (or the glass spheres), the title with when and where, the round actions and
 * what the event asks of the viewer, then the tabs Infos, Ablauf and Teilnehmer, which stay pinned under the top once
 * the page is scrolled past them. Infos opens with the description; the sign-up stands in a bar at the foot of the
 * screen the whole time.
 */
@Composable
fun EventDetailScreen(eventId: String, user: User, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val container = LocalContainer.current
    val store = container.store
    val data by store.data.collectAsStateWithLifecycle()
    val event = data.events.firstOrNull { it.id == eventId }
    val resources = LocalResources.current
    val runner = rememberActionRunner()
    var confirmDelete by remember { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    val facts = event?.let { rememberEventFacts(it, user, data.groups) }
    val actions = facts?.let { rememberEventActions(it, onShare = { sharing = true }, onEdit = { onEdit(it.event.id) }, onDelete = { confirmDelete = true }) }
    val tabs = event?.let { rememberEventTabs(it) }
    // Phones: the page starts with the picture (or the glass spheres) up under the status bar; tablets keep the plain header
    val immersive = !isTablet() && facts != null
    val listState = rememberLazyListState()
    val atTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val pinned = tabs?.pinned == true
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // White icons while a picture lies under the status bar (it is darkened at the top)
    ImmersiveStatusBar(immersive && atTop && facts.picture != null)
    FrostScaffold(
        // While the tabs are pinned the header lies on their glass, one pane from the top down to below the tabs
        topBar = {
            if (!immersive) SubPageHeader(stringResource(if (event?.isTermin == true) R.string.event_badge_termin else R.string.event_label_event), onBack,
                glass = !pinned)
        },
        // As long as one can still sign up
        bottomBar = {
            if (facts != null && actions != null && facts.event.requiresRegistration && !facts.past) SignUpBar(facts, actions)
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) { AgoraSnackbar(it) } },
        // Picture or spheres up under the status bar: no glass there, it runs on like a photo; the pinned tabs bring their own
        statusBarFrost = !pinned && !(immersive && atTop),
        overlay = { padding ->
            if (facts != null && tabs != null) PinnedTabs(facts, tabs, padding, immersive, Modifier.align(Alignment.TopCenter)) { index ->
                tabs.selected = index
                // The chosen tab from its start, right under the pinned tabs
                val offset = with(density) { (listTop(padding, immersive) - pinnedTop(padding, immersive)).roundToPx() }
                scope.launch { listState.scrollToItem(TABS_INDEX, offset) }
            }
            if (immersive) GlassBackButton(onBack, Modifier.statusBarsPadding().padding(start = 14.dp, top = 10.dp))
        }
    ) { padding ->
        if (event == null || facts == null || actions == null || tabs == null) {
            if (!data.loaded) LoadingBox(Modifier.padding(padding))
            else EmptyState(Icons.Outlined.Event, stringResource(R.string.event_not_found), modifier = Modifier.padding(padding))
            return@FrostScaffold
        }
        TrackPinnedTabs(listState, tabs, pinnedTop(padding, immersive))
        EventPage(facts, actions, user, tabs, listState, padding, immersive)
    }

    if (sharing && event != null) EventShareSheet(event, data.events, onDismiss = { sharing = false })

    if (confirmDelete && event != null) ConfirmSheet(
        title = stringResource(R.string.delete_event),
        text = stringResource(R.string.events_delete_confirm),
        confirmLabel = stringResource(R.string.delete),
        destructive = true,
        onConfirm = {
            runner.run(resources.getString(R.string.events_deleted_success)) {
                container.repo.deleteEvent(event.id)
                store.refreshAll()
                onBack()
            }
        },
        onDismiss = { confirmDelete = false }
    )
}

/** A little less than the tabs are high: what the content below them must at least fill so they can always be pinned. */
private val TABS_HEIGHT = 30.dp

/** Some more air between the tabs and their content, so it also keeps clear of the glass of the pinned tabs. */
private val TAB_GAP = 6.dp

/** The page: the cover, the head, the tabs and the content of the tab shown. */
@Composable
private fun EventPage(
    facts: EventFacts, actions: EventActions, user: User, tabs: EventTabsState, state: LazyListState, padding: PaddingValues, immersive: Boolean
) {
    var viewport by remember { mutableIntStateOf(0) }
    val bottom = padding.calculateBottomPadding() + 32.dp
    // Every tab reaches at least to the foot of the screen: switching to a short one keeps the tabs pinned where they are
    val least = with(LocalDensity.current) { viewport.toDp() } - pinnedTop(padding, immersive) - TABS_HEIGHT - 16.dp - TAB_GAP - bottom
    val content = if (tabs.shown) Modifier.padding(top = TAB_GAP).heightIn(min = least.coerceAtLeast(0.dp)) else Modifier
    LazyColumn(
        Modifier.fillMaxSize().onSizeChanged { viewport = it.height }, state = state,
        contentPadding = readingPadding(listTop(padding, immersive), bottom), verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "cover") { PageCover(facts, immersive) }
        item(key = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TitleBlock(facts)
                HeadFacts(facts, actions)
                EventQuickActions(facts, actions)
                // The sign-up is in the bar at the foot; once the event is over (no bar) its state stays here
                ForYouBlock(facts, actions, registration = facts.past)
            }
        }
        // Exactly where the pinned copy stands, so nothing moves when it takes over; hidden from screen readers meanwhile
        if (tabs.shown) item(key = "tabs") { EventTabsRow(tabs, if (tabs.pinned) Modifier.clearAndSetSemantics {} else Modifier) }
        item(key = tabs.tab.name) {
            when (tabs.tab) {
                EventTab.Info -> InfoTabContent(facts, actions, content)
                EventTab.Plan -> PlanTab(facts, actions, user, content)
                EventTab.People -> AttendeesTab(facts.event, content)
            }
        }
    }
}

/** The picture (or the spheres) at the head of the page: up under the status bar on phones, rounded inside the column on tablets. */
@Composable
private fun PageCover(facts: EventFacts, immersive: Boolean, modifier: Modifier = Modifier) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val frame = if (immersive) Modifier.fullBleed(20.dp) else Modifier.clip(RoundedCornerShape(20.dp))
    val size = if (facts.picture != null) Modifier.aspectRatio(16f / 9f) else Modifier.height(112.dp + if (immersive) statusBar else 0.dp)
    EventPicture(facts, modifier.then(frame).fillMaxWidth().then(size)) {
        if (immersive) {
            if (facts.picture != null) PictureFades()
            else Box(Modifier.fillMaxWidth().fillMaxHeight(0.4f).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
            HeadBadges(facts)
        }
    }
}

/** The bar at the foot: the viewer's state or the places left on the left, the one thing to do on the right. */
@Composable
private fun SignUpBar(facts: EventFacts, actions: EventActions) {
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

/**
 * The tabs pinned under the top once the page has run past them, on glass reaching up over the status bar: on phones
 * with the event's title beside the floating back button, on tablets under the header. They stand exactly where the
 * tabs of the page do at that moment, so only the glass appears.
 */
@Composable
private fun PinnedTabs(facts: EventFacts, tabs: EventTabsState, padding: PaddingValues, immersive: Boolean, modifier: Modifier, onSelect: (Int) -> Unit) {
    val side = readingPadding(0.dp, 0.dp).calculateStartPadding(LocalLayoutDirection.current)
    AnimatedVisibility(tabs.pinned, modifier.fillMaxWidth(), enter = fadeIn(tween(150)), exit = fadeOut(tween(120))) {
        Column(Modifier.fillMaxWidth().frosted().padding(top = padding.calculateTopPadding()).testTag("pinned-tabs")) {
            if (immersive) Box(Modifier.fillMaxWidth().height(PINNED_TITLE_ROW).padding(start = 66.dp, end = 20.dp), contentAlignment = Alignment.CenterStart) {
                Text(facts.event.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            EventTabsRow(tabs, Modifier.padding(start = side, end = side, top = PINNED_GAP, bottom = 10.dp), onSelect = onSelect)
            HorizontalDivider(color = Agora.colors.hairline)
        }
    }
}

package org.agora.app.ui.events

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.agora.app.R
import org.agora.app.data.model.User
import org.agora.app.ui.components.AgoraSnackbar
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.EmptyState
import org.agora.app.ui.components.FrostScaffold
import org.agora.app.ui.components.GlassBackButton
import org.agora.app.ui.components.ImmersiveStatusBar
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.LocalSnackbar
import org.agora.app.ui.components.SubPageHeader
import org.agora.app.ui.components.frostSurface
import org.agora.app.ui.components.frosted
import org.agora.app.ui.components.isTablet
import org.agora.app.ui.components.readingPadding
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.theme.Agora

// While the proposed layouts are compared: the one chosen last, for every event opened afterwards
private var comparedStyle by mutableStateOf(EventDetailStyle.Overview)

/**
 * The details of an event in one of the proposed layouts ([style]). All of them have the round actions and the tabs
 * Infos, Ablauf and Teilnehmer, which stay pinned under the top once the page is scrolled past them. E "Übersicht" sums
 * the event up above the tabs, F "Erst lesen" puts the description first, G "Anmeldung unten" moves the sign-up into a
 * bar at the foot, H "Kompakt" keeps the head small. [onStyle]: the switch between them, floating at the bottom while
 * they are compared (null: none).
 */
@Composable
fun EventDetailScreen(
    eventId: String,
    user: User,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    style: EventDetailStyle = comparedStyle,
    onStyle: ((EventDetailStyle) -> Unit)? = { comparedStyle = it }
) {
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
    val listState = remember(style) { LazyListState() }
    val atTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val pinned = tabs?.pinned == true
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // White icons while a picture lies under the status bar (it is darkened at the top)
    ImmersiveStatusBar(immersive && atTop && facts?.picture != null)
    FrostScaffold(
        // While the tabs are pinned the header lies on their glass, one pane from the top down to below the tabs
        topBar = {
            if (!immersive) SubPageHeader(stringResource(if (event?.isTermin == true) R.string.event_badge_termin else R.string.event_label_event), onBack,
                glass = !pinned)
        },
        bottomBar = {
            if (style == EventDetailStyle.SignUpBar && facts != null && actions != null && facts.event.requiresRegistration && !facts.past) SignUpBar(facts, actions)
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
            if (onStyle != null && facts != null) StyleSwitcher(style, onStyle, Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding() + 12.dp))
        }
    ) { padding ->
        if (event == null || facts == null || actions == null || tabs == null) {
            if (!data.loaded) LoadingBox(Modifier.padding(padding))
            else EmptyState(Icons.Outlined.Event, stringResource(R.string.event_not_found), modifier = Modifier.padding(padding))
            return@FrostScaffold
        }
        TrackPinnedTabs(listState, tabs, pinnedTop(padding, immersive))
        when (style) {
            EventDetailStyle.Overview -> OverviewLayout(facts, actions, user, tabs, listState, padding, immersive)
            EventDetailStyle.ReadFirst -> ReadFirstLayout(facts, actions, user, tabs, listState, padding, immersive)
            EventDetailStyle.SignUpBar -> SignUpBarLayout(facts, actions, user, tabs, listState, padding, immersive)
            EventDetailStyle.Compact -> CompactLayout(facts, actions, user, tabs, listState, padding, immersive)
        }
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

/** E F G H as a small frosted switch, to compare the layouts with real events. */
@Composable
private fun StyleSwitcher(style: EventDetailStyle, onStyle: (EventDetailStyle) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.event_detail_style)
    Row(
        modifier.clip(CircleShape).frosted(tint = frostSurface()).border(1.dp, Agora.colors.hairline, CircleShape).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        EventDetailStyle.entries.forEach { option ->
            val selected = option == style
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onStyle(option) }.semantics { contentDescription = "$label ${option.letter}" },
                contentAlignment = Alignment.Center
            ) {
                Text(option.letter, fontWeight = FontWeight.Bold, color = if (selected) MaterialTheme.colorScheme.onPrimary else Agora.colors.heading)
            }
        }
    }
}

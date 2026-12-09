package org.agora.app.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.agora.app.R
import org.agora.app.data.model.User
import org.agora.app.ui.components.AgoraSnackbar
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.EmptyState
import org.agora.app.ui.components.FrostScaffold
import org.agora.app.ui.components.GlassBackButton
import org.agora.app.ui.components.GlassIconButton
import org.agora.app.ui.components.ImmersiveStatusBar
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.LocalSnackbar
import org.agora.app.ui.components.SubPageHeader
import org.agora.app.ui.components.frostSurface
import org.agora.app.ui.components.frosted
import org.agora.app.ui.components.isTablet
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.theme.Agora

// While the proposed layouts are compared: the one chosen last, for every event opened afterwards
private var comparedStyle by mutableStateOf(EventDetailStyle.ForYou)

/**
 * The details of an event in one of the proposed layouts ([style]): A "Für dich" leads with the viewer's own state,
 * B "Plakat" with a large picture and the sign-up pinned below, C "Reiter" puts info, plan and people in tabs, D
 * "Zeitleiste" tells the event as a timeline from sign-up to its end. [onStyle]: the switch between them, floating at
 * the bottom while they are compared (null: none).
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
    // Phones: the page starts with the picture (or the glass spheres) up under the status bar; tablets, and C without
    // a picture, keep the plain header
    val immersive = !isTablet() && facts != null && (style != EventDetailStyle.Tabs || facts.picture != null)
    val listState = remember(style) { LazyListState() }
    val atTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    // White icons while a picture lies under the status bar (it is darkened at the top)
    ImmersiveStatusBar(immersive && atTop && facts?.picture != null)
    FrostScaffold(
        topBar = { if (!immersive) SubPageHeader(stringResource(if (event?.isTermin == true) R.string.event_badge_termin else R.string.event_label_event), onBack) },
        bottomBar = { if (style == EventDetailStyle.Poster && facts != null && actions != null) PosterBar(facts, actions) },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) { AgoraSnackbar(it) } },
        // Picture or spheres up under the status bar: no glass there, it runs on like a photo
        statusBarFrost = !(immersive && atTop),
        overlay = { padding ->
            if (immersive) GlassBackButton(onBack, Modifier.statusBarsPadding().padding(start = 14.dp, top = 10.dp))
            // The poster carries share (and edit) as floating buttons; its badges sit on the picture's foot
            if (immersive && style == EventDetailStyle.Poster && actions != null) Row(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 14.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                actions.edit?.let { GlassIconButton(Icons.Outlined.Edit, stringResource(R.string.edit), it) }
                GlassIconButton(Icons.Outlined.Share, stringResource(R.string.share_event), actions.share)
            }
            if (onStyle != null && facts != null) StyleSwitcher(style, onStyle, Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding() + 12.dp))
        }
    ) { padding ->
        if (event == null || facts == null || actions == null) {
            if (!data.loaded) LoadingBox(Modifier.padding(padding))
            else EmptyState(Icons.Outlined.Event, stringResource(R.string.event_not_found), modifier = Modifier.padding(padding))
            return@FrostScaffold
        }
        when (style) {
            EventDetailStyle.ForYou -> ForYouLayout(facts, actions, user, listState, padding, immersive)
            EventDetailStyle.Poster -> PosterLayout(facts, actions, user, listState, padding, immersive)
            EventDetailStyle.Tabs -> TabsLayout(facts, actions, user, listState, padding, immersive)
            EventDetailStyle.Timeline -> TimelineLayout(facts, actions, user, listState, padding, immersive)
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

/** A B C D as a small frosted switch, to compare the layouts with real events. */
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

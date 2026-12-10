package org.agora.app.ui.events

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.agora.app.R
import org.agora.app.data.model.AgoraEvent
import org.agora.app.ui.components.PillTabs
import org.agora.app.ui.components.frosted
import org.agora.app.ui.components.readingPadding
import org.agora.app.ui.theme.Agora

// --- The tabs of an event's details: Infos and, for those who see it, the plan (Ablauf). Scrolled past, they stay
// pinned under the top on glass reaching up over the status bar, so one can switch from deep inside either.

internal enum class EventTab { Info, Plan }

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
    /** Tabs only where there is a plan besides the infos */
    val shown: Boolean get() = options.size > 1
}

@Composable
internal fun rememberEventTabs(event: AgoraEvent): EventTabsState {
    val options = if (event.canAccessDutyPlan) listOf(EventTab.Info, EventTab.Plan) else listOf(EventTab.Info)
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
            }
        },
        tabs.selected, onSelect, modifier
    )
}

/** A little less than the tabs are high: what the content below them must at least fill so they can always be pinned. */
internal val TABS_HEIGHT = 30.dp

/** Some more air between the tabs and their content, so it also keeps clear of the glass of the pinned tabs. */
internal val TAB_GAP = 6.dp

/** On phones the pinned tabs sit under a row as high as the floating back button's, with the event's title in it. */
private val PINNED_TITLE_ROW = 60.dp
private val PINNED_GAP = 8.dp

/** Where the page's list starts: right at the top on phones (the cover runs up under the status bar), under the header elsewhere. */
internal fun listTop(padding: PaddingValues, immersive: Boolean): Dp = if (immersive) 0.dp else padding.calculateTopPadding() + 4.dp

/** Where the pinned tabs stand, from the top of the screen. */
internal fun pinnedTop(padding: PaddingValues, immersive: Boolean): Dp =
    padding.calculateTopPadding() + (if (immersive) PINNED_TITLE_ROW else 0.dp) + PINNED_GAP

/** Pins the tabs, item [index] of the page's list, once scrolling brings them up to [top], and lets them go when they come back below it. */
@Composable
internal fun TrackPinnedTabs(state: LazyListState, tabs: EventTabsState, index: Int, top: Dp) {
    val topPx = with(LocalDensity.current) { top.roundToPx() }
    val shown = tabs.shown
    LaunchedEffect(state, tabs, index, topPx, shown) {
        if (!shown) {
            tabs.pinned = false
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = state.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == index }
            // The item's offset counts from below the list's top padding; the viewport begins above it by that much
            if (item != null) item.offset - info.viewportStartOffset <= topPx else state.firstVisibleItemIndex > index
        }.collect { tabs.pinned = it }
    }
}

/**
 * The tabs pinned under the top once the page has run past them, on glass reaching up over the status bar: on phones
 * with the event's [title] beside the floating back button, on tablets under the header. They stand exactly where the
 * tabs of the page do at that moment, so only the glass appears.
 */
@Composable
internal fun PinnedTabs(title: String, tabs: EventTabsState, padding: PaddingValues, immersive: Boolean, modifier: Modifier, onSelect: (Int) -> Unit) {
    val side = readingPadding(0.dp, 0.dp).calculateStartPadding(LocalLayoutDirection.current)
    AnimatedVisibility(tabs.pinned, modifier.fillMaxWidth(), enter = fadeIn(tween(150)), exit = fadeOut(tween(120))) {
        Column(Modifier.fillMaxWidth().frosted().padding(top = padding.calculateTopPadding()).testTag("pinned-tabs")) {
            if (immersive) Box(Modifier.fillMaxWidth().height(PINNED_TITLE_ROW).padding(start = 66.dp, end = 20.dp), contentAlignment = Alignment.CenterStart) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            EventTabsRow(tabs, Modifier.padding(start = side, end = side, top = PINNED_GAP, bottom = 10.dp), onSelect = onSelect)
            HorizontalDivider(color = Agora.colors.hairline)
        }
    }
}

package org.agora.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.agora.app.R
import org.agora.app.ui.theme.Agora

/*
 * The navigation of large screens, like the web app on desktop (Sidebar.tsx): on the left beside the page, in place of
 * the header and the bottom bar. From 1024dp a sidebar: the community's logo and name, the pages one below the other
 * with their names - the current one in the nav pill, counts at their end - and the own profile at its foot, whose menu
 * opens upwards from there with its picture where the profile's was. Between 600 and 1024dp it folds to a rail: the
 * symbols with their names under them like the bottom bar stood up, the profile picture at its foot.
 *
 * The selection and the pill are the bottom bar's ([BottomBarState]): picked, the pill runs up or down to the new entry
 * like a drop, the symbols take the selected colour as it passes under them and the picked one pops. A pointer over an
 * entry tints it, keyboard focus rings it. The sidebar stays while pages open beside it.
 */

private val SidebarEntryHeight = 48.dp
private val SidebarIconSize = 22.dp
private val RailPillWidth = 56.dp
private val RailPillHeight = 32.dp
private val RailIconSize = 24.dp

/**
 * Sidebar ([NavLayout.Sidebar]) or rail ([NavLayout.Rail]) with [items], selected and animated by [state] like the
 * bottom bar. [logo] and [appName] head it (with the offline symbol while the server can't be reached, [offline]); at
 * its foot the profile, [picture] (and [profileName] in the sidebar), opens the profile menu [menu] upwards. It draws
 * its surface under the status and navigation bars and keeps its entries clear of them and of a cutout on its side.
 */
@Composable
fun AgoraSidebar(
    layout: NavLayout,
    appName: String,
    items: List<BottomNavItem>,
    state: BottomBarState,
    onSelect: (Int) -> Unit,
    menu: MorphMenuState,
    profileName: String,
    profileDescription: String,
    logo: @Composable () -> Unit,
    picture: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    offline: Boolean = false
) {
    val rail = layout == NavLayout.Rail
    val hairline = Agora.colors.hairline
    val pill = Agora.colors.navPill
    val geometry = remember(items.size) { BarGeometry(items.size, vertical = true) }
    Column(
        modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            // The line towards the page (web: border-right hairline)
            .drawBehind {
                val stroke = 1.dp.toPx()
                val x = if (layoutDirection == LayoutDirection.Ltr) size.width - stroke / 2 else stroke / 2
                drawLine(hairline, Offset(x, 0f), Offset(x, size.height), stroke)
            }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .width(layout.width)
            // The rail keeps its names as wide as it can (web: px-3)
            .padding(horizontal = if (rail) 4.dp else 12.dp)
            .padding(top = if (rail) 20.dp else 24.dp, bottom = 12.dp)
    ) {
        if (rail) {
            Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                logo()
                if (offline) OfflineIcon(Modifier.padding(top = 10.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, bottom = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                logo()
                BrandName(appName, Modifier.weight(1f).padding(start = 12.dp), fontSize = 22.sp, minFontSize = 16.sp)
                if (offline) OfflineIcon(Modifier.padding(start = 8.dp))
            }
        }
        // The entries scroll where the window is short (a phone held sideways); the pill moves with them
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .selectableGroup()
                .onPlaced { geometry.bar = it }
                .drawBehind {
                    // Round ends as at rest, also while it is drawn out up or down
                    val radius = (if (rail) RailPillHeight else SidebarEntryHeight).toPx() / 2
                    geometry.pill(state)?.let { drawRoundRect(pill, it.topLeft, it.size, CornerRadius(minOf(radius, it.width / 2, it.height / 2))) }
                },
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEachIndexed { i, item ->
                if (rail) RailEntry(i, item, state, geometry) { onSelect(i) }
                else SidebarEntry(i, item, state, geometry) { onSelect(i) }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (rail) {
            MorphMenuButton(
                menu,
                Modifier.align(Alignment.CenterHorizontally).semantics { contentDescription = profileDescription },
                upward = true
            ) { picture() }
        } else {
            MorphMenuRow(menu, profileDescription, picture = picture) {
                Text(
                    profileName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Agora.colors.heading,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OfflineIcon(modifier: Modifier) =
    Icon(Icons.Outlined.CloudOff, stringResource(R.string.offline), modifier.size(22.dp), tint = MaterialTheme.colorScheme.error)

/** Presses the symbol in like the bottom bar's: it gives way under the finger and pops once picked. */
@Composable
private fun PressFeedback(interaction: MutableInteractionSource, state: BottomBarState, index: Int) {
    LaunchedEffect(interaction) {
        interaction.interactions.collect {
            when (it) {
                is PressInteraction.Press -> state.press(index)
                is PressInteraction.Release, is PressInteraction.Cancel -> state.release(index)
            }
        }
    }
}

/**
 * Tint under a pointer (web: hover:bg-surface-alt), faded out where the pill lies under the entry, and the ring of
 * keyboard focus (web: focus-visible:shadow-ring).
 */
@Composable
private fun Modifier.entryHighlight(interaction: MutableInteractionSource, state: BottomBarState, index: Int): Modifier {
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val hover by animateColorAsState(if (hovered) Agora.colors.surfaceAlt else Color.Transparent, tween(200), label = "entryHover")
    val ring = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawRoundRect(hover, alpha = 1f - state.under(index), cornerRadius = CornerRadius(size.minDimension / 2))
        drawContent()
        if (focused) {
            val stroke = 2.dp.toPx()
            drawRoundRect(
                ring, Offset(stroke / 2, stroke / 2), size.copy(size.width - stroke, size.height - stroke),
                CornerRadius((size.minDimension - stroke) / 2), style = Stroke(stroke)
            )
        }
    }
}

@Composable
private fun SidebarEntry(index: Int, item: BottomNavItem, state: BottomBarState, geometry: BarGeometry, onSelect: () -> Unit) {
    val selected = index == state.selected
    val interaction = remember { MutableInteractionSource() }
    PressFeedback(interaction, state, index)
    val inactive = Agora.colors.navInactive
    val onPill = Agora.colors.navPillContent
    val painter = rememberVectorPainter(if (selected) item.selectedIcon else item.icon)
    Row(
        Modifier
            .fillMaxWidth()
            .height(SidebarEntryHeight)
            // The pill's place is the whole row (it is drawn by the column, so it can slide)
            .onPlaced { geometry.slots[index] = it }
            .entryHighlight(interaction, state, index)
            .clip(CircleShape)
            .hoverable(interaction)
            .selectable(selected, interaction, indication = null, role = Role.Tab) {
                state.tap(index)
                onSelect()
            }
            .padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(SidebarIconSize)
                .graphicsLayer {
                    scaleX = state.scale(index)
                    scaleY = scaleX
                }
                .drawBehind { with(painter) { draw(size, colorFilter = ColorFilter.tint(lerp(inactive, onPill, state.under(index)))) } }
        )
        // On the pill the name takes its colour as well
        BasicText(
            item.label,
            Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = { lerp(inactive, onPill, state.under(index)) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        TabBadge(item.badge)
    }
}

@Composable
private fun RailEntry(index: Int, item: BottomNavItem, state: BottomBarState, geometry: BarGeometry, onSelect: () -> Unit) {
    val selected = index == state.selected
    val interaction = remember { MutableInteractionSource() }
    PressFeedback(interaction, state, index)
    val inactive = Agora.colors.navInactive
    val onPill = Agora.colors.navPillContent
    val heading = Agora.colors.heading
    val painter = rememberVectorPainter(if (selected) item.selectedIcon else item.icon)
    Column(
        Modifier
            .fillMaxWidth()
            .hoverable(interaction)
            .selectable(selected, interaction, indication = null, role = Role.Tab) {
                state.tap(index)
                onSelect()
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // The pill's place (drawn by the column, so it can slide); a pointer over the entry tints it
        Box(
            Modifier
                .size(RailPillWidth, RailPillHeight)
                .onPlaced { geometry.slots[index] = it }
                .entryHighlight(interaction, state, index),
            contentAlignment = Alignment.Center
        ) {
            BadgedBox(badge = { TabBadge(item.badge) }) {
                Box(
                    Modifier
                        .size(RailIconSize)
                        .graphicsLayer {
                            scaleX = state.scale(index)
                            scaleY = scaleX
                        }
                        .drawBehind { with(painter) { draw(size, colorFilter = ColorFilter.tint(lerp(inactive, onPill, state.under(index)))) } }
                )
            }
        }
        BasicText(
            item.label,
            Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp, end = 2.dp),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, textAlign = TextAlign.Center
            ),
            color = { lerp(inactive, heading, state.label(index)) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

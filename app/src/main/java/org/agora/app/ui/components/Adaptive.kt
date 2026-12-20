package org.agora.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Large screens like the web on desktop: from 600dp the navigation moves from the bottom bar to a rail on the left,
 * from 1024dp to a sidebar with the community's name and the pages' names (web: a rail from 769px, the sidebar from
 * 1024px). The page is what is left beside it: it uses that width with a margin that grows with it, keeps a readable
 * width on very wide windows (1280dp at most, like the web), and content goes into columns or two panes instead of one
 * stretched list. Phones (below 600dp) stay exactly as they are.
 */

/** How the app's main navigation is laid out for the window. */
enum class NavLayout {
    /** Phones: the header on top, the bottom bar. */
    Bottom,
    /** A rail of symbols with their names under them, on the left. */
    Rail,
    /** A sidebar on the left: the community's logo and name, the pages one below the other with their names. */
    Sidebar;

    /** Width of the navigation beside the page (0 on phones). */
    val width: Dp get() = when (this) {
        Bottom -> 0.dp
        Rail -> RailWidth
        Sidebar -> SidebarWidth
    }
}

val RailWidth = 80.dp
val SidebarWidth = 248.dp

/** Width of the whole window in dp (follows rotation, split screen and desktop windows). */
@Composable
fun windowWidthDp(): Int = LocalConfiguration.current.screenWidthDp

/** The navigation the window gets: the bottom bar on phones, a rail from 600dp, the sidebar from 1024dp. */
@Composable
fun navLayout(): NavLayout = navLayoutFor(windowWidthDp())

fun navLayoutFor(windowWidthDp: Int): NavLayout = when {
    windowWidthDp >= 1024 -> NavLayout.Sidebar
    windowWidthDp >= 600 -> NavLayout.Rail
    else -> NavLayout.Bottom
}

/**
 * Width of the page in dp, set by the app's frame: the window less the navigation beside it. Null where nothing sets
 * it (sheets, previews, tests of a single screen): the whole window.
 */
val LocalPageWidth = compositionLocalOf<Int?> { null }

/** Width of the page in dp: the window less the rail or sidebar beside it (see [LocalPageWidth]). */
@Composable
fun screenWidthDp(): Int = LocalPageWidth.current ?: windowWidthDp()

/** From 600dp of window: tablet layout (page margin, card grids, larger type). */
@Composable
fun isTablet(): Boolean = windowWidthDp() >= 600

/**
 * From 760dp of page: two panes side by side (start page duties / messages, the finances, the events' calendar). It
 * counts the page beside the navigation, so a window that grows never falls back to one pane when the rail turns into
 * the sidebar (1023dp with the rail: 943dp of page; 1024dp with the sidebar: 776dp).
 */
@Composable
fun isWide(): Boolean = screenWidthDp() >= 760

/** The widest a page's content gets (web: `.app-layout` max-width 1280px); wider pages centre it. */
val MaxPageWidth = 1280.dp

/**
 * Side margin of a page: 20dp on phones, growing with the screen on tablets (web: clamp(20px, 2.8vw, 64px)), and on
 * very wide pages as much as keeps the content [MaxPageWidth] wide.
 */
@Composable
fun pageGutter(): Dp {
    val width = screenWidthDp()
    val gutter = if (width < 600) 20.dp else (width * 0.028f).coerceIn(24f, 56f).dp
    return maxOf(gutter, (width.dp - MaxPageWidth) / 2)
}

/** List padding with the page margin left and right. */
@Composable
fun pagePadding(top: Dp, bottom: Dp): PaddingValues {
    val gutter = pageGutter()
    return PaddingValues(start = gutter, end = gutter, top = top, bottom = bottom)
}

/** Reading pages (event, editor, chat) keep a readable column on tablets, centred in the page. */
@Composable
fun readingPadding(top: Dp, bottom: Dp, maxWidth: Dp = 760.dp): PaddingValues {
    val side = ((screenWidthDp().dp - maxWidth) / 2).coerceAtLeast(20.dp)
    return PaddingValues(start = side, end = side, top = top, bottom = bottom)
}

/** How many cards of at least [minWidth] fit next to each other within the page margins. */
@Composable
fun columnCount(minWidth: Dp, gap: Dp = 12.dp): Int {
    val available = screenWidthDp().dp - pageGutter() * 2
    return ((available + gap) / (minWidth + gap)).toInt().coerceAtLeast(1)
}

/**
 * [items] as rows of [columns] equally wide cells inside a lazy list, so a card grid scrolls together with the
 * rest of the page. One column is the plain list. Cells of a row share the height of the tallest one.
 */
fun <T> LazyListScope.gridItems(
    items: List<T>,
    columns: Int,
    key: (T) -> Any,
    gap: Dp = 12.dp,
    content: @Composable (item: T, modifier: Modifier) -> Unit
) {
    if (columns <= 1) {
        items(items, key = key) { content(it, Modifier) }
        return
    }
    items(items.chunked(columns), key = { row -> "row-" + key(row.first()) }) { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(gap)) {
            row.forEach { item -> Box(Modifier.weight(1f)) { content(item, Modifier.fillMaxHeight()) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Two columns next to each other on wide screens, otherwise one below the other. */
@Composable
fun TwoPane(
    wide: Boolean,
    modifier: Modifier = Modifier,
    gap: Dp = 16.dp,
    leftWeight: Float = 1f,
    rightWeight: Float = 1f,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit
) {
    if (wide) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(leftWeight), verticalArrangement = Arrangement.spacedBy(gap), content = left)
            Column(Modifier.weight(rightWeight), verticalArrangement = Arrangement.spacedBy(gap), content = right)
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            left()
            right()
        }
    }
}

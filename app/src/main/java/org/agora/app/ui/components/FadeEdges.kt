package org.agora.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** How high a soft edge is on a page of this [height] (both in pixels): thinner on a low one, most of it has to stay clear. */
fun Density.fadeHeight(height: Float): Float = minOf(26.dp.toPx(), height / 8)

/** Lets what [scroll] hides above and below fade out there instead of being cut (goes before the verticalScroll). */
fun Modifier.fadeEdges(scroll: ScrollState): Modifier =
    fadeEdges({ scroll.value }, { if (scroll.maxValue == Int.MAX_VALUE) 0 else scroll.maxValue - scroll.value })

/** Lets what a [list] hides above and below fade out there instead of being cut. */
fun Modifier.fadeEdges(list: LazyListState): Modifier = fadeEdges(
    { if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset },
    {
        val info = list.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        if (last == null) 0 else if (last.index < info.totalItemsCount - 1) Int.MAX_VALUE else last.offset + last.size + info.afterContentPadding - info.viewportEndOffset
    }
)

/** Lets what a [grid] hides above and below fade out there instead of being cut. */
fun Modifier.fadeEdges(grid: LazyGridState): Modifier = fadeEdges(
    { if (grid.firstVisibleItemIndex > 0) Int.MAX_VALUE else grid.firstVisibleItemScrollOffset },
    {
        val info = grid.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        if (last == null) 0 else if (last.index < info.totalItemsCount - 1) Int.MAX_VALUE
        else info.visibleItemsInfo.maxOf { it.offset.y + it.size.height } + info.afterContentPadding - info.viewportEndOffset
    }
)

/** Lets what a [row] hides at its sides fade out there instead of being cut (goes before the horizontalScroll). */
fun Modifier.fadeSides(row: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val fade = 20.dp.toPx()
        val left = minOf(row.value.toFloat(), fade)
        val right = if (row.maxValue == Int.MAX_VALUE) 0f else minOf((row.maxValue - row.value).toFloat(), fade)
        if (left > 0f) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = left), size = Size(left, size.height), blendMode = BlendMode.DstIn)
        if (right > 0f) drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - right, endX = size.width),
            topLeft = Offset(size.width - right, 0f), size = Size(right, size.height), blendMode = BlendMode.DstIn
        )
    }

/** [above] and [below]: how much is hidden there, in pixels. Close to an end less fades, so nothing pops up or away. */
private fun Modifier.fadeEdges(above: () -> Int, below: () -> Int): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val fade = fadeHeight(size.height)
        val top = minOf(above().toFloat(), fade)
        val bottom = minOf(below().toFloat(), fade)
        if (top > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = top), size = Size(size.width, top), blendMode = BlendMode.DstIn)
        if (bottom > 0f) drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - bottom, endY = size.height),
            topLeft = Offset(0f, size.height - bottom), size = Size(size.width, bottom), blendMode = BlendMode.DstIn
        )
    }

/** What is written or focused in [content], a page that [scroll] moves, comes clear of the soft edges there (see [fadeEdges]), not only into sight. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClearOfEdges(scroll: ScrollState, content: @Composable (ScrollState) -> Unit) {
    val density = LocalDensity.current
    val clear = remember(density, scroll) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val room = density.fadeHeight(containerSize).coerceAtMost((containerSize - size) / 2).coerceAtLeast(0f)
                val way = super.calculateScrollDistance(offset - room, size + 2 * room, containerSize)
                // Not beyond the end of the page: what it cannot scroll any more would drag its sheet along
                return way.coerceIn(-scroll.value.toFloat(), (scroll.maxValue - scroll.value).toFloat())
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides clear) { content(scroll) }
}

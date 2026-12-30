package org.agora.app.ui.ai

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Further down than any answer is long: the list then stands at its end. */
private const val FAR_DOWN = 1_000_000

/**
 * How the chat scrolls (web: features/ai/scroll.ts). An answer moves up as it grows until it begins at the top of the page,
 * so nothing of it hides under the input while there is room; a stored conversation opens at its end. Whoever scrolls to
 * the end of the chat keeps seeing it, also when the keyboard opens; whoever scrolled back stays there.
 */
@Stable
internal class ChatScroll(private val list: LazyListState, density: Density) {
    /** So close to its end the end of the chat is being read. */
    private val near = with(density) { 120.dp.toPx() }
    /** The line above an answer and the first lines of the steps that unfold below it. */
    private val firstSteps = with(density) { 200.dp.roundToPx() }

    /** Where the newest message is kept: scrolled this far (0: it begins at the top of the page); null: the chat stays where a finger left it. */
    private var keep: Int? = 0
    /** How many moves of the page itself are under way (else it is a finger that scrolls). */
    private var own by mutableIntStateOf(0)

    /** How much is hidden below [bottom] (of the list, in pixels) under the input bar. */
    private fun hiddenBelow(bottom: Int): Int = list.layoutInfo.run { bottom + afterContentPadding - viewportEndOffset }

    private fun atEnd(): Boolean {
        val last = list.layoutInfo.visibleItemsInfo.lastOrNull() ?: return true
        return last.index == list.layoutInfo.totalItemsCount - 1 && hiddenBelow(last.offset + last.size) < near
    }

    private suspend fun move(scroll: suspend () -> Unit) {
        own++
        try {
            scroll()
        } finally {
            own--
        }
    }

    /** To the newest message, the one at [index]: a new one glides in, a [stored] conversation is simply there. */
    suspend fun toNewest(index: Int, stored: Boolean) {
        val offset = if (stored) FAR_DOWN else 0
        keep = offset
        move {
            if (!stored) list.animateScrollToItem(index)
            // The answer may have grown on the way
            list.scrollToItem(index, offset)
        }
    }

    /** Goes along with what grows, as long as the page is open. */
    suspend fun follow(): Unit = coroutineScope {
        launch {
            snapshotFlow { list.isScrollInProgress && own == 0 }.drop(1).collect { finger -> keep = if (!finger && atEnd()) FAR_DOWN else null }
        }
        // The newest message, or the room the keyboard and the input leave the chat
        snapshotFlow { list.layoutInfo.run { Triple(totalItemsCount, visibleItemsInfo.lastOrNull()?.let { it.index to it.size }, afterContentPadding) } }.collect { (messages) ->
            val offset = keep
            if (offset != null && messages > 0 && own == 0) move { list.scrollToItem(messages - 1, offset) }
        }
    }

    /**
     * The steps of the answer at [index] unfold or fold. A finished answer stays where it is; steps that would unfold under
     * the input come up far enough to be seen.
     */
    suspend fun steps(index: Int, open: Boolean, working: Boolean) {
        if (working && keep != null) return
        keep = null
        // They unfold over some frames, and only so far the list can go
        if (open) move {
            withTimeoutOrNull(700) {
                while (true) {
                    withFrameNanos {}
                    val answer = list.layoutInfo.visibleItemsInfo.find { it.index == index } ?: break
                    val hidden = minOf(hiddenBelow(answer.offset + minOf(answer.size, firstSteps)), answer.offset)
                    if (hidden > 0) list.scrollBy(hidden.toFloat())
                }
            }
        }
    }
}

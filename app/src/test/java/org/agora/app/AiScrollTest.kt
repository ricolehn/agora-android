package org.agora.app

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.agora.app.ui.ai.ChatScroll
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How the AI chat scrolls while an answer grows, the keyboard opens or steps unfold (ui/ai/AiScroll.kt). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class AiScrollTest {
    @get:Rule val compose = createComposeRule()

    /** The messages and how high they are; the last one is the newest. */
    private val messages = mutableStateListOf(200, 200, 200, 200)
    /** What the input bar and the keyboard cover of the page's 640 dp. */
    private var covered by mutableIntStateOf(100)
    private lateinit var scroll: ChatScroll
    private lateinit var scope: CoroutineScope

    @Before
    fun show() = compose.setContent {
        val list = rememberLazyListState()
        val density = LocalDensity.current
        scroll = remember { ChatScroll(list, density) }
        scope = rememberCoroutineScope()
        LaunchedEffect(Unit) { scroll.follow() }
        LazyColumn(Modifier.fillMaxSize().testTag("chat"), list, PaddingValues(bottom = covered.dp)) {
            itemsIndexed(messages) { index, height -> Box(Modifier.fillMaxWidth().height(height.dp).testTag("$index")) }
        }
    }

    private fun top(message: Int) = compose.onNodeWithTag("$message").getUnclippedBoundsInRoot().top.value.toInt()
    private fun bottom(message: Int) = compose.onNodeWithTag("$message").getUnclippedBoundsInRoot().bottom.value.toInt()

    /** An answer comes; its line above it is all there is of it. */
    private fun answer(height: Int = 40) {
        messages += height
        go { scroll.toNewest(messages.lastIndex, stored = false) }
    }

    private fun grow(height: Int, message: Int = messages.lastIndex) {
        messages[message] = height
        compose.waitForIdle()
    }

    private fun go(what: suspend () -> Unit) {
        compose.runOnIdle { scope.launch { what() } }
        compose.waitForIdle()
    }

    @Test
    fun `an answer moves up as it grows until it begins at the top of the page`() {
        answer()
        assertEquals(540, bottom(4))
        grow(300)
        assertEquals(540, bottom(4))
        // Longer than the page: it is read from its beginning
        grow(900)
        assertEquals(0, top(4))
        grow(1400)
        assertEquals(0, top(4))
    }

    @Test
    fun `whoever scrolled back stays there`() {
        answer()
        compose.onNodeWithTag("chat").performTouchInput { swipeDown(startY = 100f, endY = 500f) }
        val read = top(2)
        grow(300)
        covered = 300
        compose.waitForIdle()
        assertEquals(read, top(2))
        // Until the next question
        answer()
        assertEquals(340, bottom(5))
    }

    @Test
    fun `whoever scrolled to the end keeps seeing it`() {
        answer()
        grow(900)
        repeat(3) { compose.onNodeWithTag("chat").performTouchInput { swipeUp() } }
        assertEquals(540, bottom(4))
        grow(1100)
        assertEquals(540, bottom(4))
        // The keyboard opens and closes
        covered = 400
        compose.waitForIdle()
        assertEquals(240, bottom(4))
        covered = 100
        compose.waitForIdle()
        assertEquals(540, bottom(4))
    }

    @Test
    fun `a stored conversation opens at its end`() {
        messages[3] = 2000
        go { scroll.toNewest(3, stored = true) }
        assertEquals(540, bottom(3))
    }

    @Test
    fun `the steps of a finished answer unfold in sight`() {
        answer(100)
        assertEquals(440, top(4))
        compose.runOnIdle {
            scope.launch { scroll.steps(4, open = true, working = false) }
            messages[4] = 350
        }
        compose.waitForIdle()
        // As far as their first lines, not to their end: the line that was tapped stays near the finger
        assertEquals(340, top(4))
        // Steps with room below them move nothing
        grow(1000)
        assertEquals(340, top(4))
    }
}

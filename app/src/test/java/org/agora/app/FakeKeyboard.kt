package org.agora.app

import android.graphics.Insets
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers
import kotlin.math.roundToInt

/**
 * The bars and a keyboard for the window of the sheet on top, which Robolectric does not have. It behaves like the
 * system's: a moment after a text got or lost the focus it says where it will end, then it moves there frame by frame.
 * The window has the focus a moment after it is there. Compose's clock has to be stopped, it goes on with [frame].
 */
class FakeKeyboard(private val compose: ComposeTestRule, private val height: Dp) {
    /** How far it is up, in pixels from the bottom of the screen. */
    var up = 0
        private set

    /** What it covers of the bottom of the screen or, while it is down, the navigation bar. */
    val covered get() = maxOf(up, px(BAR))
    private var goal = 0
    private var since = 0
    private var window: View? = null
    private var age = 0
    private var way: Way? = null

    private class Way(val from: Int, val to: Int) {
        val animation = WindowInsetsAnimation(WindowInsets.Type.ime(), null, DURATION)
        var frames = 0
    }

    /** Lets a frame of 16 ms pass. */
    fun frame() {
        val typing = compose.onAllNodes(isFocused() and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        val wanted = if (typing) px(height) else 0
        if (wanted != goal) { goal = wanted; since = 0 } else since++
        compose.runOnUiThread { sheet()?.let(::tell) }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun tell(view: View) {
        if (view === window) age++ else {
            window = view
            age = 0
            up = 0
            way = null
            view.dispatchApplyWindowInsets(insets(up))
        }
        if (age == 3) ReflectionHelpers.callInstanceMethod<Unit>(ViewTreeObserver::class.java, view.viewTreeObserver, "dispatchOnWindowFocusChange", ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, true))
        if (since == LATE && goal != (way?.to ?: up)) {
            way?.let { view.dispatchWindowInsetsAnimationEnd(it.animation) }
            way = Way(up, goal).also {
                view.dispatchWindowInsetsAnimationPrepare(it.animation)
                view.dispatchApplyWindowInsets(insets(it.to))
                view.dispatchWindowInsetsAnimationStart(it.animation, WindowInsetsAnimation.Bounds(Insets.NONE, Insets.of(0, 0, 0, px(height))))
            }
        }
        val now = way ?: return
        val part = (now.frames++ * 16f / DURATION).coerceAtMost(1f)
        up = (now.from + (now.to - now.from) * EASING.transform(part)).roundToInt()
        view.dispatchWindowInsetsAnimationProgress(insets(up), listOf(now.animation))
        if (part == 1f) {
            view.dispatchWindowInsetsAnimationEnd(now.animation)
            way = null
        }
    }

    private fun insets(keyboard: Int) = WindowInsets.Builder()
        .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, px(28.dp), 0, 0))
        .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, px(BAR)))
        .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, keyboard))
        .build()

    private fun px(size: Dp) = with(compose.density) { size.roundToPx() }

    private fun sheet(): View? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.let(::composeView)

    private fun composeView(view: View): View? =
        if (view.javaClass.simpleName == "AndroidComposeView") view else (view as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { composeView(group.getChildAt(it)) } }

    private companion object {
        /** Frames until it starts to move. */
        const val LATE = 5
        const val DURATION = 285L
        val BAR = 24.dp
        val EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    }
}

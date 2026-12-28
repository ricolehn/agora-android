package org.agora.app.ui.events

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.agora.app.R
import org.agora.app.ui.components.fadeEdges
import org.agora.app.ui.components.fadeHeight
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Width of the times in front of the order, wider with a larger font. */
@Composable
private fun timeWidth() = with(LocalDensity.current) { 14.sp.toDp() * 2.9f + 15.dp }

/** How far a dragged entry scrolls the page in a second at its edge. */
private val PACE = 360.dp

/** The room above the first line, for the bounce of a block that arrives there. */
private val ABOVE = 4.dp

/** The room for the cursor behind the last digit. */
private val CURSOR = 3.dp

private val BlockShape = RoundedCornerShape(18.dp)

/**
 * "Wann" of an entry: the order as it will be, quiet lines with their times and the entry among them as the only
 * coloured block. Dragged with the finger the block takes the place it is let go at, the others make room and count
 * their times anew; a tap on another line puts it there. How long it takes is set on the block itself. An entry during
 * the [whole] event covers the whole order instead ([wholeText] says so), or only the lines it is [at] already, until a
 * line is tapped. A long order scrolls: a block dragged to its edge moves it along.
 */
@Composable
internal fun PlanOrder(
    slot: PlanSlot, title: String, whole: Boolean, wholeText: String, at: Set<Int>, onPlace: (Int) -> Unit, onMinutes: (Int) -> Unit, modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val rowHeight = with(density) { maxOf(44.dp, 20.sp.toDp() + 22.dp).roundToPx() }
    val above = with(density) { ABOVE.roundToPx() }
    val count = slot.others.size
    val place by rememberUpdatedState(slot.place)
    val move by rememberUpdatedState(onPlace)
    var blockHeight by remember { mutableIntStateOf(0) }

    // The top of the block: under the finger while it is dragged, else on its way to its place, the seat
    val seat by rememberUpdatedState(if (whole) 0f else slot.place * rowHeight.toFloat())
    var blockTop by remember { mutableFloatStateOf(seat) }
    var dragged by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    var aim by remember { mutableIntStateOf(slot.place) }

    fun fade() = density.fadeHeight(scroll.viewportSize.toFloat())

    /** Where a dragged block is in sight, clear of the soft edges. */
    fun sight(): ClosedFloatingPointRange<Float> {
        val fade = fade()
        val from = scroll.value - above + minOf(scroll.value.toFloat(), fade)
        val to = scroll.value - above + scroll.viewportSize - blockHeight - minOf((scroll.maxValue - scroll.value).toFloat(), fade)
        return from..maxOf(from, to)
    }

    fun dragTo(top: Float) {
        finger = top
        // It stays in sight when the finger goes on past the edge of the page
        blockTop = top.coerceIn(sight()).coerceIn(0f, count * rowHeight.toFloat())
        // Past the middle of a line the block and the line change places
        val next = ((blockTop + rowHeight / 2f) / rowHeight).toInt().coerceIn(0, count)
        if (next != aim) {
            aim = next
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            move(next)
        }
    }

    // At the edge of the page it scrolls on under the block, until the finger moves away or the order ends there
    val overEdge by remember(density) {
        derivedStateOf {
            val sight = sight()
            if (!dragged || finger in sight) 0 else if (finger < sight.start) -1 else 1
        }
    }
    LaunchedEffect(overEdge) {
        var last = withFrameNanos { it }
        while (overEdge != 0) {
            val now = withFrameNanos { it }
            val moved = scroll.scrollBy(overEdge * with(density) { PACE.toPx() } * (now - last) / 1_000_000_000f)
            last = now
            if (moved == 0f) break
            dragTo(finger + moved)
        }
    }

    /** Where the page is scrolled to closest to [wanted] with the block in sight, with room also the line after it, whose time counts along, and the one before. */
    fun near(wanted: Float): Float {
        val fade = fade()
        val top = above + seat
        val low = top + blockHeight - scroll.viewportSize
        val from = maxOf(low, minOf(low + rowHeight + fade, top - fade))
        return wanted.coerceIn(from, maxOf(from, top - rowHeight))
    }

    // A long order opens where the entry is. When the block moves to another place the page goes along, only as far as it
    // takes to have it in sight there, until a finger scrolls
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(seat, whole, dragged) {
        if (!opened) {
            blockTop = seat
            val height = snapshotFlow { scroll.viewportSize }.first { it > 0 }
            scroll.scrollTo(near(above + seat - height / 3f).roundToInt())
            opened = true
        } else if (!dragged) {
            val start = blockTop
            val from = scroll.value.toFloat()
            var along = true
            animate(0f, 1f, animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow, visibilityThreshold = 0.0005f)) { way, _ ->
                if (!dragged) blockTop = lerp(start, seat, way)
                if (scroll.isScrollInProgress) along = false
                val to = near(from).coerceIn(0f, scroll.maxValue.toFloat())
                if (along) scroll.dispatchRawDelta(lerp(from, to, way.coerceAtMost(1f)) - scroll.value)
            }
        }
    }

    // While its minutes are typed the block stays in sight above the keyboard. [behind]: what is missing to that at first, it glides there
    var typing by remember { mutableStateOf(false) }
    val behind = remember { Animatable(0f) }
    fun missing() = near(scroll.value.toFloat()) - scroll.value
    fun follow() = Snapshot.withoutReadObservation {
        val missing = missing()
        if (typing && !dragged) scroll.dispatchRawDelta(sign(missing) * (abs(missing) - behind.value).coerceAtLeast(0f))
    }
    LaunchedEffect(typing, dragged) {
        if (!typing || dragged) return@LaunchedEffect
        behind.snapTo(abs(missing()))
        behind.animateTo(0f, tween(TURN, easing = emphasized)) { follow() }
    }

    val cover by animateFloatAsState(if (whole) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "cover")
    val room = List(count) { i ->
        key(i) { animateFloatAsState(if (whole || i >= slot.place) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "room") }
    }
    Layout(
        content = {
            slot.others.forEachIndexed { i, item ->
                key(i) {
                    OrderLine(item, cover = { if (i in at) cover else 0f }) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onPlace(if (whole) i else planPlaceOf(i, slot.place))
                    }
                }
            }
            EntryBlock(slot, title, if (whole) wholeText else null, lifted = dragged, typing, onPlace, onMinutes, Modifier.onFocusChanged { typing = it.hasFocus })
            Box(Modifier.graphicsLayer { alpha = if (count == 0) 1f - cover else 1f }) { OrderEnd(slot) }
            Box(Modifier.padding(horizontal = 12.dp).clip(BlockShape).background(shade()))
        },
        // The keyboard takes from the page, the block goes along in the same frame
        modifier = modifier.fillMaxWidth().padding(top = 6.dp).fadeEdges(scroll).onSizeChanged { follow() }.verticalScroll(scroll).padding(top = ABOVE)
            // On the whole order, which stays put, instead of the block, which moves with the finger: Compose drops a
            // move that leaves the finger on the same spot of what it touches
            .pointerInput(rowHeight, count, whole) {
                if (!whole) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val grab = down.position.y - blockTop
                    if (grab < 0f || grab > blockHeight) return@awaitEachGesture
                    val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    aim = place
                    dragged = true
                    try {
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        dragTo(start.position.y - grab)
                        verticalDrag(start.id) { change ->
                            change.consume()
                            dragTo(change.position.y - grab)
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    } finally {
                        dragged = false
                    }
                }
            }
    ) { measurables, constraints ->
        val line = Constraints.fixed(constraints.maxWidth, rowHeight)
        val wide = Constraints.fixedWidth(constraints.maxWidth)
        val lines = List(count) { measurables[it].measure(line) }
        val block = measurables[count].measure(wide)
        val end = measurables[count + 1].measure(wide)
        blockHeight = block.height
        val height = count * rowHeight + block.height + end.height
        // During the whole event a shade of the block runs on under all of the order
        val top = blockTop.coerceAtLeast(-above.toFloat())
        val covered = lerp(block.height, if (count == 0) block.height else height, cover)
        val ground = measurables[count + 2].measure(Constraints.fixed(constraints.maxWidth, covered))
        layout(constraints.maxWidth, height) {
            if (cover > 0f && at.isEmpty()) ground.place(0, top.roundToInt(), zIndex = -1f)
            lines.forEachIndexed { i, placeable -> placeable.place(0, i * rowHeight + (room[i].value * block.height).roundToInt()) }
            end.place(0, count * rowHeight + block.height)
            block.place(0, top.roundToInt(), zIndex = 1f)
        }
    }
}

/** What the entry covers in the order without a place of its own: a shade of its block. */
@Composable
private fun shade() = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)

/** Another item of the order: its time (its place without one) and its title, quiet; a tap puts the entry there. [cover]: how much of the entry's shade is on it. */
@Composable
private fun OrderLine(item: PlanSlotItem, cover: () -> Float, onTap: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shade = shade()
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.plan_put_here), role = Role.Button, onClick = onTap)
            .drawBehind {
                val (side, gap) = 12.dp.toPx() to 2.dp.toPx()
                drawRoundRect(shade, Offset(side, gap), Size(size.width - 2 * side, size.height - 2 * gap), CornerRadius(12.dp.toPx()), alpha = cover().coerceIn(0f, 1f))
            }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.time ?: "${item.place}.", style = timeStyle(), color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.width(timeWidth()))
        Text(item.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

/** Where the order ends with the entry in it, and by how much later or earlier than now. */
@Composable
private fun OrderEnd(slot: PlanSlot) {
    if (slot.finish == null) return Text(
        stringResource(R.string.plan_slot_no_start), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
    )
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(slot.finish, style = timeStyle(), color = quiet, maxLines = 1, modifier = Modifier.width(timeWidth()))
        Text(
            when {
                slot.longer > 0 -> stringResource(R.string.plan_end_later, slot.longer)
                slot.longer < 0 -> stringResource(R.string.plan_end_earlier, -slot.longer)
                else -> stringResource(R.string.plan_end)
            },
            style = MaterialTheme.typography.bodyMedium, color = quiet
        )
    }
}

/** The entry in the order: its time, its name and how long it takes, or that it has neither ([wholeText]). It lifts while it is dragged. */
@Composable
private fun EntryBlock(
    slot: PlanSlot, title: String, wholeText: String?, lifted: Boolean, typing: Boolean, onPlace: (Int) -> Unit, onMinutes: (Int) -> Unit, modifier: Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val lift by animateFloatAsState(if (lifted) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "lift")
    val placed by animateFloatAsState(if (wholeText == null) 1f else 0f, label = "placed")
    // Without minutes it has no time, only its place. Emptied for a new number it keeps the time until that is typed
    val time = rememberLast(slot.start.takeIf { slot.minutes > 0 || typing } ?: "${slot.place + 1}.", live = wholeText == null)
    val minutes = rememberLast(slot.minutes, live = wholeText == null)
    val earlier = stringResource(R.string.plan_move_earlier)
    val later = stringResource(R.string.plan_move_later)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp)
            .graphicsLayer {
                scaleX = 1f + 0.015f * lift
                scaleY = 1f + 0.015f * lift
                shadowElevation = 10.dp.toPx() * lift
                shape = BlockShape
            }
            .clip(BlockShape).background(scheme.primaryContainer)
            .padding(start = 8.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(time, style = timeStyle().copy(fontWeight = FontWeight.Bold), color = scheme.onPrimaryContainer, maxLines = 1,
            modifier = Modifier.width(timeWidth()).padding(top = 1.dp).graphicsLayer { alpha = placed }.clearAndSetSemantics { })
        Column(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = scheme.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis,
                // A screen reader moves it with actions instead of the finger
                modifier = if (wholeText != null) Modifier else Modifier.semantics {
                    stateDescription = time
                    customActions = buildList {
                        if (slot.place > 0) add(CustomAccessibilityAction(earlier) { onPlace(slot.place - 1); true })
                        if (slot.place < slot.others.size) add(CustomAccessibilityAction(later) { onPlace(slot.place + 1); true })
                    }
                }
            )
            AnimatedContent(wholeText, transitionSpec = { fadeIn(tween(180, delayMillis = 80)) togetherWith fadeOut(tween(80)) using SizeTransform(clip = false) }, label = "duration") { text ->
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                    if (text == null) MinutesStepper(minutes, onMinutes)
                    else Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimaryContainer.copy(alpha = 0.8f), modifier = Modifier.padding(top = 3.dp, bottom = 6.dp))
                }
            }
        }
        Icon(Icons.Outlined.DragHandle, null, Modifier.size(22.dp).graphicsLayer { alpha = placed }, tint = scheme.onPrimaryContainer.copy(alpha = 0.55f))
    }
}

/** "− 10 Min. +": five minutes a tap, held down it runs on; the number in the middle can be typed. */
@Composable
private fun MinutesStepper(minutes: Int, onMinutes: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    fun step(up: Boolean) {
        val next = planStepMinutes(minutes, up)
        if (next == minutes) return
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onMinutes(next)
    }
    Row(
        // The round signs start where the title does, their room to tap reaches further. With a very large font all of
        // it does, under the time, instead of giving up width
        Modifier.layout { measurable, constraints ->
            val row = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
            layout(constraints.maxWidth, row.height) { row.place(minOf(-6.dp.roundToPx(), constraints.maxWidth - row.width), 0) }
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepButton(Icons.Outlined.Remove, stringResource(R.string.plan_shorter), enabled = minutes > 0) { step(false) }
        MinutesField(minutes, onMinutes)
        StepButton(Icons.Outlined.Add, stringResource(R.string.plan_longer), enabled = minutes < PLAN_MINUTES_MAX) { step(true) }
    }
}

/**
 * A round sign: a tap is a step, held down it runs on. The finger is its own from the first touch until it is lifted, so
 * a thumb that drifts meanwhile neither drags the block nor scrolls the page away, and what runs goes on.
 */
@Composable
private fun StepButton(icon: ImageVector, label: String, enabled: Boolean, onStep: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val step by rememberUpdatedState(onStep)
    val able by rememberUpdatedState(enabled)
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        while (running && able) {
            step()
            delay(110)
        }
    }
    // The button is smaller than what it takes to hit it
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .pointerInput(Unit) {
                // Until the finger is lifted (true), or it is taken away: by the system, or because it left the button
                suspend fun AwaitPointerEventScope.lifted(anywhere: Boolean): Boolean {
                    while (true) {
                        val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                        if (changes.any { it.isConsumed || !anywhere && it.isOutOfBounds(size, extendedTouchPadding) }) return false
                        changes.forEach { it.consume() }
                        if (changes.none { it.pressed }) return true
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    if (!able) return@awaitEachGesture
                    down.consume()
                    val press = PressInteraction.Press(down.position)
                    interaction.tryEmit(press)
                    try {
                        if (withTimeout(420) { lifted(anywhere = false) }) step()
                    } catch (_: PointerEventTimeoutCancellationException) {
                        running = true
                        lifted(anywhere = true)
                    } finally {
                        running = false
                        interaction.tryEmit(PressInteraction.Release(press))
                    }
                }
            }
            .clickable(interaction, ripple(), enabled = enabled, role = Role.Button, onClick = onStep)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(scheme.surface.copy(alpha = if (enabled) 0.85f else 0.4f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = scheme.onPrimaryContainer.copy(alpha = if (enabled) 1f else 0.4f))
        }
    }
}

/**
 * The minutes as text that can be typed over, "ohne Dauer" for none. A tap selects all of them, a new number takes their
 * place. It is always as wide as its longest text: the signs beside it stay where the finger is.
 */
@Composable
private fun MinutesField(minutes: Int, onMinutes: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val label = stringResource(R.string.plan_duration_field)
    val unit = stringResource(R.string.plan_minutes_unit)
    val noDuration = stringResource(R.string.plan_no_duration)
    val quiet = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum", color = scheme.onPrimaryContainer)
    val strong = quiet.copy(fontWeight = FontWeight.Bold)
    // Between the number and its unit, the room for the cursor is part of it
    val gap = with(density) { maxOf(5.5.sp.toDp(), CURSOR) }
    val measurer = rememberTextMeasurer()
    val widest = remember(measurer, unit, noDuration, quiet) {
        fun widthOf(text: String, style: TextStyle) = with(density) { measurer.measure(text, style).size.width.toDp() }
        maxOf(widthOf(noDuration, quiet), widthOf("$PLAN_MINUTES_MAX", strong) + gap + widthOf(unit, quiet))
    }

    fun fieldOf(value: Int) = (if (value > 0) value.toString() else "").let { TextFieldValue(it, TextRange(it.length)) }
    fun minutesOf(field: TextFieldValue) = field.text.toIntOrNull() ?: 0
    var focused by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(fieldOf(minutes)) }
    // What was typed, unless the buttons have set another duration since
    val shown = if (minutesOf(typed) == minutes) typed else fieldOf(minutes)
    val none = minutes == 0 && !focused
    fun selectAll() { typed = shown.copy(selection = TextRange(0, shown.text.length)) }
    val onTap by rememberUpdatedState {
        selectAll()
        focus.requestFocus()
        keyboard?.show()
    }
    Box(Modifier.heightIn(min = 44.dp).width(widest + 12.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = shown,
                onValueChange = { next ->
                    val value = (next.text.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0).coerceAtMost(PLAN_MINUTES_MAX)
                    typed = if (next.text == fieldOf(value).text) next else fieldOf(value)
                    if (value != minutes) onMinutes(value)
                },
                singleLine = true,
                textStyle = strong,
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.asWideAsText(min = if (none) 0.dp else 10.dp).focusRequester(focus)
                    .onFocusChanged {
                        if (it.isFocused && !focused) selectAll()
                        focused = it.isFocused
                    }
                    .semantics { contentDescription = label }
            ) { number ->
                if (none) Text(noDuration, style = quiet, maxLines = 1)
                number()
            }
            if (!none) Text(unit, style = quiet, maxLines = 1, modifier = Modifier.padding(start = gap - CURSOR))
        }
        // Over the number and the room around it: a finger does not hit between two digits, and the handle for that
        // would hang out of the block
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { onTap() } })
    }
}

/** Room for the text and the cursor behind it. With less a field scrolls to the cursor, which cuts into the first digit. */
private fun Modifier.asWideAsText(min: Dp): Modifier = layout { measurable, constraints ->
    val width = maxOf(min.roundToPx(), measurable.maxIntrinsicWidth(Constraints.Infinity) + CURSOR.roundToPx())
    val field = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(width, field.height) { field.place(0, 0) }
}

@Composable
private fun timeStyle() = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")

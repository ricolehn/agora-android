package org.agora.app.ui.events

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.agora.app.R
import kotlin.math.roundToInt

/** Width of the times in front of the order, wider with a larger font. */
@Composable
private fun timeWidth() = with(LocalDensity.current) { 14.sp.toDp() * 2.9f + 15.dp }

/** How close to the edge of the page the dragged entry starts to scroll it. */
private val EDGE = 24.dp

private val BlockShape = RoundedCornerShape(18.dp)

/**
 * "Wann" of an entry: the order as it will be, quiet lines with their times and the entry among them as the only
 * coloured block. Dragged with the finger the block takes the place it is let go at, the others make room and count
 * their times anew; a tap on another line puts it there. How long it takes is set on the block itself. An entry during
 * the [whole] event covers the whole order instead ([wholeText] says so), until a line is tapped. [scroll] is the
 * page's: a block dragged to its edge moves it along.
 */
@Composable
internal fun PlanOrder(
    slot: PlanSlot, title: String, whole: Boolean, wholeText: String, scroll: ScrollState, onPlace: (Int) -> Unit, onMinutes: (Int) -> Unit, modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val rowHeight = with(density) { maxOf(44.dp, 20.sp.toDp() + 22.dp).roundToPx() }
    val edge = with(density) { EDGE.toPx() }
    val count = slot.others.size
    val place by rememberUpdatedState(slot.place)
    val move by rememberUpdatedState(onPlace)
    var blockHeight by remember { mutableIntStateOf(0) }
    var inPage by remember { mutableFloatStateOf(0f) }

    // The top of the block: under the finger while it is dragged, else on its way to its place
    val seat = if (whole) 0f else slot.place * rowHeight.toFloat()
    val glide = remember { Animatable(seat) }
    var dragged by remember { mutableStateOf(false) }
    var dragTop by remember { mutableFloatStateOf(0f) }
    var aim by remember { mutableIntStateOf(slot.place) }
    LaunchedEffect(seat, dragged) { if (!dragged) glide.animateTo(seat, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }

    fun dragTo(top: Float) {
        // It stays in sight when the finger goes on past the edge of the page
        val sight = scroll.value - inPage
        dragTop = top.coerceIn(sight, sight + (scroll.viewportSize - blockHeight).coerceAtLeast(0)).coerceIn(0f, count * rowHeight.toFloat())
        // Past the middle of a line the block and the line change places
        val next = ((dragTop + rowHeight / 2f) / rowHeight).toInt().coerceIn(0, count)
        if (next != aim) {
            aim = next
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            move(next)
        }
    }

    // At the edge of the page it scrolls on under the block, until the finger moves away or the order ends there
    val overEdge by remember(edge) {
        derivedStateOf {
            val top = inPage + dragTop - scroll.value
            when {
                !dragged -> 0
                top < edge -> -1
                top + blockHeight > scroll.viewportSize - edge -> 1
                else -> 0
            }
        }
    }
    LaunchedEffect(overEdge) {
        while (overEdge != 0) {
            withFrameNanos { }
            val moved = scroll.scrollBy(overEdge * edge / 4)
            if (moved == 0f) break
            dragTo(dragTop + moved)
        }
    }
    // A long order opens where the entry is, and goes there when the entry moves into it or out of it
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(whole) {
        val height = snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val to = (inPage + seat - height / 3f).roundToInt().coerceAtLeast(0)
        if (opened) scroll.animateScrollTo(to) else scroll.scrollTo(to)
        opened = true
    }
    // While its minutes are typed the whole block stays above the keyboard, not only the number
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(typing, seat) {
        if (typing) snapshotFlow { (inPage + seat).roundToInt() + blockHeight - scroll.viewportSize }.collect { if (scroll.value < it) scroll.scrollTo(it) }
    }

    val cover by animateFloatAsState(if (whole) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "cover")
    val room = List(count) { i ->
        key(i) { animateFloatAsState(if (whole || i >= slot.place) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "room") }
    }
    Layout(
        content = {
            slot.others.forEachIndexed { i, item ->
                key(i) {
                    OrderLine(item) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onPlace(if (whole) i else planPlaceOf(i, slot.place))
                    }
                }
            }
            EntryBlock(slot, title, if (whole) wholeText else null, lifted = dragged, onPlace, onMinutes, Modifier.onFocusChanged { typing = it.hasFocus })
            Box(Modifier.graphicsLayer { alpha = if (count == 0) 1f - cover else 1f }) { OrderEnd(slot) }
            Box(Modifier.padding(horizontal = 12.dp).clip(BlockShape).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)))
        },
        modifier = modifier.fillMaxWidth()
            .onPlaced { inPage = it.positionInParent().y }
            // On the whole order, which stays put, instead of the block, which moves with the finger: Compose drops a
            // move that leaves the finger on the same spot of what it touches
            .pointerInput(rowHeight, count, whole) {
                if (!whole) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val grab = down.position.y - glide.value
                    if (grab < 0f || grab > blockHeight) return@awaitEachGesture
                    val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    aim = place
                    dragTop = glide.value
                    dragged = true
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    dragTo(start.position.y - grab)
                    verticalDrag(start.id) { change ->
                        change.consume()
                        dragTo(change.position.y - grab)
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    val from = dragTop
                    scope.launch {
                        glide.snapTo(from)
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
        val top = if (dragged) dragTop else glide.value
        val covered = lerp(block.height, if (count == 0) block.height else height, cover)
        val ground = measurables[count + 2].measure(Constraints.fixed(constraints.maxWidth, covered))
        layout(constraints.maxWidth, height) {
            if (cover > 0f) ground.place(0, top.roundToInt(), zIndex = -1f)
            lines.forEachIndexed { i, placeable -> placeable.place(0, i * rowHeight + (room[i].value * block.height).roundToInt()) }
            end.place(0, count * rowHeight + block.height)
            block.place(0, top.roundToInt(), zIndex = 1f)
        }
    }
}

/** Another item of the order: its time (its place without one) and its title, quiet; a tap puts the entry there. */
@Composable
private fun OrderLine(item: PlanSlotItem, onTap: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.plan_put_here), role = Role.Button, onClick = onTap).padding(horizontal = 20.dp),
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
private fun EntryBlock(slot: PlanSlot, title: String, wholeText: String?, lifted: Boolean, onPlace: (Int) -> Unit, onMinutes: (Int) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val lift by animateFloatAsState(if (lifted) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "lift")
    val placed by animateFloatAsState(if (wholeText == null) 1f else 0f, label = "placed")
    val timed = slot.minutes > 0 && slot.start != null
    val time = if (timed) slot.start.orEmpty() else "${slot.place + 1}."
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
                title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = scheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis,
                // A screen reader moves it with actions instead of the finger
                modifier = if (wholeText != null) Modifier else Modifier.semantics {
                    stateDescription = time
                    customActions = buildList {
                        if (slot.place > 0) add(CustomAccessibilityAction(earlier) { onPlace(slot.place - 1); true })
                        if (slot.place < slot.others.size) add(CustomAccessibilityAction(later) { onPlace(slot.place + 1); true })
                    }
                }
            )
            AnimatedContent(wholeText, transitionSpec = { fadeIn(tween(180, delayMillis = 80)) togetherWith fadeOut(tween(80)) }, label = "duration") { text ->
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                    if (text == null) MinutesStepper(slot.minutes, onMinutes)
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
    // The round signs start where the title does, their room to tap reaches further
    Row(Modifier.offset(x = (-6).dp), verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.Outlined.Remove, stringResource(R.string.plan_shorter), enabled = minutes > 0) { step(false) }
        MinutesField(minutes, onMinutes)
        StepButton(Icons.Outlined.Add, stringResource(R.string.plan_longer), enabled = minutes < PLAN_MINUTES_MAX) { step(true) }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, enabled: Boolean, onStep: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    var ranOn by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, enabled) {
        if (pressed && enabled) {
            delay(420)
            while (true) {
                ranOn = true
                step()
                delay(110)
            }
        } else ranOn = false
    }
    // The button is smaller than what it takes to hit it
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .clickable(interaction, ripple(), enabled = enabled, role = Role.Button) { if (!ranOn) onStep() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(scheme.surface.copy(alpha = if (enabled) 0.85f else 0.4f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = scheme.onPrimaryContainer.copy(alpha = if (enabled) 1f else 0.4f))
        }
    }
}

/** The minutes as text that can be typed over: selected as soon as it is tapped, "ohne Dauer" for none. */
@Composable
private fun MinutesField(minutes: Int, onMinutes: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val label = stringResource(R.string.plan_duration_field)
    val style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontFeatureSettings = "tnum", color = scheme.onPrimaryContainer)
    fun fieldOf(value: Int) = (if (value > 0) value.toString() else "").let { TextFieldValue(it, TextRange(it.length)) }
    fun minutesOf(field: TextFieldValue) = field.text.toIntOrNull() ?: 0
    var focused by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(fieldOf(minutes)) }
    // What was typed, unless the buttons have set another duration since
    val shown = if (minutesOf(typed) == minutes) typed else fieldOf(minutes)
    LaunchedEffect(focused) { if (focused) typed = shown.copy(selection = TextRange(0, shown.text.length)) }
    val none = minutes == 0 && !focused
    Row(
        // The room around the number leads into it
        Modifier.heightIn(min = 44.dp).widthIn(min = 76.dp).pointerInput(Unit) { detectTapGestures { focus.requestFocus() } }.padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (none) Text(stringResource(R.string.plan_no_duration), style = style.copy(fontWeight = FontWeight.Medium), maxLines = 1)
        BasicTextField(
            value = shown,
            onValueChange = { next ->
                val value = (next.text.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0).coerceAtMost(PLAN_MINUTES_MAX)
                typed = if (next.text == fieldOf(value).text) next else fieldOf(value)
                if (value != minutes) onMinutes(value)
            },
            singleLine = true,
            textStyle = style.copy(fontWeight = FontWeight.Bold),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.width(IntrinsicSize.Min).widthIn(min = if (none) 0.dp else 10.dp).focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label }
        )
        if (!none) Text(" " + stringResource(R.string.plan_minutes_unit), style = style.copy(fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun timeStyle() = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")

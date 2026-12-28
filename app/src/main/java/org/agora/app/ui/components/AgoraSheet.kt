package org.agora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.agora.app.R
import org.agora.app.ui.theme.Agora

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** Closes a sheet with its slide-down animation before removing it (close button, finished actions). */
@OptIn(ExperimentalMaterial3Api::class)
class SheetController internal constructor(val state: SheetState, private val close: (after: () -> Unit) -> Unit) {
    /** The focus in the sheet, which is a window of its own: LocalFocusManager outside of it is the one of the page behind. */
    internal var focus: FocusManager? = null

    /** Ends writing in the sheet: its keyboard closes. */
    fun clearFocus() {
        focus?.clearFocus()
    }

    fun dismiss(after: () -> Unit = {}) = close(after)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSheetController(onDismiss: () -> Unit): SheetController {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    return remember(state) {
        SheetController(state) { after ->
            scope.launch { state.hide() }.invokeOnCompletion { after(); onDismiss() }
        }
    }
}

/**
 * The pull-up sheet itself: its shape and handle, where it ends under the bars and above the keyboard, and how it moves
 * with the finger. Everything in it comes from [content]: [AgoraSheet] puts its header, body and actions there, the
 * plan's entry its own pages. [room]: how that keeps clear of the keyboard and the navigation bar, by default with the
 * room they take themselves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetFrame(
    onDismiss: () -> Unit, controller: SheetController, modifier: Modifier = Modifier, room: (@Composable Modifier.() -> Modifier)? = null, content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = controller.state,
        shape = SheetShape,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            )
        },
        // Bottom only: a full sheet ends below the status bar instead of running under it with its content padded by the
        // part of the bar it covers. That padding changed while the sheet was dragged, and with it the height of sheets
        // about as tall as the screen, which then jumped back up or, dragged by the handle, swallowed every touch
        contentWindowInsets = { if (room == null) WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) else WindowInsets() },
        // statusBarsPadding reads the bar of the sheet's own window (WindowInsets.statusBars here would be the screen's).
        // The sheet is its own window: it has to ask for the high refresh rate itself while it is dragged, otherwise
        // adaptive-refresh phones drop to a low rate and the sheet stutters behind the finger. On the modifier, which
        // stays put while the sheet moves: Compose drops a move when the finger stays on the same spot of every node it
        // touches, which is what the nodes dragged along with the sheet see
        modifier = modifier.statusBarsPadding().highFrameRateWhileTouching()
    ) {
        val focus = LocalFocusManager.current
        SideEffect { controller.focus = focus }
        // Own layer: dragging only moves the already drawn content instead of redrawing it (and its blurred
        // soft shadows) in every frame
        val layer = Modifier.fillMaxWidth().graphicsLayer()
        Column(if (room == null) layer else layer.room(), content = content)
    }
}

/**
 * Pull-up sheet in the Agora style (replaces the PWA's centred modals on Android): drag handle, tinted icon tile,
 * heavy title with subtitle and a round close button, a scrolling body and actions pinned to the bottom.
 * [header] false: no header row at all, the content brings its own head (a booking's details).
 */
@Composable
fun AgoraSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    controller: SheetController = rememberSheetController(onDismiss),
    actions: (@Composable RowScope.() -> Unit)? = null,
    header: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    SheetFrame(onDismiss, controller, modifier) {
        if (header) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) IconTile(icon, iconTint, Modifier.padding(end = 12.dp), size = 42.dp)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = Agora.colors.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) Text(
                        subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
                    )
                }
                SheetCloseButton(controller, Modifier.padding(start = 8.dp))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = if (header) 16.dp else 6.dp, bottom = if (actions == null) 8.dp else 16.dp)
                .then(if (actions == null) Modifier.navigationBarsPadding() else Modifier),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        if (actions != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                Modifier.fillMaxWidth().background(Agora.colors.surfaceAlt).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

/** The round close button at the end of a sheet's head. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetCloseButton(controller: SheetController, modifier: Modifier = Modifier, onClick: () -> Unit = { controller.dismiss() }) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Agora.colors.surfaceAlt,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, stringResource(R.string.close), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Cancel + confirm buttons of a sheet footer, both half width. */
@Composable
fun RowScope.SheetActions(
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    enabled: Boolean = true,
    busy: Boolean = false,
    destructive: Boolean = false,
    confirmIcon: ImageVector? = null
) {
    SecondaryButton(onClick = onCancel, modifier = Modifier.weight(1f).height(46.dp)) { ButtonLabel(stringResource(R.string.cancel)) }
    PrimaryButton(onClick = onConfirm, enabled = enabled && !busy, danger = destructive, modifier = Modifier.weight(1f).height(46.dp)) {
        if (busy) ButtonProgress() else ButtonLabel(confirmLabel, confirmIcon)
    }
}

/** Yes/no question as a pull-up sheet (delete event, delete task, reset feed …). */
@Composable
fun ConfirmSheet(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    icon: ImageVector = if (destructive) Icons.Outlined.DeleteOutline else Icons.Outlined.HelpOutline
) {
    val controller = rememberSheetController(onDismiss)
    AgoraSheet(
        title = title,
        onDismiss = onDismiss,
        icon = icon,
        iconTint = if (destructive) Agora.colors.danger else MaterialTheme.colorScheme.primary,
        controller = controller,
        actions = {
            SheetActions(confirmLabel, onConfirm = { controller.dismiss(onConfirm) }, onCancel = { controller.dismiss() }, destructive = destructive)
        }
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Sheet with a single text input (e.g. rejection reason). */
@Composable
fun TextInputSheet(
    title: String,
    label: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    destructive: Boolean = false
) {
    val controller = rememberSheetController(onDismiss)
    var value by remember { mutableStateOf(initial) }
    AgoraSheet(
        title = title,
        onDismiss = onDismiss,
        subtitle = subtitle,
        icon = icon,
        iconTint = iconTint,
        controller = controller,
        actions = {
            SheetActions(confirmLabel, onConfirm = { controller.dismiss { onConfirm(value) } }, onCancel = { controller.dismiss() }, destructive = destructive)
        }
    ) {
        AgoraTextField(value, { value = it }, label = { Text(label) }, minLines = 3, modifier = Modifier.fillMaxWidth())
    }
}

/** Switch row on a tinted tile for sheet forms (standing order, accepting mentees …). */
@Composable
fun SheetToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, subtitle: String? = null, icon: ImageVector? = null) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = FieldShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) IconTile(icon, MaterialTheme.colorScheme.primary, Modifier.padding(end = 12.dp), size = 34.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AgoraSwitch(checked, onCheckedChange, Modifier.padding(start = 8.dp))
        }
    }
}

/** Picked attachments as removable rows (receipts). */
@Composable
fun SheetFileRow(name: String, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(FieldShape).background(Agora.colors.surfaceAlt).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.AttachFile, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
        androidx.compose.material3.IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Close, stringResource(R.string.delete), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

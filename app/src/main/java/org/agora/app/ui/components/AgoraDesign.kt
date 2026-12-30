package org.agora.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.agora.app.R
import org.agora.app.ui.settings.openInBrowser
import org.agora.app.ui.theme.Agora

// Building blocks that reproduce the PWA's look (assets/style.css) on top of Material 3.

/** Brand name in the cyan → emerald gradient (`.header-left h1`, `.login-brand h2`). */
@Composable
fun BrandName(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 27.sp,
    minFontSize: androidx.compose.ui.unit.TextUnit? = null
) {
    Text(
        text,
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // With [minFontSize] a long name gets smaller until it fits (the sidebar's narrow head), only then it is cut
        autoSize = minFontSize?.let { androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = it, maxFontSize = fontSize, stepSize = 0.5.sp) },
        style = TextStyle(brush = Agora.colors.brandGradient, fontSize = fontSize, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
    )
}

/** Page heading like "Termine & Events" (`.page-title`, weight 800). */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.headlineSmall, color = Agora.colors.heading, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** Small uppercase label ("OFFENER BETRAG", "TERMIN", "WO / ADRESSE"). */
@Composable
fun CapsLabel(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = FitLabel(MaterialTheme.typography.labelMedium.fontSize)
    )
}

/**
 * A label in one line keeps its [size] as long as it fits. Where it does not, with a large font or a long word, it gets
 * smaller instead of being cut, but stays readable. [widest]: labels that belong together go by the widest of them, in
 * pixels at the full size.
 */
internal data class FitLabel(val size: TextUnit, val widest: Int = 0) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var fitting = size
        // Once more with the smaller size: not everything follows it, the space between the letters does not
        repeat(2) {
            val laid = performLayout(constraints, text, fitting).multiParagraph
            val width = maxOf(laid.intrinsics.maxIntrinsicWidth, widest * (fitting.value / size.value), 1f)
            val fit = minOf(constraints.maxWidth / width, constraints.maxHeight / laid.height)
            if (fit >= 1f) return fitting
            fitting = (fitting.toPx() * fit * 0.99f).coerceAtLeast(minOf(10.dp.toPx(), size.toPx())).toSp()
        }
        return fitting
    }
}

/** How wide the widest of [labels] is, in pixels: those that belong together get smaller together ([FitLabel]). */
@Composable
internal fun widestOf(labels: List<String>, style: TextStyle): Int {
    val measurer = rememberTextMeasurer()
    return remember(measurer, labels, style) { labels.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0 }
}

/** Segmented pill tabs (`.pill-tabs`): grey track, white raised thumb. */
@Composable
fun PillTabs(options: List<Pair<String, ImageVector?>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp)
    val widest = widestOf(options.map { it.first }, style.copy(fontWeight = FontWeight.SemiBold))
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Agora.colors.tabTrack)
            .border(1.dp, Agora.colors.hairline, CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { i, (label, icon) ->
            val active = i == selected
            val color by animateColorAsState(if (active) Agora.colors.heading else MaterialTheme.colorScheme.onSurfaceVariant, label = "tab")
            Row(
                Modifier
                    .weight(1f)
                    .then(if (active) Modifier.softShadow(Agora.colors.shadow.copy(alpha = 0.12f), blur = 4.dp, shape = CircleShape, offsetY = 1.dp) else Modifier)
                    .clip(CircleShape)
                    .background(if (active) Agora.colors.tabThumb else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (icon != null) {
                    Icon(icon, null, Modifier.size(15.dp), tint = color)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    label, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = FitLabel(style.fontSize, widest),
                    style = style.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                )
            }
        }
    }
}

private val ButtonShape = RoundedCornerShape(12.dp)

/** `.btn-primary`: gradient, white bold text, soft shadow; `danger` makes it solid red (confirm delete). */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    shape: Shape = ButtonShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // No coloured light (web v3.1): a quiet neutral shadow under the button
    Box(
        modifier
            .defaultMinSize(minHeight = 42.dp)
            .scale(if (pressed) 0.97f else 1f)
            .alpha(if (enabled) 1f else 0.5f)
            .softShadow(Agora.colors.shadow.copy(alpha = if (enabled) 0.18f else 0f), blur = 8.dp, shape = shape, offsetY = 2.dp)
            .clip(shape)
            .then(if (danger) Modifier.background(Agora.colors.danger) else Modifier.background(Agora.colors.brandGradient))
            .clickable(interaction, androidx.compose.material3.ripple(color = Color.White), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(color = Color.White)) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
            }
        }
    }
}

enum class SecondaryStyle { Neutral, Danger, Success }

/** `.btn-secondary` / `.btn-danger`: flat surface with a thin border. */
@Composable
fun SecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: SecondaryStyle = SecondaryStyle.Neutral,
    shape: Shape = ButtonShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val (container, contentColor, border) = when (style) {
        SecondaryStyle.Neutral -> Triple(scheme.surface, Agora.colors.heading, scheme.outline)
        SecondaryStyle.Danger -> Triple(Agora.colors.danger.copy(alpha = 0.08f), Agora.colors.danger, Agora.colors.danger.copy(alpha = 0.3f))
        SecondaryStyle.Success -> Triple(Agora.colors.success.copy(alpha = 0.1f), Agora.colors.success, Agora.colors.success.copy(alpha = 0.35f))
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = container,
        contentColor = contentColor,
        border = BorderStroke(1.dp, border),
        interactionSource = interaction,
        modifier = modifier.defaultMinSize(minHeight = 40.dp).scale(if (pressed) 0.97f else 1f).alpha(if (enabled) 1f else 0.5f)
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(color = contentColor)) {
            Row(Modifier.padding(contentPadding), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

/** Label + optional leading icon for buttons, spaced like the PWA's `gap: 8px`. */
@Composable
fun ButtonLabel(text: String, icon: ImageVector? = null) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
    }
    // The line is only as high as its letters need, so a large font has room in a button of a fixed height
    val style = LocalTextStyle.current.copy(lineHeight = 1.25.em)
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style, autoSize = FitLabel(style.fontSize))
}

/**
 * Chip on top of a cover image, like the PWA's frosted badges (`.has-hero-image .event-detail-type-badge`):
 * translucent slate with a light rim; highlights in amber. (Compose can't blur what lies behind a view,
 * so this is the PWA's look without backdrop blur.)
 */
@Composable
fun GlassChip(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, highlight: Boolean = false) {
    val shape = CircleShape
    Row(
        modifier
            .softShadow(Color.Black.copy(alpha = 0.30f), blur = 8.dp, shape = shape, offsetY = 2.dp)
            .clip(shape)
            .background(if (highlight) Color(0xBFB45309) else Color(0xA60F172A))
            .border(1.dp, if (highlight) Color(0x80FDE047) else Color.White.copy(alpha = 0.3f), shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = if (highlight) Color(0xFFFEF08A) else Color.White
        if (icon != null) {
            Icon(icon, null, Modifier.size(13.dp), tint = if (highlight) color else Color(0xFF38BDF8))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text.uppercase(), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        )
    }
}

/** Markdown text sized like the PWA's rendered descriptions (h1 ≈ 1.15rem instead of Material's display size). */
@Composable
fun AgoraMarkdown(content: String, modifier: Modifier = Modifier) {
    val t = MaterialTheme.typography
    val heading = Agora.colors.heading
    val context = LocalContext.current
    val uriHandler = remember(context) { MarkdownUriHandler(context) }
    CompositionLocalProvider(LocalUriHandler provides uriHandler) {
        Markdown(
            content,
            modifier = modifier,
            typography = markdownTypography(
                h1 = t.titleLarge.copy(color = heading),
                h2 = t.titleMedium.copy(fontSize = 17.sp, color = heading),
                h3 = t.titleMedium.copy(color = heading),
                h4 = t.titleSmall.copy(color = heading),
                h5 = t.titleSmall.copy(color = heading),
                h6 = t.titleSmall.copy(color = heading),
                text = t.bodyLarge,
                paragraph = t.bodyLarge
            )
        )
    }
}

/**
 * Small markdown in one [color] (the AI's thoughts): headings, lists and links in the size of the text, links opened
 * as in [AgoraMarkdown].
 */
@Composable
fun AgoraSmallMarkdown(content: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val uriHandler = remember(context) { MarkdownUriHandler(context) }
    val strong = style.copy(fontWeight = FontWeight.SemiBold)
    val code = style.copy(fontFamily = FontFamily.Monospace)
    CompositionLocalProvider(LocalUriHandler provides uriHandler) {
        Markdown(
            content,
            colors = markdownColor(text = color),
            modifier = modifier,
            typography = markdownTypography(
                h1 = strong, h2 = strong, h3 = strong, h4 = strong, h5 = strong, h6 = strong,
                text = style, code = code, inlineCode = code, quote = style.copy(fontStyle = FontStyle.Italic),
                paragraph = style, ordered = style, bullet = style, list = style,
                link = style.copy(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
            )
        )
    }
}

/**
 * Links in markdown come from other members (event descriptions) or the AI: only web, mail and phone links open.
 * Other schemes (file:, content:, intent:, other apps' schemes) are ignored instead of being handed to other apps.
 */
private class MarkdownUriHandler(private val context: Context) : UriHandler {
    override fun openUri(uri: String) {
        val parsed = Uri.parse(uri.trim())
        when (parsed.scheme?.lowercase()) {
            "https", "http" -> runCatching { openInBrowser(context, parsed.toString()) }
            "mailto", "tel" -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, parsed)) }
        }
    }
}

/** Stretches a list item over the list's horizontal content padding (full-bleed cover image). */
fun Modifier.fullBleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = (horizontal * 2).roundToPx()
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-horizontal.roundToPx(), 0) }
}

/** Round frosted back button over a cover image. */
@Composable
fun GlassBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) =
    GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack, modifier)

/** Round frosted button floating over a cover image or the page. */
@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(40.dp)
            .softShadow(Agora.colors.shadow.copy(alpha = 0.22f), blur = 8.dp, shape = CircleShape, offsetY = 2.dp)
            .clip(CircleShape)
            .frosted(tint = frostSurface())
            .border(1.dp, Agora.colors.hairline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription, Modifier.size(21.dp), tint = Agora.colors.heading) }
}

/** Round gradient send button of the chat inputs (`.chat-send-btn`). */
@Composable
fun SendButton(enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .softShadow(Agora.colors.shadow.copy(alpha = if (enabled) 0.18f else 0f), blur = 10.dp, shape = CircleShape, offsetY = 3.dp)
            .clip(CircleShape)
            .background(Agora.colors.heroGradient)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.send), Modifier.size(22.dp), tint = Color.White) }
}

/** Pill-shaped search input (`.events-search-input`). */
@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = KeyboardActions(),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Agora.colors.surfaceAlt)
                    .border(1.dp, scheme.outlineVariant, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = FitLabel(MaterialTheme.typography.bodyLarge.fontSize))
                    inner()
                }
                if (value.isNotEmpty()) Icon(
                    Icons.Outlined.Close, stringResource(R.string.clear),
                    Modifier.size(20.dp).clip(CircleShape).clickable { onValueChange("") }, tint = scheme.onSurfaceVariant
                )
            }
        }
    )
}

/** Input colours of the PWA: light filled field, 14px radius, cyan focus ring. */
@Composable
fun agoraFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = Agora.colors.surfaceAlt,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    disabledContainerColor = Agora.colors.surfaceAlt,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedLeadingIconColor = MaterialTheme.colorScheme.primary
)

val FieldShape = RoundedCornerShape(14.dp)

/** [OutlinedTextField] in the PWA style; same parameters as the Material one. */
@Composable
fun AgoraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = FieldShape
) = OutlinedTextField(
    value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, readOnly = readOnly, textStyle = textStyle,
    label = label, placeholder = placeholder, leadingIcon = leadingIcon, trailingIcon = trailingIcon, prefix = prefix, suffix = suffix,
    supportingText = supportingText, isError = isError, visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
    keyboardActions = keyboardActions, singleLine = singleLine, maxLines = maxLines, minLines = minLines,
    interactionSource = interactionSource, shape = shape, colors = agoraFieldColors()
)

/** Toggle with the PWA's gradient-coloured "on" state. */
@Composable
fun AgoraSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) =
    Switch(
        checked, onCheckedChange, modifier, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = Color(0xFF0FB6A6),
            checkedThumbColor = Color.White,
            checkedBorderColor = Color.Transparent,
            uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant,
            uncheckedThumbColor = Color.White,
            uncheckedBorderColor = Color.Transparent
        )
    )

/** Rounded tinted icon tile used in detail rows (`.detail-info-icon`). */
@Composable
fun IconTile(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(size * 0.5f), tint = tint) }
}

/** Info tile with icon, caps label and value (event detail "TERMIN", "WO / ADRESSE"). */
@Composable
fun InfoTile(
    icon: ImageVector, tint: Color, label: String, value: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    grouped: Boolean = false, oneLine: Boolean = false, trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (grouped) Modifier else Modifier.clip(FieldShape).background(Agora.colors.surfaceAlt).border(1.dp, MaterialTheme.colorScheme.outlineVariant, FieldShape))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (grouped) 14.dp else 12.dp, vertical = if (grouped) 10.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tint)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            if (grouped) Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else CapsLabel(label)
            // One line that shrinks to fit on narrow phones (date and place of an event), ellipsis once even the smallest size is too wide
            if (oneLine) Text(value, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading, maxLines = 1, softWrap = false,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleSmall.fontSize, stepSize = 0.5.sp))
            else Text(value, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading)
        }
        trailing()
    }
}

/** Info rows that belong together (date and place of an event) in one softly tinted card with dividers. */
@Composable
fun InfoGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Agora.colors.surfaceAlt)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
        content = content
    )
}

/** Header of the main screens: logo + gradient app name, avatar on the right (`.app-header`). */
@Composable
fun AgoraHeader(appName: String, logo: @Composable () -> Unit, trailing: @Composable RowScope.() -> Unit) {
    // No own fill: the tab frame frosts it (Frost.kt), the page shows through softly
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        logo()
        // The box takes the free width; the text keeps its own width so the gradient spans just the name
        Box(Modifier.weight(1f).padding(start = 12.dp)) { BrandName(appName) }
        trailing()
    }
}

/** Top bar of sub pages: round back button like the PWA's modal close button, heavy title. */
@Composable
fun SubPageHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    // In place of the title's text, e.g. one that moves when it changes (the media library's folders)
    titleContent: (@Composable () -> Unit)? = null,
    // false: the header lies on a glass it shares with what stands under it (the media library's path) - two
    // glasses of their own showed a seam between them when pictures scrolled through underneath
    glass: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier
            .fillMaxWidth()
            // Glass over the content running on underneath (opaque page colour when the page has no source)
            .then(if (glass) Modifier.frosted() else Modifier)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), Modifier.size(21.dp), tint = Agora.colors.heading)
            }
        }
        if (leading != null) Box(Modifier.padding(start = 12.dp)) { leading() }
        Column(Modifier.weight(1f).padding(start = if (leading != null) 10.dp else 14.dp)) {
            if (titleContent != null) titleContent()
            else Text(title, style = MaterialTheme.typography.titleLarge, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        actions()
    }
}

/** Round icon button with surface background (PWA `.btn-icon`). */
@Composable
fun RoundIconButton(icon: ImageVector, contentDescription: String?, onClick: () -> Unit, tint: Color = Agora.colors.heading) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription, tint = tint) }
}

/** Dark rounded toast like the PWA's `.toast`. */
@Composable
fun AgoraSnackbar(data: SnackbarData) = Snackbar(
    data,
    shape = RoundedCornerShape(16.dp),
    containerColor = Color(0xFF2B2A28),
    contentColor = Color.White,
    actionColor = Color(0xFF63C0B4)
)

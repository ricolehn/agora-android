package org.agora.app.ui.components

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.agora.app.AppContainer
import org.agora.app.R
import org.agora.app.data.model.parseTypedAmount
import org.agora.app.util.Dates
import org.agora.app.util.Images
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * ViewModel factory with access to the app container - and to the page's extras: `createSavedStateHandle()` keeps what
 * has to be there again after the system closed the app.
 */
@Composable
inline fun <reified VM : ViewModel> containerViewModel(key: String? = null, crossinline create: CreationExtras.(AppContainer) -> VM): VM {
    val container = LocalContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}

/** Makes a read-only text field open a picker when tapped. */
@Composable
private fun clickInteraction(onClick: () -> Unit): MutableInteractionSource {
    val source = remember { MutableInteractionSource() }
    LaunchedEffect(source) {
        source.interactions.collect { if (it is PressInteraction.Release) onClick() }
    }
    return source
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    val locale = Dates.locale(LocalContext.current)
    AgoraTextField(
        value = Dates.parse(value)?.let { Dates.medium(it, locale) } ?: "",
        onValueChange = {},
        readOnly = true,
        enabled = enabled,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
        interactionSource = clickInteraction { if (enabled) open = true },
        modifier = modifier.fillMaxWidth()
    )
    if (open) {
        val initial = Dates.parse(value)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onValueChange(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } }
        ) { DatePicker(state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    AgoraTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Outlined.Schedule, null) },
        interactionSource = clickInteraction { open = true },
        modifier = modifier.fillMaxWidth()
    )
    if (open) {
        val parts = value.split(":")
        val state = rememberTimePickerState(parts.getOrNull(0)?.toIntOrNull() ?: 19, parts.getOrNull(1)?.toIntOrNull() ?: 0, is24Hour = true)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    onValueChange("%02d:%02d".format(state.hour, state.minute))
                    open = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { onValueChange(""); open = false }) { Text(stringResource(R.string.clear)) }
            },
            text = { TimePicker(state) }
        )
    }
}

/** Amount input; one that cannot be read unambiguously ("1.500": 1500 or 1.5?) is marked with how to write it. */
@Composable
fun AmountField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val unclear = value.isNotBlank() && parseTypedAmount(value) == null
    AgoraTextField(
        value = value,
        onValueChange = { input -> onValueChange(input.filter { it.isDigit() || it == ',' || it == '.' }) },
        label = { Text(label) },
        suffix = { Text("€") },
        supportingText = if (unclear) ({ Text(stringResource(R.string.amount_format_hint)) }) else null,
        isError = unclear,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(label: String, options: List<T>, selected: T, optionLabel: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        AgoraTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(optionLabel(option)) }, onClick = { onSelect(option); expanded = false })
            }
        }
    }
}

/** Picked file content (receipts, pictures). */
class PickedFile(val name: String, val mime: String, val bytes: ByteArray)

suspend fun readPickedFile(context: Context, uri: Uri): PickedFile? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "upload"
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        PickedFile(name, mime, bytes)
    }.getOrNull()
}

/** The pictures every device - and the AI assistant - can read. */
private val READ_EVERYWHERE = setOf("image/jpeg", "image/png", "image/webp")
/** A small picture goes to the server as it is. */
private const val SMALL_PICTURE = 500 * 1024
/** A photo of a receipt keeps its small print at this many pixels on its longer side (web: app/receipts.ts). */
private const val RECEIPT_SIDE = 4096

/**
 * A picked receipt as it goes to the server: a photo as a JPEG of a sensible size - phones store several megabytes, some
 * in a format that neither browsers nor the AI assistant can read -, a small picture and anything else as it is.
 */
suspend fun readReceipt(context: Context, uri: Uri): PickedFile? {
    val file = readPickedFile(context, uri) ?: return null
    if (!file.mime.startsWith("image/") || (file.mime in READ_EVERYWHERE && file.bytes.size < SMALL_PICTURE)) return file
    val jpeg = Images.jpeg(context, uri, RECEIPT_SIDE, quality = 78)
    return if (jpeg == null || (file.mime in READ_EVERYWHERE && jpeg.size >= file.bytes.size)) file
    else PickedFile(file.name.substringBeforeLast('.') + ".jpg", "image/jpeg", jpeg)
}

fun todayIso(): String = LocalDate.now().toString()

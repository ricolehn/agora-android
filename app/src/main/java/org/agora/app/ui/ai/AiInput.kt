package org.agora.app.ui.ai

import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.agora.app.R
import org.agora.app.data.AiFileLimits
import org.agora.app.ui.components.FitLabel
import org.agora.app.ui.components.SendButton
import org.agora.app.ui.components.widestOf
import org.agora.app.ui.theme.Agora
import java.io.File

/**
 * Where a question is written: one rounded field with the attached files above its text and the paperclip before it
 * ([limits]: which files the model reads, null - none, as on servers before DRAGON BONE CATACOMBS). The paperclip unfolds
 * what can be attached as a quiet row over the field; the keyboard stays as it is.
 */
@Composable
internal fun AiInput(vm: AiChatViewModel, limits: AiFileLimits?, busy: Boolean, modifier: Modifier = Modifier) {
    val files by vm.attachments.files.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(false) }
    val sources = fileSources(vm, limits) { choosing = false }
    BackHandler(choosing) { choosing = false }

    Column(modifier) {
        AnimatedVisibility(choosing && sources.size > 1, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val widest = widestOf(sources.map { it.label }, MaterialTheme.typography.labelLarge)
                sources.forEach { SourceButton(it, widest) }
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            QuestionField(vm.input, vm::type, Modifier.weight(1f), above = {
                // The row folds away with the files it had
                var last by remember { mutableStateOf(files) }
                if (files.isNotEmpty()) last = files
                AnimatedVisibility(files.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    AttachedFiles(last, vm.pictures, vm.attachments::remove, Modifier.padding(top = 8.dp))
                }
            }, before = if (sources.isEmpty()) null else ({
                IconButton(
                    onClick = { if (sources.size == 1) sources.single().open() else choosing = !choosing },
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    val tint by animateColorAsState(if (choosing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, label = "clip")
                    Icon(
                        Icons.Outlined.AttachFile,
                        stringResource(if (limits?.images != true) R.string.ai_attach_pdf else if (!limits.pdf) R.string.ai_attach_picture else R.string.ai_attach),
                        Modifier.size(22.dp), tint = tint
                    )
                }
            }))
            SendButton(enabled = (vm.input.isNotBlank() || files.isNotEmpty()) && !busy, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)) {
                choosing = false
                vm.send()
            }
        }
    }
}

/** A way to attach something: its picture, its name and what a tap opens. */
private class FileSource(val icon: ImageVector, val label: String, val open: () -> Unit)

/** What the paperclip offers: the camera (on devices with one), the gallery and PDFs, as far as the model reads them. */
@Composable
private fun fileSources(vm: AiChatViewModel, limits: AiFileLimits?, onOpen: () -> Unit): List<FileSource> {
    val context = LocalContext.current
    val resources = LocalResources.current
    val attachments = vm.attachments
    // A photo for the camera to write: the system may close the app meanwhile, its place is not forgotten
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        photo?.let(::File)?.let { if (taken) attachments.attachPhoto(it) else it.delete() }
        photo = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxOf(2, limits?.perQuestion ?: 2))) { attachments.attach(it, pdf = false) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { attachments.attach(it, pdf = true) }

    fun source(icon: ImageVector, label: Int, launch: (room: Int) -> Unit) = FileSource(icon, resources.getString(label)) {
        onOpen()
        val room = attachments.room()
        if (room > 0) try {
            launch(room)
        } catch (_: ActivityNotFoundException) {
            vm.say { it.getString(R.string.ai_no_app) }
        }
    }
    return buildList {
        if (limits?.images == true) {
            if (remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }) add(source(Icons.Outlined.PhotoCamera, R.string.ai_attach_camera) {
                val file = vm.copies.newFile(resources.getString(R.string.ai_photo_name) + ".jpg")
                photo = file.path
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.reports", file))
            })
            // The gallery takes no less than two at once; one too many is not attached
            add(source(Icons.Outlined.Image, R.string.ai_attach_gallery) { room ->
                gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly, maxOf(2, room), isOrderedSelection = true, defaultTab = PickVisualMedia.DefaultTab.PhotosTab))
            })
        }
        if (limits?.pdf == true) add(source(Icons.Outlined.Description, R.string.ai_attach_document) { documents.launch(arrayOf(AiAttachments.PDF)) })
    }
}

@Composable
private fun RowScope.SourceButton(source: FileSource, widest: Int) = Surface(
    onClick = source.open, shape = CircleShape, color = MaterialTheme.colorScheme.surface, contentColor = Agora.colors.heading,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.weight(1f, fill = false).widthIn(max = 200.dp)
) {
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 6.dp), Arrangement.Center, Alignment.CenterVertically) {
        Icon(source.icon, null, Modifier.size(18.dp), tint = aiColors().accent)
        val style = MaterialTheme.typography.labelLarge
        Text(source.label, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = FitLabel(style.fontSize, widest),
            modifier = Modifier.padding(start = 7.dp))
    }
}

/** The field in the look of the app's others: [above] its text what goes along with it, [before] it a button. */
@Composable
private fun QuestionField(value: String, onValueChange: (String) -> Unit, modifier: Modifier, above: @Composable () -> Unit, before: (@Composable () -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val container by animateColorAsState(if (focused) scheme.surface else Agora.colors.surfaceAlt, label = "container")
    val border by animateColorAsState(if (focused) scheme.primary else scheme.outline, label = "border")
    val shape = RoundedCornerShape(24.dp)
    // A question that comes back - it failed, or the phone was turned - goes on at its end
    var typed by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val text = if (typed.text == value) typed else TextFieldValue(value, TextRange(value.length))
    Column(modifier.clip(shape).background(container).border(if (focused) 2.dp else 1.dp, border, shape)) {
        above()
        Row(verticalAlignment = Alignment.Bottom) {
            before?.invoke()
            BasicTextField(
                text, { typed = it; if (it.text != value) onValueChange(it.text) }, Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface), cursorBrush = SolidColor(scheme.primary),
                maxLines = 6, interactionSource = interaction
            ) { inner ->
                Box(Modifier.padding(start = if (before == null) 16.dp else 0.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
                    if (value.isEmpty()) Text(stringResource(R.string.ai_input_placeholder), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            }
        }
    }
}

package org.agora.app.ui.ai

import android.content.ActivityNotFoundException
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.agora.app.R
import org.agora.app.data.AiFile
import org.agora.app.ui.components.fadeSides
import org.agora.app.ui.media.PdfViewer
import org.agora.app.ui.media.ReceiptViewer
import org.agora.app.ui.media.formatSize
import org.agora.app.ui.media.openInOtherApp
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates

// The pictures and PDFs of the chat (server DRAGON BONE CATACOMBS; web: features/ai/AiFiles.tsx): those attached to the
// question being written, above its text, and those of the messages.

/** A name without what the sign beside it says already. */
private fun pdfName(name: String) = name.replace(Regex("(?<=.)\\.pdf$", RegexOption.IGNORE_CASE), "")

/** The sign of a PDF, in the warm red PDFs have everywhere. */
@Composable
private fun PdfSign(size: Dp) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(if (dark) Color(0x2EF07869) else Color(0x1FDC4C3E)),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Outlined.Description, null, Modifier.size(20.dp), tint = if (dark) Color(0xFFF19A8C) else Color(0xFFC8402F)) }
}

/** The files that go along with the question being written, in one row (it scrolls when there are many). */
@Composable
internal fun AttachedFiles(files: List<AttachedFile>, pictures: AiPictures, onRemove: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    // The one just added comes into sight
    LaunchedEffect(scroll) {
        var before = 0
        snapshotFlow { scroll.maxValue }.collect { end ->
            if (end in (before + 1)..<Int.MAX_VALUE) scroll.animateScrollTo(end)
            before = end
        }
    }
    Row(modifier.fadeSides(scroll).horizontalScroll(scroll).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        files.forEach { file -> key(file.key) { AttachedTile(file, pictures) { onRemove(file.key) } } }
    }
}

/** A file above the text: pale, with a ring turning around its ✕, while it is on its way. */
@Composable
private fun AttachedTile(file: AttachedFile, pictures: AiPictures, onRemove: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(16.dp)
    val waiting = file.stored == null
    val strength by animateFloatAsState(if (waiting) 0.45f else 1f, label = "strength")
    Box(Modifier.height(56.dp).clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, Agora.colors.hairline, shape)) {
        if (file.isPdf) Row(
            Modifier.widthIn(max = 168.dp).height(56.dp).alpha(strength).padding(start = 8.dp, end = 30.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PdfSign(36.dp)
            Text(pdfName(file.name), style = MaterialTheme.typography.labelMedium, color = Agora.colors.heading, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
        } else AsyncImage(
            model = remember(file.picture, file.stored?.id) { file.picture ?: file.stored?.let { pictures.request(context, it) } },
            contentDescription = file.name, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).alpha(strength)
        )
        // Easy to hit: the corner around the small sign belongs to it
        Box(Modifier.align(Alignment.TopEnd).size(34.dp).clickable(role = Role.Button, onClick = onRemove), contentAlignment = Alignment.TopEnd) {
            if (waiting) CircularProgressIndicator(Modifier.padding(2.dp).size(26.dp), strokeWidth = 2.dp)
            Box(Modifier.padding(5.dp).size(20.dp).clip(CircleShape).background(Color(0x9E14100C)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, stringResource(R.string.ai_file_remove, file.name), Modifier.size(13.dp), tint = Color.White)
            }
        }
    }
}

/** The files of a question, above its words: the pictures side by side, the PDFs below them. */
@Composable
internal fun MessageFiles(files: List<AiFile>, pictures: AiPictures, onOpen: (AiFile) -> Unit) {
    val (pdfs, images) = files.partition { it.isPdf }
    if (images.isNotEmpty()) FlowRow(
        Modifier.widthIn(max = 320.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        images.forEach { key(it.id) { MessagePicture(it, if (images.size == 1) 200.dp else 100.dp, pictures) { onOpen(it) } } }
    }
    pdfs.forEach { key(it.id) { MessagePdf(it) { onOpen(it) } } }
}

/** A picture of a message: a square of its middle, a tap opens the whole picture. */
@Composable
private fun MessagePicture(file: AiFile, side: Dp, pictures: AiPictures, onOpen: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    var tries by remember { mutableIntStateOf(0) }
    key(tries) {
        var state by remember { mutableStateOf<AsyncImagePainter.State?>(null) }
        // Only a picture that takes its time says so: one that was just sent is there at once
        var slow by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(400)
            slow = true
        }
        val failed = state is AsyncImagePainter.State.Error
        Box(
            Modifier.size(side).clip(shape).background(Agora.colors.surfaceAlt).border(1.dp, Agora.colors.hairline, shape)
                .clickable(role = Role.Button) { if (failed) tries++ else onOpen() },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(remember { pictures.request(context, file) }, file.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onState = { state = it })
            when {
                failed -> Icon(Icons.Outlined.BrokenImage, stringResource(R.string.fee_retry), Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                slow && state !is AsyncImagePainter.State.Success -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
        }
    }
}

@Composable
private fun MessagePdf(file: AiFile, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.widthIn(max = 320.dp).clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, Agora.colors.hairline, shape)
            .clickable(role = Role.Button, onClick = onOpen).padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PdfSign(40.dp)
        Column(Modifier.padding(start = 10.dp).weight(1f, fill = false)) {
            Text(pdfName(file.name), style = MaterialTheme.typography.labelLarge, color = Agora.colors.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("PDF · " + formatSize(file.size, Dates.locale(LocalContext.current)), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** A file of a question full screen: the pictures of the question ([files]) side by side, or a PDF page by page. */
@Composable
internal fun AiFileViewer(file: AiFile, files: List<AiFile>, vm: AiChatViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    if (!file.isPdf) {
        val images = files.filter { !it.isPdf }
        ReceiptViewer(remember(images) { images.map { vm.pictures.request(context, it) } }, images.map { it.name }, images.indexOf(file), onClose)
        return
    }
    val scope = rememberCoroutineScope()
    PdfViewer(file.id, file.name, load = { vm.localCopy(file, it) }, onClose = onClose, onOpenElsewhere = {
        scope.launch {
            try {
                openInOtherApp(context, vm.localCopy(file), AiAttachments.PDF)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Said on the page: the viewer covers it
                vm.say(if (e is ActivityNotFoundException) { { it.getString(R.string.ai_no_app) } } else failure(e, R.string.ai_file_gone))
                onClose()
            }
        }
    })
}

package org.agora.app.ui.ai

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.buffer
import okio.source
import org.agora.app.AppContainer
import org.agora.app.R
import org.agora.app.data.AgoraRepository
import org.agora.app.data.AiFile
import org.agora.app.data.AiFileLimits
import org.agora.app.data.aiFileUrl
import org.agora.app.data.deleteAiFile
import org.agora.app.data.remote.ApiException
import org.agora.app.data.uploadAiFile
import org.agora.app.ui.components.knownErrorText
import org.agora.app.ui.media.formatSize
import org.agora.app.util.Images
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException

// The pictures and PDFs of the chat (server DRAGON BONE CATACOMBS; web: features/ai/files.ts).

/** A message for the snackbar, in the language of the screen that shows it. */
typealias AiNotice = (Resources) -> String

/** What went wrong: the app's own words for what every server answers alike, else the server's - or [fallback]. */
internal fun failure(e: Exception, @StringRes fallback: Int): AiNotice {
    val answer = (e as? ApiException)?.takeIf { it.status != 0 }
    val known = answer?.let(::knownErrorText)
    return { if (known != null) it.getString(known) else answer?.message?.takeIf(String::isNotBlank) ?: it.getString(fallback) }
}

/**
 * A file of the question being written: [size] once it is ready to go out, [picture] the JPEG that does (null: not ready
 * yet, or a file that came back) and [stored] what the server made of it - null while it is on its way there.
 */
class AttachedFile(val key: Int, val name: String, val isPdf: Boolean, val size: Long = 0, val picture: ByteArray? = null, val stored: AiFile? = null)

/**
 * The files of the question being written: one that is picked or photographed goes to the server right away and waits
 * there for its question (never sent, it goes after a day). A picture goes out as a JPEG of a sensible size, turned
 * the right way and without the place it was taken. [saved] keeps the files for a chat that the system closed
 * meanwhile, while the camera was open, say.
 */
class AiAttachments(
    private val c: AppContainer,
    context: Context,
    private val scope: CoroutineScope,
    private val pictures: AiPictures,
    private val saved: SavedStateHandle,
    private val say: (AiNotice) -> Unit
) {
    private val context = context.applicationContext
    private var keys = 0
    private val _files = MutableStateFlow(restored())
    val files = _files.asStateFlow()
    private val uploads = mutableMapOf<Int, Job>()
    /** One at a time: a photo takes much memory while it is open. */
    private val preparing = Mutex()

    private val limits: AiFileLimits? get() = c.store.data.value.ai.files

    /** A file has not reached the server yet: the question waits for it. */
    val onTheWay: Boolean get() = _files.value.any { it.stored == null }

    /** How many more files the question takes; with none left it says so. */
    fun room(): Int {
        val most = limits?.perQuestion ?: 0
        val room = (most - _files.value.size).coerceAtLeast(0)
        if (room == 0) sayFull(most)
        return room
    }

    private fun sayFull(most: Int) = say { it.getString(R.string.ai_files_too_many, most) }

    /** Attaches the picked pictures, or PDFs. */
    fun attach(uris: List<Uri>, pdf: Boolean) {
        val limits = limits ?: return
        val room = (limits.perQuestion - _files.value.size).coerceAtLeast(0)
        if (uris.size > room) sayFull(limits.perQuestion)
        uris.take(room).forEach { attach(it, pdf, limits) }
    }

    /** Attaches the [photo] the camera took; the app's copy of it goes once the picture is made. */
    fun attachPhoto(photo: File) {
        val limits = limits
        if (limits == null || photo.length() == 0L || room() == 0) photo.delete()
        else attach(Uri.fromFile(photo), pdf = false, limits, photo)
    }

    /** Why a file does not go along. */
    private class Refused(val notice: AiNotice) : Exception()

    private fun attach(uri: Uri, pdf: Boolean, limits: AiFileLimits, photo: File? = null) {
        val key = ++keys
        put(_files.value + AttachedFile(key, "", pdf))
        uploads[key] = scope.launch {
            try {
                val chosen = photo?.name ?: withContext(Dispatchers.IO) { nameOf(uri) }
                val name = if (pdf) chosen else chosen.substringBeforeLast('.') + ".jpg"
                change(AttachedFile(key, name, pdf))
                val most = if (pdf) limits.pdfBytes else limits.imageBytes
                val content = if (pdf) readPdf(uri, most) else preparing.withLock { Images.jpeg(context, uri, PICTURE_SIDE, PICTURE_QUALITY) }
                    ?: throw Refused { it.getString(R.string.ai_picture_unreadable, chosen) }
                photo?.delete()
                if (content == null || content.size > most) throw Refused { it.getString(R.string.ai_file_too_large, chosen, size(it, most)) }
                val picture = content.takeUnless { pdf }
                change(AttachedFile(key, name, pdf, content.size.toLong(), picture))
                if (_files.value.sumOf { it.size } > limits.totalBytes) throw Refused { it.getString(R.string.ai_files_too_large, size(it, limits.totalBytes)) }
                val stored = c.repo.uploadAiFile(name, if (pdf) PDF else "image/jpeg", content)
                if (picture != null) pictures.keep(stored.id, picture)
                change(AttachedFile(key, name, pdf, stored.size, picture, stored))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                put(_files.value.filter { it.key != key })
                say((e as? Refused)?.notice ?: failure(e, R.string.ai_file_failed))
            } finally {
                uploads.remove(key)
                photo?.delete()
            }
        }
    }

    /** Takes a file off the question again; the server forgets it, too. */
    fun remove(key: Int) {
        uploads.remove(key)?.cancel()
        val file = _files.value.find { it.key == key } ?: return
        put(_files.value - file)
        file.stored?.let { stored -> c.appScope.launch { c.repo.deleteAiFile(stored.id) } }
    }

    /** The question goes out with its files: the row above its text is empty again. */
    fun take(): List<AiFile> = _files.value.mapNotNull { it.stored }.also { put(emptyList()) }

    /** The question failed: its [files] are back, before those attached meanwhile - as far as there is room for them. */
    fun giveBack(files: List<AiFile>) {
        if (files.isEmpty()) return
        put(files.map(::waiting) + _files.value)
        _files.value.drop(maxOf(limits?.perQuestion ?: 0, files.size)).forEach { remove(it.key) }
    }

    /** The model turned out not to read a kind of file: the question goes on without those. */
    fun dropUnreadable() {
        val limits = limits
        _files.value.filterNot { if (it.isPdf) limits?.pdf == true else limits?.images == true }.forEach { remove(it.key) }
    }

    private fun waiting(stored: AiFile) = AttachedFile(++keys, stored.name, stored.isPdf, stored.size, stored = stored)

    private fun change(file: AttachedFile) = put(_files.value.map { if (it.key == file.key) file else it })

    private fun put(files: List<AttachedFile>) {
        _files.value = files
        saved[SAVED] = Json.encodeToString(files.mapNotNull { it.stored })
    }

    private fun restored(): List<AttachedFile> =
        saved.get<String>(SAVED)?.let { runCatching { Json.decodeFromString<List<AiFile>>(it) }.getOrNull() }.orEmpty().map(::waiting)

    private fun nameOf(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()

    /** The PDF at [uri]; null when it is larger than [most] bytes (it is not read to its end then). */
    private suspend fun readPdf(uri: Uri, most: Long): ByteArray? = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException()
        input.source().buffer().use { if (it.request(most + 1)) null else it.readByteArray() }
    }

    private fun size(resources: Resources, bytes: Long) = formatSize(bytes, resources.configuration.locales[0])

    companion object {
        const val PDF = "application/pdf"
        private const val SAVED = "files"
        /**
         * The AI services look at a picture with at most this many pixels on its longer side: a receipt stays readable
         * down to its small print, and a photo is sent within seconds.
         */
        private const val PICTURE_SIDE = 2576
        private const val PICTURE_QUALITY = 85
    }
}

/**
 * The pictures of the messages, the last ones seen in memory: nothing of a conversation stays on the device. One that
 * was just sent is there already, one of a stored conversation is fetched when it comes into sight.
 */
class AiPictures(private val repo: AgoraRepository) {
    private val kept = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?) = size > MOST
    }

    fun keep(id: String, picture: ByteArray) {
        synchronized(kept) { kept[id] = picture }
    }

    private suspend fun load(file: AiFile): ByteArray = synchronized(kept) { kept[file.id] }
        ?: ByteArrayOutputStream().also { repo.api.download(repo.aiFileUrl(file), it) }.toByteArray().also { keep(file.id, it) }

    /** What draws the picture [file], at whatever size it is shown. */
    fun request(context: Context, file: AiFile): ImageRequest = ImageRequest.Builder(context)
        .data(file)
        .memoryCacheKey(file.id)
        .fetcherFactory(Fetcher.Factory<AiFile> { data, options, _ ->
            Fetcher { SourceFetchResult(ImageSource(Buffer().write(load(data)), options.fileSystem), null, DataSource.MEMORY) }
        })
        .crossfade(true)
        .build()

    private companion object {
        const val MOST = 12
    }
}

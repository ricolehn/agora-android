package org.agora.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import org.agora.app.data.remote.AgoraApi
import org.agora.app.data.remote.ApiException
import java.io.File
import java.security.MessageDigest

/**
 * Files on this device for what works with files only: the server's as copies - a PDF shown page by page, anything
 * handed to another app -, and a photo the camera writes ([newFile]). They lie in the cache (its folder "media", which
 * the FileProvider hands out) for a day at most and go when the person signs out. [area]: a folder of its own there.
 */
class LocalCopies(context: Context, private val api: AgoraApi, area: String = "") {
    private val folder = File(context.applicationContext.cacheDir, "media").let { if (area.isEmpty()) it else File(it, area) }

    /** The copy of the file at [url], fetched once: [id] is another one when its content is, [name] what other apps show. */
    suspend fun of(id: String, name: String, size: Long?, url: HttpUrl, progress: (done: Long, total: Long) -> Unit = { _, _ -> }): File = withContext(Dispatchers.IO) {
        dropOld()
        val key = MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
        val own = File(folder, key)
        // No path of its own: neither folders nor "..", which would lead out of here
        val target = File(own, if (name.all { it == '.' || it.isWhitespace() }) "file" else name.replace('/', '_'))
        if (target.exists() && size != null && target.length() == size) return@withContext target
        own.mkdirs()
        val part = File(own, ".part")
        try {
            part.outputStream().use { api.download(url, it, progress) }
            if (!part.renameTo(target)) throw ApiException(0, "")
        } finally {
            part.delete()
        }
        target
    }

    /** A place for a file another app writes, named [name]. */
    fun newFile(name: String): File {
        dropOld()
        return File(File(folder, "new-${System.currentTimeMillis()}").apply { mkdirs() }, name)
    }

    /** Deletes them all. */
    fun clear() {
        folder.deleteRecursively()
    }

    private fun dropOld() {
        folder.mkdirs()
        val now = System.currentTimeMillis()
        folder.listFiles()?.forEach { if (now - it.lastModified() > DAY_MS) it.deleteRecursively() }
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}

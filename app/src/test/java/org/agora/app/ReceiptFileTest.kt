package org.agora.app

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.agora.app.ui.components.PickedFile
import org.agora.app.ui.components.readReceipt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/** Stands in for the gallery and the files of the phone: gives out what lies in the app's cache. */
class PickedFiles : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?) =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(uri.lastPathSegment)) }
    override fun getType(uri: Uri) = when (val ending = uri.lastPathSegment.orEmpty().substringAfterLast('.')) {
        "pdf" -> "application/pdf"
        "jpg" -> "image/jpeg"
        else -> "image/$ending"
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(context!!.cacheDir, uri.lastPathSegment!!), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
}

/** How a picked receipt goes to the server ([readReceipt]), so that browsers and the AI can read it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35])
class ReceiptFileTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()

    @Before
    fun files() {
        Robolectric.buildContentProvider(PickedFiles::class.java).create("receipts")
    }

    private fun pick(name: String): PickedFile = runBlocking { readReceipt(context, Uri.parse("content://receipts/$name"))!! }

    private fun file(name: String, bytes: ByteArray): ByteArray = bytes.also { File(context.cacheDir, name).writeBytes(it) }

    /** A picture as large as a photo: noise is hard to compress. */
    private fun photo(name: String, width: Int, height: Int, format: Bitmap.CompressFormat) = File(context.cacheDir, name).also { file ->
        val picture = createBitmap(width, height)
        picture.eraseColor(android.graphics.Color.WHITE)
        val noise = Random(1)
        picture.setPixels(IntArray(width * 400) { noise.nextInt() or (0xFF shl 24) }, 0, width, 0, 0, width, 400)
        file.outputStream().use { picture.compress(format, 95, it) }
        assertTrue(file.length() > 500 * 1024)
    }

    private fun size(picture: ByteArray) = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        .also { BitmapFactory.decodeByteArray(picture, 0, picture.size, it) }.let { it.outWidth to it.outHeight }

    @Test
    fun `a photo goes as a JPEG of a sensible size`() {
        val taken = photo("Bon.png", 4400, 1100, Bitmap.CompressFormat.PNG)
        val sent = pick("Bon.png")
        assertEquals("Bon.jpg" to "image/jpeg", sent.name to sent.mime)
        assertEquals(4096 to 1024, size(sent.bytes))
        assertTrue(sent.bytes.size < taken.length())
    }

    @Test
    fun `a photo taken upright stands upright`() {
        // Phones store it lying and note how to turn it
        ExifInterface(photo("Bon.jpg", 1600, 800, Bitmap.CompressFormat.JPEG)).run {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        assertEquals(800 to 1600, size(pick("Bon.jpg").bytes))
    }

    @Test
    fun `everything else stays as it is`() {
        val small = java.io.ByteArrayOutputStream().also { createBitmap(300, 200).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        listOf(
            "Klein.png" to small,
            "Rechnung.pdf" to "%PDF-1.4".toByteArray() + ByteArray(600 * 1024),
            // A format this phone cannot open: the server says so
            "Bon.heic" to ByteArray(600 * 1024) { 7 }
        ).forEach { (name, bytes) ->
            file(name, bytes)
            val sent = pick(name)
            assertEquals(name, sent.name)
            assertArrayEquals(bytes, sent.bytes)
        }
    }
}

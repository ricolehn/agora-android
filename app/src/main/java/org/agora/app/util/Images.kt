package org.agora.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Image preparation matching the PWA: centre crop at a fixed size, or the whole picture at a sensible one, as JPEG. */
object Images {

    // ImageDecoder (EXIF rotation, HEIF) with BitmapFactory as fallback for formats or environments it rejects
    private fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap? =
        (if (Build.VERSION.SDK_INT >= 28) runCatching { decodeModern(context, uri, maxSide) }.getOrNull() else null)
            ?: decodeLegacy(context, uri, maxSide)

    @androidx.annotation.RequiresApi(28)
    private fun decodeModern(context: Context, uri: Uri, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide * 2) {
                val scale = (maxSide * 2).toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

    private fun decodeLegacy(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide * 2) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        return upright(bitmap, runCatching { context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } }.getOrNull() ?: 0)
    }

    /** Phones store a photo as the sensor saw it and note how to turn it, which BitmapFactory leaves to the app. */
    private fun upright(bitmap: Bitmap, degrees: Int): Bitmap =
        if (degrees == 0) bitmap
        else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

    private fun Bitmap.toJpeg(quality: Int): ByteArray = ByteArrayOutputStream().use { out ->
        compress(Bitmap.CompressFormat.JPEG, quality, out)
        out.toByteArray()
    }

    /** Downscaled bitmap for the crop screen (longest side about [maxSide]). */
    suspend fun preview(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { decode(context, uri, maxSide / 2) }.getOrNull()
    }

    /**
     * Crops to [width]x[height] and encodes as JPEG. [region] is the part the user picked on the crop screen,
     * as fractions (0..1) of the image; without it the image is centre-cropped.
     */
    suspend fun cropJpeg(context: Context, uri: Uri, width: Int, height: Int, quality: Int, region: RectF? = null): ByteArray? = withContext(Dispatchers.Default) {
        runCatching {
            val source = decode(context, uri, maxOf(width, height)) ?: return@runCatching null
            val targetRatio = width.toFloat() / height
            val sourceRatio = source.width.toFloat() / source.height
            val crop = if (region != null) {
                Rect(
                    (region.left * source.width).toInt().coerceIn(0, source.width - 1),
                    (region.top * source.height).toInt().coerceIn(0, source.height - 1),
                    (region.right * source.width).toInt().coerceIn(1, source.width),
                    (region.bottom * source.height).toInt().coerceIn(1, source.height)
                )
            } else if (sourceRatio > targetRatio) {
                val w = (source.height * targetRatio).toInt()
                Rect((source.width - w) / 2, 0, (source.width + w) / 2, source.height)
            } else {
                val h = (source.width / targetRatio).toInt()
                Rect(0, (source.height - h) / 2, source.width, (source.height + h) / 2)
            }
            val output = drawn(source, crop, width, height)
            output.toJpeg(quality).also {
                source.recycle()
                output.recycle()
            }
        }.getOrNull()
    }

    /** [part] of [source] at the size [width]x[height], on white (JPEG knows nothing transparent). */
    private fun drawn(source: Bitmap, part: Rect?, width: Int, height: Int): Bitmap = createBitmap(width, height).also {
        Canvas(it).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, part, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    /**
     * The whole picture as a JPEG, turned the right way and made smaller until neither side is longer than [maxSide]
     * (never larger than it is) - without what the camera wrote into it, like the place it was taken. Null when it
     * cannot be opened.
     */
    suspend fun jpeg(context: Context, uri: Uri, maxSide: Int, quality: Int): ByteArray? = withContext(Dispatchers.Default) {
        runCatching {
            val source = decode(context, uri, maxSide / 2) ?: return@runCatching null
            val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
            val output = if (scale == 1f && !source.hasAlpha()) source
            else drawn(source, null, (source.width * scale).roundToInt().coerceAtLeast(1), (source.height * scale).roundToInt().coerceAtLeast(1))
            output.toJpeg(quality).also {
                output.recycle()
                source.recycle()
            }
        }.getOrNull()
    }

    suspend fun profilePicture(context: Context, uri: Uri, region: RectF? = null) = cropJpeg(context, uri, 256, 256, 85, region)
    suspend fun eventCover(context: Context, uri: Uri, region: RectF? = null) = cropJpeg(context, uri, 1280, 720, 82, region)
}

package com.roihan.depthclock.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

class ImageStorage(context: Context) {

    private val appContext = context.applicationContext

    private val backgroundFile: File
        get() = File(appContext.filesDir, BACKGROUND_FILENAME)

    private val cutoutFile: File
        get() = File(appContext.filesDir, CUTOUT_FILENAME)

    fun hasBackgroundFile(): Boolean = backgroundFile.exists() && backgroundFile.length() > 0L

    fun hasCutoutFile(): Boolean = cutoutFile.exists() && cutoutFile.length() > 0L

    fun saveBackgroundFromUri(uri: Uri): Boolean =
        importImageToInternalFile(uri = uri, target = backgroundFile, maxEdgePx = MAX_STORED_EDGE_PX)

    fun saveCutoutFromUri(uri: Uri): Boolean =
        importImageToInternalFile(uri = uri, target = cutoutFile, maxEdgePx = MAX_STORED_EDGE_PX)

    fun clearBackground() {
        backgroundFile.delete()
    }

    fun clearCutout() {
        cutoutFile.delete()
    }

    fun loadBackgroundBitmap(maxEdgePx: Int = MAX_STORED_EDGE_PX): Bitmap? =
        decodeFileScaled(backgroundFile, maxEdgePx)

    fun loadCutoutBitmap(maxEdgePx: Int = MAX_STORED_EDGE_PX): Bitmap? =
        decodeFileScaled(cutoutFile, maxEdgePx)

    private fun importImageToInternalFile(uri: Uri, target: File, maxEdgePx: Int): Boolean {
        val resolver = appContext.contentResolver

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOk = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            bounds.outWidth > 0 && bounds.outHeight > 0
        }.getOrDefault(false)

        if (!boundsOk) return false

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val rawBitmap = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        }.getOrNull() ?: return false

        val oriented = applyExifOrientation(rawBitmap, orientation)
        if (oriented !== rawBitmap) {
            rawBitmap.recycle()
        }

        val finalBitmap = scaleDownIfNeeded(oriented, maxEdgePx)
        if (finalBitmap !== oriented) {
            oriented.recycle()
        }

        val tempFile = File(target.parentFile, "${target.name}.tmp")
        return try {
            FileOutputStream(tempFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
            if (target.exists()) {
                target.delete()
            }
            tempFile.renameTo(target)
        } catch (_: Exception) {
            tempFile.delete()
            false
        } finally {
            finalBitmap.recycle()
        }
    }

    private fun decodeFileScaled(file: File, maxEdgePx: Int): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdgePx) return bitmap
        val ratio = maxEdgePx.toFloat() / longest.toFloat()
        val dstW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val dstH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
    }

    companion object {
        private const val BACKGROUND_FILENAME = "wallpaper_background.png"
        private const val CUTOUT_FILENAME = "wallpaper_cutout.png"
        const val MAX_STORED_EDGE_PX = 2400

        fun computeInSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
            var sampleSize = 1
            val longest = max(width, height)
            while (longest / (sampleSize * 2) >= maxEdgePx) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}

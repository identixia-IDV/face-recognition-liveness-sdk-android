package com.identixia.facesdk.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bitmap plumbing around the SDK.
 *
 * `FaceFullSDK.Frame.fromBitmap` uploads the bitmap at its own size, so every `FaceHit.bounds`
 * comes back in the coordinates of the bitmap that was handed in. Everything here keeps that
 * true: decode once, at a known size, and crop from the same bitmap the SDK saw.
 */
object ImageUtils {

    /** Long side the kit decodes stills to. Big enough for accuracy, small enough to stay quick. */
    const val STILL_MAX_SIDE = 1280

    /** Long side for live camera frames, where latency matters more than pixels. */
    const val PREVIEW_MAX_SIDE = 640

    /** Decodes a picked photo upright (honoring EXIF) with its long side at most [maxSide]. */
    fun decodeUri(context: Context, uri: Uri, maxSide: Int = STILL_MAX_SIDE): Bitmap? {
        val cr = context.contentResolver
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null

            val orientation = runCatching {
                cr.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            scaleDown(applyExif(raw, orientation), maxSide)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun decodeBytes(bytes: ByteArray, maxSide: Int = STILL_MAX_SIDE): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.let { scaleDown(it, maxSide) }
    }.getOrNull()

    private fun applyExif(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    fun scaleDown(src: Bitmap, maxSide: Int): Bitmap {
        val longSide = max(src.width, src.height)
        if (longSide <= maxSide) return src
        val s = maxSide.toFloat() / longSide
        return Bitmap.createScaledBitmap(
            src,
            max(1, (src.width * s).roundToInt()),
            max(1, (src.height * s).roundToInt()),
            true,
        )
    }

    /** The face box plus [paddingFraction] of its shorter side, clamped to the image. */
    fun cropFace(src: Bitmap, box: Rect, paddingFraction: Float = 0.18f): Bitmap? {
        val w = box.width()
        val h = box.height()
        if (w <= 1 || h <= 1) return null
        val pad = max(4, (min(w, h) * paddingFraction).toInt())
        val left = max(0, box.left - pad)
        val top = max(0, box.top - pad)
        val right = min(src.width, box.right + pad)
        val bottom = min(src.height, box.bottom + pad)
        if (right - left <= 1 || bottom - top <= 1) return null
        return runCatching { Bitmap.createBitmap(src, left, top, right - left, bottom - top) }.getOrNull()
    }

    /** A square crop centred on the face, for avatar tiles. */
    fun squareAround(src: Bitmap, box: Rect, scale: Float = 1.7f): Bitmap {
        val side = min(
            (max(box.width(), box.height()) * scale).roundToInt(),
            min(src.width, src.height),
        )
        if (side <= 1) return src
        val left = (box.centerX() - side / 2).coerceIn(0, src.width - side)
        val top = (box.centerY() - side / 2).coerceIn(0, src.height - side)
        return runCatching { Bitmap.createBitmap(src, left, top, side, side) }.getOrDefault(src)
    }

    /** An ARGB_8888 copy. The SDK reads pixels directly, so hardware bitmaps must be copied first. */
    fun toArgb(src: Bitmap): Bitmap {
        if (src.config == Bitmap.Config.ARGB_8888) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, null)
        return out
    }

    fun jpeg(bitmap: Bitmap, quality: Int = 92): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    fun png(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val s = c.getString(0)
                        if (!s.isNullOrBlank()) return s
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "photo"
    }

    fun stripExtension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    /** Image URIs under a tree from [OpenDocumentTree], non-recursive. */
    fun listImagesInTree(context: Context, treeUri: Uri): List<Uri> {
        val cr = context.contentResolver
        val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            android.provider.DocumentsContract.getTreeDocumentId(treeUri),
        )
        val out = ArrayList<Uri>()
        runCatching {
            cr.query(
                children,
                arrayOf(
                    android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                    android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
                null,
                null,
                null,
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeIdx = c.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (c.moveToNext()) {
                    val mime = c.getString(mimeIdx) ?: continue
                    if (!mime.startsWith("image/")) continue
                    out += android.provider.DocumentsContract.buildDocumentUriUsingTree(
                        treeUri,
                        c.getString(idIdx),
                    )
                }
            }
        }
        return out
    }
}

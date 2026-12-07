package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ImagePreprocessor {

    /**
     * Crops a rotated camera bitmap to match the viewfinder cutout inside a FILL_CENTER PreviewView,
     * keeping a tiny safety margin so boundary symbols are never clipped.
     */
    fun cropToViewfinder(
        bitmap: Bitmap,
        viewWidth: Float,
        viewHeight: Float,
        frameLeft: Float,
        frameTop: Float,
        frameWidth: Float,
        frameHeight: Float,
        marginFraction: Float = 0.04f
    ): Bitmap {
        if (viewWidth <= 0f || viewHeight <= 0f || frameWidth <= 0f || frameHeight <= 0f) {
            return bitmap
        }

        val bmpW = bitmap.width.toFloat()
        val bmpH = bitmap.height.toFloat()

        // PreviewView FILL_CENTER scales the image uniformly so both dimensions >= view dimensions
        val scale = max(viewWidth / bmpW, viewHeight / bmpH)
        val scaledW = bmpW * scale
        val scaledH = bmpH * scale
        val offsetX = (scaledW - viewWidth) / 2f
        val offsetY = (scaledH - viewHeight) / 2f

        val padX = frameWidth * marginFraction
        val padY = frameHeight * marginFraction

        val leftPx = ((frameLeft - padX + offsetX) / scale).roundToInt().coerceIn(0, bitmap.width - 1)
        val topPx = ((frameTop - padY + offsetY) / scale).roundToInt().coerceIn(0, bitmap.height - 1)
        val rightPx = ((frameLeft + frameWidth + padX + offsetX) / scale).roundToInt().coerceIn(leftPx + 1, bitmap.width)
        val bottomPx = ((frameTop + frameHeight + padY + offsetY) / scale).roundToInt().coerceIn(topPx + 1, bitmap.height)

        val cropW = (rightPx - leftPx).coerceAtLeast(1)
        val cropH = (bottomPx - topPx).coerceAtLeast(1)

        if (cropW < 32 || cropH < 32) return bitmap
        return Bitmap.createBitmap(bitmap, leftPx, topPx, cropW, cropH)
    }

    /**
     * Applies a gentle document-clarity filter (contrast boost + brightness lift + crisp ink tone)
     * that significantly improves handwritten & printed math/physics/chemistry OCR accuracy.
     */
    fun enhanceForOcr(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(
            source.width,
            source.height,
            source.config ?: Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Slight desaturation helps colored pen/highlighters separate cleanly from paper
        val satMatrix = ColorMatrix().apply { setSaturation(0.35f) }

        // Contrast & brightness calibration: new = 1.26 * old - 18
        val contrast = 1.26f
        val translate = (-0.5f * contrast + 0.5f) * 255f + 10f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )

        satMatrix.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(satMatrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    /**
     * Decodes a gallery URI into an upright, mutable ARGB_8888 Bitmap with safe stream handling
     * and EXIF orientation correction.
     */
    fun decodeUriWithOrientation(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
        return try {
            val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.isMutableRequired = true
                    val w = info.size.width
                    val h = info.size.height
                    if (w > maxDim || h > maxDim) {
                        val ratio = min(maxDim.toFloat() / w, maxDim.toFloat() / h)
                        decoder.setTargetSize(
                            (w * ratio).roundToInt().coerceAtLeast(1),
                            (h * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                } ?: return null

                val rotation = context.contentResolver.openInputStream(uri)?.use { exifStream ->
                    when (ExifInterface(exifStream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f

                if (rotation != 0f) {
                    val matrix = Matrix().apply { postRotate(rotation) }
                    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                } else {
                    raw
                }
            }
            decoded
        } catch (_: Exception) {
            null
        }
    }
}

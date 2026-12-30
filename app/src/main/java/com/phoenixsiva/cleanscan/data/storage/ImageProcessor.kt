package com.phoenixsiva.cleanscan.data.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

enum class ScanFilter(val storageKey: String) {
    ORIGINAL("original"),
    BW("bw"),
    ENHANCED("enhanced");

    fun toColorMatrix(): ColorMatrix? = when (this) {
        ORIGINAL -> null
        BW -> {
            val saturation = ColorMatrix().apply { setSaturation(0f) }
            val contrast = 1.45f
            val translate = (-0.5f * contrast + 0.5f) * 255f + 16f
            val tone = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            saturation.apply { postConcat(tone) }
        }
        ENHANCED -> {
            val saturation = ColorMatrix().apply { setSaturation(1.18f) }
            val contrast = 1.24f
            val translate = (-0.5f * contrast + 0.5f) * 255f + 10f
            val tone = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            saturation.apply { postConcat(tone) }
        }
    }
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class CropPoints(
    val topLeft: NormalizedPoint = NormalizedPoint(0f, 0f),
    val topRight: NormalizedPoint = NormalizedPoint(1f, 0f),
    val bottomRight: NormalizedPoint = NormalizedPoint(1f, 1f),
    val bottomLeft: NormalizedPoint = NormalizedPoint(0f, 1f)
) {
    fun asList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun withCorner(index: Int, point: NormalizedPoint): CropPoints {
        val clamped = NormalizedPoint(
            x = point.x.coerceIn(0f, 1f),
            y = point.y.coerceIn(0f, 1f)
        )
        return when (index) {
            0 -> copy(topLeft = clamped)
            1 -> copy(topRight = clamped)
            2 -> copy(bottomRight = clamped)
            3 -> copy(bottomLeft = clamped)
            else -> this
        }
    }

    fun isFullFrame(tolerance: Float = 0.005f): Boolean {
        return abs(topLeft.x) <= tolerance &&
            abs(topLeft.y) <= tolerance &&
            abs(topRight.x - 1f) <= tolerance &&
            abs(topRight.y) <= tolerance &&
            abs(bottomRight.x - 1f) <= tolerance &&
            abs(bottomRight.y - 1f) <= tolerance &&
            abs(bottomLeft.x) <= tolerance &&
            abs(bottomLeft.y - 1f) <= tolerance
    }

    fun toJson(): String {
        return asList().joinToString(prefix = "[", postfix = "]") { p ->
            String.format(Locale.US, "[%.4f,%.4f]", p.x, p.y)
        }
    }

    companion object {
        fun fullFrame(): CropPoints = CropPoints()
    }
}

object ImageProcessor {

    fun decodeSampledBitmap(path: String, maxDimension: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, decodeOptions) ?: return null

        val exifRotation = readExifRotationDegrees(path)
        val rotated = if (exifRotation != 0) {
            val matrix = Matrix().apply { postRotate(exifRotation.toFloat()) }
            val result = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (result !== decoded) decoded.recycle()
            result
        } else {
            decoded
        }

        val currentMax = max(rotated.width, rotated.height)
        return if (currentMax > maxDimension && maxDimension > 0) {
            val scale = maxDimension.toFloat() / currentMax.toFloat()
            val targetW = (rotated.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (rotated.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
            if (scaled !== rotated) rotated.recycle()
            scaled
        } else {
            rotated
        }
    }

    fun rotateBitmap(source: Bitmap, rotationDeg: Int): Bitmap {
        val normalized = ((rotationDeg % 360) + 360) % 360
        if (normalized == 0) return source
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun applyCropAndFilter(
        source: Bitmap,
        cropPoints: CropPoints,
        filter: ScanFilter,
        maxOutputDimension: Int = 2200
    ): Bitmap {
        val cropped = if (cropPoints.isFullFrame()) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            warpPerspective(source, cropPoints, maxOutputDimension)
        }

        val colorMatrix = filter.toColorMatrix() ?: return cropped
        val filtered = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(filtered)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        cropped.recycle()
        return filtered
    }

    private fun warpPerspective(
        source: Bitmap,
        cropPoints: CropPoints,
        maxOutputDimension: Int
    ): Bitmap {
        val srcW = source.width.toFloat()
        val srcH = source.height.toFloat()

        val tlX = cropPoints.topLeft.x * srcW
        val tlY = cropPoints.topLeft.y * srcH
        val trX = cropPoints.topRight.x * srcW
        val trY = cropPoints.topRight.y * srcH
        val brX = cropPoints.bottomRight.x * srcW
        val brY = cropPoints.bottomRight.y * srcH
        val blX = cropPoints.bottomLeft.x * srcW
        val blY = cropPoints.bottomLeft.y * srcH

        val topWidth = hypot(trX - tlX, trY - tlY)
        val bottomWidth = hypot(brX - blX, brY - blY)
        val leftHeight = hypot(blX - tlX, blY - tlY)
        val rightHeight = hypot(brX - trX, brY - trY)

        var outW = max(topWidth, bottomWidth).roundToInt().coerceAtLeast(64)
        var outH = max(leftHeight, rightHeight).roundToInt().coerceAtLeast(64)

        val maxSide = max(outW, outH)
        if (maxSide > maxOutputDimension) {
            val scale = maxOutputDimension.toFloat() / maxSide.toFloat()
            outW = (outW * scale).roundToInt().coerceAtLeast(64)
            outH = (outH * scale).roundToInt().coerceAtLeast(64)
        }

        val srcPoly = floatArrayOf(
            tlX, tlY,
            trX, trY,
            brX, brY,
            blX, blY
        )
        val dstPoly = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val success = matrix.setPolyToPoly(srcPoly, 0, dstPoly, 0, 4)
        if (!success) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    fun saveJpeg(bitmap: Bitmap, outputFile: File, quality: Int = 90) {
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), stream)
            stream.flush()
        }
    }

    private fun readExifRotationDegrees(path: String): Int {
        return runCatching {
            val exif = ExifInterface(path)
            when (
                exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            ) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        val maxSide = max(width, height)
        if (maxSide > maxDimension && maxDimension > 0) {
            val halfMax = maxSide / 2
            while ((halfMax / inSampleSize) >= maxDimension) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}

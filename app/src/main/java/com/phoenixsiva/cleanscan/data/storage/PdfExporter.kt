package com.phoenixsiva.cleanscan.data.storage

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.min

enum class PdfPageSize(
    val widthPt: Int,
    val heightPt: Int
) {
    A4(widthPt = 595, heightPt = 842),
    LETTER(widthPt = 612, heightPt = 792),
    FIT_IMAGE(widthPt = 0, heightPt = 0)
}

enum class PdfQuality(
    val maxBitmapDimension: Int,
    val jpegQuality: Int
) {
    STANDARD(maxBitmapDimension = 1800, jpegQuality = 85),
    COMPACT(maxBitmapDimension = 1200, jpegQuality = 65)
}

object PdfExporter {

    private const val STANDARD_MARGIN_PT = 24f

    fun exportToCache(
        context: Context,
        documentName: String,
        pages: List<PageEntity>,
        pageSize: PdfPageSize,
        quality: PdfQuality
    ): File {
        val outputFile = ScanStorage.exportPdfFile(context, documentName)
        FileOutputStream(outputFile).use { stream ->
            writePdf(
                pages = pages,
                pageSize = pageSize,
                quality = quality,
                outputStream = stream
            )
        }
        return outputFile
    }

    fun writePdf(
        pages: List<PageEntity>,
        pageSize: PdfPageSize,
        quality: PdfQuality,
        outputStream: OutputStream
    ): Int {
        require(pages.isNotEmpty()) { "Cannot export a PDF with no pages." }

        val pdfDocument = PdfDocument()
        var writtenPages = 0
        try {
            pages.forEachIndexed { index, page ->
                val imagePath = page.processedPath?.takeIf { File(it).exists() } ?: page.originalPath
                val decoded = ImageProcessor.decodeSampledBitmap(
                    path = imagePath,
                    maxDimension = quality.maxBitmapDimension
                ) ?: return@forEachIndexed

                val bitmap = recompressIfCompact(decoded, quality)
                if (bitmap !== decoded) decoded.recycle()

                try {
                    val (pageW, pageH, dstRect) = computePageLayout(
                        bitmapWidth = bitmap.width,
                        bitmapHeight = bitmap.height,
                        pageSize = pageSize
                    )
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, index + 1).create()
                    val pdfPage = pdfDocument.startPage(pageInfo)
                    pdfPage.canvas.drawColor(Color.WHITE)
                    pdfPage.canvas.drawBitmap(bitmap, null, dstRect, null)
                    pdfDocument.finishPage(pdfPage)
                    writtenPages++
                } finally {
                    bitmap.recycle()
                }
            }

            check(writtenPages > 0) { "No readable page images were found for PDF export." }
            pdfDocument.writeTo(outputStream)
            outputStream.flush()
            return writtenPages
        } finally {
            pdfDocument.close()
        }
    }

    fun createShareIntent(
        context: Context,
        pdfFile: File,
        documentName: String
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, documentName)
            putExtra(Intent.EXTRA_TITLE, pdfFile.name)
            clipData = ClipData.newRawUri(documentName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun computePageLayout(
        bitmapWidth: Int,
        bitmapHeight: Int,
        pageSize: PdfPageSize
    ): Triple<Int, Int, RectF> {
        if (pageSize == PdfPageSize.FIT_IMAGE) {
            return Triple(
                bitmapWidth,
                bitmapHeight,
                RectF(0f, 0f, bitmapWidth.toFloat(), bitmapHeight.toFloat())
            )
        }

        val isLandscape = bitmapWidth > bitmapHeight
        val pageW = if (isLandscape) pageSize.heightPt else pageSize.widthPt
        val pageH = if (isLandscape) pageSize.widthPt else pageSize.heightPt

        val availW = pageW - STANDARD_MARGIN_PT * 2f
        val availH = pageH - STANDARD_MARGIN_PT * 2f
        val scale = min(availW / bitmapWidth.toFloat(), availH / bitmapHeight.toFloat())
        val drawW = bitmapWidth * scale
        val drawH = bitmapHeight * scale
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f

        return Triple(pageW, pageH, RectF(left, top, left + drawW, top + drawH))
    }

    private fun recompressIfCompact(bitmap: Bitmap, quality: PdfQuality): Bitmap {
        if (quality == PdfQuality.STANDARD) return bitmap
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, baos)
        val bytes = baos.toByteArray()
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: bitmap
    }
}

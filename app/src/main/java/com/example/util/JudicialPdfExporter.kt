package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withTranslation
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object JudicialPdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 48f
    private const val HEADER_TOP = 38f
    private const val CONTENT_TOP = 92f
    private const val CONTENT_BOTTOM = 785f
    private const val FOOTER_Y = 816f

    suspend fun exportToPdfAndShare(
        context: Context,
        fileNumber: String,
        caseTypeLabel: String,
        content: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val serifFont = ResourcesCompat.getFont(context, R.font.noto_serif_ethiopic)
                ?: Typeface.SERIF
            val sansFont = ResourcesCompat.getFont(context, R.font.noto_sans_ethiopic)
                ?: Typeface.SANS_SERIF

            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(24, 32, 42)
                textSize = 11f
                typeface = serifFont
            }

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(16, 32, 47)
                textSize = 12f
                typeface = Typeface.create(serifFont, Typeface.BOLD)
            }

            val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(158, 116, 30)
                textSize = 9.5f
                typeface = sansFont
            }

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(90, 98, 110)
                textSize = 8.5f
                typeface = sansFont
            }

            val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(20, 16, 32, 47)
                textSize = 24f
                typeface = Typeface.create(serifFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(158, 116, 30)
                strokeWidth = 1.2f
            }

            val contentWidth = (PAGE_WIDTH - MARGIN_H * 2).toInt()
            val fullLayout = StaticLayout.Builder.obtain(
                content.ifBlank { "ባዶ ሰነድ" },
                0,
                content.ifBlank { "ባዶ ሰነድ" }.length,
                bodyPaint,
                contentWidth
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.18f)
                .setIncludePad(false)
                .build()

            val usableHeight = CONTENT_BOTTOM - CONTENT_TOP
            val pageLineRanges = mutableListOf<Pair<Int, Int>>()
            var startLine = 0
            while (startLine < fullLayout.lineCount) {
                val startTop = fullLayout.getLineTop(startLine)
                var endLine = startLine
                while (endLine < fullLayout.lineCount) {
                    val lineBottom = fullLayout.getLineBottom(endLine)
                    if (lineBottom - startTop <= usableHeight || endLine == startLine) {
                        endLine++
                    } else {
                        break
                    }
                }
                pageLineRanges.add(startLine to endLine)
                startLine = endLine
            }
            if (pageLineRanges.isEmpty()) {
                pageLineRanges.add(0 to 0)
            }

            val document = PdfDocument()
            val totalPages = pageLineRanges.size

            pageLineRanges.forEachIndexed { pageIndex, (lineStart, lineEnd) ->
                val pageInfo = PdfDocument.PageInfo.Builder(
                    PAGE_WIDTH,
                    PAGE_HEIGHT,
                    pageIndex + 1
                ).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                // Official Court Header
                canvas.drawText("የሐረሪ ክልል ከፍተኛ ፍርድ ቤት", MARGIN_H, HEADER_TOP, headerPaint)
                val metaLabel = buildString {
                    append(caseTypeLabel)
                    if (fileNumber.isNotBlank()) append(" | የመ/ቁ: $fileNumber")
                }
                canvas.drawText(metaLabel, MARGIN_H, HEADER_TOP + 16f, subHeaderPaint)
                canvas.drawLine(MARGIN_H, HEADER_TOP + 26f, PAGE_WIDTH - MARGIN_H, HEADER_TOP + 26f, rulePaint)

                // Diagonal Watermark
                canvas.save()
                canvas.rotate(-32f, PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f)
                canvas.drawText(
                    "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - ኦፊሴላዊ ቅጂ",
                    PAGE_WIDTH / 2f,
                    PAGE_HEIGHT / 2f,
                    watermarkPaint
                )
                canvas.restore()

                // Page Text Lines
                if (lineEnd > lineStart) {
                    val clipTop = fullLayout.getLineTop(lineStart).toFloat()
                    val clipBottom = fullLayout.getLineBottom(lineEnd - 1).toFloat()
                    canvas.withTranslation(MARGIN_H, CONTENT_TOP - clipTop) {
                        clipRect(0f, clipTop, contentWidth.toFloat(), clipBottom)
                        fullLayout.draw(this)
                    }
                }

                // Official Footer
                canvas.drawLine(MARGIN_H, FOOTER_Y - 14f, PAGE_WIDTH - MARGIN_H, FOOTER_Y - 14f, rulePaint)
                canvas.drawText(
                    "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - ኦፊሴላዊ ቅጂ",
                    MARGIN_H,
                    FOOTER_Y,
                    footerPaint
                )
                val pageNumText = "ገጽ ${pageIndex + 1} / $totalPages"
                val numWidth = footerPaint.measureText(pageNumText)
                canvas.drawText(pageNumText, PAGE_WIDTH - MARGIN_H - numWidth, FOOTER_Y, footerPaint)

                document.finishPage(page)
            }

            val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val safeFileNum = fileNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "draft" }
            val pdfFile = File(pdfDir, "harari_court_${safeFileNum}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(pdfFile).use { fos ->
                document.writeTo(fos)
            }
            document.close()

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
        }
    }

    fun launchShareOrViewPdf(context: Context, uri: Uri, title: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "ኦፊሴላዊ PDF አጋራ / አስቀምጥ")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}

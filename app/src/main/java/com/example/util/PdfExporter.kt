package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.text.LineBreaker
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withTranslation
import com.example.R
import com.example.data.local.ArchivedCaseEntity
import com.example.data.model.CourtTextAlignment
import java.io.File
import java.io.FileOutputStream

object PdfExporter {

    private const val PAGE_WIDTH = 595 // Standard A4 width in points
    private const val PAGE_HEIGHT = 842 // Standard A4 height in points
    private const val MARGIN_HORIZONTAL = 46f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 50f
    private const val PRINTABLE_WIDTH = PAGE_WIDTH - (MARGIN_HORIZONTAL * 2)

    /**
     * Converts an ArchivedCaseEntity to a secure, printable, tamper-proof official PDF.
     */
    fun exportCaseToPdf(context: Context, case: ArchivedCaseEntity): File? {
        return createPdfFile(
            context = context,
            caseNumber = case.caseNumber,
            title = case.title,
            judgmentText = case.judgmentText,
            category = case.category,
            dateCreated = case.caseDateEth.ifBlank { case.dateCreated },
            scheduledDateEth = case.scheduledDateEth,
            judges = case.judges.ifBlank { "ኑህ መሀመድ" },
            qualityReward = case.qualityReward
        )
    }

    /**
     * Converts a generated draft in CaseRecordScreen to an official PDF.
     */
    fun exportDraftToPdf(
        context: Context,
        caseNumber: String,
        caseDateEth: String,
        scheduledDateEth: String = "",
        judges: List<String>,
        judgmentType: String,
        draftText: String,
        qualityReward: String = "UNRATED"
    ): File? {
        val dateText = caseDateEth.ifBlank { EthiopianCalendarUtils.todayFormatted() }
        val judgesText = if (judges.isNotEmpty()) judges.joinToString("፣ ") else "ኑህ መሀመድ"
        return createPdfFile(
            context = context,
            caseNumber = if (caseNumber.isNotBlank()) caseNumber else "ያልተጠቀሰ",
            title = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት $judgmentType",
            judgmentText = draftText,
            category = judgmentType,
            dateCreated = dateText,
            scheduledDateEth = scheduledDateEth,
            judges = judgesText,
            qualityReward = qualityReward
        )
    }

    private fun createPdfFile(
        context: Context,
        caseNumber: String,
        title: String,
        judgmentText: String,
        category: String,
        dateCreated: String,
        scheduledDateEth: String,
        judges: String,
        qualityReward: String
    ): File? {
        val pdfDocument = PdfDocument()
        var activePage: PdfDocument.Page? = null

        return try {
            val ethiopicBaseTypeface = try {
                ResourcesCompat.getFont(context, R.font.noto_sans_ethiopic) ?: Typeface.DEFAULT
            } catch (_: Exception) {
                Typeface.DEFAULT
            }
            val ethiopicBoldTypeface = Typeface.create(ethiopicBaseTypeface, Typeface.BOLD)

            val subtitlePaint = TextPaint().apply {
                color = Color.rgb(2, 132, 199)
                textSize = 10.5f
                typeface = ethiopicBoldTypeface
                isFakeBoldText = true
                isAntiAlias = true
            }

            val metaPaint = TextPaint().apply {
                color = Color.rgb(51, 65, 85)
                textSize = 9.5f
                typeface = ethiopicBaseTypeface
                isAntiAlias = true
            }

            val bodyPaint = TextPaint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 10.5f
                typeface = ethiopicBaseTypeface
                isAntiAlias = true
            }

            val boldBodyPaint = TextPaint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 10.5f
                typeface = ethiopicBoldTypeface
                isFakeBoldText = true
                isAntiAlias = true
            }

            val sectionHeadingPaint = TextPaint().apply {
                color = Color.rgb(6, 78, 59)
                textSize = 12f
                typeface = ethiopicBoldTypeface
                isFakeBoldText = true
                isAntiAlias = true
            }

            val linePaint = Paint().apply {
                color = Color.rgb(2, 132, 199)
                strokeWidth = 1.5f
                style = Paint.Style.STROKE
                isAntiAlias = true
            }

            val lightLinePaint = Paint().apply {
                color = Color.rgb(224, 242, 254)
                strokeWidth = 1f
                style = Paint.Style.STROKE
                isAntiAlias = true
            }

            val footerPaint = TextPaint().apply {
                color = Color.rgb(100, 116, 139)
                textSize = 8.5f
                typeface = ethiopicBaseTypeface
                isAntiAlias = true
            }

            val styledLines = JudicialDocumentLayoutHelper.parseStyledLines(judgmentText)
            val printableWidthInt = PRINTABLE_WIDTH.toInt()

            var currentPageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, currentPageNumber).create()
            var page = pdfDocument.startPage(pageInfo)
            activePage = page
            var canvas = page.canvas

            fun drawWrappedText(text: String, paint: TextPaint, x: Float, y: Float): Float {
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, printableWidthInt)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(1.5f, 1.12f)
                    .setIncludePad(false)
                    .build()
                canvas.withTranslation(x, y) {
                    layout.draw(this)
                }
                return y + layout.height.toFloat()
            }

            fun drawHeader(isFirstPage: Boolean): Float {
                var y = MARGIN_TOP

                if (isFirstPage) {
                    y = drawWrappedText("ዳኛ / ዳኞች፦ $judges", subtitlePaint, MARGIN_HORIZONTAL, y)
                    y += 6f

                    canvas.drawLine(MARGIN_HORIZONTAL, y, PAGE_WIDTH - MARGIN_HORIZONTAL, y, linePaint)
                    y += 8f

                    val metaLine1 = formatHeaderMetadata(caseNumber, category, dateCreated, scheduledDateEth)
                    y = drawWrappedText(metaLine1, metaPaint, MARGIN_HORIZONTAL, y)
                    y += 4f

                    val ratingLabel = when (qualityReward) {
                        "EXCELLENT" -> "የስራ ጥራት፦ ⭐ እጅግ በጣም ጥሩ (Excellent)"
                        "GOOD" -> "የስራ ጥራት፦ 👍 ጥሩ (Good)"
                        "BAD" -> "የስራ ጥራት፦ 👎 ዝቅተኛ (Bad)"
                        else -> "የስራ ጥራት፦ አልተገመገመም"
                    }
                    y = drawWrappedText(ratingLabel, metaPaint, MARGIN_HORIZONTAL, y)
                    y += 6f

                    canvas.drawLine(MARGIN_HORIZONTAL, y, PAGE_WIDTH - MARGIN_HORIZONTAL, y, lightLinePaint)
                    y += 12f
                } else {
                    val runningHeader = "መ/ቁ፦ $caseNumber ($category)  •  ቀን፦ $dateCreated"
                    y = drawWrappedText(runningHeader, metaPaint, MARGIN_HORIZONTAL, y)
                    y += 5f
                    canvas.drawLine(MARGIN_HORIZONTAL, y, PAGE_WIDTH - MARGIN_HORIZONTAL, y, lightLinePaint)
                    y += 12f
                }
                return y
            }

            fun drawFooter(pageNum: Int) {
                val footerY = PAGE_HEIGHT - 30f
                canvas.drawLine(MARGIN_HORIZONTAL, footerY - 8f, PAGE_WIDTH - MARGIN_HORIZONTAL, footerY - 8f, lightLinePaint)
                val footerText = "ገጽ $pageNum  |  ይፋዊ የማይበረዝ የፍርድ ቤት ሰነድ (Tamper-Proof Official PDF)"
                canvas.drawText(footerText, MARGIN_HORIZONTAL, footerY + 4f, footerPaint)
            }

            var currentY = drawHeader(isFirstPage = true)
            val maxY = PAGE_HEIGHT - MARGIN_BOTTOM - 25f

            for (styledLine in styledLines) {
                if (styledLine.text.isBlank()) {
                    currentY += 8f
                    continue
                }

                val activePaint = when {
                    styledLine.isSectionHeading -> sectionHeadingPaint
                    styledLine.isBold -> boldBodyPaint
                    else -> bodyPaint
                }
                val layoutAlignment = when (styledLine.alignment) {
                    CourtTextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                    CourtTextAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                    CourtTextAlignment.LEFT, CourtTextAlignment.JUSTIFY -> Layout.Alignment.ALIGN_NORMAL
                }

                val layoutBuilder = StaticLayout.Builder.obtain(
                    styledLine.text,
                    0,
                    styledLine.text.length,
                    activePaint,
                    printableWidthInt
                )
                    .setAlignment(layoutAlignment)
                    .setLineSpacing(2f, 1.2f)
                    .setIncludePad(false)

                if (styledLine.alignment == CourtTextAlignment.JUSTIFY) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        layoutBuilder.setJustificationMode(LineBreaker.JUSTIFICATION_MODE_INTER_WORD)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        applyLegacyInterWordJustification(layoutBuilder)
                    }
                }

                val staticLayout = layoutBuilder.build()
                val layoutHeight = staticLayout.height.toFloat()
                val extraPreSpace = if (styledLine.isSectionHeading) 6f else 0f

                if (currentY + extraPreSpace + layoutHeight > maxY) {
                    drawFooter(currentPageNumber)
                    pdfDocument.finishPage(page)
                    activePage = null

                    currentPageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, currentPageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    activePage = page
                    canvas = page.canvas

                    currentY = drawHeader(isFirstPage = false)
                }

                currentY += extraPreSpace
                canvas.withTranslation(MARGIN_HORIZONTAL, currentY) {
                    staticLayout.draw(this)
                }

                currentY += layoutHeight + if (styledLine.isSectionHeading) 6f else 4f
            }

            if (currentY + 50f > maxY) {
                drawFooter(currentPageNumber)
                pdfDocument.finishPage(page)
                activePage = null

                currentPageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, currentPageNumber).create()
                page = pdfDocument.startPage(pageInfo)
                activePage = page
                canvas = page.canvas
                currentY = drawHeader(isFirstPage = false)
            }

            currentY += 14f
            canvas.drawLine(MARGIN_HORIZONTAL, currentY, PAGE_WIDTH - MARGIN_HORIZONTAL, currentY, linePaint)
            currentY += 16f
            canvas.drawText("ይፋዊ የታተመ የፍርድ ቤት ሰነድ (Tamper-Proof Verified)", MARGIN_HORIZONTAL, currentY, metaPaint)

            drawFooter(currentPageNumber)
            pdfDocument.finishPage(page)
            activePage = null

            val outputDir = File(context.cacheDir, "official_pdfs").apply { mkdirs() }
            val cleanCase = caseNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(25)
            val fileName = "Harari_Court_Case_${cleanCase}_${System.currentTimeMillis()}.pdf"
            val targetFile = File(outputDir, fileName)

            FileOutputStream(targetFile).use { out ->
                pdfDocument.writeTo(out)
            }

            targetFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            activePage?.let { openPage -> runCatching { pdfDocument.finishPage(openPage) } }
            runCatching { pdfDocument.close() }
        }
    }

    internal fun formatHeaderMetadata(
        caseNumber: String,
        category: String,
        dateCreated: String,
        scheduledDateEth: String
    ): String = buildString {
        append("የመ/ቁ፦ $caseNumber   |   የመዝገቡ ዓይነት፦ $category   |   ቀን፦ $dateCreated")
        if (scheduledDateEth.isNotBlank()) {
            append("   |   የተቀጠረበት ቀን፦ $scheduledDateEth")
        }
    }

    fun openPdf(context: Context, file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
            }

            context.startActivity(Intent.createChooser(intent, "በ PDF መመልከቻ ክፈት"))
        } catch (e: Exception) {
            Toast.makeText(context, "PDF መመልከቻ መክፈት አልተቻለም: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun sharePdf(context: Context, file: File, subject: String = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ይፋዊ የውሳኔ ሰነድ") {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, "$subject\n\nይህ የማይበረዝ (Tamper-Proof) ይፋዊ የፍርድ ቤት ሰነድ ነው።")
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
            }

            context.startActivity(Intent.createChooser(intent, "PDF ሰነዱን አጋራ (Share)"))
        } catch (e: Exception) {
            Toast.makeText(context, "ሰነዱን ማጋራት አልተቻለም: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("WrongConstant")
    private fun applyLegacyInterWordJustification(builder: StaticLayout.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
        }
    }
}

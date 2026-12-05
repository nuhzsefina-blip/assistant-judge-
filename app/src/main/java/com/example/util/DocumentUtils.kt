package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.graphics.createBitmap
import com.example.data.model.JudgmentType
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.zip.ZipInputStream

data class ProcessedDocument(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val isPdf: Boolean,
    val isImage: Boolean,
    val isText: Boolean,
    val isDocx: Boolean = false,
    val extractedText: String? = null,
    val renderedPagesBase64: List<String> = emptyList(),
    val thumbnailBitmap: Bitmap? = null
)

object DocumentUtils {

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBoxInit(context: Context) {
        if (!pdfBoxInitialized) {
            synchronized(this) {
                if (!pdfBoxInitialized) {
                    try {
                        PDFBoxResourceLoader.init(context.applicationContext)
                        pdfBoxInitialized = true
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    fun getFileName(context: Context, uri: Uri): String {
        var name: String? = null
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "ሰነድ"
    }

    /**
     * Heuristic Amharic Case Type detector for pre-tagging uploaded historical decisions.
     */
    fun detectJudgmentTypeFromText(text: String, fileName: String = ""): JudgmentType {
        val sample = (fileName + " " + text.take(1500)).lowercase()
        return when {
            sample.contains("ይግባኝ ባይ") || sample.contains("መልስ ሰጭ") ||
                sample.contains("መልስ ሰጪ") || sample.contains("348(") ||
                sample.contains("የይግባኝ") || sample.contains("appeal") -> JudgmentType.APPEAL
            sample.contains("ብ ይ ን") || sample.contains("ተበይኗል") ||
                sample.contains("የመጀመሪያ ደረጃ መቃወሚያ") || sample.contains("244(") ||
                sample.contains("መቃወሚያ") || sample.contains("decree") ||
                sample.contains("ruling") -> JudgmentType.RULING
            else -> JudgmentType.DIRECT_SUIT
        }
    }

    /**
     * Parses Word OOXML (word/document.xml) while preserving paragraph alignments
     * (center, right, left, both/justify) and bold heading formatting so uploaded
     * court samples retain their exact visual structure for style learning & display.
     */
    internal fun extractDocxWithFormatting(xmlContent: String): String {
        return try {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = false
            }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xmlContent))

            val paragraphs = mutableListOf<String>()
            var inParagraph = false
            var inRun = false
            var inRunProps = false
            var inText = false

            var paragraphAlign: String? = null
            val paragraphText = StringBuilder()
            var runIsBold = false
            var anyBoldText = false
            var allNonEmptyRunsBold = true

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name
                        when {
                            tag == "w:p" || tag.endsWith(":p") -> {
                                inParagraph = true
                                paragraphAlign = null
                                paragraphText.clear()
                                anyBoldText = false
                                allNonEmptyRunsBold = true
                            }
                            inParagraph && (tag == "w:jc" || tag.endsWith(":jc")) -> {
                                val valAttr = parser.getAttributeValue(null, "w:val")
                                    ?: parser.getAttributeValue(null, "val")
                                if (!valAttr.isNullOrBlank()) {
                                    paragraphAlign = valAttr.lowercase()
                                }
                            }
                            inParagraph && (tag == "w:r" || tag.endsWith(":r")) -> {
                                inRun = true
                                runIsBold = false
                            }
                            inRun && (tag == "w:rPr" || tag.endsWith(":rPr")) -> {
                                inRunProps = true
                            }
                            inRunProps && (tag == "w:b" || tag.endsWith(":b")) -> {
                                val valAttr = parser.getAttributeValue(null, "w:val")
                                    ?: parser.getAttributeValue(null, "val")
                                runIsBold = valAttr == null || (valAttr != "0" && !valAttr.equals("false", ignoreCase = true))
                            }
                            inRun && (tag == "w:t" || tag.endsWith(":t")) -> {
                                inText = true
                            }
                            inParagraph && (tag == "w:tab" || tag.endsWith(":tab")) -> {
                                paragraphText.append("   ")
                            }
                            inParagraph && (tag == "w:br" || tag.endsWith(":br")) -> {
                                paragraphText.append("\n")
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inParagraph && inText) {
                            val t = parser.text.orEmpty()
                            if (t.isNotBlank()) {
                                if (runIsBold) anyBoldText = true else allNonEmptyRunsBold = false
                            }
                            paragraphText.append(t)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name
                        when {
                            tag == "w:t" || tag.endsWith(":t") -> inText = false
                            tag == "w:rPr" || tag.endsWith(":rPr") -> inRunProps = false
                            tag == "w:r" || tag.endsWith(":r") -> inRun = false
                            tag == "w:p" || tag.endsWith(":p") -> {
                                val rawLine = paragraphText.toString().trimEnd()
                                if (rawLine.isBlank()) {
                                    paragraphs.add("")
                                } else {
                                    val alignTag = when (paragraphAlign) {
                                        "center" -> "[CENTER]"
                                        "right", "end" -> "[RIGHT]"
                                        "left", "start" -> "[LEFT]"
                                        "both", "distribute" -> "[JUSTIFY]"
                                        else -> ""
                                    }
                                    val boldTag = if (anyBoldText && allNonEmptyRunsBold && rawLine.length <= 160) "[BOLD]" else ""
                                    val prefix = "$alignTag$boldTag"
                                    val formatted = if (prefix.isNotEmpty()) "$prefix ${rawLine.trimStart()}" else rawLine.trimStart()
                                    paragraphs.add(formatted)
                                }
                                inParagraph = false
                            }
                        }
                    }
                }
                eventType = parser.next()
            }

            paragraphs.joinToString("\n")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        } catch (_: Exception) {
            xmlContent
                .replace(Regex("<w:br[^>]*/>"), "\n")
                .replace(Regex("</w:p>"), "\n")
                .replace(Regex("<w:p[^>]*>"), "")
                .replace(Regex("<w:tab[^>]*/>"), "\t")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        }
    }

    suspend fun processDocumentUri(context: Context, uri: Uri): ProcessedDocument =
        withContext(Dispatchers.IO) {
            val originalName = getFileName(context, uri)
            val fileName = originalName.lowercase()
            val systemMime = context.contentResolver.getType(uri) ?: ""
            val mimeType = when {
                systemMime.isNotBlank() -> systemMime
                fileName.endsWith(".pdf") -> "application/pdf"
                fileName.endsWith(".docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                fileName.endsWith(".doc") -> "application/msword"
                fileName.endsWith(".txt") -> "text/plain"
                fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") -> "image/jpeg"
                fileName.endsWith(".png") -> "image/png"
                else -> "application/octet-stream"
            }

            val isPdf = mimeType == "application/pdf" || fileName.endsWith(".pdf")
            val isDocx = fileName.endsWith(".docx") || mimeType.contains("wordprocessingml")
            val isText = mimeType.startsWith("text/") || fileName.endsWith(".txt") || fileName.endsWith(".csv") || fileName.endsWith(".md")
            val isImage = mimeType.startsWith("image/") || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png") || fileName.endsWith(".webp")

            var extractedText: String? = null
            val renderedPages = mutableListOf<String>()
            var thumbnail: Bitmap? = null

            try {
                if (isDocx) {
                    // Extract text & formatting from docx (ZIP archive containing word/document.xml)
                    context.contentResolver.openInputStream(uri)?.use { inputStream ->
                        ZipInputStream(inputStream).use { zipStream ->
                            var entry = zipStream.nextEntry
                            while (entry != null) {
                                if (entry.name == "word/document.xml") {
                                    val xmlContent = zipStream.bufferedReader(Charsets.UTF_8).readText()
                                    extractedText = extractDocxWithFormatting(xmlContent)
                                    break
                                }
                                entry = zipStream.nextEntry
                            }
                        }
                    }
                } else if (isText) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        extractedText = stream.bufferedReader(Charsets.UTF_8).readText().trim()
                    }
                } else if (isPdf) {
                    ensurePdfBoxInit(context)
                    val tempFile = File(context.cacheDir, "temp_pdf_${System.currentTimeMillis()}.pdf")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }

                    if (tempFile.exists() && tempFile.length() > 0) {
                        // 1. Extract text layer with PDFBox-Android
                        try {
                            PDDocument.load(tempFile).use { pdDoc ->
                                val stripper = PDFTextStripper()
                                val text = stripper.getText(pdDoc).trim()
                                if (text.isNotBlank()) {
                                    extractedText = text
                                }
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }

                        // 2. Render PDF pages as images only when text extraction is sparse (scanned PDFs),
                        //    keeping at most a thumbnail for text-rich PDFs so API payloads don't bloat and time out.
                        var pfd: ParcelFileDescriptor? = null
                        var renderer: PdfRenderer? = null
                        try {
                            val hasRichText = extractedText.orEmpty().trim().length >= 80
                            pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                            renderer = PdfRenderer(pfd)
                            val pageCount = if (hasRichText) {
                                minOf(renderer.pageCount, 1)
                            } else {
                                renderer.pageCount.coerceAtMost(6)
                            }

                            for (i in 0 until pageCount) {
                                val page = renderer.openPage(i)
                                try {
                                    if (page.width <= 0 || page.height <= 0) continue
                                    val width = page.width.coerceIn(720, 1100)
                                    val height = (width * page.height / page.width).coerceAtLeast(1)
                                    val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                    if (i == 0) {
                                        thumbnail = bitmap
                                    }

                                    if (!hasRichText) {
                                        val baos = ByteArrayOutputStream()
                                        bitmap.compress(Bitmap.CompressFormat.JPEG, 75, baos)
                                        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                                        renderedPages.add(b64)
                                        if (i > 0) {
                                            bitmap.recycle()
                                        }
                                    }
                                } finally {
                                    page.close()
                                }
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            try { renderer?.close() } catch (_: Exception) {}
                            try { pfd?.close() } catch (_: Exception) {}
                            try { tempFile.delete() } catch (_: Exception) {}
                        }
                    }
                } else if (isImage) {
                    val b64 = ImageUtils.uriToBase64(context, uri)
                    if (b64 != null) {
                        renderedPages.add(b64)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            ProcessedDocument(
                uri = uri,
                displayName = originalName,
                mimeType = mimeType,
                isPdf = isPdf,
                isImage = isImage,
                isText = isText,
                isDocx = isDocx,
                extractedText = extractedText,
                renderedPagesBase64 = renderedPages,
                thumbnailBitmap = thumbnail
            )
        }
}

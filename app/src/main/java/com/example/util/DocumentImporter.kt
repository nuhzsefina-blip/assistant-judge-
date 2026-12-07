package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.data.AttachedDocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

sealed class ImportedDocumentResult {
    data class TextReady(
        val fileName: String,
        val format: String,
        val text: String
    ) : ImportedDocumentResult()

    data class PdfPagesForVision(
        val fileName: String,
        val pages: List<Bitmap>
    ) : ImportedDocumentResult()

    data class Error(val message: String) : ImportedDocumentResult()
}

object DocumentImporter {
    private const val MAX_PDF_PAGES = 10
    private const val MAX_INLINE_PDF_BYTES = 18 * 1024 * 1024L

    suspend fun prepareDocumentForAi(
        context: Context,
        uri: Uri
    ): Result<AttachedDocumentFile> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveFileName(context, uri)
            val lower = fileName.lowercase()
            val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()

            when {
                lower.endsWith(".pdf") || mimeType == "application/pdf" -> {
                    val docsDir = File(context.filesDir, "attached_docs").apply { mkdirs() }
                    val docId = UUID.randomUUID().toString()
                    val destFile = File(docsDir, "$docId.pdf")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output) }
                    } ?: error("የPDF ፋይሉን መክፈት አልተቻለም ($fileName)")

                    val size = destFile.length()
                    if (size <= 0L) {
                        destFile.delete()
                        error("የPDF ፋይሉ ባዶ ነው ($fileName)")
                    }
                    if (size > MAX_INLINE_PDF_BYTES) {
                        destFile.delete()
                        error("PDF ($fileName) ከ18MB በላይ ነው፤ እባክዎ አነስተኛ ፋይል ይምረጡ።")
                    }

                    val pageCount = runCatching {
                        ParcelFileDescriptor.open(destFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                            PdfRenderer(fd).use { it.pageCount }
                        }
                    }.getOrDefault(0)

                    AttachedDocumentFile(
                        id = docId,
                        fileName = fileName,
                        mimeType = "application/pdf",
                        localCachePath = destFile.absolutePath,
                        pageCountEstimate = pageCount,
                        sizeBytes = size
                    )
                }

                lower.endsWith(".docx") || mimeType.contains("wordprocessingml") -> {
                    val text = extractDocxText(context, uri)
                    require(text.isNotBlank()) { "የDOCX ሰነዱ ጽሁፍ አልተገኘበትም ($fileName)" }
                    AttachedDocumentFile(
                        id = UUID.randomUUID().toString(),
                        fileName = fileName,
                        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        extractedText = text.take(45_000),
                        sizeBytes = text.toByteArray().size.toLong()
                    )
                }

                else -> {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?.trim()
                        .orEmpty()
                    require(text.isNotBlank()) {
                        "ፋይሉን ($fileName) ማንበብ አልተቻለም። PDF፣ DOCX ወይም TXT ይምረጡ።"
                    }
                    AttachedDocumentFile(
                        id = UUID.randomUUID().toString(),
                        fileName = fileName,
                        mimeType = "text/plain",
                        extractedText = text.take(45_000),
                        sizeBytes = text.toByteArray().size.toLong()
                    )
                }
            }
        }
    }

    fun deleteCachedDocument(doc: AttachedDocumentFile) {
        if (doc.localCachePath.isNotBlank()) {
            runCatching { File(doc.localCachePath).delete() }
        }
    }

    suspend fun extractFromUri(context: Context, uri: Uri): ImportedDocumentResult =
        withContext(Dispatchers.IO) {
            val fileName = resolveFileName(context, uri)
            val lower = fileName.lowercase()
            val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()

            return@withContext when {
                lower.endsWith(".txt") || mimeType.startsWith("text/") -> {
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    }.getOrNull().orEmpty()

                    if (text.isBlank()) {
                        ImportedDocumentResult.Error("የTXT ፋይሉ ባዶ ነው ወይም ሊነበብ አልቻለም ($fileName)")
                    } else {
                        ImportedDocumentResult.TextReady(fileName, "TXT", text.trim())
                    }
                }

                lower.endsWith(".docx") ||
                    mimeType.contains("wordprocessingml") -> {
                    val text = extractDocxText(context, uri)
                    if (text.isBlank()) {
                        ImportedDocumentResult.Error("የDOCX ሰነዱ ጽሁፍ አልተገኘበትም ($fileName)")
                    } else {
                        ImportedDocumentResult.TextReady(fileName, "DOCX", text.trim())
                    }
                }

                lower.endsWith(".pdf") || mimeType == "application/pdf" -> {
                    val bitmaps = renderPdfPages(context, uri)
                    if (bitmaps.isEmpty()) {
                        ImportedDocumentResult.Error("የPDF ገጾችን ማንበብ አልተቻለም ($fileName)")
                    } else {
                        ImportedDocumentResult.PdfPagesForVision(fileName, bitmaps)
                    }
                }

                else -> {
                    // Attempt plain text fallback
                    val fallbackText = runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    }.getOrNull().orEmpty()
                    if (fallbackText.isNotBlank()) {
                        ImportedDocumentResult.TextReady(fileName, "TXT", fallbackText.trim())
                    } else {
                        ImportedDocumentResult.Error("የማይደገፍ የፋይል ዓይነት ነው ($fileName)። TXT፣ DOCX ወይም PDF ይምረጡ።")
                    }
                }
            }
        }

    private fun extractDocxText(context: Context, uri: Uri): String {
        val sb = StringBuilder()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                ZipInputStream(rawStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (entry.name == "word/document.xml") {
                            val factory = XmlPullParserFactory.newInstance()
                            val parser = factory.newPullParser()
                            parser.setInput(zip, "UTF-8")

                            var eventType = parser.eventType
                            while (eventType != XmlPullParser.END_DOCUMENT) {
                                when (eventType) {
                                    XmlPullParser.START_TAG -> {
                                        val name = parser.name
                                        if (name == "w:t" || name == "t") {
                                            sb.append(parser.nextText())
                                        } else if (name == "w:tab" || name == "tab") {
                                            sb.append("  ")
                                        } else if (name == "w:br" || name == "br") {
                                            sb.append("\n")
                                        }
                                    }

                                    XmlPullParser.END_TAG -> {
                                        if (parser.name == "w:p" || parser.name == "p") {
                                            sb.append("\n")
                                        }
                                    }
                                }
                                eventType = parser.next()
                            }
                            break
                        }
                        entry = zip.nextEntry
                    }
                }
            }
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun renderPdfPages(context: Context, uri: Uri): List<Bitmap> {
        val result = mutableListOf<Bitmap>()
        val tempFile = File(context.cacheDir, "import_${UUID.randomUUID()}.pdf")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            }
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(MAX_PDF_PAGES)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val targetWidth = 1150
                            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                            val targetHeight = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(
                                targetWidth,
                                targetHeight,
                                Bitmap.Config.ARGB_8888
                            )
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            result.add(bitmap)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            result.forEach { it.recycle() }
            result.clear()
        } finally {
            tempFile.delete()
        }
        return result
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        var name: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1 && cursor.moveToFirst()) {
                    name = cursor.getString(idx)
                }
            }
        }
        return name ?: uri.lastPathSegment ?: "document"
    }
}

package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.QualityReward
import com.example.data.model.CourtDocumentStyle
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GoogleDocsExporter {

    private const val TAG = "GoogleDocsExporter"
    const val GOOGLE_DOCS_PACKAGE = "com.google.android.apps.docs.editors.docs"
    const val GOOGLE_DRIVE_PACKAGE = "com.google.android.apps.docs"

    /**
     * Checks if Google Docs app is installed on the device.
     */
    fun isGoogleDocsAppInstalled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    GOOGLE_DOCS_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(GOOGLE_DOCS_PACKAGE, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Formats case content into a clean, Google Docs and Microsoft Word compatible
     * structured HTML document with Ethiopian judicial styling and headers.
     */
    fun buildGoogleDocsHtml(
        caseNumber: String,
        judgmentType: String,
        documentText: String,
        qualityReward: String = "UNRATED",
        style: CourtDocumentStyle = CourtDocumentStyle()
    ): String {
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val cleanCaseNum = if (caseNumber.isNotBlank()) caseNumber else "መ/ቁ አልተጠቀሰም"
        val cleanType = if (judgmentType.isNotBlank()) judgmentType else "የፍትሐብሔር ፍርድ/ውሳኔ"

        val rewardBadge = if (qualityReward != QualityReward.UNRATED.code) {
            val r = QualityReward.fromCode(qualityReward)
            """<p style="text-align: center; color: #15803d; font-weight: bold; background: #dcfce7; padding: 6px; border-radius: 6px; margin: 8px 0;">የውሳኔ ጥራት ደረጃ፦ ${r.labelAmharic} (${r.emoji})</p>"""
        } else ""

        val styledLines = JudicialDocumentLayoutHelper.parseStyledLines(documentText)
        val paragraphs = styledLines.joinToString("\n") { line ->
            if (line.text.isBlank()) {
                "<div style=\"height: 8px;\"></div>"
            } else {
                val cssAlign = when (line.alignment) {
                    com.example.data.model.CourtTextAlignment.CENTER -> "center"
                    com.example.data.model.CourtTextAlignment.RIGHT -> "right"
                    com.example.data.model.CourtTextAlignment.JUSTIFY -> "justify"
                    com.example.data.model.CourtTextAlignment.LEFT -> "left"
                }
                val escaped = line.text
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace(Regex("\\*(.*?)\\*"), "<i>$1</i>")
                val weightCss = if (line.isBold) "font-weight: bold;" else "font-weight: normal;"
                val sizeCss = if (line.isSectionHeading) "font-size: ${style.fontSizeSp + 2}pt; color: #064e3b; margin-top: 14px; margin-bottom: 8px;" else "margin: 6px 0;"
                "<p style=\"$sizeCss line-height: ${style.lineSpacing}; text-align: $cssAlign; $weightCss\">$escaped</p>"
            }
        }

        return """
            <!DOCTYPE html>
            <html lang="am">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - መ/ቁ $cleanCaseNum</title>
                <style>
                    body {
                        font-family: 'Abyssinica SIL', 'Nyala', 'Noto Sans Ethiopic', 'Segoe UI', Arial, sans-serif;
                        font-size: ${style.fontSizeSp}pt;
                        line-height: ${style.lineSpacing};
                        color: #1a1a1a;
                        margin: 24px 32px;
                        background-color: #ffffff;
                    }
                    .header-box {
                        text-align: center;
                        border-bottom: 2px solid #064e3b;
                        padding-bottom: 14px;
                        margin-bottom: 18px;
                    }
                    .court-title {
                        font-size: 17pt;
                        font-weight: bold;
                        color: #064e3b;
                        margin: 0;
                    }
                    .bench-title {
                        font-size: 13pt;
                        color: #b45309;
                        margin: 4px 0;
                        font-weight: bold;
                    }
                    .judges-box {
                        font-size: 11pt;
                        color: #374151;
                        margin-top: 6px;
                    }
                    .meta-table {
                        width: 100%;
                        border-collapse: collapse;
                        margin: 12px 0 16px 0;
                        font-size: 11pt;
                        background: #f9fafb;
                        border: 1px solid #e5e7eb;
                    }
                    .meta-table td {
                        padding: 6px 10px;
                        border: 1px solid #e5e7eb;
                    }
                    .footer-box {
                        margin-top: 36px;
                        border-top: 1px solid #cbd5e1;
                        padding-top: 12px;
                        font-size: 10pt;
                        color: #64748b;
                        display: flex;
                        justify-content: space-between;
                    }
                </style>
            </head>
            <body>
                <div class="header-box">
                    <div class="court-title">በሐረሪ ሕዝብ ክልላዊ መንግሥት የከፍተኛ ፍርድ ቤት</div>
                    <div class="bench-title">የፍትሐብሔር ችሎት - $cleanType</div>
                    <div class="judges-box">
                        <b>የችሎቱ ዳኞች፦</b> ዳኛ አብራሂም ረሺድ &nbsp;|&nbsp; ዳኛ ኑህ መሀመድ &nbsp;|&nbsp; ዳኛ ቲማጅ አብዱልቃድር
                    </div>
                </div>

                <table class="meta-table">
                    <tr>
                        <td><b>የመዝገብ ቁጥር፡</b> $cleanCaseNum</td>
                        <td><b>የጉዳዩ ዓይነት፡</b> $cleanType</td>
                    </tr>
                    <tr>
                        <td><b>የተዘጋጀበት ቀን፡</b> $nowStr</td>
                        <td><b>የሰነድ ምንጭ፡</b> ረዳት ዳኛ (Google Docs Export)</td>
                    </tr>
                </table>

                $rewardBadge

                <div class="content-box">
                    $paragraphs
                </div>

                <div class="footer-box">
                    <div>ሐረሪ ክልል ከፍተኛ ፍርድ ቤት - የፍትሐብሔር ችሎት</div>
                    <div>በ Google Docs የተመሳከረ ይፋዊ የውሳኔ ረቂቅ</div>
                </div>
            </body>
            </html>
        """.trimIndent()
    }

    /**
     * Saves the ruling text as an HTML document compatible with Google Docs & Word,
     * stored in the application's cache directory ready for FileProvider sharing.
     */
    fun saveAsGoogleDocFile(
        context: Context,
        caseNumber: String,
        judgmentType: String,
        documentText: String,
        qualityReward: String = "UNRATED",
        style: CourtDocumentStyle = CourtDocumentStyle()
    ): File? {
        return try {
            val docsDir = File(context.cacheDir, "court_docs")
            if (!docsDir.exists()) docsDir.mkdirs()

            val sanitizedCase = if (caseNumber.isNotBlank()) {
                caseNumber.replace("/", "_").replace(" ", "_")
            } else {
                "ረቂቅ_${System.currentTimeMillis() % 10000}"
            }
            val fileName = "መዝገብ_${sanitizedCase}_GoogleDoc.html"
            val file = File(docsDir, fileName)

            val htmlContent = buildGoogleDocsHtml(
                caseNumber = caseNumber,
                judgmentType = judgmentType,
                documentText = documentText,
                qualityReward = qualityReward,
                style = style
            )

            FileOutputStream(file).use { out ->
                out.write(htmlContent.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            Log.d(TAG, "Saved Google Doc export to: ${file.absolutePath}")
            file
        } catch (e: Exception) {
            Log.e(TAG, "Error saving Google Doc file", e)
            null
        }
    }

    /**
     * Opens the legal ruling directly in Google Docs app, or shows app chooser,
     * with fallback to web Google Docs.
     */
    fun openInGoogleDocs(
        context: Context,
        caseNumber: String,
        judgmentType: String,
        documentText: String,
        qualityReward: String = "UNRATED",
        style: CourtDocumentStyle = CourtDocumentStyle()
    ): Boolean {
        try {
            val file = saveAsGoogleDocFile(
                context = context,
                caseNumber = caseNumber,
                judgmentType = judgmentType,
                documentText = documentText,
                qualityReward = qualityReward,
                style = style
            )

            if (file == null || !file.exists()) {
                Toast.makeText(context, "የሰነድ ፋይል ማዘጋጀት አልተቻለም", Toast.LENGTH_SHORT).show()
                return false
            }

            val authority = "${context.packageName}.fileprovider"
            val contentUri: Uri = FileProvider.getUriForFile(context, authority, file)

            // Try opening in Google Docs editor application
            val docsIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "text/html")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage(GOOGLE_DOCS_PACKAGE)
            }

            if (isGoogleDocsAppInstalled(context)) {
                context.startActivity(docsIntent)
                Toast.makeText(context, "በ Google Docs እየተከፈተ ነው...", Toast.LENGTH_SHORT).show()
                return true
            }

            // Fallback: Generic chooser with text/html or msword
            val chooserIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "text/html")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val chooser = Intent.createChooser(chooserIntent, "ሰነዱን በ Google Docs ወይም በ Word ክፈት")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            Toast.makeText(context, "ሰነዱ በ Google Docs / Word እንዲከፈት ተልኳል", Toast.LENGTH_SHORT).show()
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open in Google Docs", e)
            // Fallback to opening Web Google Docs
            openWebGoogleDocs(context)
            return false
        }
    }

    /**
     * Creates an Intent to share or export the file directly into Google Docs or Drive.
     */
    fun createGoogleDocsShareIntent(
        context: Context,
        caseNumber: String,
        judgmentType: String,
        documentText: String,
        qualityReward: String = "UNRATED",
        style: CourtDocumentStyle = CourtDocumentStyle()
    ): Intent? {
        val file = saveAsGoogleDocFile(
            context = context,
            caseNumber = caseNumber,
            judgmentType = judgmentType,
            documentText = documentText,
            qualityReward = qualityReward,
            style = style
        ) ?: return null

        val authority = "${context.packageName}.fileprovider"
        val contentUri: Uri = FileProvider.getUriForFile(context, authority, file)

        return Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "የፍርድ ቤት ውሳኔ - መ/ቁ $caseNumber (Google Docs)")
            putExtra(Intent.EXTRA_TEXT, "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት መ/ቁ $caseNumber ይፋዊ የውሳኔ ረቂቅ። በ Google Docs ውስጥ በቀጥታ ማረምና ማስተካከል ይችላሉ።")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Opens the Google Docs web editor (docs.google.com/document/create)
     */
    fun openWebGoogleDocs(context: Context) {
        try {
            val webIntent = Intent(Intent.ACTION_VIEW, "https://docs.google.com/document/create".toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
            Toast.makeText(context, "የ Google Docs ድረ-ገጽ እየተከፈተ ነው...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "አሳሽ (Browser) መክፈት አልተቻለም", Toast.LENGTH_SHORT).show()
        }
    }
}

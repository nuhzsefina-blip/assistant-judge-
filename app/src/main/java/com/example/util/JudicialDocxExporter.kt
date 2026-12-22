package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.CaseType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class CourtHeaderType(val amharicLabel: String, val spacedTitle: String, val spacedDecisionTitle: String) {
    JUDGMENT(
        amharicLabel = "ፍርድ",
        spacedTitle = "ፍ ር ድ",
        spacedDecisionTitle = "ው ሳ ኔ"
    ),
    DECREE(
        amharicLabel = "ብይን",
        spacedTitle = "ብ ይ ን",
        spacedDecisionTitle = "ብ ይ ን"
    )
}

data class CourtDecisionData(
    val caseNumber: String,
    val date: String,
    val judges: List<String>,
    val plaintiffs: List<String>,
    val defendants: List<String>,
    val headerType: CourtHeaderType,
    val adjournmentNote: String? = null,
    val bodyParagraphs: List<String>,
    val issues: List<String>,
    val analysisAfterIssues: List<String> = emptyList(),
    val decisionItems: List<String>,
    val closingLines: List<String> = emptyList()
)

object JudicialDocxExporter {
    private const val FONT_NAME = "Power Geez Unicode1"
    private const val FONT_SIZE_HALF_POINTS = 24 // 12pt
    private const val TWIP_TOP = 2880    // 2.0 in
    private const val TWIP_BOTTOM = 1440 // 1.0 in
    private const val TWIP_LEFT = 1008   // 0.7 in
    private const val TWIP_RIGHT = 1008  // 0.7 in
    private const val PAGE_A4_WIDTH = 11906
    private const val PAGE_A4_HEIGHT = 16838
    private const val DOCX_MIME_TYPE =
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    private val BULLET_PREFIX_REGEX = Regex("""^(?:[•·▪▫◦*\-–—]+|\d+[.)፡])\s+""")
    private val CASE_NUMBER_REGEX = Regex("""(?:የመ/ቁ|መ/ቁ|የመዝገብ\s*ቁጥር)[:፡\s]+([^\n]+)""")
    private val DATE_REGEX = Regex("""^ቀን[:፡\s]+(.+)$""")
    private val SPACED_JUDGMENT_REGEX = Regex("""^ፍ\s*ር\s*ድ$""")
    private val SPACED_DECREE_REGEX = Regex("""^ብ\s*ይ\s*ን$""")
    private val SPACED_DECISION_REGEX = Regex("""^(?:ው\s*ሳ\s*ኔ|ት\s*ዕ\s*ዛ\s*ዝ)$""")
    private val SIGNATURE_REGEX = Regex("""የማይነበብ\s*የዳኞች\s*ፊርማ""")
    private val CLOSING_LINE_REGEX = Regex("""(ይግባኝ|መዝገቡ\s*ተዘግቷል|መዝገቡ\s*ተመልሷል|ወደ\s*መዝገብ\s*ቤት|ግልባጭ)""")

    fun parseCourtDecisionText(
        rawText: String,
        fallbackFileNumber: String,
        fallbackDate: String,
        fallbackJudgesText: String,
        caseType: CaseType,
        fallbackPlaintiffNotes: String = "",
        fallbackDefendantNotes: String = ""
    ): CourtDecisionData {
        val cleanedLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim() }

        var detectedCaseNum = ""
        var detectedDate = ""
        val detectedJudges = mutableListOf<String>()
        val detectedPlaintiffs = mutableListOf<String>()
        val detectedDefendants = mutableListOf<String>()
        var detectedAdjournment: String? = null

        var headerType = if (caseType == CaseType.DECREE) {
            CourtHeaderType.DECREE
        } else {
            CourtHeaderType.JUDGMENT
        }

        // First scan header block up to the first body title (ፍ ር ድ / ብ ይ ን)
        var bodyStartIndex = -1
        var inJudgesSection = false
        var partySection = 0 // 0=none, 1=plaintiff, 2=defendant

        for (i in cleanedLines.indices) {
            val line = cleanedLines[i]
            if (line.isBlank()) continue
            val normalizedHeading = line.replace(Regex("""[:፡_\-*#]+"""), "").trim()

            if (SPACED_JUDGMENT_REGEX.matches(normalizedHeading)) {
                headerType = CourtHeaderType.JUDGMENT
                bodyStartIndex = i + 1
                break
            }
            if (SPACED_DECREE_REGEX.matches(normalizedHeading)) {
                headerType = CourtHeaderType.DECREE
                bodyStartIndex = i + 1
                break
            }
            if (line.startsWith("መዝገቡ የተቀጠረው")) {
                detectedAdjournment = line
                inJudgesSection = false
                partySection = 0
                continue
            }

            if (detectedCaseNum.isBlank()) {
                val m = CASE_NUMBER_REGEX.find(line)
                if (m != null && line.length <= 60) {
                    detectedCaseNum = m.groupValues[1].trim()
                    continue
                }
            }
            if (detectedDate.isBlank()) {
                val m = DATE_REGEX.find(line)
                if (m != null && line.length <= 48) {
                    detectedDate = m.groupValues[1].trim()
                    continue
                }
            }
            if (line.startsWith("ዳኞች")) {
                inJudgesSection = true
                partySection = 0
                val afterColon = line.substringAfter('፤', "").substringAfter(':', "").substringAfter('፡', "").trim()
                if (afterColon.isNotBlank()) {
                    detectedJudges.addAll(splitJudges(afterColon))
                    inJudgesSection = false
                }
                continue
            }
            if (line.contains("ከሳሽ") || line.contains("ይግባኝ ባይ") || line.contains("አመልካች")) {
                inJudgesSection = false
                partySection = 1
                detectedPlaintiffs.add(line)
                continue
            }
            if (line.contains("ተከሳሽ") || line.contains("መልስ ሰጪ") || line.contains("ተጠሪ")) {
                inJudgesSection = false
                partySection = 2
                detectedDefendants.add(line)
                continue
            }

            when {
                inJudgesSection && line.length <= 64 -> detectedJudges.add(line)
                partySection == 1 && line.length <= 90 -> detectedPlaintiffs.add(line)
                partySection == 2 && line.length <= 90 -> detectedDefendants.add(line)
            }
        }

        // If no explicit header title was found, start from the first line after any detected header metadata
        val effectiveBodyLines = if (bodyStartIndex >= 0) {
            cleanedLines.subList(bodyStartIndex, cleanedLines.size)
        } else {
            cleanedLines.filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("የመ/ቁ") &&
                    !line.startsWith("መ/ቁ") &&
                    !DATE_REGEX.matches(line) &&
                    !line.startsWith("ዳኞች") &&
                    !detectedJudges.contains(line) &&
                    !detectedPlaintiffs.contains(line) &&
                    !detectedDefendants.contains(line) &&
                    line != detectedAdjournment
            }
        }

        val bodyParagraphs = mutableListOf<String>()
        val issues = mutableListOf<String>()
        val analysisAfterIssues = mutableListOf<String>()
        val decisionItems = mutableListOf<String>()
        val closingLines = mutableListOf<String>()

        var inDecisionSection = false
        var seenIssueMarker = false
        var issuesEnded = false

        for (rawLine in effectiveBodyLines) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            if (SIGNATURE_REGEX.containsMatchIn(line)) continue

            val strippedHeading = line.replace(Regex("""[:፡_\-*#]+"""), "").trim()
            val isDecisionHeading = SPACED_DECISION_REGEX.matches(strippedHeading) ||
                (SPACED_DECREE_REGEX.matches(strippedHeading) &&
                    (bodyParagraphs.isNotEmpty() || issues.isNotEmpty() || analysisAfterIssues.isNotEmpty()))

            if (isDecisionHeading) {
                inDecisionSection = true
                continue
            }

            val isBullet = BULLET_PREFIX_REGEX.containsMatchIn(line)
            val cleanText = stripBulletPrefix(line)

            if (inDecisionSection) {
                if (!isBullet && CLOSING_LINE_REGEX.containsMatchIn(line)) {
                    closingLines.add(line)
                } else {
                    decisionItems.add(cleanText)
                }
            } else {
                if (line.contains("ጭብጥ") || line.contains("ጭብጦች")) {
                    if (!issuesEnded && issues.isEmpty()) {
                        bodyParagraphs.add(line)
                        seenIssueMarker = true
                        continue
                    }
                }

                if (isBullet && !issuesEnded) {
                    issues.add(cleanText)
                    seenIssueMarker = true
                } else if (seenIssueMarker && issues.isNotEmpty()) {
                    issuesEnded = true
                    analysisAfterIssues.add(line)
                } else if (CLOSING_LINE_REGEX.containsMatchIn(line) &&
                    (bodyParagraphs.size >= 2 || analysisAfterIssues.isNotEmpty()) &&
                    !isBullet &&
                    line.length <= 220
                ) {
                    closingLines.add(line)
                } else {
                    bodyParagraphs.add(line)
                }
            }
        }

        val finalCaseNum = fallbackFileNumber.trim().ifBlank { detectedCaseNum.ifBlank { "---" } }
        val finalDate = fallbackDate.trim().ifBlank { detectedDate }
        val finalJudges = formatJudgesList(
            if (detectedJudges.isNotEmpty()) detectedJudges else splitJudges(fallbackJudgesText)
        )
        val finalPlaintiffs = if (detectedPlaintiffs.isNotEmpty()) {
            detectedPlaintiffs
        } else {
            fallbackPlaintiffNotes
                .lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(4)
                .ifEmpty {
                    listOf(
                        if (caseType == CaseType.APPEAL) "ይግባኝ ባይ፡ ---" else "ከሳሽ፡ ---"
                    )
                }
        }
        val finalDefendants = if (detectedDefendants.isNotEmpty()) {
            detectedDefendants
        } else {
            fallbackDefendantNotes
                .lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(4)
                .ifEmpty {
                    listOf(
                        if (caseType == CaseType.APPEAL) "መልስ ሰጪ፡ ---" else "ተከሳሽ፡ ---"
                    )
                }
        }

        return CourtDecisionData(
            caseNumber = finalCaseNum,
            date = finalDate,
            judges = finalJudges,
            plaintiffs = finalPlaintiffs,
            defendants = finalDefendants,
            headerType = headerType,
            adjournmentNote = detectedAdjournment,
            bodyParagraphs = bodyParagraphs,
            issues = issues,
            analysisAfterIssues = analysisAfterIssues,
            decisionItems = decisionItems,
            closingLines = closingLines
        )
    }

    suspend fun exportDecisionToWord(
        context: Context,
        data: CourtDecisionData
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val docxBytesDir = File(context.cacheDir, "docx").apply { mkdirs() }
            val safeCaseNumber = data.caseNumber
                .replace("/", "-")
                .replace(Regex("""[\\:*?"<>|\s]+"""), "_")
                .trim('_')
                .ifBlank { "draft" }
            val docxFile = File(docxBytesDir, "ውሳኔ_${safeCaseNumber}.docx")

            ZipOutputStream(FileOutputStream(docxFile)).use { zip ->
                writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
                writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
                writeZipEntry(zip, "word/_rels/document.xml.rels", DOCUMENT_RELS_XML)
                writeZipEntry(zip, "word/styles.xml", buildStylesXml())
                writeZipEntry(zip, "word/numbering.xml", NUMBERING_XML)
                writeZipEntry(zip, "word/document.xml", buildDocumentXml(data))
            }

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                docxFile
            )
        }
    }

    fun launchShareOrOpenWord(context: Context, uri: Uri, title: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = DOCX_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "የWord ሰነድ (.docx) አጋራ / አስቀምጥ")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun buildDocumentXml(data: CourtDecisionData): String {
        val isJudgment = data.headerType == CourtHeaderType.JUDGMENT
        val spacedTitle = data.headerType.spacedTitle
        val spacedDecisionTitle = data.headerType.spacedDecisionTitle
        val defaultAdjournment = if (isJudgment) {
            "መዝገቡ የተቀጠረው ለውሳኔ ሲሆን ተመርምሮ የሚከተለው ተወስኗል።"
        } else {
            "መዝገቡ የተቀጠረው ለብይን ሲሆን ተመርምሮ የሚከተለው ተበይኗል።"
        }

        val body = buildString {
            // 1. የመ/ቁ እና ቀን (Right)
            append(
                paragraph(
                    text = "የመ/ቁ: ${data.caseNumber}",
                    alignment = "right",
                    spaceAfter = 60
                )
            )
            append(
                paragraph(
                    text = "ቀን: ${data.date}",
                    alignment = "right",
                    spaceAfter = 160
                )
            )

            // 2. ዳኞች (Center)
            append(
                paragraph(
                    text = "ዳኞች፤",
                    alignment = "center",
                    spaceAfter = 40,
                    bold = true
                )
            )
            data.judges.forEachIndexed { idx, judge ->
                append(
                    paragraph(
                        text = judge,
                        alignment = "center",
                        spaceAfter = if (idx == data.judges.lastIndex) 160 else 40
                    )
                )
            }

            // 3. ከሳሾች ከነጠበቃቸው (Right)
            data.plaintiffs.forEachIndexed { idx, plaintiff ->
                append(
                    paragraph(
                        text = plaintiff,
                        alignment = "right",
                        spaceAfter = if (idx == data.plaintiffs.lastIndex) 120 else 40
                    )
                )
            }

            // 4. ተከሳሾች (Right)
            data.defendants.forEachIndexed { idx, defendant ->
                append(
                    paragraph(
                        text = defendant,
                        alignment = "right",
                        spaceAfter = if (idx == data.defendants.lastIndex) 180 else 40
                    )
                )
            }

            // 5. መዝገቡ የተቀጠረው... (Center)
            append(
                paragraph(
                    text = data.adjournmentNote?.takeIf { it.isNotBlank() } ?: defaultAdjournment,
                    alignment = "center",
                    spaceBefore = 80,
                    spaceAfter = 160
                )
            )

            // 6. ፍ ር ድ / ብ ይ ን (Center + Bold + Underline)
            append(
                paragraph(
                    text = spacedTitle,
                    alignment = "center",
                    spaceBefore = 80,
                    spaceAfter = 180,
                    bold = true,
                    underline = true
                )
            )

            // 7. የክስና የመልስ አጭር ይዘት (Justified)
            data.bodyParagraphs.forEach { text ->
                append(
                    paragraph(
                        text = text,
                        alignment = "both",
                        spaceAfter = 120,
                        lineSpacing = 340
                    )
                )
            }

            // 8. ጭብጦች (Bullets + Justified)
            data.issues.forEach { issue ->
                append(
                    paragraph(
                        text = issue,
                        alignment = "both",
                        spaceAfter = 80,
                        lineSpacing = 320,
                        isBullet = true
                    )
                )
            }

            // 9. ከጭብጦቹ በኋላ ያለው ህጋዊ ትንታኔ (Justified)
            data.analysisAfterIssues.forEach { text ->
                append(
                    paragraph(
                        text = text,
                        alignment = "both",
                        spaceBefore = 80,
                        spaceAfter = 120,
                        lineSpacing = 340
                    )
                )
            }

            // 10. ው ሳ ኔ / ብ ይ ን (Center + Bold + Underline)
            if (data.decisionItems.isNotEmpty() || data.closingLines.isNotEmpty()) {
                append(
                    paragraph(
                        text = spacedDecisionTitle,
                        alignment = "center",
                        spaceBefore = 160,
                        spaceAfter = 160,
                        bold = true,
                        underline = true
                    )
                )
            }

            // 11. የመጨረሻው ውሳኔ / ትዕዛዞች (Bullets + Justified)
            data.decisionItems.forEach { item ->
                append(
                    paragraph(
                        text = item,
                        alignment = "both",
                        spaceAfter = 80,
                        lineSpacing = 320,
                        isBullet = true
                    )
                )
            }

            // 12. መዝጊያ (ይግባኝ፣ መዝገቡ ተዘግቷል)
            data.closingLines.forEach { line ->
                append(
                    paragraph(
                        text = line,
                        alignment = "both",
                        spaceBefore = 80,
                        spaceAfter = 60
                    )
                )
            }

            // 13. የዳኞች ፊርማ ቦታ
            append(
                paragraph(
                    text = "የማይነበብ የዳኞች ፊርማ አለበት።",
                    alignment = "center",
                    spaceBefore = 360
                )
            )
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
$body    <w:sectPr>
      <w:pgSz w:w="$PAGE_A4_WIDTH" w:h="$PAGE_A4_HEIGHT"/>
      <w:pgMar w:top="$TWIP_TOP" w:right="$TWIP_RIGHT" w:bottom="$TWIP_BOTTOM" w:left="$TWIP_LEFT" w:header="720" w:footer="720" w:gutter="0"/>
    </w:sectPr>
  </w:body>
</w:document>"""
    }

    private fun paragraph(
        text: String,
        alignment: String,
        spaceBefore: Int = 0,
        spaceAfter: Int = 0,
        lineSpacing: Int? = null,
        bold: Boolean = false,
        underline: Boolean = false,
        isBullet: Boolean = false
    ): String {
        val spacingAttrs = buildString {
            if (spaceBefore > 0) append(""" w:before="$spaceBefore"""")
            append(""" w:after="$spaceAfter"""")
            if (lineSpacing != null) {
                append(""" w:line="$lineSpacing" w:lineRule="auto"""")
            }
        }
        val numPrXml = if (isBullet) {
            """<w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr>"""
        } else {
            ""
        }
        val boldXml = if (bold) "<w:b/><w:bCs/>" else ""
        val underlineXml = if (underline) """<w:u w:val="single"/>""" else ""
        val escaped = escapeXml(text)

        return """    <w:p>
      <w:pPr>
        $numPrXml
        <w:spacing$spacingAttrs/>
        <w:jc w:val="$alignment"/>
      </w:pPr>
      <w:r>
        <w:rPr>
          <w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME" w:eastAsia="$FONT_NAME"/>
          $boldXml
          <w:sz w:val="$FONT_SIZE_HALF_POINTS"/>
          <w:szCs w:val="$FONT_SIZE_HALF_POINTS"/>
          $underlineXml
        </w:rPr>
        <w:t xml:space="preserve">$escaped</w:t>
      </w:r>
    </w:p>
"""
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME" w:eastAsia="$FONT_NAME"/>
        <w:sz w:val="$FONT_SIZE_HALF_POINTS"/>
        <w:szCs w:val="$FONT_SIZE_HALF_POINTS"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:qFormat/>
  </w:style>
</w:styles>"""

    private fun splitJudges(raw: String): List<String> {
        return raw
            .split(Regex("""[,፣;\n]+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    private fun formatJudgesList(judges: List<String>): List<String> {
        val cleaned = judges.map { it.trim().trimEnd('፣', ',') }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return listOf("ኑህ መሀመድ")
        return cleaned.mapIndexed { idx, name ->
            if (idx < cleaned.lastIndex) "$name፣" else name
        }
    }

    private fun stripBulletPrefix(line: String): String =
        line.replaceFirst(BULLET_PREFIX_REGEX, "").trim()

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private const val DOCUMENT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>
</Relationships>"""

    private const val NUMBERING_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:abstractNum w:abstractNumId="0">
    <w:multiLevelType w:val="hybridMultilevel"/>
    <w:lvl w:ilvl="0">
      <w:start w:val="1"/>
      <w:numFmt w:val="bullet"/>
      <w:lvlText w:val="•"/>
      <w:lvlJc w:val="left"/>
      <w:pPr>
        <w:ind w:left="720" w:hanging="360"/>
      </w:pPr>
      <w:rPr>
        <w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:hint="default"/>
      </w:rPr>
    </w:lvl>
  </w:abstractNum>
  <w:num w:numId="1">
    <w:abstractNumId w:val="0"/>
  </w:num>
</w:numbering>"""
}

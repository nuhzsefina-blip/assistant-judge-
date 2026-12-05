package com.example.util

import com.example.data.model.CourtTextAlignment

data class StyledJudicialLine(
    val text: String,
    val alignment: CourtTextAlignment,
    val isBold: Boolean = false,
    val isSectionHeading: Boolean = false
)

/**
 * Parses and formats Amharic judicial texts with explicit or inferred
 * Middle/Center, Left, Right, Justify alignments and Bold section styles,
 * while stripping internal formatting markers for plain-text copy/TTS/preview.
 */
object JudicialDocumentLayoutHelper {

    private val leadingTagRegex = Regex(
        """^\s*(\[(CENTER|MIDDLE|RIGHT|LEFT|JUSTIFY|BOLD)\]\s*)+""",
        RegexOption.IGNORE_CASE
    )
    private val individualTagRegex = Regex(
        """\[(CENTER|MIDDLE|RIGHT|LEFT|JUSTIFY|BOLD)\]""",
        RegexOption.IGNORE_CASE
    )

    private val centeredHeadingTokens = setOf(
        "ፍርድ",
        "ውሳኔ",
        "ብይን",
        "ትዕዛዝ",
        "ማጠቃለያ",
        "የፍርድቤቱትዕዛዝ",
        "የፍርድቤቱውሳኔ",
        "የፍርድቤቱብይን"
    )

    private val metadataPrefixes = listOf(
        "የመ/ቁ",
        "መ/ቁ",
        "ቀን",
        "ዳኛ",
        "ዳኞች",
        "ይግባኝ ባይ",
        "መልስ ሰጭ",
        "መልስ ሰጪ",
        "ከሳሽ",
        "ከሳሾች",
        "ተከሳሽ",
        "ተከሳሾች"
    )

    fun parseStyledLines(
        rawText: String,
        overrideAlignment: CourtTextAlignment? = null
    ): List<StyledJudicialLine> {
        if (rawText.isBlank()) return emptyList()

        val lines = rawText.replace("\r\n", "\n").split("\n")
        return lines.map { rawLine ->
            parseSingleLine(rawLine, overrideAlignment)
        }
    }

    internal fun parseSingleLine(
        rawLine: String,
        overrideAlignment: CourtTextAlignment? = null
    ): StyledJudicialLine {
        val leadingMatch = leadingTagRegex.find(rawLine)
        val tagPrefix = leadingMatch?.value.orEmpty()
        var explicitAlign: CourtTextAlignment? = null
        var explicitBold = false

        if (tagPrefix.isNotEmpty()) {
            individualTagRegex.findAll(tagPrefix).forEach { m ->
                when (m.groupValues[1].uppercase()) {
                    "CENTER", "MIDDLE" -> explicitAlign = CourtTextAlignment.CENTER
                    "RIGHT" -> explicitAlign = CourtTextAlignment.RIGHT
                    "LEFT" -> explicitAlign = CourtTextAlignment.LEFT
                    "JUSTIFY" -> explicitAlign = CourtTextAlignment.JUSTIFY
                    "BOLD" -> explicitBold = true
                }
            }
        }

        var content = rawLine.removePrefix(tagPrefix).trimEnd()
        // Strip stray markdown bold/heading syntax gracefully
        val trimmedContent = content.trim()
        val hadMarkdownHeading = trimmedContent.startsWith("#")
        if (hadMarkdownHeading) {
            content = trimmedContent.trimStart('#').trim()
            explicitBold = true
        }
        val boldWrapped = Regex("^\\*\\*(.+)\\*\\*$").find(content.trim())
        if (boldWrapped != null) {
            content = boldWrapped.groupValues[1].trim()
            explicitBold = true
        } else {
            content = content.replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
        }

        val cleanTrimmed = content.trim()
        if (cleanTrimmed.isEmpty()) {
            return StyledJudicialLine(
                text = "",
                alignment = CourtTextAlignment.LEFT,
                isBold = false,
                isSectionHeading = false
            )
        }

        val normalizedToken = cleanTrimmed.replace(Regex("\\s+"), "")
        val isHeading = centeredHeadingTokens.contains(normalizedToken) ||
            (cleanTrimmed.length <= 28 && (
                cleanTrimmed == "ፍ ር ድ" ||
                    cleanTrimmed == "ው ሳ ኔ" ||
                    cleanTrimmed == "ብ ይ ን" ||
                    cleanTrimmed == "ት ዕ ዛ ዝ"
                ))

        val isSignatureLine = cleanTrimmed.contains("ፊርማ አለበት") ||
            cleanTrimmed.contains("የዳኛው ፊርማ") ||
            cleanTrimmed.contains("የዳኞች ፊርማ") ||
            cleanTrimmed.contains("የችሎቱ ፊርማ")

        val isMetadataLine = metadataPrefixes.any { prefix ->
            cleanTrimmed.startsWith(prefix)
        } && cleanTrimmed.length <= 120

        val isNumberedOrder = Regex("^\\d+[\\.\\)]\\s+.*").matches(cleanTrimmed)

        val resolvedAlign = when {
            explicitAlign != null -> explicitAlign!!
            isHeading -> CourtTextAlignment.CENTER
            isSignatureLine -> CourtTextAlignment.RIGHT
            overrideAlignment != null -> overrideAlignment
            isMetadataLine || isNumberedOrder -> CourtTextAlignment.LEFT
            else -> CourtTextAlignment.JUSTIFY
        }

        val resolvedBold = explicitBold || isHeading || isSignatureLine || hadMarkdownHeading

        return StyledJudicialLine(
            text = cleanTrimmed,
            alignment = resolvedAlign,
            isBold = resolvedBold,
            isSectionHeading = isHeading
        )
    }

    /**
     * Strips formatting tags ([CENTER], [RIGHT], [LEFT], [JUSTIFY], [BOLD]) for clean
     * clipboard copy, TTS voice reading, and compact list previews.
     */
    fun toPlainText(rawText: String): String {
        if (rawText.isBlank()) return ""
        return rawText
            .replace("\r\n", "\n")
            .split("\n")
            .joinToString("\n") { line ->
                val match = leadingTagRegex.find(line)
                val body = if (match != null) line.removePrefix(match.value) else line
                body.trimStart().replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
            }
    }

    /**
     * Analyzes the visual alignment and font-weight blueprint of an uploaded sample document
     * so Gemini reproduces its exact Middle/Center, Left, Right, and Bold layout.
     */
    fun summarizeLayoutProfile(rawText: String): String {
        val lines = parseStyledLines(rawText).filter { it.text.isNotBlank() }
        if (lines.isEmpty()) return "መደበኛ የፍርድ ቤት አቀማመጥ"

        val headerLines = lines.take(6)
        val headerCaseAlign = headerLines.firstOrNull {
            it.text.startsWith("የመ/ቁ") || it.text.startsWith("መ/ቁ") || it.text.startsWith("ቀን")
        }?.alignment ?: CourtTextAlignment.LEFT

        val headingAlign = lines.firstOrNull { it.isSectionHeading }?.alignment ?: CourtTextAlignment.CENTER
        val signatureAlign = lines.lastOrNull {
            it.text.contains("ፊርማ")
        }?.alignment ?: CourtTextAlignment.RIGHT

        val bodyCounts = lines.filter { !it.isSectionHeading && it.text.length > 50 }
            .groupingBy { it.alignment }
            .eachCount()
        val dominantBodyAlign = bodyCounts.maxByOrNull { it.value }?.key ?: CourtTextAlignment.JUSTIFY

        val hasBoldHeaders = lines.any { it.isBold }

        return buildString {
            append("ራስጌ (የመ/ቁ፣ ቀን)=[${headerCaseAlign.name}] | ")
            append("ዋና ርዕሶች (ፍርድ/ብይን/ውሳኔ/ትዕዛዝ)=[${headingAlign.name}]${if (hasBoldHeaders) "+[BOLD]" else ""} | ")
            append("ዋና አንቀጾች=[${dominantBodyAlign.name}] | ")
            append("ፊርማ=[${signatureAlign.name}]")
        }
    }
}

package com.example.util

import com.example.data.CaseEntity

enum class CitationSeverity {
    OK,
    WARNING
}

enum class CitationCategory(val amharicLabel: String) {
    CIVIL_CODE("ፍትሐ ብሔር ሕግ"),
    CIVIL_PROCEDURE("ፍ/ብ/ሥ/ሥ/ሕግ"),
    CRIMINAL_CODE("ወንጀል ሕግ / ሥነ ሥርዓት"),
    CONSTITUTION("ሕገ መንግሥት"),
    CASSATION("የሰበር ሰሚ ችሎት ውሳኔ"),
    PROCLAMATION("አዋጅ")
}

data class LegalCitationItem(
    val rawMatch: String,
    val category: CitationCategory,
    val normalizedKey: String,
    val count: Int,
    val severity: CitationSeverity,
    val noteAmharic: String,
    val archiveMatchesCount: Int = 0
)

data class CitationAuditReport(
    val totalCitations: Int,
    val uniqueCitations: Int,
    val warningCount: Int,
    val items: List<LegalCitationItem>
)

object CitationChecker {
    private val CIVIL_CODE_REGEX = Regex(
        """(?:ፍ/ብ/ሕ(?:ግ)?|የፍ/ብ/ሕ(?:ግ)?|የፍትሐ\s*ብሔር\s*ሕግ)[^\n።፣]{0,28}?(?:ቁ\.?|አንቀጽ|ቁጥር)?\s*(\d{1,4})(?:\s*\([^)]+\))?"""
    )
    private val CIVIL_PROC_REGEX = Regex(
        """(?:ፍ/ሥ/ሥ/ሕ(?:ግ)?|የፍ/ሥ/ሥ/ሕ(?:ግ)?|ፍ/ብ/ሥ/ሥ/ሕ(?:ግ)?|የፍትሐ\s*ብሔር\s*ሥነ\s*ሥርዓት\s*ሕግ)[^\n።፣]{0,28}?(?:ቁ\.?|አንቀጽ|ቁጥር)?\s*(\d{1,4})(?:\s*\([^)]+\))?"""
    )
    private val CRIMINAL_REGEX = Regex(
        """(?:ወ/ሕ(?:ግ)?|የወ/ሕ(?:ግ)?|ወ/ሥ/ሥ/ሕ(?:ግ)?|የወንጀል\s*ሕግ)[^\n።፣]{0,28}?(?:ቁ\.?|አንቀጽ|ቁጥር)?\s*(\d{1,4})(?:\s*\([^)]+\))?"""
    )
    private val CONSTITUTION_REGEX = Regex(
        """(?:ሕገ\s*መንግሥት|የኢ\.ፌ\.ዲ\.ሪ\s*ሕገ\s*መንግሥት|የኢፌዴሪ\s*ሕገ\s*መንግሥት)[^\n።፣]{0,28}?(?:ቁ\.?|አንቀጽ|ቁጥር)?\s*(\d{1,3})(?:\s*\([^)]+\))?"""
    )
    private val CASSATION_REGEX = Regex(
        """(?:ሰበር\s*(?:ሰሚ\s*ችሎት)?[^\n።]{0,36}?(?:መ/ቁ|መዝገብ\s*ቁጥር|ቁ\.?)\s*[:፡]?\s*(\d{4,7}))|(?:ቅጽ\s*(\d{1,2})[^\n።]{0,24}?(?:መ/ቁ|ቁ\.?)\s*[:፡]?\s*(\d{4,7}))"""
    )
    private val PROCLAMATION_REGEX = Regex(
        """አዋጅ\s*(?:ቁጥር|ቁ\.?)?\s*(\d{2,4}/\d{2,4})"""
    )

    fun analyze(draftText: String, archivedCases: List<CaseEntity> = emptyList()): CitationAuditReport {
        val cleaned = draftText.trim()
        if (cleaned.isBlank()) {
            return CitationAuditReport(0, 0, 0, emptyList())
        }

        val hits = linkedMapOf<String, MutableList<Pair<String, CitationCategory>>>()

        fun collect(regex: Regex, category: CitationCategory, keyBuilder: (MatchResult) -> String) {
            regex.findAll(cleaned).forEach { match ->
                val raw = match.value.trim().take(72)
                val key = keyBuilder(match)
                if (key.isNotBlank()) {
                    hits.getOrPut(key) { mutableListOf() }.add(raw to category)
                }
            }
        }

        collect(CIVIL_PROC_REGEX, CitationCategory.CIVIL_PROCEDURE) { "ፍ/ሥ/ሥ/ሕ ${it.groupValues[1]}" }
        collect(CIVIL_CODE_REGEX, CitationCategory.CIVIL_CODE) { "ፍ/ብ/ሕ ${it.groupValues[1]}" }
        collect(CRIMINAL_REGEX, CitationCategory.CRIMINAL_CODE) { "ወ/ሕ ${it.groupValues[1]}" }
        collect(CONSTITUTION_REGEX, CitationCategory.CONSTITUTION) { "ሕገ መንግሥት ${it.groupValues[1]}" }
        collect(CASSATION_REGEX, CitationCategory.CASSATION) { m ->
            val fileNo = m.groupValues[1].ifBlank { m.groupValues[3] }
            val vol = m.groupValues[2]
            if (vol.isNotBlank()) "ሰበር ቅጽ $vol መ/ቁ $fileNo" else "ሰበር መ/ቁ $fileNo"
        }
        collect(PROCLAMATION_REGEX, CitationCategory.PROCLAMATION) { "አዋጅ ${it.groupValues[1]}" }

        val items = hits.map { (normalizedKey, occurrences) ->
            val first = occurrences.first()
            val category = first.second
            val num = normalizedKey.filter { it.isDigit() }.toIntOrNull()
            val (severity, note) = evaluateCitation(category, num, first.first, normalizedKey)

            val archiveMatches = if (archivedCases.isNotEmpty()) {
                val needle = normalizedKey.substringAfterLast(' ')
                if (needle.length >= 2) {
                    archivedCases.count { entity ->
                        entity.draftText.contains(needle, ignoreCase = true)
                    }
                } else {
                    0
                }
            } else {
                0
            }

            LegalCitationItem(
                rawMatch = first.first,
                category = category,
                normalizedKey = normalizedKey,
                count = occurrences.size,
                severity = severity,
                noteAmharic = note,
                archiveMatchesCount = archiveMatches
            )
        }.sortedWith(compareByDescending<LegalCitationItem> { it.severity == CitationSeverity.WARNING }.thenBy { it.category.ordinal })

        val total = items.sumOf { it.count }
        val warnings = items.count { it.severity == CitationSeverity.WARNING }
        return CitationAuditReport(
            totalCitations = total,
            uniqueCitations = items.size,
            warningCount = warnings,
            items = items
        )
    }

    private fun evaluateCitation(
        category: CitationCategory,
        number: Int?,
        rawMatch: String,
        normalizedKey: String
    ): Pair<CitationSeverity, String> {
        return when (category) {
            CitationCategory.CIVIL_CODE -> when {
                number == null -> CitationSeverity.WARNING to "የአንቀጽ ቁጥር በግልጽ አልተጻፈም።"
                number !in 1..3367 -> CitationSeverity.WARNING to "የኢትዮጵያ ፍትሐ ብሔር ሕግ አንቀጾች ከ1 እስከ 3367 ናቸው፤ እባክዎ ቁጥሩን ያረጋግጡ።"
                else -> CitationSeverity.OK to "ትክክለኛ የፍ/ብ/ሕ አንቀጽ አጠቃቀስ።"
            }
            CitationCategory.CIVIL_PROCEDURE -> when {
                number == null -> CitationSeverity.WARNING to "የፍ/ሥ/ሥ/ሕ አንቀጽ ቁጥር አልተገኘም።"
                number !in 1..482 -> CitationSeverity.WARNING to "የፍ/ሥ/ሥ/ሕ አንቀጾች ከ1 እስከ 482 ናቸው፤ እባክዎ ያረጋግጡ።"
                else -> CitationSeverity.OK to "ትክክለኛ የፍ/ሥ/ሥ/ሕ አንቀጽ አጠቃቀስ።"
            }
            CitationCategory.CONSTITUTION -> when {
                number == null -> CitationSeverity.WARNING to "የሕገ መንግሥት አንቀጽ ቁጥር አልተገኘም።"
                number !in 1..106 -> CitationSeverity.WARNING to "የኢፌዴሪ ሕገ መንግሥት አንቀጾች ከ1 እስከ 106 ናቸው፤ ያረጋግጡ።"
                else -> CitationSeverity.OK to "ትክክለኛ የሕገ መንግሥት አንቀጽ።"
            }
            CitationCategory.CRIMINAL_CODE -> when {
                number == null -> CitationSeverity.WARNING to "የወ/ሕ አንቀጽ ቁጥር አልተገኘም።"
                number !in 1..865 -> CitationSeverity.WARNING to "የአንቀጽ ቁጥሩን ያረጋግጡ (ወ/ሕ 1–865)።"
                else -> CitationSeverity.OK to "ትክክለኛ የወ/ሕ አንቀጽ አጠቃቀስ።"
            }
            CitationCategory.CASSATION -> {
                if (!normalizedKey.contains("ቅጽ") && !rawMatch.contains("ቅጽ")) {
                    CitationSeverity.WARNING to "የሰበር ቅጽ ቁጥር ቢጨመር ዋቢነቱን የበለጠ ያጠናክራል።"
                } else {
                    CitationSeverity.OK to "የሰበር ሰሚ ችሎት ዋቢ (ቅጽና መ/ቁ ተጠቅሷል)።"
                }
            }
            CitationCategory.PROCLAMATION -> {
                CitationSeverity.OK to "የአዋጅ ቁጥርና ዓመተ ምህረት ተጠቅሷል።"
            }
        }
    }
}

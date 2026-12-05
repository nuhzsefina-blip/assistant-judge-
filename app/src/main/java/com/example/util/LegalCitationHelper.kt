package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import java.net.URLEncoder

enum class CitationCategory(
    val titleAmharic: String,
    val iconEmoji: String,
    val badgeColor: Long
) {
    CASSATION("የሰበር አስገዳጅ ውሳኔ", "⚖️", 0xFF0D5E57),
    PROCLAMATION("አዋጅ", "📜", 0xFF0F766E),
    REGULATION("ደንብ", "📑", 0xFF0284C7),
    CIVIL_CODE("የፍትሐብሔር ህግ", "📘", 0xFFD97706),
    CIVIL_PROCEDURE("የፍትሐብሔር ሥነ-ሥርዓት", "⚖️", 0xFFB45309),
    CRIMINAL_CODE("የወንጀል ህግ", "📕", 0xFFDC2626),
    COMMERCIAL_CODE("የንግድ ህግ", "💼", 0xFF4F46E5),
    CONSTITUTION("ህገ-መንግስት", "🏛️", 0xFF7C3AED),
    HARARI_LAW("የሐረሪ ክልል ህግ", "🕌", 0xFF059669),
    GENERAL_ARTICLE("የህግ ድንጋጌ", "📌", 0xFF475569)
}

data class LegalCitation(
    val rawMatch: String,
    val category: CitationCategory,
    val formattedTitle: String,
    val shortLabel: String,
    val inAppSearchQuery: String,
    val onlineDatabaseUrl: String,
    val startIndex: Int = 0,
    val endIndex: Int = 0
)

object LegalCitationHelper {

    private const val ONLINE_LAW_BASE = "https://chilot.me/?s="
    private const val ETHIOPIAN_LEGAL_BRIEF = "https://www.google.com/search?q="

    // Regular Expression Patterns for Ethiopian & Harari Regional Citations
    private val CASSATION_REGEX = Regex(
        "(?:የፌዴራል\\s+ጠቅላይ\\s+ፍርድ\\s+ቤት\\s+)?የሰበር\\s+(?:ሰሚ\\s+ችሎት\\s+)?(?:መዝገብ\\s+|ውሳኔ\\s+)?(?:ቁጥር|መ/ቁ)\\s*[:፡-]?\\s*(\\d+)",
        RegexOption.IGNORE_CASE
    )
    private val CASSATION_VOLUME_REGEX = Regex(
        "የሰበር\\s+(?:ውሳኔ|ውሳኔዎች)\\s+ቅጽ\\s*[:፡-]?\\s*(\\d+)",
        RegexOption.IGNORE_CASE
    )
    private val CIVIL_PROCEDURE_REGEX = Regex(
        "የፍትሐብሔር\\s+ሥነ[- ]ሥርዓት\\s+(?:ህግ|ሕግ)\\s+(?:ቁጥር|ቁ\\.|አንቀጽ|አንቀፅ)\\s*[:፡-]?\\s*(\\d+(?:\\s*\\([0-9a-zA-Zሀ-ፐ]+\\))*)",
        RegexOption.IGNORE_CASE
    )
    private val CIVIL_CODE_REGEX = Regex(
        "የፍትሐብሔር\\s+(?:ህግ|ሕግ)\\s+(?:ቁጥር|ቁ\\.|አንቀጽ|አንቀፅ)\\s*[:፡-]?\\s*(\\d+(?:\\s*\\([0-9a-zA-Zሀ-ፐ]+\\))*)",
        RegexOption.IGNORE_CASE
    )
    private val CRIMINAL_CODE_REGEX = Regex(
        "የወንጀል\\s+(?:ህግ|ሕግ)\\s+(?:ቁጥር|ቁ\\.|አንቀጽ|አንቀፅ)\\s*[:፡-]?\\s*(\\d+(?:\\s*\\([0-9a-zA-Zሀ-ፐ]+\\))*)",
        RegexOption.IGNORE_CASE
    )
    private val COMMERCIAL_CODE_REGEX = Regex(
        "የንግድ\\s+(?:ህግ|ሕግ)\\s+(?:ቁጥር|ቁ\\.|አንቀጽ|አንቀፅ)\\s*[:፡-]?\\s*(\\d+(?:\\s*\\([0-9a-zA-Zሀ-ፐ]+\\))*)",
        RegexOption.IGNORE_CASE
    )
    private val PROCLAMATION_REGEX = Regex(
        "(?:አዋጅ|የአዋጅ)\\s+ቁጥር\\s*[:፡-]?\\s*(\\d+(?:[/／]\\d+)?)",
        RegexOption.IGNORE_CASE
    )
    private val REGULATION_REGEX = Regex(
        "(?:የሚኒስትሮች\\s+ምክር\\s+ቤት\\s+)?ደንብ\\s+ቁጥር\\s*[:፡-]?\\s*(\\d+(?:[/／]\\d+)?)",
        RegexOption.IGNORE_CASE
    )
    private val HARARI_LAW_REGEX = Regex(
        "የሐረሪ\\s+ክልል\\s+(?:ህገ[- ]መንግስት|አዋጅ|ደንብ)\\s*(?:ቁጥር\\s*)?[:፡-]?\\s*(\\d+(?:[/／]\\d+)?)?",
        RegexOption.IGNORE_CASE
    )
    private val CONSTITUTION_REGEX = Regex(
        "(?:የኢፌዴሪ\\s+)?ህገ[- ]መንግስት\\s+አንቀጽ\\s*[:፡-]?\\s*(\\d+(?:\\s*\\([0-9a-zA-Zሀ-ፐ]+\\))*)",
        RegexOption.IGNORE_CASE
    )
    private val GENERAL_ARTICLE_REGEX = Regex(
        "በአንቀጽ\\s*[:፡-]?\\s*(\\d+(?:\\s*\\([0-9a-zA-Zሀ-ፐ]+\\))*)|አንቀጽ\\s*[:፡-]?\\s*(\\d+(?:\\s*\\([0-9a-zA-Zሀ-ፐ]+\\))*)",
        RegexOption.IGNORE_CASE
    )

    /**
     * Extracts and automatically formats all legal citations present in a document or chat response.
     */
    fun extractLegalCitations(text: String): List<LegalCitation> {
        if (text.isBlank()) return emptyList()

        val results = mutableListOf<LegalCitation>()
        val foundKeys = mutableSetOf<String>()

        fun addMatch(
            match: MatchResult,
            category: CitationCategory,
            titleBuilder: (String) -> String,
            shortLabelBuilder: (String) -> String,
            searchQueryBuilder: (String) -> String,
            urlBuilder: (String) -> String
        ) {
            val raw = match.value
            val capture = match.groupValues.getOrNull(1)?.trim() ?: raw
            val formattedTitle = titleBuilder(capture)
            val dedupeKey = formattedTitle.trim().lowercase()

            if (dedupeKey !in foundKeys) {
                foundKeys.add(dedupeKey)
                results.add(
                    LegalCitation(
                        rawMatch = raw,
                        category = category,
                        formattedTitle = formattedTitle,
                        shortLabel = shortLabelBuilder(capture),
                        inAppSearchQuery = searchQueryBuilder(capture),
                        onlineDatabaseUrl = urlBuilder(capture),
                        startIndex = match.range.first,
                        endIndex = match.range.last + 1
                    )
                )
            }
        }

        // 1. Cassation Case Number
        CASSATION_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.CASSATION,
                titleBuilder = { "የሰበር መዝገብ ቁጥር $it" },
                shortLabelBuilder = { "ሰበር መ/ቁ $it" },
                searchQueryBuilder = { "የሰበር መዝገብ ቁጥር $it" },
                urlBuilder = { buildOnlineSearchUrl("የፌዴራል ጠቅላይ ፍርድ ቤት የሰበር መዝገብ ቁጥር $it") }
            )
        }

        // 2. Cassation Volume
        CASSATION_VOLUME_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.CASSATION,
                titleBuilder = { "የሰበር ውሳኔ ቅጽ $it" },
                shortLabelBuilder = { "ሰበር ቅጽ $it" },
                searchQueryBuilder = { "የሰበር ውሳኔዎች ቅጽ $it" },
                urlBuilder = { buildOnlineSearchUrl("የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ቅጽ $it") }
            )
        }

        // 3. Civil Procedure Code
        CIVIL_PROCEDURE_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.CIVIL_PROCEDURE,
                titleBuilder = { "የፍትሐብሔር ሥነ-ሥርዓት ህግ ቁጥር $it" },
                shortLabelBuilder = { "ፍትሐ/ሥ/ሥ ቁ. $it" },
                searchQueryBuilder = { "የፍትሐብሔር ሥነ ሥርዓት ህግ ቁጥር $it" },
                urlBuilder = { buildOnlineSearchUrl("የፍትሐብሔር ሥነ ሥርዓት ህግ ቁጥር $it") }
            )
        }

        // 4. Civil Code
        CIVIL_CODE_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.CIVIL_CODE,
                titleBuilder = { "የፍትሐብሔር ህግ ቁጥር $it" },
                shortLabelBuilder = { "ፍትሐ/ህግ ቁ. $it" },
                searchQueryBuilder = { "የፍትሐብሔር ህግ ቁጥር $it" },
                urlBuilder = { buildOnlineSearchUrl("የኢትዮጵያ ፍትሐብሔር ህግ ቁጥር $it") }
            )
        }

        // 5. Criminal Code
        CRIMINAL_CODE_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.CRIMINAL_CODE,
                titleBuilder = { "የወንጀል ህግ አንቀጽ $it" },
                shortLabelBuilder = { "ወንጀል/ህግ አንቀጽ $it" },
                searchQueryBuilder = { "የወንጀል ህግ አንቀጽ $it" },
                urlBuilder = { buildOnlineSearchUrl("የኢትዮጵያ የወንጀል ህግ አንቀጽ $it") }
            )
        }

        // 6. Commercial Code
        COMMERCIAL_CODE_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.COMMERCIAL_CODE,
                titleBuilder = { "የንግድ ህግ አንቀጽ $it" },
                shortLabelBuilder = { "ንግድ/ህግ አንቀጽ $it" },
                searchQueryBuilder = { "የንግድ ህግ አንቀጽ $it" },
                urlBuilder = { buildOnlineSearchUrl("የኢትዮጵያ የንግድ ህግ አንቀጽ $it") }
            )
        }

        // 7. Federal Proclamations
        PROCLAMATION_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.PROCLAMATION,
                titleBuilder = { "አዋጅ ቁጥር $it" },
                shortLabelBuilder = { "አዋጅ $it" },
                searchQueryBuilder = { "አዋጅ ቁጥር $it" },
                urlBuilder = { buildOnlineSearchUrl("የፌዴራል ነጋሪት ጋዜጣ አዋጅ ቁጥር $it") }
            )
        }

        // 8. Regulations
        REGULATION_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.REGULATION,
                titleBuilder = { "ደንብ ቁጥር $it" },
                shortLabelBuilder = { "ደንብ $it" },
                searchQueryBuilder = { "ደንብ ቁጥር $it" },
                urlBuilder = { buildOnlineSearchUrl("የሚኒስትሮች ምክር ቤት ደንብ ቁጥር $it") }
            )
        }

        // 9. Harari Regional Laws
        HARARI_LAW_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.HARARI_LAW,
                titleBuilder = { "የሐረሪ ክልል ህግ $it" },
                shortLabelBuilder = { "ሐረሪ ህግ $it" },
                searchQueryBuilder = { "የሐረሪ ክልል አዋጅ $it" },
                urlBuilder = { buildOnlineSearchUrl("የሐረሪ ክልል ህግ እና አዋጅ $it") }
            )
        }

        // 10. Constitution
        CONSTITUTION_REGEX.findAll(text).forEach { m ->
            addMatch(
                match = m,
                category = CitationCategory.CONSTITUTION,
                titleBuilder = { "የኢፌዴሪ ህገ-መንግስት አንቀጽ $it" },
                shortLabelBuilder = { "ህገ-መንግስት አንቀጽ $it" },
                searchQueryBuilder = { "የኢፌዴሪ ህገ መንግስት አንቀጽ $it" },
                urlBuilder = { buildOnlineSearchUrl("የኢፌዴሪ ህገ መንግስት አንቀጽ $it") }
            )
        }

        return results
    }

    /**
     * Builds an AnnotatedString highlighting citations with emerald color and bold styling.
     */
    fun formatTextWithCitations(
        text: String,
        highlightColor: Color = Color(0xFF0F766E)
    ): AnnotatedString {
        val citations = extractLegalCitations(text)
        if (citations.isEmpty()) return AnnotatedString(text)

        return buildAnnotatedString {
            append(text)
            for (cit in citations) {
                // Find all occurrences of the rawMatch in text
                var startIndex = text.indexOf(cit.rawMatch)
                while (startIndex >= 0) {
                    val endIndex = startIndex + cit.rawMatch.length
                    addStyle(
                        style = SpanStyle(
                            color = highlightColor,
                            fontWeight = FontWeight.Bold
                        ),
                        start = startIndex,
                        end = endIndex
                    )
                    addStringAnnotation(
                        tag = "CITATION_URL",
                        annotation = cit.onlineDatabaseUrl,
                        start = startIndex,
                        end = endIndex
                    )
                    addStringAnnotation(
                        tag = "CITATION_QUERY",
                        annotation = cit.inAppSearchQuery,
                        start = startIndex,
                        end = endIndex
                    )
                    startIndex = text.indexOf(cit.rawMatch, endIndex)
                }
            }
        }
    }

    /**
     * Launches external browser intent to look up the citation on online legal databases.
     */
    fun openCitationInOnlineDatabase(context: Context, citation: LegalCitation) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, citation.onlineDatabaseUrl.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "የህግ ድረ-ገጹን መክፈት አልተቻለም: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildOnlineSearchUrl(query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            "$ONLINE_LAW_BASE$encoded"
        } catch (e: Exception) {
            "$ETHIOPIAN_LEGAL_BRIEF$query"
        }
    }
}

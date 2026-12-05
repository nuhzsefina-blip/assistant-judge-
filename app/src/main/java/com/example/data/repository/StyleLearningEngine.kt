package com.example.data.repository

import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.QualityReward
import com.example.data.model.JudgmentType
import com.example.util.JudicialDocumentLayoutHelper
import kotlin.math.sqrt

data class StyleMatchResult(
    val caseEntity: ArchivedCaseEntity,
    val score: Double,
    val matchedTerms: List<String>
)

data class StyleLearningContext(
    val totalStyleLearnedCount: Int,
    val uploadedReferenceCount: Int,
    val excellentRatedCount: Int,
    val matchedExamples: List<StyleMatchResult>,
    val extractedLegalPhrases: List<String>,
    val promptInjectionBlock: String
)

/**
 * Deep Case Study, Similar-Case Source Retrieval & Style Learning Engine.
 * Strictly prioritizes user-uploaded court samples (`isStyleReference = true`) as the
 * primary writing, legal-reasoning, and visual-alignment blueprint (`[CENTER]`, `[LEFT]`,
 * `[RIGHT]`, `[JUSTIFY]`, `[BOLD]`), and matches similar issues as authoritative source material.
 */
object StyleLearningEngine {

    private val legalDomainMarkers = listOf(
        "ይግባኝ", "መልስ ሰጪ", "መልስ ሰጭ", "ከሳሽ", "ተከሳሽ", "ጭብጥ", "ውሳኔ", "ብይን",
        "ፍ/ሥ/ሥ", "ፍ/ሕግ", "ፍትሐብሔር", "ሰበር", "ቅጽ", "አንቀፅ", "አንቀጽ", "ይርጋ",
        "ውል", "ካሳ", "ኪሳራ", "ዳኝነት", "ሥልጣን", "መቃወሚያ", "ማስረጃ",
        "ርትዕ", "እግድ", "ውርስ", "ንብረት", "ቤት", "መሬት", "ይዞታ", "ኪራይ",
        "ባልና ሚስት", "ፍቺ", "ቀለብ", "አሰሪና ሰራተኛ", "ስንብት", "ብድር", "ቼክ",
        "ወለድ", "ሐራጅ", "መያዣ", "አፈጻጸም", "348", "244", "1731", "1845", "መዝገብ"
    )

    fun buildStyleLearningContext(
        allCases: List<ArchivedCaseEntity>,
        targetType: JudgmentType,
        caseNumber: String,
        customNotes: String,
        judges: List<String>,
        documentTexts: List<String>
    ): StyleLearningContext {
        val uploadedRefs = allCases.filter { it.isStyleReference }
        val excellentCases = allCases.filter { it.qualityReward == QualityReward.EXCELLENT.code }
        val totalLearnedCount = allCases.count {
            it.isStyleReference || it.qualityReward == QualityReward.EXCELLENT.code
        }

        // Exclude BAD-rated records, chats, and generic summaries from style/source learning
        val eligibleCases = allCases.filter {
            it.qualityReward != QualityReward.BAD.code &&
                it.judgmentText.isNotBlank() &&
                it.category != "ውይይት" &&
                it.category != "ማጠቃለያ"
        }

        val queryCorpus = buildString {
            append(targetType.labelAmharic).append(" ")
            append(caseNumber).append(" ")
            append(customNotes).append(" ")
            append(judges.joinToString(" ")).append(" ")
            documentTexts.forEach { append(it.take(4000)).append(" ") }
        }
        val queryTokens = tokenizeAmharic(queryCorpus)

        val scored = eligibleCases.map { entity ->
            val entityType = JudgmentType.fromLabel(entity.category)
            val typeMatchBoost = if (entityType == targetType) 3.5 else 0.2
            // Uploaded training samples are strictly the authoritative source & style blueprint
            val styleRefBoost = if (entity.isStyleReference) 6.0 else 0.0
            val typePlusRefBonus = if (entity.isStyleReference && entityType == targetType) 2.5 else 0.0
            val qualityBoost = when (entity.qualityReward) {
                QualityReward.EXCELLENT.code -> 1.8
                QualityReward.GOOD.code -> 0.5
                else -> 0.0
            }

            val plainSampleText = JudicialDocumentLayoutHelper.toPlainText(entity.judgmentText)
            val docTokens = tokenizeAmharic(entity.title + " " + plainSampleText.take(6000))
            val semanticSim = cosineSimilarity(queryTokens, docTokens)
            val overlapTerms = queryTokens.keys.intersect(docTokens.keys)
                .filter { it.length >= 2 }
                .sortedByDescending { term ->
                    if (legalDomainMarkers.any { term.contains(it) }) 2 else 1
                }
                .take(12)

            val legalOverlapBoost = overlapTerms.count { term ->
                legalDomainMarkers.any { term.contains(it) }
            } * 0.45

            val totalScore = typeMatchBoost +
                styleRefBoost +
                typePlusRefBonus +
                qualityBoost +
                (semanticSim * 10.0) +
                legalOverlapBoost

            StyleMatchResult(
                caseEntity = entity,
                score = totalScore,
                matchedTerms = overlapTerms
            )
        }.sortedByDescending { it.score }

        // Strictly prioritize uploaded training samples (isStyleReference = true) matching targetType first
        val uploadedScored = scored.filter { it.caseEntity.isStyleReference }
        val uploadedSameType = uploadedScored.filter {
            JudgmentType.fromLabel(it.caseEntity.category) == targetType
        }
        val selected = when {
            uploadedSameType.isNotEmpty() -> uploadedSameType.take(3)
            uploadedScored.isNotEmpty() -> uploadedScored.take(3)
            else -> {
                val sameTypeTop = scored.filter { JudgmentType.fromLabel(it.caseEntity.category) == targetType }.take(2)
                if (sameTypeTop.isNotEmpty()) sameTypeTop else scored.take(2)
            }
        }

        val extractedPhrases = extractKeyLegalPhrases(selected.map { it.caseEntity })

        val promptBlock = buildString {
            if (selected.isNotEmpty()) {
                val primaryMatch = selected.first()
                val primaryLayout = JudicialDocumentLayoutHelper.summarizeLayoutProfile(primaryMatch.caseEntity.judgmentText)

                appendLine("=== [ጥብቅ የዳኝነት መመሪያ] ከተጫኑ የመማሪያ መዝገቦች የተገኘ ቀዳሚ ስልት እና ምንጭ (STRICT SOURCE & STYLE BLUEPRINT) ===")
                appendLine("የተገኙ ተዛማጅ የመማሪያ ናሙናዎች (${selected.size}):")
                appendLine("• ዋና ተመሳሳይ ጉዳይ ምንጭ (Primary Source Case): መ/ቁ ${primaryMatch.caseEntity.caseNumber} (${primaryMatch.caseEntity.title})")
                if (primaryMatch.matchedTerms.isNotEmpty()) {
                    appendLine("• ከአሁኑ መዝገብ ጋር የተመሳሰሉ ቁልፍ ጉዳዮች/ቃላት: ${primaryMatch.matchedTerms.joinToString("፣ ")}")
                }
                appendLine("• የናሙናው የገጽ አቀማመጥና Font Style (Layout Profile): $primaryLayout")
                if (extractedPhrases.isNotEmpty()) {
                    appendLine("• ከናሙናዎቹ የተወሰዱ ቋሚ የዳኝነት ሐረጎች: ${extractedPhrases.joinToString(" | ")}")
                }
                appendLine()
                appendLine("[ግዴታ ትዕዛዞች]:")
                appendLine("1. ከታች የቀረቡትን የተጫኑ ናሙናዎች በጥልቀት አጥንተህ ልክ እንደነሱ አወቃቀር፣ አረፍተ ነገር አመሰራረት፣ ስርዓተ ነጥብ (:- / ፦ / ፤) እና የህግ አቀራረብ አዘጋጅ።")
                appendLine("2. ተመሳሳይ ጭብጥ፣ ክርክር ወይም የህግ ድንጋጌ በናሙናው ውስጥ ካለ ያንን ናሙና እንደ ቀጥተኛ ምንጭ (Source Precedent) ተጠቅመህ ለአዲሱ መዝገብ ፍሬ ነገሮች አዋህደው።")
                appendLine("3. በናሙናዎቹ ላይ ያሉትን [CENTER], [LEFT], [RIGHT], [JUSTIFY], [BOLD] የአሰላለፍና የፊደል ስልት መመሪያዎች በትክክል ተከተል።")
                appendLine()

                selected.forEachIndexed { index, match ->
                    val c = match.caseEntity
                    val roleLabel = if (index == 0) "ዋና ምንጭና የስልት መሪ (PRIMARY SOURCE)" else "ተጨማሪ የመማሪያ ናሙና ${index + 1}"
                    val badge = buildList {
                        if (c.isStyleReference) add("ለመማሪያ የተጫነ ናሙና")
                        if (!c.sourceFileName.isNullOrBlank()) add("ፋይል: ${c.sourceFileName}")
                        if (c.qualityReward == QualityReward.EXCELLENT.code) add("⭐ እጅግ በጣም ጥሩ")
                    }.joinToString(" | ").ifBlank { "የተመዘገበ መዝገብ" }

                    val charLimit = if (index == 0) 5500 else 3200
                    val sampleLayout = JudicialDocumentLayoutHelper.summarizeLayoutProfile(c.judgmentText)

                    appendLine("--- [$roleLabel] መ/ቁ: ${c.caseNumber} | $badge ---")
                    appendLine("የዚህ ናሙና አቀማመጥ: $sampleLayout")
                    appendLine(c.judgmentText.take(charLimit))
                    appendLine()
                }
                appendLine("=== የመማሪያ መዝገቦች ምንጭና ስልት መጨረሻ ===")
            }
        }

        return StyleLearningContext(
            totalStyleLearnedCount = totalLearnedCount,
            uploadedReferenceCount = uploadedRefs.size,
            excellentRatedCount = excellentCases.size,
            matchedExamples = selected,
            extractedLegalPhrases = extractedPhrases,
            promptInjectionBlock = promptBlock
        )
    }

    private fun extractKeyLegalPhrases(cases: List<ArchivedCaseEntity>): List<String> {
        val phrases = linkedSetOf<String>()
        val signatureOpeners = listOf(
            "ለዚህ ውሳኔ ምክንያት የሆነው",
            "ለዚህ ብይን ምክንያት የሆነው",
            "የግራ ቀኙ",
            "ወደ ያዝነው ጭብጥ ስንመለስ",
            "ወደ ያዝነው ጉዳይ ስንመለስ",
            "ወደ ሌላኛው ጭብጥ ስንመጣ",
            "በፍ/ሥ/ሥ ሕግ አንቀፅ",
            "የፌዴራል ሰበር ሰሚ ችሎት",
            "መዝገቡ ተዘግቷል"
        )
        val combined = cases.joinToString("\n") {
            JudicialDocumentLayoutHelper.toPlainText(it.judgmentText)
        }
        signatureOpeners.forEach { marker ->
            if (combined.contains(marker)) phrases.add(marker)
        }
        legalDomainMarkers.forEach { term ->
            if (combined.contains(term) && phrases.size < 16) {
                phrases.add(term)
            }
        }
        return phrases.toList()
    }

    private fun tokenizeAmharic(text: String): Map<String, Double> {
        val counts = mutableMapOf<String, Double>()
        val cleaned = text.replace(Regex("[\\p{Punct}፡።፣፤፥፦፧፨()\\[\\]]"), " ")
        val words = cleaned.split(Regex("\\s+")).filter { it.length >= 2 }
        for (word in words) {
            val weight = if (legalDomainMarkers.any { word.contains(it) }) 2.5 else 1.0
            counts[word] = (counts[word] ?: 0.0) + weight
        }
        return counts
    }

    private fun cosineSimilarity(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for ((k, v) in a) {
            normA += v * v
            val bv = b[k]
            if (bv != null) dot += v * bv
        }
        for (v in b.values) {
            normB += v * v
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 0.0) dot / denom else 0.0
    }
}

package com.example.data

enum class CaseType(
    val amharicLabel: String,
    val shortLabel: String,
    val partyALabel: String,
    val partyBLabel: String,
    val defaultJudges: String
) {
    APPEAL(
        amharicLabel = "የይግባኝ ውሳኔ",
        shortLabel = "ይግባኝ",
        partyALabel = "የይግባኝ ባይ ክስ/ቅሬታ ፎቶዎች",
        partyBLabel = "የመልስ ሰጪ መልስ ፎቶዎች",
        defaultJudges = "ኑህ መሀመድ፣ አብራሂም ረሺድ፣ ቲማጅ አብዱልቃድር"
    ),
    DIRECT(
        amharicLabel = "የቀጥታ ውሳኔ",
        shortLabel = "ቀጥታ",
        partyALabel = "የከሳሽ ክስ ፎቶዎች",
        partyBLabel = "የተከሳሽ መልስ/መከላከያ ፎቶዎች",
        defaultJudges = "ኑህ መሀመድ"
    ),
    DECREE(
        amharicLabel = "ብይን",
        shortLabel = "ብይን",
        partyALabel = "የከሳሽ ክስ ፎቶዎች",
        partyBLabel = "የተከሳሽ መቃወሚያ/መልስ ፎቶዎች",
        defaultJudges = "ኑህ መሀመድ"
    );

    companion object {
        fun fromName(name: String): CaseType =
            entries.firstOrNull { it.name == name } ?: DIRECT
    }
}

enum class DraftGrade(val amharicLabel: String) {
    NONE("ያልተመዘነ"),
    BAD("ዝቅተኛ"),
    GOOD("ጥሩ"),
    EXCELLENT("እጅግ በጣም ጥሩ");

    companion object {
        fun fromName(name: String): DraftGrade =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

enum class ThemeMode(val amharicLabel: String) {
    SYSTEM("እንደ ስልኩ"),
    LIGHT("ብርሃን"),
    DARK("ጨለማ");

    companion object {
        fun fromName(name: String): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

enum class AiModelOption(val modelId: String, val displayLabel: String) {
    HYDROGEN("gemini-4-hydrogen", "Gemini 4 Hydrogen (ነባሪ/ፈጣን)"),
    CARBON("gemini-4-carbon", "Gemini 4 Carbon (ጥልቅ ትንተና)"),
    FLASH_38("gemini-3.8-flash", "Gemini 3.8 Flash"),
    FLASH_LITE_35("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (ከፍተኛ ኮታ)");

    companion object {
        fun fromModelId(id: String): AiModelOption = when (id) {
            "gemini-4-argon" -> CARBON
            else -> entries.firstOrNull { it.modelId == id } ?: HYDROGEN
        }
    }
}

data class GroundedSource(
    val title: String,
    val uri: String
)

data class RefinementMessage(
    val role: String, // "user" or "model"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val sources: List<GroundedSource> = emptyList(),
    val searchSuggestionHtml: String = "",
    val attachmentLabel: String = ""
)

data class AttachedDocumentFile(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val localCachePath: String = "",
    val extractedText: String = "",
    val pageCountEstimate: Int = 0,
    val sizeBytes: Long = 0L
) {
    val isPdf: Boolean
        get() = mimeType == "application/pdf" || fileName.lowercase().endsWith(".pdf")
}

data class TriageChecklistItem(
    val label: String,
    val passed: Boolean,
    val note: String = ""
)

data class CaseTriageResult(
    val recommendedCaseType: CaseType,
    val legalDomain: String,
    val readinessScore: Int,
    val urgencyLevel: String,
    val decisionLabel: String,
    val summaryReason: String,
    val checklist: List<TriageChecklistItem>,
    val missingItems: List<String>
)

data class SemanticArchiveMatch(
    val caseId: String,
    val relevanceScore: Int,
    val reasonAmharic: String,
    val matchedConcepts: List<String> = emptyList()
)

enum class CourtLanguage(val amharicLabel: String, val englishPromptName: String) {
    AMHARIC("አማርኛ (Amharic)", "Amharic"),
    AFAAN_OROMOO("Afaan Oromoo", "Afaan Oromoo (Oromo)"),
    ENGLISH("English", "English"),
    HARARI("ሐረሪ (Harari)", "Harari (Adare)")
}

enum class LiveSessionMode(val amharicLabel: String) {
    LEGAL_CONVERSATION("ቀጥታ የሕግ ውይይት (Voice Chat)"),
    COURT_TRANSLATION("ቀጥታ የችሎት ትርጉም (Live Translate)")
}

enum class VoiceCommandAction {
    SEARCH_LEGAL_MODAL,
    SEARCH_GOOGLE_WEB,
    SEARCH_ARCHIVES,
    OPEN_ARCHIVE_CASE,
    OPEN_NEXT_ARCHIVE_CASE,
    OPEN_PREVIOUS_ARCHIVE_CASE,
    NEW_CASE,
    OPEN_TAB_WORKSPACE,
    OPEN_TAB_COMPANION,
    OPEN_TAB_ARCHIVES,
    RUN_TRIAGE,
    RUN_STEP1_SUMMARY,
    RUN_STEP2_DRAFT,
    SAVE_TO_ARCHIVE,
    EXPORT_PDF,
    OPEN_DOC_READER,
    OPEN_DRIVE_SYNC,
    ASK_COMPANION,
    UNKNOWN
}

data class VoiceCommandResult(
    val transcript: String,
    val action: VoiceCommandAction,
    val query: String = "",
    val fileNumber: String = "",
    val legalScope: String = "ALL",
    val useSmartSearch: Boolean = false,
    val feedbackAmharic: String = ""
)



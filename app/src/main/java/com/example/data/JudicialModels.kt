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
    ARGON("gemini-4-argon", "Gemini 4 Argon (ጥልቅ ትንተና)"),
    FLASH_38("gemini-3.8-flash", "Gemini 3.8 Flash");

    companion object {
        fun fromModelId(id: String): AiModelOption =
            entries.firstOrNull { it.modelId == id } ?: HYDROGEN
    }
}

data class RefinementMessage(
    val role: String, // "user" or "model"
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

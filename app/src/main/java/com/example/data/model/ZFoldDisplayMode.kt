package com.example.data.model

enum class ZFoldDisplayMode(
    val code: String,
    val labelAmharic: String,
    val descriptionAmharic: String
) {
    AUTO(
        code = "AUTO",
        labelAmharic = "አውቶማቲክ (Auto-Detect)",
        descriptionAmharic = "ስልኩ ሲታጠፍ ወደ ውጫዊ (Cover Screen)፣ ሲዘረጋ ወደ ውስጣዊ (Main Screen) በራሱ ይቀያየራል"
    ),
    FORCE_MAIN_SCREEN(
        code = "FORCE_MAIN_SCREEN",
        labelAmharic = "ውስጣዊ ስክሪን (Main Screen)",
        descriptionAmharic = "ሰፊ ባለሁለት አምድ (Dual-Pane) የዳኝነት የስራ ገበታ ሁልጊዜ ይሰራበታል"
    ),
    FORCE_COVER_SCREEN(
        code = "FORCE_COVER_SCREEN",
        labelAmharic = "ውጫዊ ስክሪን (Cover Screen)",
        descriptionAmharic = "ለአንድ እጅ ምቹ የሆነ ቀጠን ያለ የአንድ አምድ ገጽታ ሁልጊዜ ይሰራል"
    );

    companion object {
        fun fromCode(code: String?): ZFoldDisplayMode {
            return entries.find { it.code.equals(code, ignoreCase = true) } ?: AUTO
        }
    }
}

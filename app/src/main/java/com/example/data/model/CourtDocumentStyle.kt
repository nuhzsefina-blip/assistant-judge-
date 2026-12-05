package com.example.data.model

import androidx.compose.ui.text.style.TextAlign

enum class CourtTextAlignment(val code: String, val labelAmharic: String, val composeAlign: TextAlign) {
    JUSTIFY("JUSTIFY", "የተስተካከለ (Justify)", TextAlign.Justify),
    LEFT("LEFT", "ወደ ግራ (Left)", TextAlign.Start),
    CENTER("CENTER", "መሃል (Center)", TextAlign.Center),
    RIGHT("RIGHT", "ወደ ቀኝ (Right)", TextAlign.End);

    companion object {
        fun fromCode(code: String): CourtTextAlignment {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: JUSTIFY
        }
    }
}

enum class CourtLineSpacing(val value: Float, val labelAmharic: String) {
    SINGLE(1.15f, "1.15 (መደበኛ)"),
    LEGAL_STANDARD(1.5f, "1.5 (የፍርድ ቤት)"),
    DOUBLE(2.0f, "2.0 (ድርብ)");

    companion object {
        fun fromValue(value: Float): CourtLineSpacing {
            return entries.minByOrNull { kotlin.math.abs(it.value - value) } ?: LEGAL_STANDARD
        }
    }
}

data class CourtDocumentStyle(
    val alignment: CourtTextAlignment = CourtTextAlignment.JUSTIFY,
    val lineSpacing: Float = 1.5f,
    val fontSizeSp: Int = 14,
    val isA4PaperPreview: Boolean = false,
    val showPageNumbers: Boolean = true,
    val showCourtHeader: Boolean = true
)

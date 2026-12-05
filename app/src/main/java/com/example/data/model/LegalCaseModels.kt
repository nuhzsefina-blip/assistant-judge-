package com.example.data.model

import android.net.Uri

data class LegalAttachment(
    val id: String = java.util.UUID.randomUUID().toString(),
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val isPdf: Boolean = false,
    val isImage: Boolean = true,
    val isText: Boolean = false,
    val isDocx: Boolean = false,
    val extractedText: String? = null
)

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val isUser: Boolean,
    val attachedImages: List<Uri> = emptyList(),
    val attachedFiles: List<LegalAttachment> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class RefinementTurn(
    val id: String = java.util.UUID.randomUUID().toString(),
    val instruction: String,
    val summaryReply: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ImportedArchiveCandidate(
    val id: String = java.util.UUID.randomUUID().toString(),
    val uri: Uri,
    val fileName: String,
    val caseNumber: String,
    val title: String,
    val extractedText: String,
    val selectedType: JudgmentType,
    val needsOcrFromImages: Boolean = false,
    val renderedPagesBase64: List<String> = emptyList()
)

sealed interface SyncStatus {
    data object Synced : SyncStatus
    data class Syncing(val message: String) : SyncStatus
    data class PendingSync(val pendingCount: Int, val isOnline: Boolean) : SyncStatus
}

enum class BenchMode(val labelAmharic: String, val targetCount: Int) {
    SINGLE("በአንድ ዳኛ", 1),
    THREE_JUDGES("በሶስት ዳኞች", 3)
}

enum class JudgmentType(
    val labelAmharic: String,
    val titleAmharic: String,
    val descriptionAmharic: String
) {
    APPEAL(
        labelAmharic = "የይግባኝ ውሳኔ",
        titleAmharic = "ፍ ር ድ",
        descriptionAmharic = "የይግባኝ አቤቱታና መልስ መሰረት የተዘጋጀ የይግባኝ ችሎት ውሳኔ (Template A)"
    ),
    DIRECT_SUIT(
        labelAmharic = "የቀጥታ ውሳኔ",
        titleAmharic = "ፍ ር ድ",
        descriptionAmharic = "በከሳሾች እና ተከሳሾች የቀጥታ ክስ ክርክር ላይ የሚሰጥ ውሳኔ (Template B)"
    ),
    RULING(
        labelAmharic = "ብይን",
        titleAmharic = "ብ ይ ን",
        descriptionAmharic = "በመጀመሪያ ደረጃ መቃወሚያ ወይም ሥነ-ሥርዓት ላይ የሚሰጥ ብይን (Template C)"
    );

    companion object {
        fun fromLabel(label: String): JudgmentType {
            return entries.firstOrNull {
                it.labelAmharic == label ||
                    (label.contains("ይግባኝ") && it == APPEAL) ||
                    (label.contains("ቀጥታ") && it == DIRECT_SUIT) ||
                    (label.contains("ብይን") && it == RULING)
            } ?: DIRECT_SUIT
        }
    }
}

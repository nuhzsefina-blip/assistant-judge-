package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class QualityReward(val code: String, val labelAmharic: String, val shortLabel: String, val emoji: String) {
    UNRATED("UNRATED", "አልተገመገመም", "ያልተገመገመ", "⚖️"),
    BAD("BAD", "ዝቅተኛ (Bad)", "ዝቅተኛ", "👎"),
    GOOD("GOOD", "ጥሩ (Good)", "ጥሩ", "👍"),
    EXCELLENT("EXCELLENT", "እጅግ በጣም ጥሩ (Excellent)", "እጅግ በጣም ጥሩ", "⭐");

    companion object {
        fun fromCode(code: String): QualityReward {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: UNRATED
        }
    }
}

@Entity(tableName = "archived_cases")
data class ArchivedCaseEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val caseNumber: String,
    val caseDateEth: String = "",
    val scheduledDateEth: String = "",
    val judges: String = "ኑህ መሀመድ",
    val title: String,
    val judgmentText: String,
    val keyIssues: String = "",
    val courtOrders: String = "",
    val citedLaws: String = "",
    val category: String = "የቀጥታ ውሳኔ",
    val isStyleReference: Boolean = false,
    val sourceFileName: String? = null,
    val dateCreated: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isSyncedWithDrive: Boolean = false,
    val driveFileId: String? = null,
    val lastSyncedAt: String? = null,
    val qualityReward: String = "UNRATED",
    val syncStatus: String = "SYNCED"
)

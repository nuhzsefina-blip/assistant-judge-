package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "cases")
data class CaseEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val fileNumber: String = "",
    val ethiopianDate: String = "",
    val caseType: String = CaseType.DIRECT.name,
    val judgesText: String = "ኑህ መሀመድ",
    val plaintiffLabel: String = "",
    val defendantLabel: String = "",
    val witnessNotes: String = "",
    val plaintiffImagePathsJson: String = "[]",
    val defendantImagePathsJson: String = "[]",
    val witnessImagePathsJson: String = "[]",
    val judgeDirection: String = "",
    val step1ExtractionText: String = "",
    val draftText: String = "",
    val grade: String = DraftGrade.NONE.name,
    val chatHistoryJson: String = "[]",
    val isArchived: Boolean = false,
    val isStyleReference: Boolean = false,
    val sourceFormat: String = "WORKSPACE",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

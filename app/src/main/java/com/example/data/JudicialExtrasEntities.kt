package com.example.data

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room FTS4 virtual table indexing durable CaseEntity text columns for fast millisecond search
 * across hundreds or thousands of archived court rulings.
 */
@Fts4(contentEntity = CaseEntity::class)
@Entity(tableName = "cases_fts")
data class CaseFtsEntity(
    val fileNumber: String,
    val judgesText: String,
    val plaintiffLabel: String,
    val defendantLabel: String,
    val witnessNotes: String,
    val judgeDirection: String,
    val step1ExtractionText: String,
    val draftText: String
)

/**
 * Local snapshot history for Undo / Restore of judge-edited and AI-generated drafts.
 */
@Entity(tableName = "draft_versions")
data class DraftVersionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val caseId: String,
    val draftText: String,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Court calendar & hearing reminders using Ethiopian Calendar date strings.
 */
@Entity(tableName = "court_reminders")
data class CourtReminderEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val caseId: String = "",
    val fileNumber: String = "",
    val caseType: String = CaseType.DIRECT.name,
    val title: String,
    val ethiopianDate: String,
    val reminderType: String = "ለውሳኔ",
    val notes: String = "",
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Durable offline queue for Firestore upserts/deletes when courtroom internet drops.
 */
@Entity(tableName = "pending_sync_ops")
data class PendingSyncEntity(
    @PrimaryKey val caseId: String,
    val opType: String, // "UPSERT" or "DELETE"
    val queuedAt: Long = System.currentTimeMillis(),
    val lastError: String = "",
    val retryCount: Int = 0
)

/**
 * Cached OCR/summary extraction for a Workspace evidence bundle hash so repeated
 * Companion turns and refinements do not re-analyze unchanged photos from scratch.
 */
@Entity(tableName = "evidence_cache")
data class EvidenceCacheEntity(
    @PrimaryKey val caseId: String,
    val evidenceHash: String,
    val summaryText: String,
    val photoCount: Int,
    val docCount: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface JudicialExtrasDao {
    // --- FTS4 Full-Text Search ---
    @Query(
        """
        SELECT cases.* FROM cases
        JOIN cases_fts ON cases.rowid = cases_fts.rowid
        WHERE cases.isArchived = 1 AND cases_fts MATCH :ftsQuery
        ORDER BY cases.updatedAt DESC
        LIMIT :limit
        """
    )
    suspend fun searchArchivedFts(ftsQuery: String, limit: Int = 80): List<CaseEntity>

    @Query(
        """
        SELECT cases.* FROM cases
        JOIN cases_fts ON cases.rowid = cases_fts.rowid
        WHERE cases.isArchived = 1 AND cases_fts MATCH :ftsQuery
        ORDER BY cases.updatedAt DESC
        LIMIT :limit
        """
    )
    fun observeArchivedFts(ftsQuery: String, limit: Int = 100): Flow<List<CaseEntity>>

    @Query("INSERT INTO cases_fts(cases_fts) VALUES('rebuild')")
    suspend fun rebuildFtsIndex()

    // --- Draft Version History ---
    @Query("SELECT * FROM draft_versions WHERE caseId = :caseId ORDER BY createdAt DESC LIMIT 30")
    fun observeDraftVersions(caseId: String): Flow<List<DraftVersionEntity>>

    @Query("SELECT * FROM draft_versions WHERE caseId = :caseId ORDER BY createdAt DESC LIMIT 30")
    suspend fun getDraftVersionsOnce(caseId: String): List<DraftVersionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftVersion(version: DraftVersionEntity)

    @Query("DELETE FROM draft_versions WHERE id = :versionId")
    suspend fun deleteDraftVersion(versionId: String)

    @Query(
        """
        DELETE FROM draft_versions
        WHERE caseId = :caseId AND id NOT IN (
            SELECT id FROM draft_versions WHERE caseId = :caseId ORDER BY createdAt DESC LIMIT 25
        )
        """
    )
    suspend fun trimOldVersions(caseId: String)

    // --- Court Reminders ---
    @Query("SELECT * FROM court_reminders ORDER BY isCompleted ASC, createdAt DESC")
    fun observeAllReminders(): Flow<List<CourtReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: CourtReminderEntity)

    @Query("UPDATE court_reminders SET isCompleted = :completed WHERE id = :id")
    suspend fun setReminderCompleted(id: String, completed: Boolean)

    @Query("DELETE FROM court_reminders WHERE id = :id")
    suspend fun deleteReminder(id: String)

    // --- Offline Sync Queue ---
    @Query("SELECT * FROM pending_sync_ops ORDER BY queuedAt ASC")
    fun observePendingSyncOps(): Flow<List<PendingSyncEntity>>

    @Query("SELECT * FROM pending_sync_ops ORDER BY queuedAt ASC")
    suspend fun getPendingSyncOpsOnce(): List<PendingSyncEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingSyncOp(op: PendingSyncEntity)

    @Query("DELETE FROM pending_sync_ops WHERE caseId = :caseId")
    suspend fun deletePendingSyncOp(caseId: String)

    // --- Evidence OCR/Summary Cache ---
    @Query("SELECT * FROM evidence_cache WHERE caseId = :caseId LIMIT 1")
    fun observeEvidenceCache(caseId: String): Flow<EvidenceCacheEntity?>

    @Query("SELECT * FROM evidence_cache WHERE caseId = :caseId LIMIT 1")
    suspend fun getEvidenceCache(caseId: String): EvidenceCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvidenceCache(cache: EvidenceCacheEntity)

    @Query("DELETE FROM evidence_cache WHERE caseId = :caseId")
    suspend fun clearEvidenceCache(caseId: String)
}

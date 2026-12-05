package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ArchiveDao {

    @Query("SELECT * FROM archived_cases ORDER BY isStyleReference DESC, timestamp DESC")
    fun getAllArchivedCases(): Flow<List<ArchivedCaseEntity>>

    @Query("SELECT * FROM archived_cases ORDER BY isStyleReference DESC, timestamp DESC")
    suspend fun getAllArchivedCasesSnapshot(): List<ArchivedCaseEntity>

    @Query("SELECT * FROM archived_cases WHERE caseNumber LIKE '%' || :query || '%' OR title LIKE '%' || :query || '%' OR judgmentText LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' OR judges LIKE '%' || :query || '%' ORDER BY isStyleReference DESC, timestamp DESC")
    fun searchArchivedCases(query: String): Flow<List<ArchivedCaseEntity>>

    @Query("SELECT * FROM archived_cases WHERE id = :id LIMIT 1")
    suspend fun getCaseById(id: Long): ArchivedCaseEntity?

    @Query("SELECT COUNT(*) FROM archived_cases")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM archived_cases WHERE isStyleReference = 1 OR qualityReward = 'EXCELLENT'")
    fun observeStyleLearningCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM archived_cases WHERE syncStatus = 'PENDING_SYNC'")
    fun observePendingArchiveSyncCount(): Flow<Int>

    @Query("SELECT * FROM archived_cases WHERE isSyncedWithDrive = 0")
    suspend fun getUnsyncedCases(): List<ArchivedCaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCase(archivedCase: ArchivedCaseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCases(cases: List<ArchivedCaseEntity>)

    @Update
    suspend fun updateCase(archivedCase: ArchivedCaseEntity)

    @Query("UPDATE archived_cases SET isSyncedWithDrive = :synced, driveFileId = :driveFileId, lastSyncedAt = :syncedAt, syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markCaseSynced(id: Long, synced: Boolean = true, driveFileId: String?, syncedAt: String)

    @Query("UPDATE archived_cases SET qualityReward = :reward WHERE id = :id")
    suspend fun updateQualityReward(id: Long, reward: String)

    @Query("UPDATE archived_cases SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: Long, category: String)

    @Query("DELETE FROM archived_cases WHERE id = :id")
    suspend fun deleteCaseById(id: Long)

    @Query("DELETE FROM archived_cases")
    suspend fun clearAll()
}

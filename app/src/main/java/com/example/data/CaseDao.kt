package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CaseDao {
    @Query("SELECT * FROM cases WHERE isArchived = 0 ORDER BY updatedAt DESC")
    fun observeWorkspaceCases(): Flow<List<CaseEntity>>

    @Query("SELECT * FROM cases WHERE isArchived = 1 ORDER BY updatedAt DESC")
    fun observeArchivedCases(): Flow<List<CaseEntity>>

    @Query("SELECT * FROM cases ORDER BY updatedAt DESC")
    suspend fun getAllCasesOnce(): List<CaseEntity>

    @Query("SELECT * FROM cases WHERE id = :id LIMIT 1")
    suspend fun getCaseById(id: String): CaseEntity?

    @Query(
        """
        SELECT * FROM cases
        WHERE isArchived = 1
          AND draftText != ''
          AND (isStyleReference = 1 OR grade = 'EXCELLENT')
        ORDER BY
          CASE WHEN caseType = :caseType THEN 0 ELSE 1 END,
          CASE WHEN isStyleReference = 1 THEN 0 ELSE 1 END,
          CASE WHEN grade = 'EXCELLENT' THEN 0 ELSE 1 END,
          updatedAt DESC
        LIMIT :limit
        """
    )
    suspend fun getTopStyleReferences(caseType: String, limit: Int = 5): List<CaseEntity>

    @Query(
        """
        SELECT * FROM cases
        WHERE isArchived = 1 AND draftText != ''
        ORDER BY
          CASE WHEN caseType = :caseType THEN 0 ELSE 1 END,
          updatedAt DESC
        LIMIT :limit
        """
    )
    suspend fun getFallbackArchiveReferences(caseType: String, limit: Int = 5): List<CaseEntity>

    @Query("SELECT * FROM cases WHERE isArchived = 1 AND draftText != '' ORDER BY updatedAt DESC")
    suspend fun getAllArchivedCasesWithDraftOnce(): List<CaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCase(entity: CaseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCases(entities: List<CaseEntity>)

    @Query("DELETE FROM cases WHERE id = :id")
    suspend fun deleteCaseById(id: String)
}

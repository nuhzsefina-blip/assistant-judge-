package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingSyncDao {

    @Query("SELECT * FROM pending_sync_tasks WHERE status = 'PENDING' ORDER BY createdAt ASC")
    fun observePendingTasks(): Flow<List<PendingSyncTaskEntity>>

    @Query("SELECT * FROM pending_sync_tasks WHERE status = 'PENDING' ORDER BY createdAt ASC")
    suspend fun getPendingTasksSnapshot(): List<PendingSyncTaskEntity>

    @Query("SELECT COUNT(*) FROM pending_sync_tasks WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: PendingSyncTaskEntity): Long

    @Query("UPDATE pending_sync_tasks SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM pending_sync_tasks WHERE id = :id")
    suspend fun deleteTask(id: Long)
}

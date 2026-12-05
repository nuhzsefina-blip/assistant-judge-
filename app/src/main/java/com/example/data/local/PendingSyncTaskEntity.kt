package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_sync_tasks")
data class PendingSyncTaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val caseNumber: String,
    val caseDateEth: String,
    val scheduledDateEth: String = "",
    val judgmentTypeName: String,
    val judgesCsv: String,
    val customNotes: String,
    val plaintiffUrisJson: String,
    val defendantUrisJson: String,
    val status: String = "PENDING", // PENDING, PROCESSING, COMPLETED, FAILED
    val createdAt: Long = System.currentTimeMillis()
)

package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CaseEntity::class,
        CaseFtsEntity::class,
        DraftVersionEntity::class,
        CourtReminderEntity::class,
        PendingSyncEntity::class,
        EvidenceCacheEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class JudicialDatabase : RoomDatabase() {
    abstract fun caseDao(): CaseDao
    abstract fun extrasDao(): JudicialExtrasDao

    companion object {
        @Volatile
        private var INSTANCE: JudicialDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cases ADD COLUMN witnessNotes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cases ADD COLUMN witnessImagePathsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS `cases_fts`
                    USING FTS4(
                        `fileNumber`,
                        `judgesText`,
                        `plaintiffLabel`,
                        `defendantLabel`,
                        `witnessNotes`,
                        `judgeDirection`,
                        `step1ExtractionText`,
                        `draftText`,
                        content=`cases`
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO `cases_fts`(`cases_fts`) VALUES('rebuild')")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `draft_versions` (
                        `id` TEXT NOT NULL,
                        `caseId` TEXT NOT NULL,
                        `draftText` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `court_reminders` (
                        `id` TEXT NOT NULL,
                        `caseId` TEXT NOT NULL,
                        `fileNumber` TEXT NOT NULL,
                        `caseType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `ethiopianDate` TEXT NOT NULL,
                        `reminderType` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_sync_ops` (
                        `caseId` TEXT NOT NULL,
                        `opType` TEXT NOT NULL,
                        `queuedAt` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        PRIMARY KEY(`caseId`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `evidence_cache` (
                        `caseId` TEXT NOT NULL,
                        `evidenceHash` TEXT NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `photoCount` INTEGER NOT NULL,
                        `docCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`caseId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): JudicialDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JudicialDatabase::class.java,
                    "judicial_assistant.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

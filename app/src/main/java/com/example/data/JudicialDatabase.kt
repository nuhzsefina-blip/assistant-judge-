package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [CaseEntity::class], version = 1, exportSchema = false)
abstract class JudicialDatabase : RoomDatabase() {
    abstract fun caseDao(): CaseDao

    companion object {
        @Volatile
        private var INSTANCE: JudicialDatabase? = null

        fun getInstance(context: Context): JudicialDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JudicialDatabase::class.java,
                    "judicial_assistant.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

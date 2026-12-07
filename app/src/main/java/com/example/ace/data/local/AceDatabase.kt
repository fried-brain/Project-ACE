package com.example.ace.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WorkflowCheckpointEntity::class,
        AgentTaskEntity::class,
        RenderJobEntity::class,
        ResearchCacheEntity::class,
        LocalNotificationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AceDatabase : RoomDatabase() {
    abstract fun aceDao(): AceDao

    companion object {
        @Volatile
        private var INSTANCE: AceDatabase? = null

        fun getInstance(context: Context): AceDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AceDatabase::class.java,
                    "project_ace_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}

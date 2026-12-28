package com.prernamittal.teleprompter.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * The app's database: scripts and recordings.
 *
 * The schema of every version is exported to app/schemas. When a table changes: raise [version],
 * add a Migration to [MIGRATIONS] that alters the tables, and add a case to the migration test.
 * There is no destructive fallback on purpose, so a missing migration fails loudly in testing
 * instead of silently deleting a creator's scripts.
 */
@Database(
    entities = [ScriptEntity::class, RecordingEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scriptDao(): ScriptDao
    abstract fun recordingDao(): RecordingDao

    companion object {
        const val NAME = "teleprompter.db"

        /** Version 1 is the first released schema, so there is nothing to migrate from yet. */
        val MIGRATIONS: Array<Migration> = arrayOf()

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}

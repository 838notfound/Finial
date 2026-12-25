package com.finial.clock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CachedPlinthAlarmEntity::class,
        CachedPlinthStatusEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class FinialDatabase : RoomDatabase() {
    abstract fun plinthCacheDao(): PlinthCacheDao

    companion object {
        private const val DB_NAME = "finial.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_plinth_alarms ADD COLUMN ringtoneTitle TEXT")
                db.execSQL("ALTER TABLE cached_plinth_status ADD COLUMN appVersion TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_plinth_status ADD COLUMN accentColor TEXT NOT NULL DEFAULT 'teal'")
                db.execSQL("ALTER TABLE cached_plinth_status ADD COLUMN allFilesGranted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cached_plinth_status ADD COLUMN soundsFolder TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_plinth_alarms ADD COLUMN skippedDatesCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_plinth_alarms ADD COLUMN skippedSummary TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instance: FinialDatabase? = null

        fun getInstance(context: Context): FinialDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinialDatabase::class.java,
                    DB_NAME
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { instance = it }
            }
        }
    }
}

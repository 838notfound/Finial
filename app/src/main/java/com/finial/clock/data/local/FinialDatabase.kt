package com.finial.clock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedPlinthAlarmEntity::class,
        CachedPlinthStatusEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class FinialDatabase : RoomDatabase() {
    abstract fun plinthCacheDao(): PlinthCacheDao

    companion object {
        private const val DB_NAME = "finial.db"

        @Volatile
        private var instance: FinialDatabase? = null

        fun getInstance(context: Context): FinialDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinialDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
        }
    }
}

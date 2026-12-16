package com.finial.clock.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlinthCacheDao {

    @Query("SELECT * FROM cached_plinth_alarms WHERE endpointKey = :endpointKey ORDER BY hour ASC, minute ASC, id ASC")
    fun observeAlarms(endpointKey: String): Flow<List<CachedPlinthAlarmEntity>>

    @Query("SELECT * FROM cached_plinth_status WHERE endpointKey = :endpointKey LIMIT 1")
    fun observeStatus(endpointKey: String): Flow<CachedPlinthStatusEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarms(alarms: List<CachedPlinthAlarmEntity>)

    @Query("DELETE FROM cached_plinth_alarms WHERE endpointKey = :endpointKey")
    suspend fun deleteAlarmsForEndpoint(endpointKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStatus(status: CachedPlinthStatusEntity)

    @Query("DELETE FROM cached_plinth_status WHERE endpointKey = :endpointKey")
    suspend fun deleteStatusForEndpoint(endpointKey: String)

    @Transaction
    suspend fun replaceAlarms(endpointKey: String, alarms: List<CachedPlinthAlarmEntity>) {
        deleteAlarmsForEndpoint(endpointKey)
        if (alarms.isNotEmpty()) {
            insertAlarms(alarms)
        }
    }
}

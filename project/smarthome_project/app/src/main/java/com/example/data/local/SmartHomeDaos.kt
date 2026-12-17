package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceCacheDao {
    @Query("SELECT * FROM cached_devices WHERE isSimulated = :isSimulated ORDER BY id ASC")
    fun observeDevices(isSimulated: Boolean): Flow<List<CachedDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(devices: List<CachedDeviceEntity>)

    @Query("DELETE FROM cached_devices WHERE isSimulated = :isSimulated")
    suspend fun clearByMode(isSimulated: Boolean)
}

@Dao
interface AlarmEventDao {
    @Query("SELECT * FROM alarm_events WHERE isSimulated = :isSimulated ORDER BY timestampMillis DESC LIMIT 200")
    fun observeAlarms(isSimulated: Boolean): Flow<List<AlarmEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alarm: AlarmEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(alarms: List<AlarmEventEntity>)

    @Query("UPDATE alarm_events SET isAcknowledged = 1, acknowledgedBy = :username, acknowledgedAtMillis = :ackTime WHERE id = :alarmId")
    suspend fun markAcknowledged(alarmId: String, username: String, ackTime: Long)

    @Query("DELETE FROM alarm_events WHERE isSimulated = :isSimulated")
    suspend fun clearByMode(isSimulated: Boolean)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs WHERE isSimulated = :isSimulated ORDER BY timestampMillis DESC LIMIT 100")
    fun observeLogs(isSimulated: Boolean): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AuditLogEntity)

    @Query("DELETE FROM audit_logs WHERE isSimulated = :isSimulated")
    suspend fun clearByMode(isSimulated: Boolean)
}

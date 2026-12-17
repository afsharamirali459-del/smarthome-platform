package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_devices")
data class CachedDeviceEntity(
    @PrimaryKey val id: String,
    val nameFa: String,
    val subtitleFa: String,
    val controlType: String,
    val currentState: String,
    val lcdLine1: String?,
    val lcdLine2: String?,
    val isOnline: Boolean,
    val firmwareCommandVerified: Boolean,
    val lastUpdatedMillis: Long,
    val isSimulated: Boolean
)

@Entity(tableName = "alarm_events")
data class AlarmEventEntity(
    @PrimaryKey val id: String,
    val alarmType: String,
    val sensorNameFa: String,
    val timestampMillis: Long,
    val isActive: Boolean,
    val isAcknowledged: Boolean,
    val acknowledgedBy: String?,
    val acknowledgedAtMillis: Long?,
    val details: String,
    val isSimulated: Boolean
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val username: String,
    val action: String,
    val target: String,
    val timestampMillis: Long,
    val success: Boolean,
    val isSimulated: Boolean
)

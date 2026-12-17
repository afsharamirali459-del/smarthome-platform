package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LoginRequest(
    val username: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class UserPermissionsDto(
    @Json(name = "allowed_device_ids") val allowedDeviceIds: List<String> = emptyList(),
    @Json(name = "can_acknowledge_alarms") val canAcknowledgeAlarms: Boolean = false,
    @Json(name = "can_manage_alarm_settings") val canManageAlarmSettings: Boolean = false,
    @Json(name = "can_manage_users") val canManageUsers: Boolean = false,
    @Json(name = "can_manage_config") val canManageConfig: Boolean = false
)

@JsonClass(generateAdapter = true)
data class UserDto(
    val id: Int,
    val username: String,
    val role: String,
    @Json(name = "is_active") val isActive: Boolean = true,
    @Json(name = "must_change_password") val mustChangePassword: Boolean = false,
    val permissions: UserPermissionsDto = UserPermissionsDto(),
    @Json(name = "last_login_at") val lastLoginAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class LoginResponse(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "token_type") val tokenType: String = "bearer",
    @Json(name = "expires_in") val expiresIn: Long = 3600,
    val user: UserDto
)

@JsonClass(generateAdapter = true)
data class ChangePasswordRequest(
    @Json(name = "current_password") val currentPassword: String,
    @Json(name = "new_password") val newPassword: String
)

@JsonClass(generateAdapter = true)
data class CreateUserRequest(
    val username: String,
    val password: String,
    val role: String,
    @Json(name = "is_active") val isActive: Boolean = true,
    val permissions: UserPermissionsDto
)

@JsonClass(generateAdapter = true)
data class UpdateUserRequest(
    val username: String? = null,
    val password: String? = null,
    val role: String? = null,
    @Json(name = "is_active") val isActive: Boolean? = null,
    val permissions: UserPermissionsDto? = null
)

@JsonClass(generateAdapter = true)
data class Mq9SensorDto(
    @Json(name = "digital_value") val digitalValue: Int? = null,
    @Json(name = "monitoring_active") val monitoringActive: Boolean = true,
    @Json(name = "alarm_active") val alarmActive: Boolean = false,
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "updated_at_ms") val updatedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class FlameSensorDto(
    @Json(name = "digital_value") val digitalValue: Int? = null,
    @Json(name = "monitoring_active") val monitoringActive: Boolean = true,
    @Json(name = "alarm_active") val alarmActive: Boolean = false,
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "updated_at_ms") val updatedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class W1209ThermostatDto(
    @Json(name = "is_active") val isActive: Boolean? = null,
    @Json(name = "temperature_c") val temperatureC: Double? = null,
    @Json(name = "high_temp_warning") val highTempWarning: Boolean = false,
    @Json(name = "status_text") val statusText: String? = null,
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "updated_at_ms") val updatedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SensorsSnapshotDto(
    val mq9: Mq9SensorDto = Mq9SensorDto(),
    val flame: FlameSensorDto = FlameSensorDto(),
    val w1209: W1209ThermostatDto = W1209ThermostatDto(),
    @Json(name = "updated_at_ms") val updatedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SensorMonitoringUpdateRequest(
    @Json(name = "monitoring_active") val monitoringActive: Boolean
)

@JsonClass(generateAdapter = true)
data class DeviceStatusDto(
    val id: String,
    @Json(name = "name_fa") val nameFa: String? = null,
    @Json(name = "current_state") val currentState: String = "UNKNOWN",
    @Json(name = "lcd_line1") val lcdLine1: String? = null,
    @Json(name = "lcd_line2") val lcdLine2: String? = null,
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "firmware_command_verified") val firmwareCommandVerified: Boolean = false,
    @Json(name = "updated_at_ms") val updatedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class DeviceCommandRequest(
    val command: String,
    @Json(name = "request_id") val requestId: String
)

@JsonClass(generateAdapter = true)
data class DeviceCommandResponse(
    @Json(name = "request_id") val requestId: String,
    @Json(name = "device_id") val deviceId: String,
    val status: String, // "pending_ack", "confirmed", "firmware_unverified", "timeout", "rejected"
    val message: String,
    @Json(name = "current_state") val currentState: String? = null
)

@JsonClass(generateAdapter = true)
data class AlarmDto(
    val id: String,
    @Json(name = "alarm_type") val alarmType: String,
    @Json(name = "sensor_name") val sensorName: String,
    @Json(name = "timestamp_ms") val timestampMs: Long,
    @Json(name = "is_active") val isActive: Boolean,
    @Json(name = "is_acknowledged") val isAcknowledged: Boolean = false,
    @Json(name = "acknowledged_by") val acknowledgedBy: String? = null,
    @Json(name = "acknowledged_at_ms") val acknowledgedAtMs: Long? = null,
    val details: String = ""
)

@JsonClass(generateAdapter = true)
data class SystemHealthDto(
    @Json(name = "server_online") val serverOnline: Boolean = true,
    @Json(name = "esp32_online") val esp32Online: Boolean = false,
    @Json(name = "mqtt_broker_online") val mqttBrokerOnline: Boolean = false,
    @Json(name = "esp32_firmware_verified") val esp32FirmwareVerified: Boolean = false,
    @Json(name = "last_esp32_heartbeat_ms") val lastEsp32HeartbeatMs: Long = 0L,
    @Json(name = "connected_clients") val connectedClients: Int = 0,
    @Json(name = "server_version") val serverVersion: String = "1.0.0"
)

@JsonClass(generateAdapter = true)
data class AuditLogDto(
    val id: String,
    val username: String,
    val action: String,
    val target: String,
    @Json(name = "timestamp_ms") val timestampMs: Long,
    val success: Boolean = true
)

@JsonClass(generateAdapter = true)
data class GenericMessageResponse(
    val status: String = "ok",
    val message: String = ""
)

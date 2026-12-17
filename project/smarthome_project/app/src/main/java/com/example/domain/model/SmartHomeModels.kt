package com.example.domain.model

enum class UserRole(val apiValue: String, val persianLabel: String) {
    ADMIN("admin", "مدیر سیستم"),
    STANDARD("standard", "کاربر مجاز"),
    VIEWER("viewer", "بازدیدکننده (فقط خواندنی)");

    companion object {
        fun fromApi(value: String?): UserRole =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: VIEWER
    }
}

data class UserPermissions(
    val allowedDeviceIds: Set<String> = emptySet(),
    val canAcknowledgeAlarms: Boolean = false,
    val canManageAlarmSettings: Boolean = false,
    val canManageUsers: Boolean = false,
    val canManageConfig: Boolean = false
) {
    companion object {
        val ALL_DEVICE_IDS = setOf(
            DeviceIds.MAIN_LIGHT,
            DeviceIds.YARD_LIGHTS,
            DeviceIds.CEILING_LIGHTS,
            DeviceIds.MAIN_DOOR_SERVO,
            DeviceIds.ROLLER_SHUTTER,
            DeviceIds.WATER_PUMP,
            DeviceIds.LCD_DISPLAY
        )

        fun defaultForRole(role: UserRole): UserPermissions = when (role) {
            UserRole.ADMIN -> UserPermissions(
                allowedDeviceIds = ALL_DEVICE_IDS,
                canAcknowledgeAlarms = true,
                canManageAlarmSettings = true,
                canManageUsers = true,
                canManageConfig = true
            )
            UserRole.STANDARD -> UserPermissions(
                allowedDeviceIds = setOf(
                    DeviceIds.MAIN_LIGHT,
                    DeviceIds.YARD_LIGHTS,
                    DeviceIds.CEILING_LIGHTS,
                    DeviceIds.MAIN_DOOR_SERVO,
                    DeviceIds.ROLLER_SHUTTER
                ),
                canAcknowledgeAlarms = true,
                canManageAlarmSettings = false,
                canManageUsers = false,
                canManageConfig = false
            )
            UserRole.VIEWER -> UserPermissions(
                allowedDeviceIds = emptySet(),
                canAcknowledgeAlarms = false,
                canManageAlarmSettings = false,
                canManageUsers = false,
                canManageConfig = false
            )
        }
    }
}

data class UserAccount(
    val id: Int,
    val username: String,
    val role: UserRole,
    val isActive: Boolean = true,
    val mustChangePassword: Boolean = false,
    val permissions: UserPermissions = UserPermissions.defaultForRole(role),
    val lastLoginAt: String? = null,
    val createdAt: String? = null
) {
    fun canControlDevice(deviceId: String): Boolean {
        if (!isActive || role == UserRole.VIEWER) return false
        if (role == UserRole.ADMIN) return true
        return permissions.allowedDeviceIds.contains(deviceId)
    }
}

object DeviceIds {
    const val MAIN_LIGHT = "main_light"
    const val YARD_LIGHTS = "yard_lights"
    const val CEILING_LIGHTS = "ceiling_lights"
    const val MAIN_DOOR_SERVO = "main_door_servo"
    const val ROLLER_SHUTTER = "roller_shutter"
    const val WATER_PUMP = "water_pump"
    const val LCD_DISPLAY = "lcd_display"
}

enum class DeviceControlType {
    BINARY_SWITCH,     // ON / OFF
    SERVO_DOOR,        // OPEN / CLOSE
    SHUTTER_MOTOR,     // OPEN / CLOSE / STOP
    LCD_READOUT        // Status + display lines
}

enum class CommandAckState(val persianLabel: String) {
    IDLE("آماده"),
    PENDING("در انتظار تأیید ESP32..."),
    CONFIRMED("تأیید شد"),
    TIMEOUT("عدم پاسخ ESP32 (تایم‌اوت)"),
    FAILED("خطا در ارسال فرمان"),
    FIRMWARE_UNVERIFIED("در انتظار نگاشت فریمور ESP32")
}

data class SmartDevice(
    val id: String,
    val nameFa: String,
    val subtitleFa: String,
    val controlType: DeviceControlType,
    val currentState: String, // "ON", "OFF", "OPEN", "CLOSED", "STOPPED", "ACTIVE", "UNKNOWN"
    val lcdLine1: String? = null,
    val lcdLine2: String? = null,
    val isOnline: Boolean = false,
    val firmwareCommandVerified: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val ackState: CommandAckState = CommandAckState.IDLE,
    val ackMessage: String? = null,
    val isSimulated: Boolean = false
)

/**
 * Known hardware behavior from project specification:
 * - MQ-9 Gas Sensor: Digital sensor; 0 = Gas Danger / Detection, 1 = Normal
 * - Flame / Light Sensor: Digital output; 0 = Flame Detected, 1 = No Flame
 * - W1209 Thermostat: Active/Inactive; temperature only shown if ESP32 actually provides it
 */
data class Mq9GasSensorState(
    val digitalValue: Int? = null, // 0 = danger, 1 = normal, null = no data
    val monitoringActive: Boolean = true,
    val alarmActive: Boolean = false,
    val isOnline: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val isSimulated: Boolean = false
) {
    val isDanger: Boolean get() = digitalValue == 0 || alarmActive
}

data class FlameSensorState(
    val digitalValue: Int? = null, // 0 = flame detected, 1 = no flame, null = no data
    val monitoringActive: Boolean = true,
    val alarmActive: Boolean = false,
    val isOnline: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val isSimulated: Boolean = false
) {
    val isFlameDetected: Boolean get() = digitalValue == 0 || alarmActive
}

data class W1209ThermostatState(
    val isActive: Boolean? = null,
    val reportedTemperatureC: Double? = null, // Never invented when ESP32 does not report it
    val highTempWarning: Boolean = false,
    val statusTextFa: String? = null,
    val isOnline: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val isSimulated: Boolean = false
)

data class SensorsSnapshot(
    val mq9: Mq9GasSensorState = Mq9GasSensorState(),
    val flame: FlameSensorState = FlameSensorState(),
    val thermostat: W1209ThermostatState = W1209ThermostatState(),
    val lastUpdatedMillis: Long = 0L,
    val isSimulated: Boolean = false
) {
    val activeSensorCount: Int
        get() = listOf(
            mq9.isOnline && mq9.monitoringActive,
            flame.isOnline && flame.monitoringActive,
            thermostat.isOnline && (thermostat.isActive == true)
        ).count { it }

    val inactiveSensorCount: Int
        get() = 3 - activeSensorCount
}

enum class AlarmType(val apiValue: String, val persianTitle: String) {
    GAS_DANGER("gas_danger", "خطر نشت گاز (MQ-9)"),
    FLAME_DETECTED("flame_detected", "شناسایی شعله / حریق"),
    THERMOSTAT_HIGH_TEMP("thermostat_high_temp", "هشدار دمای بالای ترموستات W1209");

    companion object {
        fun fromApi(value: String?): AlarmType =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: GAS_DANGER
    }
}

data class AlarmEvent(
    val id: String,
    val type: AlarmType,
    val sensorNameFa: String,
    val timestampMillis: Long,
    val isActive: Boolean,
    val isAcknowledged: Boolean = false,
    val acknowledgedBy: String? = null,
    val acknowledgedAtMillis: Long? = null,
    val details: String = "",
    val isSimulated: Boolean = false
)

enum class ConnectionMode(val persianLabel: String) {
    LOCAL_LAN("شبکه محلی (LAN)"),
    REMOTE_TAILSCALE("دسترسی راه دور (Tailscale)"),
    BLUETOOTH_DIRECT("بلوتوث مستقیم ESP32")
}

enum class BluetoothProtocolMode(val persianLabel: String, val shortTag: String) {
    CLASSIC_SPP("بلوتوث کلاسیک (SPP)", "SPP"),
    BLE_GATT("بلوتوث کم‌مصرف (BLE)", "BLE")
}

enum class BluetoothLinkState(val persianLabel: String) {
    DISCONNECTED("قطع"),
    SCANNING("در حال جستجو..."),
    CONNECTING("در حال اتصال..."),
    CONNECTED("متصل"),
    RECONNECTING("تلاش مجدد اتصال..."),
    TIMEOUT("وقفه ارتباطی (تایم‌اوت)"),
    ERROR("خطای ارتباطی")
}

data class DiscoveredBluetoothDevice(
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isBonded: Boolean = false,
    val protocolMode: BluetoothProtocolMode
)

data class BluetoothStatus(
    val selectedMode: BluetoothProtocolMode = BluetoothProtocolMode.CLASSIC_SPP,
    val linkState: BluetoothLinkState = BluetoothLinkState.DISCONNECTED,
    val connectedDeviceName: String? = null,
    val connectedDeviceAddress: String? = null,
    val autoReconnect: Boolean = true,
    val lastSuccessMillis: Long = 0L,
    val errorMessage: String? = null,
    val discoveredDevices: List<DiscoveredBluetoothDevice> = emptyList(),
    val recentLogs: List<String> = emptyList()
)

data class ServerConfig(
    val localHost: String = "192.168.1.100",
    val localPort: Int = 8000,
    val tailscaleHost: String = "100.64.0.10",
    val tailscalePort: Int = 8000,
    val useHttps: Boolean = false,
    val activeConnectionMode: ConnectionMode = ConnectionMode.LOCAL_LAN,
    val bleServiceUuid: String = "4fafc201-1fb5-459e-8fcc-c5c9c331914b",
    val bleTxCharUuid: String = "beb5483e-36e1-4688-b7f5-ea07361b26a8",
    val bleRxCharUuid: String = "beb5483e-36e1-4688-b7f5-ea07361b26a9",
    val staleTimeoutSeconds: Int = 5,
    val simulationModeEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val alarmSoundEnabled: Boolean = true
) {
    val activeBaseUrl: String
        get() {
            val scheme = if (useHttps) "https" else "http"
            return when (activeConnectionMode) {
                ConnectionMode.REMOTE_TAILSCALE -> "$scheme://$tailscaleHost:$tailscalePort/"
                else -> "$scheme://$localHost:$localPort/"
            }
        }

    val activeWebSocketUrl: String
        get() {
            val scheme = if (useHttps) "wss" else "ws"
            return when (activeConnectionMode) {
                ConnectionMode.REMOTE_TAILSCALE -> "$scheme://$tailscaleHost:$tailscalePort/ws/realtime"
                else -> "$scheme://$localHost:$localPort/ws/realtime"
            }
        }
}

enum class CommunicationHealth(val persianLabel: String) {
    OPTIMAL("سالم و پایدار"),
    DEGRADED("تاخیر بالا / ناپایدار"),
    STALE("داده منقضی‌شده"),
    DISCONNECTED("قطع ارتباط"),
    SIMULATION("حالت نمایشی (Demo)")
}

data class SystemHealthSnapshot(
    val serverOnline: Boolean = false,
    val webSocketConnected: Boolean = false,
    val esp32Online: Boolean = false,
    val wifiConnected: Boolean = false,
    val bluetoothConnected: Boolean = false,
    val mqttBrokerOnline: Boolean = false,
    val lastUpdateMillis: Long = 0L,
    val isStale: Boolean = true,
    val latencyMs: Long? = null,
    val communicationHealth: CommunicationHealth = CommunicationHealth.DISCONNECTED,
    val esp32FirmwareStatus: String = "در انتظار بررسی فریمور موجود ESP32"
)

data class AuditLogEntry(
    val id: String,
    val username: String,
    val action: String,
    val target: String,
    val timestampMillis: Long,
    val success: Boolean = true
)

/**
 * Modular data contract for the future interactive 2-story 3D Smart Home visualizer.
 * Any future 3D engine (Filament / SceneView / OpenGL) consumes this single immutable state.
 */
data class SmartHome3DVisualState(
    val mainLightOn: Boolean = false,
    val yardLightsOn: Boolean = false,
    val ceilingLightsOn: Boolean = false,
    val gasDangerActive: Boolean = false,
    val flameDetectedActive: Boolean = false,
    val mainDoorOpen: Boolean = false,
    val rollerShutterState: String = "UNKNOWN",
    val waterPumpRunning: Boolean = false,
    val activeAlarmCount: Int = 0,
    val isLiveTelemetryFresh: Boolean = false,
    val isSimulated: Boolean = false
)

fun defaultDeviceList(isSimulated: Boolean = false): List<SmartDevice> = listOf(
    SmartDevice(
        id = DeviceIds.MAIN_LIGHT,
        nameFa = "روشنایی اصلی خانه",
        subtitleFa = "مدار روشنایی طبقه اول و سالن",
        controlType = DeviceControlType.BINARY_SWITCH,
        currentState = if (isSimulated) "ON" else "UNKNOWN",
        isOnline = isSimulated,
        firmwareCommandVerified = isSimulated,
        isSimulated = isSimulated
    ),
    SmartDevice(
        id = DeviceIds.YARD_LIGHTS,
        nameFa = "روشنایی حیاط (۴ LED)",
        subtitleFa = "آرایه ۴ چراغ LED محوطه بیرونی",
        controlType = DeviceControlType.BINARY_SWITCH,
        currentState = if (isSimulated) "OFF" else "UNKNOWN",
        isOnline = isSimulated,
        firmwareCommandVerified = isSimulated,
        isSimulated = isSimulated
    ),
    SmartDevice(
        id = DeviceIds.CEILING_LIGHTS,
        nameFa = "روشنایی سقف (۴ LED)",
        subtitleFa = "آرایه ۴ چراغ LED سقفی داخلی",
        controlType = DeviceControlType.BINARY_SWITCH,
        currentState = if (isSimulated) "ON" else "UNKNOWN",
        isOnline = isSimulated,
        firmwareCommandVerified = isSimulated,
        isSimulated = isSimulated
    ),
    SmartDevice(
        id = DeviceIds.MAIN_DOOR_SERVO,
        nameFa = "درب اصلی (سروو SG90)",
        subtitleFa = "مکانیزم باز و بسته کردن سروو موتور",
        controlType = DeviceControlType.SERVO_DOOR,
        currentState = if (isSimulated) "CLOSED" else "UNKNOWN",
        isOnline = isSimulated,
        firmwareCommandVerified = isSimulated,
        isSimulated = isSimulated
    ),
    SmartDevice(
        id = DeviceIds.ROLLER_SHUTTER,
        nameFa = "موتور کرکره برقی",
        subtitleFa = "کنترل سه حالته: باز، بسته و توقف",
        controlType = DeviceControlType.SHUTTER_MOTOR,
        currentState = if (isSimulated) "STOPPED" else "UNKNOWN",
        isOnline = isSimulated,
        firmwareCommandVerified = isSimulated,
        isSimulated = isSimulated
    ),
    SmartDevice(
        id = DeviceIds.WATER_PUMP,
        nameFa = "موتور پمپ آب",
        subtitleFa = "کنترل روشن و خاموش پمپ آبرسانی",
        controlType = DeviceControlType.BINARY_SWITCH,
        currentState = if (isSimulated) "OFF" else "UNKNOWN",
        isOnline = isSimulated,
        firmwareCommandVerified = isSimulated,
        isSimulated = isSimulated
    ),
    SmartDevice(
        id = DeviceIds.LCD_DISPLAY,
        nameFa = "نمایشگر LCD",
        subtitleFa = "وضعیت فعلی و اطلاعات نمایشی روی سخت‌افزار",
        controlType = DeviceControlType.LCD_READOUT,
        currentState = if (isSimulated) "ACTIVE" else "UNKNOWN",
        lcdLine1 = if (isSimulated) "SMARTHOME DEMO" else null,
        lcdLine2 = if (isSimulated) "GAS:OK  FLAME:OK" else null,
        isOnline = isSimulated,
        firmwareCommandVerified = isSimulated,
        isSimulated = isSimulated
    )
)

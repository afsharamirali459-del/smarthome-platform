package com.example.data.simulation

import com.example.domain.model.AlarmEvent
import com.example.domain.model.AlarmType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.CommandAckState
import com.example.domain.model.DeviceIds
import com.example.domain.model.FlameSensorState
import com.example.domain.model.Mq9GasSensorState
import com.example.domain.model.SensorsSnapshot
import com.example.domain.model.SmartDevice
import com.example.domain.model.UserAccount
import com.example.domain.model.UserPermissions
import com.example.domain.model.UserRole
import com.example.domain.model.W1209ThermostatState
import com.example.domain.model.defaultDeviceList
import java.util.UUID

/**
 * Isolated hardware-free Simulation Mode engine for testing UI, RBAC permissions,
 * 1Hz telemetry ticks, device ACK round-trips, and safety alarm notifications.
 *
 * SECURITY & DATA ISOLATION:
 * - Never mixes simulated events with real production server/ESP32 state.
 * - Never embeds or hardcodes the real server administrator password.
 */
class SmartHomeSimulationEngine {

    private var nextUserId = 4
    private val simUsers = mutableListOf(
        UserAccount(
            id = 1,
            username = "admin",
            role = UserRole.ADMIN,
            isActive = true,
            mustChangePassword = false,
            permissions = UserPermissions.defaultForRole(UserRole.ADMIN),
            lastLoginAt = "حالت نمایشی"
        ),
        UserAccount(
            id = 2,
            username = "operator_home",
            role = UserRole.STANDARD,
            isActive = true,
            mustChangePassword = false,
            permissions = UserPermissions.defaultForRole(UserRole.STANDARD),
            lastLoginAt = "حالت نمایشی"
        ),
        UserAccount(
            id = 3,
            username = "guest_viewer",
            role = UserRole.VIEWER,
            isActive = true,
            mustChangePassword = false,
            permissions = UserPermissions.defaultForRole(UserRole.VIEWER),
            lastLoginAt = "حالت نمایشی"
        )
    )

    private var simDevices = defaultDeviceList(isSimulated = true).toMutableList()

    private var simSensors = SensorsSnapshot(
        mq9 = Mq9GasSensorState(
            digitalValue = 1, // 1 = normal
            monitoringActive = true,
            alarmActive = false,
            isOnline = true,
            lastUpdatedMillis = System.currentTimeMillis(),
            isSimulated = true
        ),
        flame = FlameSensorState(
            digitalValue = 1, // 1 = no flame
            monitoringActive = true,
            alarmActive = false,
            isOnline = true,
            lastUpdatedMillis = System.currentTimeMillis(),
            isSimulated = true
        ),
        thermostat = W1209ThermostatState(
            isActive = true,
            reportedTemperatureC = null, // Respects spec: never invent temperature unless provided
            highTempWarning = false,
            statusTextFa = "فعال (رله خروجی نرمال)",
            isOnline = true,
            lastUpdatedMillis = System.currentTimeMillis(),
            isSimulated = true
        ),
        lastUpdatedMillis = System.currentTimeMillis(),
        isSimulated = true
    )

    private val simAlarms = mutableListOf(
        AlarmEvent(
            id = "demo-hist-1",
            type = AlarmType.GAS_DANGER,
            sensorNameFa = "سنسور گاز MQ-9",
            timestampMillis = System.currentTimeMillis() - 3_600_000L * 4,
            isActive = false,
            isAcknowledged = true,
            acknowledgedBy = "admin",
            acknowledgedAtMillis = System.currentTimeMillis() - 3_540_000L * 4,
            details = "آزمایش دوره‌ای سنسور گاز MQ-9 — وضعیت به عادی (خروجی 1) بازگشت (نمونه نمایشی)",
            isSimulated = true
        ),
        AlarmEvent(
            id = "demo-hist-2",
            type = AlarmType.FLAME_DETECTED,
            sensorNameFa = "سنسور شعله / نور",
            timestampMillis = System.currentTimeMillis() - 3_600_000L * 18,
            isActive = false,
            isAcknowledged = true,
            acknowledgedBy = "operator_home",
            acknowledgedAtMillis = System.currentTimeMillis() - 3_580_000L * 18,
            details = "بازتاب نور شدید در آزمایش سنسور شعله — برطرف و تأیید شد (نمونه نمایشی)",
            isSimulated = true
        )
    )

    private val simAuditLogs = mutableListOf(
        AuditLogEntry(
            id = "demo-audit-1",
            username = "admin",
            action = "راه‌اندازی حالت نمایشی سامانه",
            target = "SmartHome Demo",
            timestampMillis = System.currentTimeMillis() - 60_000L,
            success = true
        ),
        AuditLogEntry(
            id = "demo-audit-2",
            username = "operator_home",
            action = "فرمان ON",
            target = "روشنایی اصلی خانه",
            timestampMillis = System.currentTimeMillis() - 180_000L,
            success = true
        )
    )

    fun loginSimulatedRole(role: UserRole, requireFirstPasswordChange: Boolean = false): UserAccount {
        val base = simUsers.firstOrNull { it.role == role && it.isActive }
            ?: simUsers.first()
        val account = if (role == UserRole.ADMIN && requireFirstPasswordChange) {
            base.copy(mustChangePassword = true)
        } else base
        recordAudit(account.username, "ورود نمایشی (${role.persianLabel})", "Auth", true)
        return account
    }

    fun completeSimulatedPasswordChange(userId: Int): UserAccount? {
        val index = simUsers.indexOfFirst { it.id == userId }
        if (index == -1) return null
        val updated = simUsers[index].copy(mustChangePassword = false)
        simUsers[index] = updated
        recordAudit(updated.username, "تغییر رمز عبور اولیه (شبیه‌سازی)", "Auth", true)
        return updated
    }

    fun getUsers(): List<UserAccount> = simUsers.toList()

    fun addUser(username: String, role: UserRole, permissions: UserPermissions): Result<UserAccount> {
        if (simUsers.any { it.username.equals(username.trim(), ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("نام کاربری تکراری است."))
        }
        val user = UserAccount(
            id = nextUserId++,
            username = username.trim(),
            role = role,
            isActive = true,
            mustChangePassword = false,
            permissions = permissions,
            createdAt = "شبیه‌سازی"
        )
        simUsers.add(user)
        recordAudit("admin", "ایجاد کاربر جدید", user.username, true)
        return Result.success(user)
    }

    fun updateUser(updated: UserAccount): Result<UserAccount> {
        val idx = simUsers.indexOfFirst { it.id == updated.id }
        if (idx == -1) return Result.failure(IllegalArgumentException("کاربر یافت نشد."))
        simUsers[idx] = updated
        recordAudit("admin", "ویرایش کاربر و مجوزها", updated.username, true)
        return Result.success(updated)
    }

    fun deleteUser(userId: Int): Result<Unit> {
        val user = simUsers.firstOrNull { it.id == userId }
            ?: return Result.failure(IllegalArgumentException("کاربر یافت نشد."))
        if (user.username == "admin") {
            return Result.failure(IllegalArgumentException("حذف حساب مدیر اصلی مجاز نیست."))
        }
        simUsers.removeAll { it.id == userId }
        recordAudit("admin", "حذف کاربر", user.username, true)
        return Result.success(Unit)
    }

    fun tickTelemetry(): SensorsSnapshot {
        val now = System.currentTimeMillis()
        simSensors = simSensors.copy(
            mq9 = simSensors.mq9.copy(lastUpdatedMillis = now),
            flame = simSensors.flame.copy(lastUpdatedMillis = now),
            thermostat = simSensors.thermostat.copy(lastUpdatedMillis = now),
            lastUpdatedMillis = now
        )
        return simSensors
    }

    fun getDevices(): List<SmartDevice> = simDevices.toList()

    fun getSensors(): SensorsSnapshot = simSensors

    fun getAlarms(): List<AlarmEvent> = simAlarms.sortedByDescending { it.timestampMillis }

    fun getAuditLogs(): List<AuditLogEntry> = simAuditLogs.sortedByDescending { it.timestampMillis }

    fun applyDeviceCommand(deviceId: String, command: String, actorUsername: String): SmartDevice? {
        val idx = simDevices.indexOfFirst { it.id == deviceId }
        if (idx == -1) return null
        val current = simDevices[idx]
        val nextState = when (command.uppercase()) {
            "ON" -> "ON"
            "OFF" -> "OFF"
            "OPEN" -> "OPEN"
            "CLOSE" -> "CLOSED"
            "STOP" -> "STOPPED"
            else -> current.currentState
        }
        val now = System.currentTimeMillis()
        val updated = current.copy(
            currentState = nextState,
            lastUpdatedMillis = now,
            ackState = CommandAckState.CONFIRMED,
            ackMessage = "تأیید شبیه‌سازی ESP32 برای فرمان $command"
        )
        simDevices[idx] = updated
        // Update LCD readout line 1 in simulation
        val lcdIdx = simDevices.indexOfFirst { it.id == DeviceIds.LCD_DISPLAY }
        if (lcdIdx != -1) {
            simDevices[lcdIdx] = simDevices[lcdIdx].copy(
                lcdLine1 = "CMD:${deviceId.take(6).uppercase()}=$nextState",
                lastUpdatedMillis = now
            )
        }
        recordAudit(actorUsername, "فرمان $command", current.nameFa, true)
        return updated
    }

    fun toggleSensorMonitoring(sensorId: String, active: Boolean, actorUsername: String): SensorsSnapshot {
        val now = System.currentTimeMillis()
        simSensors = when (sensorId) {
            "mq9" -> simSensors.copy(
                mq9 = simSensors.mq9.copy(monitoringActive = active, lastUpdatedMillis = now),
                lastUpdatedMillis = now
            )
            "flame" -> simSensors.copy(
                flame = simSensors.flame.copy(monitoringActive = active, lastUpdatedMillis = now),
                lastUpdatedMillis = now
            )
            else -> simSensors
        }
        recordAudit(actorUsername, if (active) "فعال‌سازی پایش" else "غیرفعال‌سازی پایش نرم‌افزاری", sensorId, true)
        return simSensors
    }

    fun triggerSimulatedAlarm(type: AlarmType): AlarmEvent {
        val now = System.currentTimeMillis()
        val alarm = when (type) {
            AlarmType.GAS_DANGER -> {
                simSensors = simSensors.copy(
                    mq9 = simSensors.mq9.copy(digitalValue = 0, alarmActive = true, lastUpdatedMillis = now),
                    lastUpdatedMillis = now
                )
                AlarmEvent(
                    id = "sim-${UUID.randomUUID()}",
                    type = AlarmType.GAS_DANGER,
                    sensorNameFa = "سنسور گاز MQ-9",
                    timestampMillis = now,
                    isActive = true,
                    details = "خروجی دیجیتال سنسور MQ-9 برابر 0 (وضعیت خطر گاز شبیه‌سازی‌شده)",
                    isSimulated = true
                )
            }
            AlarmType.FLAME_DETECTED -> {
                simSensors = simSensors.copy(
                    flame = simSensors.flame.copy(digitalValue = 0, alarmActive = true, lastUpdatedMillis = now),
                    lastUpdatedMillis = now
                )
                AlarmEvent(
                    id = "sim-${UUID.randomUUID()}",
                    type = AlarmType.FLAME_DETECTED,
                    sensorNameFa = "سنسور شعله / نور",
                    timestampMillis = now,
                    isActive = true,
                    details = "خروجی دیجیتال سنسور شعله برابر 0 (شناسایی شعله شبیه‌سازی‌شده)",
                    isSimulated = true
                )
            }
            AlarmType.THERMOSTAT_HIGH_TEMP -> {
                simSensors = simSensors.copy(
                    thermostat = simSensors.thermostat.copy(
                        highTempWarning = true,
                        statusTextFa = "هشدار دمای بالا (شبیه‌سازی)",
                        lastUpdatedMillis = now
                    ),
                    lastUpdatedMillis = now
                )
                AlarmEvent(
                    id = "sim-${UUID.randomUUID()}",
                    type = AlarmType.THERMOSTAT_HIGH_TEMP,
                    sensorNameFa = "ترموستات W1209",
                    timestampMillis = now,
                    isActive = true,
                    details = "هشدار دمای بالای ترموستات W1209 (شبیه‌سازی)",
                    isSimulated = true
                )
            }
        }
        simAlarms.add(0, alarm)
        updateSimulatedLcdForAlarms()
        return alarm
    }

    fun clearSimulatedAlarms() {
        val now = System.currentTimeMillis()
        simSensors = simSensors.copy(
            mq9 = simSensors.mq9.copy(digitalValue = 1, alarmActive = false, lastUpdatedMillis = now),
            flame = simSensors.flame.copy(digitalValue = 1, alarmActive = false, lastUpdatedMillis = now),
            thermostat = simSensors.thermostat.copy(
                highTempWarning = false,
                statusTextFa = "فعال (رله خروجی نرمال)",
                lastUpdatedMillis = now
            ),
            lastUpdatedMillis = now
        )
        for (i in simAlarms.indices) {
            if (simAlarms[i].isActive) {
                simAlarms[i] = simAlarms[i].copy(isActive = false)
            }
        }
        updateSimulatedLcdForAlarms()
    }

    fun acknowledgeAlarm(alarmId: String, username: String): AlarmEvent? {
        val idx = simAlarms.indexOfFirst { it.id == alarmId }
        if (idx == -1) return null
        val updated = simAlarms[idx].copy(
            isAcknowledged = true,
            acknowledgedBy = username,
            acknowledgedAtMillis = System.currentTimeMillis()
        )
        simAlarms[idx] = updated
        recordAudit(username, "تأیید مشاهده هشدار", updated.sensorNameFa, true)
        return updated
    }

    private fun updateSimulatedLcdForAlarms() {
        val lcdIdx = simDevices.indexOfFirst { it.id == DeviceIds.LCD_DISPLAY }
        if (lcdIdx != -1) {
            val gasStr = if (simSensors.mq9.isDanger) "DANGER" else "OK"
            val flmStr = if (simSensors.flame.isFlameDetected) "FIRE!" else "OK"
            simDevices[lcdIdx] = simDevices[lcdIdx].copy(
                lcdLine2 = "GAS:$gasStr FLM:$flmStr",
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }
    }

    private fun recordAudit(user: String, action: String, target: String, success: Boolean) {
        simAuditLogs.add(
            0,
            AuditLogEntry(
                id = "sim-audit-${UUID.randomUUID()}",
                username = user,
                action = action,
                target = target,
                timestampMillis = System.currentTimeMillis(),
                success = success
            )
        )
        if (simAuditLogs.size > 100) simAuditLogs.removeAt(simAuditLogs.lastIndex)
    }
}

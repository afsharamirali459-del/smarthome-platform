package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AlarmType
import com.example.domain.model.CommunicationHealth
import com.example.domain.model.DeviceControlType
import com.example.ui.SmartHomeUiState
import com.example.ui.components.ActiveAlarmEmergencyBanner
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.SimulationModeBanner
import com.example.ui.components.SmartHome3DPlaceholderPanel
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatTimeOnly
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: SmartHomeUiState,
    onNavigateToSensors: () -> Unit,
    onNavigateToDevices: () -> Unit,
    onNavigateToAlarms: () -> Unit,
    onNavigateToServer: () -> Unit,
    onNavigateToBluetooth: () -> Unit,
    onQuickDeviceCommand: (deviceId: String, command: String) -> Unit,
    onTriggerSimulatedAlarm: (AlarmType) -> Unit,
    onClearSimulatedAlarms: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    val health = uiState.systemHealth
    val activeDevicesCount = uiState.devices.count {
        it.currentState == "ON" || it.currentState == "OPEN" || it.currentState == "ACTIVE"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (uiState.serverConfig.simulationModeEnabled) {
            item { SimulationModeBanner() }
        }

        if (uiState.activeAlarms.isNotEmpty()) {
            item {
                ActiveAlarmEmergencyBanner(
                    activeAlarms = uiState.activeAlarms,
                    onClickViewAlarms = onNavigateToAlarms
                )
            }
        }

        // Stale-Data / Disconnected Warning Strip (never present outdated data as current)
        if (!uiState.serverConfig.simulationModeEnabled && health.isStale) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("stale_data_warning"),
                    color = ind.dangerContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, ind.warningOrange),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "هشدار سلامت ارتباط: داده‌های زنده دریافت نمی‌شوند یا منقضی شده‌اند (${health.communicationHealth.persianLabel}). وضعیت نمایش‌داده‌شده به‌روز نیست.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ind.warningOrange,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Real-Time Connectivity & Communication Health Matrix
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(
                    title = "وضعیت ارتباطات و سلامت سامانه",
                    icon = Icons.Filled.Dns,
                    trailing = {
                        val healthColor = when (health.communicationHealth) {
                            CommunicationHealth.OPTIMAL -> ind.normalGreen
                            CommunicationHealth.SIMULATION, CommunicationHealth.DEGRADED -> ind.warningOrange
                            else -> ind.dangerRed
                        }
                        val healthBg = when (health.communicationHealth) {
                            CommunicationHealth.OPTIMAL -> ind.normalContainer
                            CommunicationHealth.SIMULATION, CommunicationHealth.DEGRADED -> ind.warningContainer
                            else -> ind.dangerContainer
                        }
                        StatusBadgePill(
                            label = health.communicationHealth.persianLabel,
                            dotColor = healthColor,
                            containerColor = healthBg,
                            pulsing = health.communicationHealth == CommunicationHealth.OPTIMAL
                        )
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TelemetryNodeChip(
                        label = "ESP32",
                        online = health.esp32Online,
                        icon = Icons.Filled.Memory,
                        onClick = onNavigateToBluetooth
                    )
                    TelemetryNodeChip(
                        label = "سرور لپ‌تاپ",
                        online = health.serverOnline,
                        icon = Icons.Filled.Dns,
                        onClick = onNavigateToServer
                    )
                    TelemetryNodeChip(
                        label = "بلوتوث",
                        online = health.bluetoothConnected,
                        icon = Icons.Filled.Bluetooth,
                        onClick = onNavigateToBluetooth
                    )
                    TelemetryNodeChip(
                        label = "Wi-Fi",
                        online = health.wifiConnected,
                        icon = Icons.Filled.Wifi,
                        onClick = onNavigateToServer
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "آخرین بروزرسانی: ${formatTimeOnly(health.lastUpdateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = health.latencyMs?.let { "${it} ms" } ?: "— ms",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = ind.cyanAccent
                    )
                }
            }
        }

        // Central Reserved Modular 3D Smart Home Area (Section 8)
        item {
            SmartHome3DPlaceholderPanel(visualState = uiState.visual3DState)
        }

        // 4 Industrial KPI Tiles (Active Sensors, Inactive Sensors, Active Devices, Active Alarms)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    title = "سنسورهای فعال",
                    value = uiState.sensors.activeSensorCount.toString(),
                    accent = ind.normalGreen,
                    icon = Icons.Filled.Sensors,
                    onClick = onNavigateToSensors,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    title = "سنسور غیرفعال",
                    value = uiState.sensors.inactiveSensorCount.toString(),
                    accent = ind.offlineSlate,
                    icon = Icons.Filled.Sensors,
                    onClick = onNavigateToSensors,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    title = "تجهیزات فعال",
                    value = "$activeDevicesCount / ${uiState.devices.size}",
                    accent = ind.cyanAccent,
                    icon = Icons.Filled.Devices,
                    onClick = onNavigateToDevices,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    title = "هشدارهای فعال",
                    value = uiState.activeAlarms.size.toString(),
                    accent = if (uiState.activeAlarms.isNotEmpty()) ind.dangerRed else ind.normalGreen,
                    icon = Icons.Filled.NotificationsActive,
                    onClick = onNavigateToAlarms,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Safety Sensors Summary
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(
                    title = "خلاصه وضعیت سنسورهای ایمنی",
                    icon = Icons.Filled.Sensors,
                    trailing = {
                        TextButton(onClick = onNavigateToSensors) {
                            Text("جزئیات")
                        }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SensorSummaryRow(
                        name = "سنسور گاز MQ-9 (دیجیتال)",
                        statusText = when {
                            !uiState.sensors.mq9.isOnline -> "آفلاین / بدون داده"
                            uiState.sensors.mq9.isDanger -> "خطر نشت گاز (خروجی 0)"
                            else -> "وضعیت عادی (خروجی 1)"
                        },
                        color = when {
                            !uiState.sensors.mq9.isOnline -> ind.offlineSlate
                            uiState.sensors.mq9.isDanger -> ind.dangerRed
                            else -> ind.normalGreen
                        },
                        icon = Icons.Filled.Sensors
                    )
                    SensorSummaryRow(
                        name = "سنسور شعله / نور (دیجیتال)",
                        statusText = when {
                            !uiState.sensors.flame.isOnline -> "آفلاین / بدون داده"
                            uiState.sensors.flame.isFlameDetected -> "شعله شناسایی شد (خروجی 0)"
                            else -> "بدون شعله (خروجی 1)"
                        },
                        color = when {
                            !uiState.sensors.flame.isOnline -> ind.offlineSlate
                            uiState.sensors.flame.isFlameDetected -> ind.dangerRed
                            else -> ind.normalGreen
                        },
                        icon = Icons.Filled.LocalFireDepartment
                    )
                    SensorSummaryRow(
                        name = "ترموستات W1209",
                        statusText = when {
                            !uiState.sensors.thermostat.isOnline -> "آفلاین / بدون داده"
                            uiState.sensors.thermostat.highTempWarning -> "هشدار دمای بالا"
                            uiState.sensors.thermostat.reportedTemperatureC != null ->
                                "${uiState.sensors.thermostat.reportedTemperatureC}°C"
                            uiState.sensors.thermostat.isActive == true -> "فعال (دما گزارش نشده)"
                            else -> "غیرفعال"
                        },
                        color = when {
                            !uiState.sensors.thermostat.isOnline -> ind.offlineSlate
                            uiState.sensors.thermostat.highTempWarning -> ind.warningOrange
                            else -> ind.cyanAccent
                        },
                        icon = Icons.Filled.Thermostat
                    )
                }
            }
        }

        // Quick Interactive Device Control Panel right on Dashboard
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(
                    title = "کنترل سریع تجهیزات",
                    icon = Icons.Filled.Devices,
                    trailing = {
                        TextButton(onClick = onNavigateToDevices) {
                            Text("همه تجهیزات")
                        }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.devices
                        .filter { it.controlType != DeviceControlType.LCD_READOUT }
                        .take(5)
                        .forEach { dev ->
                            val canControl = uiState.currentUser?.canControlDevice(dev.id) == true
                            val isActive = dev.currentState == "ON" || dev.currentState == "OPEN"
                            val nextCmd = when (dev.controlType) {
                                DeviceControlType.SERVO_DOOR, DeviceControlType.SHUTTER_MOTOR ->
                                    if (dev.currentState == "OPEN") "CLOSE" else "OPEN"
                                else -> if (dev.currentState == "ON") "OFF" else "ON"
                            }
                            Surface(
                                color = ind.panelElevated,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.nameFa,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = when (dev.currentState) {
                                                "ON" -> "وضعیت: روشن"
                                                "OFF" -> "وضعیت: خاموش"
                                                "OPEN" -> "وضعیت: باز"
                                                "CLOSED" -> "وضعیت: بسته"
                                                "STOPPED" -> "وضعیت: متوقف"
                                                else -> "وضعیت: نامشخص"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isActive) ind.normalGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = { onQuickDeviceCommand(dev.id, nextCmd) },
                                        enabled = canControl,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isActive) ind.normalGreen else ind.blueAccent,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dash_quick_${dev.id}")
                                    ) {
                                        Text(
                                            text = when (nextCmd) {
                                                "ON" -> "روشن کردن"
                                                "OFF" -> "خاموش کردن"
                                                "OPEN" -> "باز کردن"
                                                else -> "بستن"
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                }
            }
        }

        // Quick Demo Alarm Test Strip (only shown in Demo / Simulation Mode)
        if (uiState.serverConfig.simulationModeEnabled) {
            item {
                IndustrialPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = ind.warningOrange.copy(alpha = 0.55f)
                ) {
                    SectionHeaderRow(
                        title = "آزمایش سریع هشدارهای ایمنی (حالت نمایشی)",
                        icon = Icons.Filled.Science
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onTriggerSimulatedAlarm(AlarmType.GAS_DANGER) },
                            colors = ButtonDefaults.buttonColors(containerColor = ind.dangerRed),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dash_demo_gas")
                        ) {
                            Text("شبیه‌سازی نشت گاز")
                        }
                        Button(
                            onClick = { onTriggerSimulatedAlarm(AlarmType.FLAME_DETECTED) },
                            colors = ButtonDefaults.buttonColors(containerColor = ind.warningOrange),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dash_demo_flame")
                        ) {
                            Text("شبیه‌سازی شعله")
                        }
                    }
                    if (uiState.activeAlarms.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onClearSimulatedAlarms,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dash_demo_clear")
                        ) {
                            Text("رفع هشدار و بازگشت به وضعیت عادی")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryNodeChip(
    label: String,
    online: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    val fg = if (online) ind.normalGreen else ind.offlineSlate
    val bg = if (online) ind.normalContainer else ind.offlineContainer
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(
                text = "$label: ${if (online) "آنلاین" else "آفلاین"}",
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun KpiTile(
    title: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ind = LocalIndustrialColors.current
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = ind.panelBackground,
        border = BorderStroke(1.dp, ind.panelBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SensorSummaryRow(
    name: String,
    statusText: String,
    color: Color,
    icon: ImageVector
) {
    val ind = LocalIndustrialColors.current
    Surface(
        color = ind.panelElevated,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(text = name, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

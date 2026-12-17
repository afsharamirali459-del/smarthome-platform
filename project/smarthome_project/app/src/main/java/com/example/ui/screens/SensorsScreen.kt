package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.GasMeter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.UserRole
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SimulationModeBanner
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatTimeOnly
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors

@Composable
fun SensorsScreen(
    uiState: SmartHomeUiState,
    onToggleMonitoring: (sensorId: String, active: Boolean) -> Unit
) {
    val ind = LocalIndustrialColors.current
    val canManageSafety = uiState.currentUser?.let {
        it.role == UserRole.ADMIN || it.permissions.canManageAlarmSettings
    } == true

    var pendingDisableSensor by remember { mutableStateOf<Pair<String, String>?>(null) }

    pendingDisableSensor?.let { (sensorId, sensorName) ->
        AlertDialog(
            onDismissRequest = { pendingDisableSensor = null },
            containerColor = ind.panelBackground,
            title = {
                Text(
                    text = "تأیید غیرفعال‌سازی پایش نرم‌افزاری",
                    color = ind.warningOrange
                )
            },
            text = {
                Text(
                    text = "شما در حال غیرفعال‌سازی پایش نرم‌افزاری برای «$sensorName» هستید. توجه داشته باشید این گزینه تنها پایش و اعلان نرم‌افزاری را متوقف می‌کند و برق فیزیکی سنسور روی ESP32 را قطع نمی‌کند. آیا مطمئن هستید؟",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onToggleMonitoring(sensorId, false)
                        pendingDisableSensor = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ind.dangerRed)
                ) {
                    Text("تأیید توقف پایش")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDisableSensor = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("sensors_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (uiState.serverConfig.simulationModeEnabled) {
            item { SimulationModeBanner() }
        }

        // Important Engineering Distinction Notice (Section 14)
        item {
            Surface(
                color = ind.panelElevated,
                border = BorderStroke(1.dp, ind.cyanAccent.copy(alpha = 0.4f)),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = ind.cyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "تفکیک ایمنی: وضعیت «پایش نرم‌افزاری» با قطع فیزیکی برق سنسور متفاوت است. سنسورهای MQ-9 و شعله دارای خروجی دیجیتال هستند (0 = خطر/شناسایی، 1 = عادی).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 1. MQ-9 Digital Gas Sensor Card
        item {
            val mq9 = uiState.sensors.mq9
            val borderColor = when {
                !mq9.isOnline -> ind.panelBorder
                mq9.isDanger -> ind.dangerRed
                else -> ind.normalGreen.copy(alpha = 0.55f)
            }
            SensorDetailCard(
                title = "سنسور گاز MQ-9 (خروجی دیجیتال)",
                icon = Icons.Filled.GasMeter,
                accent = when {
                    !mq9.isOnline -> ind.offlineSlate
                    mq9.isDanger -> ind.dangerRed
                    else -> ind.normalGreen
                },
                borderColor = borderColor,
                statusBadge = when {
                    !mq9.isOnline -> "آفلاین / بدون داده"
                    mq9.isDanger -> "خطر نشت گاز!"
                    else -> "وضعیت عادی"
                },
                pulsing = mq9.isDanger,
                metrics = listOf(
                    "خروجی دیجیتال سخت‌افزار" to (mq9.digitalValue?.toString() ?: "نامشخص"),
                    "تفسیر سیگنال" to when (mq9.digitalValue) {
                        0 -> "0 = شناسایی گاز / خطر"
                        1 -> "1 = وضعیت عادی"
                        else -> "در انتظار داده از ESP32"
                    },
                    "وضعیت پایش نرم‌افزاری" to if (mq9.monitoringActive) "پایش فعال" else "پایش غیرفعال",
                    "وضعیت هشدار (Alarm)" to if (mq9.alarmActive) "آلارم فعال!" else "بدون هشدار",
                    "آخرین قرائت" to formatTimeOnly(mq9.lastUpdatedMillis)
                ),
                monitoringSwitchEnabled = canManageSafety,
                monitoringChecked = mq9.monitoringActive,
                onMonitoringToggle = { checked ->
                    if (!checked) {
                        pendingDisableSensor = "mq9" to "سنسور گاز MQ-9"
                    } else {
                        onToggleMonitoring("mq9", true)
                    }
                },
                testTagPrefix = "sensor_mq9"
            )
        }

        // 2. Flame / Light Digital Sensor Card
        item {
            val flame = uiState.sensors.flame
            val borderColor = when {
                !flame.isOnline -> ind.panelBorder
                flame.isFlameDetected -> ind.dangerRed
                else -> ind.normalGreen.copy(alpha = 0.55f)
            }
            SensorDetailCard(
                title = "سنسور شعله / نور (خروجی دیجیتال)",
                icon = Icons.Filled.LocalFireDepartment,
                accent = when {
                    !flame.isOnline -> ind.offlineSlate
                    flame.isFlameDetected -> ind.dangerRed
                    else -> ind.normalGreen
                },
                borderColor = borderColor,
                statusBadge = when {
                    !flame.isOnline -> "آفلاین / بدون داده"
                    flame.isFlameDetected -> "شعله شناسایی شد!"
                    else -> "بدون شعله"
                },
                pulsing = flame.isFlameDetected,
                metrics = listOf(
                    "خروجی دیجیتال سخت‌افزار" to (flame.digitalValue?.toString() ?: "نامشخص"),
                    "تفسیر سیگنال" to when (flame.digitalValue) {
                        0 -> "0 = شناسایی شعله / نور شدید"
                        1 -> "1 = عدم شناسایی شعله"
                        else -> "در انتظار داده از ESP32"
                    },
                    "وضعیت پایش نرم‌افزاری" to if (flame.monitoringActive) "پایش فعال" else "پایش غیرفعال",
                    "وضعیت هشدار (Alarm)" to if (flame.alarmActive) "آلارم فعال!" else "بدون هشدار",
                    "آخرین قرائت" to formatTimeOnly(flame.lastUpdatedMillis)
                ),
                monitoringSwitchEnabled = canManageSafety,
                monitoringChecked = flame.monitoringActive,
                onMonitoringToggle = { checked ->
                    if (!checked) {
                        pendingDisableSensor = "flame" to "سنسور شعله / نور"
                    } else {
                        onToggleMonitoring("flame", true)
                    }
                },
                testTagPrefix = "sensor_flame"
            )
        }

        // 3. W1209 Thermostat Card (Never invents temperature measurements!)
        item {
            val thermo = uiState.sensors.thermostat
            val accent = when {
                !thermo.isOnline -> ind.offlineSlate
                thermo.highTempWarning -> ind.warningOrange
                thermo.isActive == true -> ind.cyanAccent
                else -> ind.offlineSlate
            }
            SensorDetailCard(
                title = "ترموستات W1209",
                icon = Icons.Filled.Thermostat,
                accent = accent,
                borderColor = if (thermo.highTempWarning) ind.warningOrange else ind.panelBorder,
                statusBadge = when {
                    !thermo.isOnline -> "آفلاین / بدون داده"
                    thermo.highTempWarning -> "هشدار دمای بالا"
                    thermo.isActive == true -> "فعال"
                    else -> "غیرفعال"
                },
                pulsing = thermo.highTempWarning,
                metrics = listOf(
                    "وضعیت عملیاتی" to when (thermo.isActive) {
                        true -> "فعال"
                        false -> "غیرفعال"
                        null -> "نامشخص (آفلاین)"
                    },
                    "دمای گزارش‌شده توسط ESP32" to (
                        thermo.reportedTemperatureC?.let { "$it °C" }
                            ?: "توسط ESP32 گزارش نشده (بدون تولید عدد جعلی)"
                        ),
                    "وضعیت دمایی" to (thermo.statusTextFa ?: "در انتظار فریمور ESP32"),
                    "هشدار دمای بالا" to if (thermo.highTempWarning) "فعال" else "عادی",
                    "آخرین قرائت" to formatTimeOnly(thermo.lastUpdatedMillis)
                ),
                monitoringSwitchEnabled = null,
                monitoringChecked = false,
                onMonitoringToggle = {},
                testTagPrefix = "sensor_w1209"
            )
        }
    }
}

@Composable
private fun SensorDetailCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    borderColor: Color,
    statusBadge: String,
    pulsing: Boolean,
    metrics: List<Pair<String, String>>,
    monitoringSwitchEnabled: Boolean?,
    monitoringChecked: Boolean,
    onMonitoringToggle: (Boolean) -> Unit,
    testTagPrefix: String
) {
    val ind = LocalIndustrialColors.current
    IndustrialPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
        borderColor = borderColor
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            StatusBadgePill(
                label = statusBadge,
                dotColor = accent,
                containerColor = accent.copy(alpha = 0.14f),
                pulsing = pulsing
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = ind.panelBorderSubtle)
        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            metrics.forEach { (k, v) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = k,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = v,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = if (v.all { it.isDigit() || it == ':' || it == '.' || it == '-' }) {
                            JetBrainsMonoFontFamily
                        } else MaterialTheme.typography.bodySmall.fontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (monitoringSwitchEnabled != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = ind.panelBorderSubtle)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پایش نرم‌افزاری و ارسال هشدار",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = if (monitoringSwitchEnabled) {
                            "فقط کنترل نرم‌افزاری است و برق سخت‌افزار را قطع نمی‌کند"
                        } else {
                            "تغییر این تنظیم تنها برای مدیر سیستم یا کاربر مجاز فعال است"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = monitoringChecked,
                    onCheckedChange = onMonitoringToggle,
                    enabled = monitoringSwitchEnabled,
                    modifier = Modifier.testTag("${testTagPrefix}_monitoring_switch")
                )
            }
        }
    }
}

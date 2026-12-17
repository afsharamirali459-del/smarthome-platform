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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.ServerConfig
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.LocalIndustrialColors
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: SmartHomeUiState,
    onUpdateConfig: (ServerConfig) -> Unit,
    onClearCache: () -> Unit,
    onLogout: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    val cfg = uiState.serverConfig

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Simulation Mode Isolation Switch
        item {
            IndustrialPanelCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (cfg.simulationModeEnabled) ind.warningOrange else ind.panelBorder
            ) {
                SectionHeaderRow(title = "حالت تست و شبیه‌سازی", icon = Icons.Filled.Science)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("فعال‌سازی حالت شبیه‌سازی (بدون سخت‌افزار)", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "داده‌های شبیه‌سازی هرگز با داده‌های واقعی سرور یا ESP32 ترکیب نمی‌شوند. در خروج از این حالت، وضعیت واقعی پاکسازی و از سرور دریافت می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = cfg.simulationModeEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateConfig(cfg.copy(simulationModeEnabled = enabled))
                        },
                        modifier = Modifier.testTag("settings_simulation_switch")
                    )
                }
            }
        }

        // Notifications & Stale-Data Threshold
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(title = "اعلان‌ها و تشخیص داده منقضی", icon = Icons.Filled.Notifications)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("اعلان فوری اندروید برای هشدار گاز و شعله", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "ارسال نوتیفیکیشن با اولویت بالا هنگام تحریک سنسور MQ-9 یا شعله",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = cfg.notificationsEnabled,
                        onCheckedChange = { onUpdateConfig(cfg.copy(notificationsEnabled = it)) },
                        modifier = Modifier.testTag("settings_notifications_switch")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = ind.panelBorderSubtle)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "آستانه تشخیص داده منقضی‌شده (Stale Data): ${cfg.staleTimeoutSeconds} ثانیه",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "اگر بیش از این زمان داده جدیدی از سرور یا ESP32 نرسد، هشدار قطع/منقضی نمایش داده می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = cfg.staleTimeoutSeconds.toFloat(),
                    onValueChange = { value ->
                        onUpdateConfig(cfg.copy(staleTimeoutSeconds = value.roundToInt()))
                    },
                    valueRange = 3f..30f,
                    steps = 26
                )
            }
        }

        // Maintenance & Session
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(title = "نگهداری و نشست کاربری", icon = Icons.Filled.Settings)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "کاربر فعلی: ${uiState.currentUser?.username ?: "-"} (${uiState.currentUser?.role?.persianLabel ?: "-"})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_clear_cache")
                ) {
                    Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("پاکسازی حافظه کش محلی (Room)")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onLogout,
                    colors = ButtonDefaults.buttonColors(containerColor = ind.dangerRed),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("خروج امن از حساب کاربری", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SystemInfoScreen(uiState: SmartHomeUiState) {
    val ind = LocalIndustrialColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("system_info_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Ecosystem Identity
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(title = "معماری اکوسیستم SmartHome", icon = Icons.Filled.Info)
                Spacer(modifier = Modifier.height(10.dp))
                InfoKeyValue("اپلیکیشن کلاینت", "Android Native (Kotlin + Jetpack Compose + M3 + Room)")
                InfoKeyValue("سرور مرکزی", "Dell Precision 5540 • Windows 10 • Python 3.12 + FastAPI + SQLite + Mosquitto MQTT")
                InfoKeyValue("کنترلر سخت‌افزاری", "ESP32 DevKit (ESP-WROOM-32) با Wi-Fi و بلوتوث داخلی")
                InfoKeyValue("دسترسی راه دور امن", "Tailscale Private Mesh VPN (بدون باز کردن پورت عمومی)")
                InfoKeyValue("وضعیت فریمور ESP32", uiState.systemHealth.esp32FirmwareStatus)
            }
        }

        // Honest Implementation Status Matrix (Implemented vs Simulated vs Pending ESP32 Firmware)
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(title = "وضعیت دقیق قابلیت‌ها (پیاده‌سازی / شبیه‌سازی / نیازمند سخت‌افزار)", icon = Icons.Filled.Build)
                Spacer(modifier = Modifier.height(10.dp))

                FeatureStatusRow(
                    title = "۱۰ صفحه کامل فارسی RTL، داشبورد صنعتی، RBAC و Room",
                    badge = "پیاده‌سازی کامل",
                    color = ind.normalGreen,
                    icon = Icons.Filled.CheckCircle
                )
                FeatureStatusRow(
                    title = "سرور FastAPI + SQLite + JWT + MQTT + اسکریپت‌های Windows 10",
                    badge = "آماده نصب روی لپ‌تاپ",
                    color = ind.cyanAccent,
                    icon = Icons.Filled.CheckCircle
                )
                FeatureStatusRow(
                    title = "ماژول بلوتوث مستقیم ESP32 (تک‌حالته SPP یا BLE)",
                    badge = "پیاده‌سازی کامل",
                    color = ind.normalGreen,
                    icon = Icons.Filled.CheckCircle
                )
                FeatureStatusRow(
                    title = "تست بدون سخت‌افزار (حالت شبیه‌سازی مجزا)",
                    badge = "شبیه‌سازی مجزا",
                    color = ind.warningOrange,
                    icon = Icons.Filled.Science
                )
                FeatureStatusRow(
                    title = "نگاشت نهایی فرمان‌ها و GPIO فریمور موجود ESP32",
                    badge = "در انتظار کد ESP32 شما",
                    color = ind.warningOrange,
                    icon = Icons.Filled.PendingActions
                )
                FeatureStatusRow(
                    title = "مدل تعاملی سه‌بعدی ساختمان دوطبقه",
                    badge = "ماژولار (آینده)",
                    color = ind.blueAccent,
                    icon = Icons.Filled.Memory
                )
            }
        }

        // Firmware Preservation Notice (Section 18)
        item {
            Surface(
                color = ind.warningContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, ind.warningOrange),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "گام بعدی برای اتصال فیزیکی ESP32:",
                        style = MaterialTheme.typography.titleSmall,
                        color = ind.warningOrange,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مطابق بند ۱۸، هیچ فرمان یا پایه GPIO به‌صورت فرضی بازنویسی نشده است. لطفاً سورس‌کد کامل فعلی ESP32 خود را ارسال کنید تا نگاشت دقیق MQTT و بلوتوث را بدون تغییر پایه‌ها و عملکرد فعلی سخت‌افزار به لایه سازگاری اضافه کنیم.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoKeyValue(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FeatureStatusRow(
    title: String,
    badge: String,
    color: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                Text(text = title, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusBadgePill(label = badge, dotColor = color, containerColor = color.copy(alpha = 0.14f))
        }
        HorizontalDivider(color = LocalIndustrialColors.current.panelBorderSubtle)
    }
}

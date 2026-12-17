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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.ConnectionMode
import com.example.domain.model.ServerConfig
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors

@Composable
fun ServerScreen(
    uiState: SmartHomeUiState,
    onSaveConfig: (ServerConfig) -> Unit,
    onTestConnection: () -> Unit,
    onRefreshData: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    val cfg = uiState.serverConfig
    var localHost by remember(cfg.localHost) { mutableStateOf(cfg.localHost) }
    var localPort by remember(cfg.localPort) { mutableStateOf(cfg.localPort.toString()) }
    var tailscaleHost by remember(cfg.tailscaleHost) { mutableStateOf(cfg.tailscaleHost) }
    var tailscalePort by remember(cfg.tailscalePort) { mutableStateOf(cfg.tailscalePort.toString()) }
    var useHttps by remember(cfg.useHttps) { mutableStateOf(cfg.useHttps) }
    var selectedMode by remember(cfg.activeConnectionMode) { mutableStateOf(cfg.activeConnectionMode) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("server_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(
                    title = "وضعیت اتصال سرور مرکزی (Dell Precision 5540)",
                    icon = Icons.Filled.Dns,
                    trailing = {
                        val online = uiState.systemHealth.serverOnline
                        StatusBadgePill(
                            label = if (online) "آنلاین" else "آفلاین",
                            dotColor = if (online) ind.normalGreen else ind.dangerRed,
                            containerColor = if (online) ind.normalContainer else ind.dangerContainer
                        )
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "آدرس فعال REST: ${cfg.activeBaseUrl}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = ind.cyanAccent
                )
                Text(
                    text = "آدرس فعال WebSocket: ${cfg.activeWebSocketUrl}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusBadgePill(
                        label = if (uiState.systemHealth.webSocketConnected) "WebSocket متصل" else "WebSocket قطع",
                        dotColor = if (uiState.systemHealth.webSocketConnected) ind.normalGreen else ind.offlineSlate,
                        containerColor = ind.panelElevated
                    )
                    StatusBadgePill(
                        label = if (uiState.systemHealth.mqttBrokerOnline) "MQTT آنلاین" else "MQTT آفلاین",
                        dotColor = if (uiState.systemHealth.mqttBrokerOnline) ind.normalGreen else ind.offlineSlate,
                        containerColor = ind.panelElevated
                    )
                }
            }
        }

        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "انتخاب حالت شبکه (محلی یا Tailscale)",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedMode == ConnectionMode.LOCAL_LAN,
                        onClick = { selectedMode = ConnectionMode.LOCAL_LAN },
                        label = { Text("شبکه محلی LAN") },
                        leadingIcon = { Icon(Icons.Filled.Lan, null, Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("server_mode_lan")
                    )
                    FilterChip(
                        selected = selectedMode == ConnectionMode.REMOTE_TAILSCALE,
                        onClick = { selectedMode = ConnectionMode.REMOTE_TAILSCALE },
                        label = { Text("Tailscale راه دور") },
                        leadingIcon = { Icon(Icons.Filled.Cloud, null, Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("server_mode_tailscale")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("تنظیمات شبکه محلی (IP ثابت با DHCP Reservation)", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = localHost,
                        onValueChange = { localHost = it },
                        label = { Text("IP محلی لپ‌تاپ") },
                        singleLine = true,
                        modifier = Modifier.weight(2f).testTag("server_local_host")
                    )
                    OutlinedTextField(
                        value = localPort,
                        onValueChange = { localPort = it.filter(Char::isDigit) },
                        label = { Text("پورت") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("server_local_port")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("تنظیمات شبکه خصوصی Tailscale (دسترسی خارج از خانه)", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = tailscaleHost,
                        onValueChange = { tailscaleHost = it },
                        label = { Text("IP یا MagicDNS Tailscale") },
                        singleLine = true,
                        modifier = Modifier.weight(2f).testTag("server_tailscale_host")
                    )
                    OutlinedTextField(
                        value = tailscalePort,
                        onValueChange = { tailscalePort = it.filter(Char::isDigit) },
                        label = { Text("پورت") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("server_tailscale_port")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("استفاده از HTTPS / WSS (در صورت فعال‌سازی TLS)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useHttps, onCheckedChange = { useHttps = it })
                }

                if (!uiState.serverTestMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val c = if (uiState.serverTestSuccess == true) ind.normalGreen else ind.warningOrange
                    Surface(
                        color = c.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, c.copy(alpha = 0.5f)),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.serverTestMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = c,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onSaveConfig(
                                cfg.copy(
                                    localHost = localHost.trim(),
                                    localPort = localPort.toIntOrNull() ?: 8000,
                                    tailscaleHost = tailscaleHost.trim(),
                                    tailscalePort = tailscalePort.toIntOrNull() ?: 8000,
                                    useHttps = useHttps,
                                    activeConnectionMode = selectedMode
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("server_save_button")
                    ) {
                        Text("ذخیره تنظیمات", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onTestConnection,
                        enabled = !uiState.isTestingServer,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("server_test_button")
                    ) {
                        Text("تست سلامت")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRefreshData,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("همگام‌سازی فوری داده‌ها با سرور")
                }
            }
        }

        // Security Note: No Public Internet Port Forwarding
        item {
            IndustrialPanelCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = ind.cyanAccent.copy(alpha = 0.45f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = ind.cyanAccent)
                    Text("الزام امنیتی دسترسی راه دور", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = ind.panelBorderSubtle)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "پورت‌های MQTT (1883)، پایگاه داده SQLite و API سرور را هرگز مستقیماً روی اینترنت عمومی (Port Forwarding) باز نکنید. برای کنترل از خارج خانه، تنها از شبکه خصوصی رمزگذاری‌شده Tailscale بین گوشی اندروید و لپ‌تاپ Dell استفاده کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.bluetooth.Esp32BluetoothManager
import com.example.domain.model.BluetoothLinkState
import com.example.domain.model.BluetoothProtocolMode
import com.example.domain.model.DiscoveredBluetoothDevice
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatTimeOnly
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors

@Composable
fun BluetoothScreen(
    uiState: SmartHomeUiState,
    bluetoothManager: Esp32BluetoothManager,
    onSelectMode: (BluetoothProtocolMode) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (DiscoveredBluetoothDevice) -> Unit,
    onDisconnect: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    val bt = uiState.bluetoothStatus
    var hasPermissions by remember { mutableStateOf(bluetoothManager.hasBluetoothPermissions()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPermissions = results.values.all { it }
        if (hasPermissions) {
            onStartScan()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("bluetooth_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ESP32 Built-in Bluetooth Status & Single-Mode Selector
        item {
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeaderRow(
                    title = "بلوتوث داخلی ESP32 (مستقل از سرور)",
                    icon = if (bt.linkState == BluetoothLinkState.CONNECTED) {
                        Icons.Filled.BluetoothConnected
                    } else Icons.Filled.Bluetooth,
                    trailing = {
                        val color = when (bt.linkState) {
                            BluetoothLinkState.CONNECTED -> ind.normalGreen
                            BluetoothLinkState.SCANNING, BluetoothLinkState.CONNECTING, BluetoothLinkState.RECONNECTING -> ind.cyanAccent
                            BluetoothLinkState.TIMEOUT, BluetoothLinkState.ERROR -> ind.dangerRed
                            BluetoothLinkState.DISCONNECTED -> ind.offlineSlate
                        }
                        StatusBadgePill(
                            label = bt.linkState.persianLabel,
                            dotColor = color,
                            containerColor = color.copy(alpha = 0.14f),
                            pulsing = bt.linkState == BluetoothLinkState.SCANNING || bt.linkState == BluetoothLinkState.CONNECTING
                        )
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "تراشه ESP-WROOM-32 دارای بلوتوث داخلی است (بدون نیاز به HC-05). بسته به فریمور نهایی ESP32، تنها یکی از دو حالت Classic SPP یا BLE فعال می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BluetoothProtocolMode.entries.forEach { mode ->
                        FilterChip(
                            selected = bt.selectedMode == mode,
                            onClick = { onSelectMode(mode) },
                            label = { Text(mode.persianLabel) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bt_mode_${mode.shortTag.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("اتصال مجدد خودکار (Auto-Reconnect)", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "آخرین ارتباط موفق: ${formatTimeOnly(bt.lastSuccessMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = bt.autoReconnect,
                        onCheckedChange = onToggleAutoReconnect,
                        modifier = Modifier.testTag("bt_auto_reconnect_switch")
                    )
                }

                if (!bt.connectedDeviceName.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = ind.normalContainer,
                        border = BorderStroke(1.dp, ind.normalGreen.copy(alpha = 0.5f)),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "متصل به: ${bt.connectedDeviceName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ind.normalGreen
                                )
                                Text(
                                    text = bt.connectedDeviceAddress ?: "",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onDisconnect,
                                modifier = Modifier.testTag("bt_disconnect_button")
                            ) {
                                Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("قطع اتصال")
                            }
                        }
                    }
                }

                if (!bt.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = bt.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ind.dangerRed
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (uiState.serverConfig.simulationModeEnabled) {
                                onStartScan()
                            } else if (bluetoothManager.hasBluetoothPermissions()) {
                                hasPermissions = true
                                onStartScan()
                            } else {
                                permissionLauncher.launch(bluetoothManager.requiredPermissions())
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("bt_scan_button")
                    ) {
                        Icon(Icons.Filled.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (uiState.serverConfig.simulationModeEnabled || hasPermissions) {
                                "جستجوی دستگاه‌های ESP32"
                            } else {
                                "درخواست مجوز و جستجو"
                            }
                        )
                    }
                    if (bt.linkState == BluetoothLinkState.SCANNING) {
                        OutlinedButton(
                            onClick = onStopScan,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("توقف اسکن")
                        }
                    }
                }
            }
        }

        // Discovered & Paired Devices List
        item {
            SectionHeaderRow(
                title = "دستگاه‌های یافت‌شده و جفت‌شده (${bt.discoveredDevices.size})",
                icon = Icons.Filled.BluetoothSearching
            )
        }

        if (bt.discoveredDevices.isEmpty()) {
            item {
                IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "هنوز دستگاه بلوتوثی در لیست وجود ندارد. دکمه جستجو را بزنید تا دستگاه‌های جفت‌شده و اطراف (ESP32) نمایش داده شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(bt.discoveredDevices, key = { it.address }) { dev ->
                IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dev.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${dev.address}${dev.rssi?.let { "  |  ${it} dBm" } ?: ""}${if (dev.isBonded) "  •  جفت‌شده" else ""}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onConnect(dev) },
                            colors = ButtonDefaults.buttonColors(containerColor = ind.blueAccent),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("اتصال")
                        }
                    }
                }
            }
        }

        // Direct Protocol Log Console
        if (bt.recentLogs.isNotEmpty()) {
            item {
                IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                    SectionHeaderRow(title = "گزارش ارتباط بلوتوث", icon = Icons.Filled.Terminal)
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = ind.panelBorderSubtle)
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        bt.recentLogs.take(8).forEach { entry ->
                            Text(
                                text = "• $entry",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

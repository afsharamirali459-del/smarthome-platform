package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Blinds
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CommandAckState
import com.example.domain.model.DeviceControlType
import com.example.domain.model.DeviceIds
import com.example.domain.model.SmartDevice
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SimulationModeBanner
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors

@Composable
fun DevicesScreen(
    uiState: SmartHomeUiState,
    onSendCommand: (deviceId: String, command: String) -> Unit
) {
    val ind = LocalIndustrialColors.current
    val currentUser = uiState.currentUser

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("devices_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.serverConfig.simulationModeEnabled) {
            item { SimulationModeBanner() }
        }

        if (!uiState.serverConfig.simulationModeEnabled) {
            item {
                Surface(
                    color = ind.panelElevated,
                    border = BorderStroke(1.dp, ind.blueAccent.copy(alpha = 0.45f)),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "پروتکل تأیید فرمان (ACK): فرمان‌های مهم تنها پس از دریافت تأییدیه رسمی از ESP32 به‌عنوان «تأیید شد» ثبت می‌شوند. نگاشت نهایی فرمان‌ها پس از بررسی فریمور موجود ESP32 فعال می‌گردد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        items(uiState.devices, key = { it.id }) { device ->
            val canControl = currentUser?.canControlDevice(device.id) == true
            DeviceControlCard(
                device = device,
                canControl = canControl,
                onSendCommand = { cmd -> onSendCommand(device.id, cmd) }
            )
        }
    }
}

@Composable
private fun DeviceControlCard(
    device: SmartDevice,
    canControl: Boolean,
    onSendCommand: (String) -> Unit
) {
    val ind = LocalIndustrialColors.current
    val isActive = device.currentState in setOf("ON", "OPEN", "ACTIVE")
    val stateColor = when {
        !device.isOnline -> ind.offlineSlate
        isActive -> ind.normalGreen
        device.currentState == "STOPPED" -> ind.warningOrange
        else -> ind.cyanAccent
    }
    val stateLabelFa = when (device.currentState.uppercase()) {
        "ON" -> "روشن"
        "OFF" -> "خاموش"
        "OPEN" -> "باز"
        "CLOSED" -> "بسته"
        "STOPPED" -> "متوقف"
        "ACTIVE" -> "فعال"
        else -> "نامشخص / آفلاین"
    }

    IndustrialPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_card_${device.id}"),
        borderColor = if (isActive) ind.cyanAccent.copy(alpha = 0.65f) else ind.panelBorder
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
                Icon(
                    imageVector = deviceIconFor(device.id),
                    contentDescription = null,
                    tint = stateColor,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(text = device.nameFa, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = device.subtitleFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusBadgePill(
                label = stateLabelFa,
                dotColor = stateColor,
                containerColor = stateColor.copy(alpha = 0.14f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = ind.panelBorderSubtle)
        Spacer(modifier = Modifier.height(12.dp))

        when (device.controlType) {
            DeviceControlType.BINARY_SWITCH -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onSendCommand("ON") },
                        enabled = canControl,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (device.currentState == "ON") ind.normalGreen else ind.panelElevated,
                            contentColor = if (device.currentState == "ON") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cmd_${device.id}_on")
                    ) {
                        Text("روشن (ON)", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onSendCommand("OFF") },
                        enabled = canControl,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cmd_${device.id}_off")
                    ) {
                        Text("خاموش (OFF)")
                    }
                }
            }

            DeviceControlType.SERVO_DOOR -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onSendCommand("OPEN") },
                        enabled = canControl,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (device.currentState == "OPEN") ind.warningOrange else ind.panelElevated,
                            contentColor = if (device.currentState == "OPEN") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cmd_${device.id}_open")
                    ) {
                        Text("باز کردن (OPEN)", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onSendCommand("CLOSE") },
                        enabled = canControl,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cmd_${device.id}_close")
                    ) {
                        Text("بستن (CLOSE)")
                    }
                }
            }

            DeviceControlType.SHUTTER_MOTOR -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onSendCommand("OPEN") },
                        enabled = canControl,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cmd_${device.id}_open")
                    ) {
                        Text("باز")
                    }
                    Button(
                        onClick = { onSendCommand("STOP") },
                        enabled = canControl,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ind.warningContainer,
                            contentColor = ind.warningOrange
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cmd_${device.id}_stop")
                    ) {
                        Text("توقف")
                    }
                    OutlinedButton(
                        onClick = { onSendCommand("CLOSE") },
                        enabled = canControl,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cmd_${device.id}_close")
                    ) {
                        Text("بستن")
                    }
                }
            }

            DeviceControlType.LCD_READOUT -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = Color(0xFF061B1A),
                    border = BorderStroke(1.dp, ind.cyanAccent.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF061B1A))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = device.lcdLine1 ?: "NO ESP32 LCD DATA",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 14.sp,
                            color = ind.normalGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = device.lcdLine2 ?: "WAITING FOR FIRMWARE",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 14.sp,
                            color = ind.cyanAccent
                        )
                    }
                }
            }
        }

        // Permission lock or Command ACK feedback row
        if (!canControl && device.controlType != DeviceControlType.LCD_READOUT) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "عدم دسترسی",
                    tint = ind.warningOrange,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "دسترسی کنترل این تجهیز برای حساب کاربری شما محدود شده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ind.warningOrange
                )
            }
        } else if (device.ackState != CommandAckState.IDLE || !device.ackMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            val ackColor = when (device.ackState) {
                CommandAckState.CONFIRMED -> ind.normalGreen
                CommandAckState.PENDING -> ind.cyanAccent
                CommandAckState.FIRMWARE_UNVERIFIED -> ind.warningOrange
                else -> ind.dangerRed
            }
            Text(
                text = "${device.ackState.persianLabel}${device.ackMessage?.let { " — $it" } ?: ""}",
                style = MaterialTheme.typography.bodySmall,
                color = ackColor
            )
        }
    }
}

private fun deviceIconFor(deviceId: String): ImageVector = when (deviceId) {
    DeviceIds.MAIN_LIGHT, DeviceIds.YARD_LIGHTS, DeviceIds.CEILING_LIGHTS -> Icons.Filled.Lightbulb
    DeviceIds.MAIN_DOOR_SERVO -> Icons.Filled.DoorFront
    DeviceIds.ROLLER_SHUTTER -> Icons.Filled.Blinds
    DeviceIds.WATER_PUMP -> Icons.Filled.WaterDrop
    DeviceIds.LCD_DISPLAY -> Icons.Filled.Monitor
    else -> Icons.Filled.Lightbulb
}

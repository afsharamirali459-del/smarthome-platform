package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GasMeter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.domain.model.AlarmEvent
import com.example.domain.model.AlarmType
import com.example.domain.model.UserRole
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SimulationModeBanner
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatDateTime
import com.example.ui.theme.LocalIndustrialColors

private enum class AlarmFilter(val labelFa: String) {
    ALL("همه"),
    ACTIVE("فعال"),
    GAS("گاز MQ-9"),
    FLAME("شعله")
}

@Composable
fun AlarmsScreen(
    uiState: SmartHomeUiState,
    onAcknowledgeAlarm: (String) -> Unit,
    onTriggerSimulatedAlarm: (AlarmType) -> Unit,
    onClearSimulatedAlarms: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    var selectedFilter by remember { mutableStateOf(AlarmFilter.ALL) }
    val canAck = uiState.currentUser?.let {
        it.role != UserRole.VIEWER || it.permissions.canAcknowledgeAlarms
    } == true

    val filtered = remember(uiState.alarms, selectedFilter) {
        when (selectedFilter) {
            AlarmFilter.ALL -> uiState.alarms
            AlarmFilter.ACTIVE -> uiState.alarms.filter { it.isActive }
            AlarmFilter.GAS -> uiState.alarms.filter { it.type == AlarmType.GAS_DANGER }
            AlarmFilter.FLAME -> uiState.alarms.filter { it.type == AlarmType.FLAME_DETECTED }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("alarms_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.serverConfig.simulationModeEnabled) {
            item { SimulationModeBanner() }

            // Simulation-only alarm test controls
            item {
                IndustrialPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = ind.warningOrange.copy(alpha = 0.6f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Science, null, tint = ind.warningOrange, modifier = Modifier.size(20.dp))
                        Text("تست هشدارها و اعلان اندروید (فقط حالت شبیه‌سازی)", style = MaterialTheme.typography.titleSmall, color = ind.warningOrange)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onTriggerSimulatedAlarm(AlarmType.GAS_DANGER) },
                            colors = ButtonDefaults.buttonColors(containerColor = ind.dangerRed),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sim_trigger_gas")
                        ) { Text("تست نشت گاز") }
                        Button(
                            onClick = { onTriggerSimulatedAlarm(AlarmType.FLAME_DETECTED) },
                            colors = ButtonDefaults.buttonColors(containerColor = ind.warningOrange),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sim_trigger_flame")
                        ) { Text("تست شعله") }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onClearSimulatedAlarms,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sim_clear_alarms")
                    ) {
                        Text("بازگشت سنسورهای شبیه‌سازی به وضعیت عادی (خروجی 1)")
                    }
                }
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlarmFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.labelFa) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.NotificationsOff, null, tint = ind.normalGreen, modifier = Modifier.size(24.dp))
                        Text(
                            text = "هیچ هشداری در این فیلتر ثبت نشده است. وضعیت ایمنی سامانه نرمال است.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { alarm ->
                AlarmHistoryCard(
                    alarm = alarm,
                    canAck = canAck,
                    onAck = { onAcknowledgeAlarm(alarm.id) }
                )
            }
        }
    }
}

@Composable
private fun AlarmHistoryCard(
    alarm: AlarmEvent,
    canAck: Boolean,
    onAck: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    val accent = when {
        alarm.isActive && alarm.type != AlarmType.THERMOSTAT_HIGH_TEMP -> ind.dangerRed
        alarm.isActive -> ind.warningOrange
        else -> ind.normalGreen
    }
    val icon = when (alarm.type) {
        AlarmType.GAS_DANGER -> Icons.Filled.GasMeter
        AlarmType.FLAME_DETECTED -> Icons.Filled.LocalFireDepartment
        AlarmType.THERMOSTAT_HIGH_TEMP -> Icons.Filled.Thermostat
    }

    IndustrialPanelCard(
        modifier = Modifier.fillMaxWidth().testTag("alarm_item_${alarm.id}"),
        borderColor = if (alarm.isActive) accent else ind.panelBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Text(
                    text = alarm.type.persianTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            StatusBadgePill(
                label = if (alarm.isActive) "فعال" else "برطرف‌شده",
                dotColor = accent,
                containerColor = accent.copy(alpha = 0.14f),
                pulsing = alarm.isActive
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "سنسور: ${alarm.sensorNameFa}  •  زمان: ${formatDateTime(alarm.timestampMillis)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (alarm.details.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = alarm.details, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = ind.panelBorderSubtle)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (alarm.isAcknowledged) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, null, tint = ind.normalGreen, modifier = Modifier.size(16.dp))
                    Text(
                        text = "تأیید مشاهده توسط ${alarm.acknowledgedBy ?: "کاربر"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ind.normalGreen
                    )
                }
            } else {
                Text(
                    text = "تأیید مشاهده نشده",
                    style = MaterialTheme.typography.bodySmall,
                    color = ind.warningOrange
                )
                if (canAck) {
                    OutlinedButton(
                        onClick = onAck,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تأیید مشاهده")
                    }
                }
            }
        }
    }
}

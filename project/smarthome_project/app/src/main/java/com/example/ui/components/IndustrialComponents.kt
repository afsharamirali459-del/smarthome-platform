package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AlarmEvent
import com.example.domain.model.SmartHome3DVisualState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IndustrialPanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val ind = LocalIndustrialColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor ?: ind.panelBackground,
        border = BorderStroke(1.dp, borderColor ?: ind.panelBorder),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusBadgePill(
    label: String,
    dotColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false
) {
    val pulseAlpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "pulse")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
            label = "dotAlpha"
        )
        anim
    } else 1f

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = dotColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun SimulationModeBanner(modifier: Modifier = Modifier) {
    val ind = LocalIndustrialColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("simulation_mode_banner"),
        color = ind.warningContainer,
        border = BorderStroke(1.dp, ind.warningOrange),
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Science,
                contentDescription = "حالت شبیه‌سازی",
                tint = ind.warningOrange,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "حالت شبیه‌سازی (آزمایشی) فعال است — داده‌های نمایشی از داده‌های واقعی سخت‌افزار جدا شده‌اند.",
                style = MaterialTheme.typography.bodySmall,
                color = ind.warningOrange,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ActiveAlarmEmergencyBanner(
    activeAlarms: List<AlarmEvent>,
    onClickViewAlarms: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeAlarms.isEmpty()) return
    val ind = LocalIndustrialColors.current
    val transition = rememberInfiniteTransition(label = "alarm_flash")
    val borderAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "alarmBorder"
    )
    val latest = activeAlarms.first()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClickViewAlarms)
            .testTag("active_alarm_banner"),
        color = ind.dangerContainer,
        border = BorderStroke(1.5.dp, ind.dangerRed.copy(alpha = borderAlpha)),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "هشدار بحرانی",
                tint = ind.dangerRed,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "هشدار بحرانی فعال (${activeAlarms.size}) — ${latest.type.persianTitle}",
                    style = MaterialTheme.typography.titleSmall,
                    color = ind.dangerRed,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${latest.sensorNameFa} • ساعت ${formatTimeOnly(latest.timestampMillis)} • برای مدیریت کلیک کنید",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Modular Central 3D Smart Home Area.
 * Strictly obeys Section 8:
 * - No fictional house, no stock images, no fake 3D model.
 * - Clean empty industrial engineering viewport displaying exact text:
 *   "3D SMART HOME – COMING SOON"
 * - Receives live SmartHome3DVisualState contract ready for future Filament/SceneView drop-in.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartHome3DPlaceholderPanel(
    visualState: SmartHome3DVisualState,
    modifier: Modifier = Modifier
) {
    val ind = LocalIndustrialColors.current
    val borderTint = when {
        visualState.gasDangerActive || visualState.flameDetectedActive -> ind.dangerRed
        visualState.isLiveTelemetryFresh -> ind.cyanAccent.copy(alpha = 0.7f)
        else -> ind.panelBorder
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("central_3d_placeholder"),
        shape = MaterialTheme.shapes.large,
        color = ind.panelBackground,
        border = BorderStroke(1.2.dp, borderTint)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Empty industrial viewport canvas (no fictional house!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background,
                                ind.panelBackground
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 28.dp.toPx()
                    val gridColor = ind.panelBorderSubtle.copy(alpha = 0.55f)
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += step
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += step
                    }
                    // Corner engineering calibration reticles
                    val m = 16.dp.toPx()
                    val len = 18.dp.toPx()
                    val accent = ind.cyanAccent.copy(alpha = 0.65f)
                    // Top-left
                    drawLine(accent, Offset(m, m), Offset(m + len, m), 2f)
                    drawLine(accent, Offset(m, m), Offset(m, m + len), 2f)
                    // Top-right
                    drawLine(accent, Offset(size.width - m, m), Offset(size.width - m - len, m), 2f)
                    drawLine(accent, Offset(size.width - m, m), Offset(size.width - m, m + len), 2f)
                    // Bottom-left
                    drawLine(accent, Offset(m, size.height - m), Offset(m + len, size.height - m), 2f)
                    drawLine(accent, Offset(m, size.height - m), Offset(m, size.height - m - len), 2f)
                    // Bottom-right
                    drawLine(accent, Offset(size.width - m, size.height - m), Offset(size.width - m - len, size.height - m), 2f)
                    drawLine(accent, Offset(size.width - m, size.height - m), Offset(size.width - m, size.height - m - len), 2f)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ViewInAr,
                        contentDescription = "نمای سه‌بعدی آینده",
                        tint = ind.cyanAccent,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "3D SMART HOME – COMING SOON",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 1.sp,
                        color = ind.cyanAccent,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "فضای ماژولار رزروشده برای مدل واقعی سه‌بعدی ساختمان دوطبقه",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Live 3D Data-Binding Telemetry Strip (proves modular state wiring for future 3D model)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ind.panelElevated)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "کانال‌های داده زنده متصل به ماژول 3D (آماده برای ادغام آینده):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val litCount = listOf(
                        visualState.mainLightOn,
                        visualState.yardLightsOn,
                        visualState.ceilingLightsOn
                    ).count { it }
                    StatusBadgePill(
                        label = "روشنایی: $litCount/3",
                        dotColor = if (litCount > 0) ind.cyanAccent else ind.offlineSlate,
                        containerColor = if (litCount > 0) MaterialTheme.colorScheme.primaryContainer else ind.offlineContainer
                    )
                    StatusBadgePill(
                        label = if (visualState.gasDangerActive) "گاز: خطر" else "گاز: عادی",
                        dotColor = if (visualState.gasDangerActive) ind.dangerRed else ind.normalGreen,
                        containerColor = if (visualState.gasDangerActive) ind.dangerContainer else ind.normalContainer,
                        pulsing = visualState.gasDangerActive
                    )
                    StatusBadgePill(
                        label = if (visualState.flameDetectedActive) "شعله: خطر" else "شعله: عادی",
                        dotColor = if (visualState.flameDetectedActive) ind.dangerRed else ind.normalGreen,
                        containerColor = if (visualState.flameDetectedActive) ind.dangerContainer else ind.normalContainer,
                        pulsing = visualState.flameDetectedActive
                    )
                    StatusBadgePill(
                        label = if (visualState.mainDoorOpen) "درب: باز" else "درب: بسته",
                        dotColor = if (visualState.mainDoorOpen) ind.warningOrange else ind.normalGreen,
                        containerColor = if (visualState.mainDoorOpen) ind.warningContainer else ind.normalContainer
                    )
                    StatusBadgePill(
                        label = if (visualState.waterPumpRunning) "پمپ: روشن" else "پمپ: خاموش",
                        dotColor = if (visualState.waterPumpRunning) ind.blueAccent else ind.offlineSlate,
                        containerColor = if (visualState.waterPumpRunning) MaterialTheme.colorScheme.secondaryContainer else ind.offlineContainer
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeaderRow(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val ind = LocalIndustrialColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ind.cyanAccent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        trailing?.invoke()
    }
}

fun formatTimeOnly(millis: Long): String {
    if (millis <= 0L) return "--:--:--"
    return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(millis))
}

fun formatDateTime(millis: Long): String {
    if (millis <= 0L) return "نامشخص"
    return SimpleDateFormat("yyyy/MM/dd  HH:mm:ss", Locale.US).format(Date(millis))
}

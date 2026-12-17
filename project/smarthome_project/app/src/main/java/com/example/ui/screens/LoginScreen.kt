package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.ConnectionMode
import com.example.domain.model.ServerConfig
import com.example.domain.model.UserRole
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors

@Composable
fun LoginScreen(
    uiState: SmartHomeUiState,
    onLoginProduction: (String, String) -> Unit,
    onLoginSimulation: (UserRole) -> Unit,
    onUpdateServerConfig: (ServerConfig) -> Unit,
    onTestServer: () -> Unit
) {
    val ind = LocalIndustrialColors.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var hostInput by remember(uiState.serverConfig.activeConnectionMode) {
        mutableStateOf(
            if (uiState.serverConfig.activeConnectionMode == ConnectionMode.REMOTE_TAILSCALE) {
                uiState.serverConfig.tailscaleHost
            } else {
                uiState.serverConfig.localHost
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        ind.panelBackground.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Brand Header
            Surface(
                shape = MaterialTheme.shapes.large,
                color = ind.panelElevated,
                border = BorderStroke(1.5.dp, ind.cyanAccent.copy(alpha = 0.6f))
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = "لوگوی SmartHome",
                    tint = ind.cyanAccent,
                    modifier = Modifier
                        .padding(16.dp)
                        .size(40.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "SmartHome",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.displaySmall,
                    color = ind.cyanAccent
                )
                Text(
                    text = "سامانه صنعتی پایش و کنترل خانه هوشمند",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // Production Server Login Card
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "احراز هویت سرور مرکزی لپ‌تاپ",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "اعتبارسنجی رمز عبور و مجوزها به‌صورت امن روی سرور FastAPI انجام می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Connection Mode Chips (LAN vs Tailscale)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.serverConfig.activeConnectionMode != ConnectionMode.REMOTE_TAILSCALE,
                        onClick = {
                            onUpdateServerConfig(
                                uiState.serverConfig.copy(
                                    activeConnectionMode = ConnectionMode.LOCAL_LAN,
                                    simulationModeEnabled = false
                                )
                            )
                        },
                        label = { Text("شبکه محلی LAN") },
                        leadingIcon = {
                            Icon(Icons.Filled.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.weight(1f).testTag("login_mode_lan")
                    )
                    FilterChip(
                        selected = uiState.serverConfig.activeConnectionMode == ConnectionMode.REMOTE_TAILSCALE,
                        onClick = {
                            onUpdateServerConfig(
                                uiState.serverConfig.copy(
                                    activeConnectionMode = ConnectionMode.REMOTE_TAILSCALE,
                                    simulationModeEnabled = false
                                )
                            )
                        },
                        label = { Text("Tailscale راه دور") },
                        leadingIcon = {
                            Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.weight(1f).testTag("login_mode_tailscale")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { value ->
                        hostInput = value
                        val updated = if (uiState.serverConfig.activeConnectionMode == ConnectionMode.REMOTE_TAILSCALE) {
                            uiState.serverConfig.copy(tailscaleHost = value)
                        } else {
                            uiState.serverConfig.copy(localHost = value)
                        }
                        onUpdateServerConfig(updated)
                    },
                    label = {
                        Text(
                            if (uiState.serverConfig.activeConnectionMode == ConnectionMode.REMOTE_TAILSCALE) {
                                "آدرس IP یا نام Tailscale لپ‌تاپ"
                            } else {
                                "آدرس IP محلی لپ‌تاپ سرور"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("login_host_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("نام کاربری") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("username_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("رمز عبور") },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "پنهان کردن رمز" else "نمایش رمز"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("password_input")
                )

                if (!uiState.authError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = ind.dangerContainer,
                        border = BorderStroke(1.dp, ind.dangerRed.copy(alpha = 0.6f)),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.authError,
                            style = MaterialTheme.typography.bodySmall,
                            color = ind.dangerRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (!uiState.serverTestMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val color = if (uiState.serverTestSuccess == true) ind.normalGreen else ind.warningOrange
                    Text(
                        text = uiState.serverTestMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = color
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onLoginProduction(username, password) },
                        enabled = !uiState.isAuthLoading,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("login_button")
                    ) {
                        if (uiState.isAuthLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("ورود به سرور", fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = onTestServer,
                        enabled = !uiState.isTestingServer,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("login_test_server_button")
                    ) {
                        Text("تست سرور")
                    }
                }
            }

            // Isolated Simulation Mode Card (for testing without physical ESP32 / Laptop Server)
            IndustrialPanelCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = ind.warningOrange.copy(alpha = 0.55f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Science,
                        contentDescription = null,
                        tint = ind.warningOrange,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "حالت شبیه‌سازی (آزمایش بدون سخت‌افزار)",
                        style = MaterialTheme.typography.titleSmall,
                        color = ind.warningOrange,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "برای بررسی کامل رابط کاربری، سطوح دسترسی، هشدارهای گاز/شعله و کنترل تجهیزات پیش از راه‌اندازی لپ‌تاپ سرور، یکی از نقش‌های آزمایشی را انتخاب کنید. داده‌های شبیه‌سازی کاملاً از محیط واقعی جدا هستند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onLoginSimulation(UserRole.ADMIN) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ind.warningContainer,
                            contentColor = ind.warningOrange
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sim_login_admin")
                    ) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("مدیر", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onLoginSimulation(UserRole.STANDARD) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sim_login_standard")
                    ) {
                        Text("کاربر", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onLoginSimulation(UserRole.VIEWER) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sim_login_viewer")
                    ) {
                        Text("بازدیدکننده", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun MandatoryPasswordChangeDialog(
    isSimulated: Boolean,
    errorText: String?,
    onSubmit: (current: String, newPass: String, confirmPass: String) -> Unit,
    onLogout: () -> Unit
) {
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    val ind = LocalIndustrialColors.current

    AlertDialog(
        onDismissRequest = { /* Mandatory: cannot dismiss without updating or logging out */ },
        containerColor = ind.panelBackground,
        title = {
            Text(
                text = "تغییر اجباری رمز عبور اولیه",
                style = MaterialTheme.typography.titleLarge,
                color = ind.warningOrange
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isSimulated) {
                        "در ورود اول مدیر سیستم (حتی در حالت شبیه‌سازی)، باید رمز عبور اولیه تغییر یابد."
                    } else {
                        "طبق سیاست امنیتی سرور SmartHome، پیش از دسترسی به سامانه باید رمز عبور اولیه مدیر سیستم را به یک رمز امن (حداقل ۸ کاراکتر) تغییر دهید."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = ind.panelBorderSubtle)
                if (!isSimulated) {
                    OutlinedTextField(
                        value = currentPass,
                        onValueChange = { currentPass = it },
                        label = { Text("رمز عبور فعلی") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pw_change_current")
                    )
                }
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("رمز عبور جدید (حداقل ۸ کاراکتر)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pw_change_new")
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("تکرار رمز عبور جدید") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pw_change_confirm")
                )
                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = ind.dangerRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(currentPass, newPass, confirmPass) },
                modifier = Modifier.testTag("pw_change_submit")
            ) {
                Text("ثبت رمز جدید")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.testTag("pw_change_logout")
            ) {
                Text("خروج")
            }
        }
    )
}

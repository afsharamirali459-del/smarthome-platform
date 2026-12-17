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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.UserAccount
import com.example.domain.model.UserPermissions
import com.example.domain.model.UserRole
import com.example.domain.model.defaultDeviceList
import com.example.ui.SmartHomeUiState
import com.example.ui.components.IndustrialPanelCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.SimulationModeBanner
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatDateTime
import com.example.ui.theme.LocalIndustrialColors

@Composable
fun UsersScreen(
    uiState: SmartHomeUiState,
    onCreateUser: (username: String, password: String, role: UserRole, permissions: UserPermissions) -> Unit,
    onUpdateUser: (userId: Int, username: String, newPassword: String?, role: UserRole, isActive: Boolean, permissions: UserPermissions) -> Unit,
    onDeleteUser: (userId: Int) -> Unit
) {
    val ind = LocalIndustrialColors.current
    val isAdmin = uiState.currentUser?.role == UserRole.ADMIN
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserAccount?>(null) }
    var deletingUser by remember { mutableStateOf<UserAccount?>(null) }

    if (!isAdmin) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .testTag("users_access_denied"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IndustrialPanelCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = ind.dangerRed.copy(alpha = 0.6f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "دسترسی غیرمجاز",
                    tint = ind.dangerRed,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "دسترسی محدود به مدیر سیستم",
                    style = MaterialTheme.typography.titleMedium,
                    color = ind.dangerRed
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "فقط کاربران با نقش «مدیر سیستم (Administrator)» مجاز به مشاهده و مدیریت حساب‌های کاربری، مجوز تجهیزات و گزارش فعالیت‌ها هستند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    if (showCreateDialog) {
        UserEditorDialog(
            existingUser = null,
            onDismiss = { showCreateDialog = false },
            onConfirm = { username, password, role, _, permissions ->
                onCreateUser(username, password, role, permissions)
                showCreateDialog = false
            }
        )
    }

    editingUser?.let { target ->
        UserEditorDialog(
            existingUser = target,
            onDismiss = { editingUser = null },
            onConfirm = { username, password, role, isActive, permissions ->
                onUpdateUser(target.id, username, password.takeIf { it.isNotBlank() }, role, isActive, permissions)
                editingUser = null
            }
        )
    }

    deletingUser?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingUser = null },
            containerColor = ind.panelBackground,
            title = { Text("حذف حساب کاربری", color = ind.dangerRed) },
            text = { Text("آیا از حذف دائمی کاربر «${target.username}» مطمئن هستید؟") },
            confirmButton = {
                Button(onClick = {
                    onDeleteUser(target.id)
                    deletingUser = null
                }) { Text("حذف") }
            },
            dismissButton = {
                OutlinedButton(onClick = { deletingUser = null }) { Text("انصراف") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("users_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.serverConfig.simulationModeEnabled) {
            item { SimulationModeBanner() }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeaderRow(
                    title = "حساب‌های کاربری (${uiState.users.size})",
                    icon = Icons.Filled.SupervisorAccount,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_user_button")
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("کاربر جدید")
                }
            }
        }

        items(uiState.users, key = { it.id }) { user ->
            IndustrialPanelCard(modifier = Modifier.fillMaxWidth().testTag("user_card_${user.username}")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.username,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${user.role.persianLabel} • تجهیزات مجاز: ${user.permissions.allowedDeviceIds.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadgePill(
                        label = if (user.isActive) "فعال" else "غیرفعال",
                        dotColor = if (user.isActive) ind.normalGreen else ind.dangerRed,
                        containerColor = if (user.isActive) ind.normalContainer else ind.dangerContainer
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { editingUser = user },
                        modifier = Modifier.testTag("edit_user_${user.username}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "ویرایش کاربر", tint = ind.cyanAccent)
                    }
                    if (!user.username.equals("admin", ignoreCase = true)) {
                        IconButton(
                            onClick = { deletingUser = user },
                            modifier = Modifier.testTag("delete_user_${user.username}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف کاربر", tint = ind.dangerRed)
                        }
                    }
                }
            }
        }

        // User Activity / Audit Log Section
        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeaderRow(title = "گزارش فعالیت کاربران (Audit Log)", icon = Icons.Filled.History)
        }

        if (uiState.auditLogs.isEmpty()) {
            item {
                IndustrialPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "هنوز گزارشی ثبت نشده است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(uiState.auditLogs.take(15), key = { it.id }) { log ->
                Surface(
                    color = ind.panelElevated,
                    border = BorderStroke(1.dp, ind.panelBorderSubtle),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${log.username} • ${log.action}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "${log.target} | ${formatDateTime(log.timestampMillis)}",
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

@Composable
private fun UserEditorDialog(
    existingUser: UserAccount?,
    onDismiss: () -> Unit,
    onConfirm: (username: String, password: String, role: UserRole, isActive: Boolean, permissions: UserPermissions) -> Unit
) {
    val ind = LocalIndustrialColors.current
    var username by remember { mutableStateOf(existingUser?.username ?: "") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(existingUser?.role ?: UserRole.STANDARD) }
    var isActive by remember { mutableStateOf(existingUser?.isActive ?: true) }
    var allowedDevices by remember {
        mutableStateOf(
            existingUser?.permissions?.allowedDeviceIds
                ?: UserPermissions.defaultForRole(role).allowedDeviceIds
        )
    }
    var canAckAlarms by remember {
        mutableStateOf(existingUser?.permissions?.canAcknowledgeAlarms ?: true)
    }
    var canManageAlarmSettings by remember {
        mutableStateOf(existingUser?.permissions?.canManageAlarmSettings ?: false)
    }

    val allDevices = remember { defaultDeviceList(isSimulated = false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ind.panelBackground,
        title = { Text(if (existingUser == null) "افزودن کاربر جدید" else "ویرایش کاربر و مجوزها") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("نام کاربری") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("user_dialog_username")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = {
                        Text(if (existingUser == null) "رمز عبور (حداقل ۸ کاراکتر)" else "رمز عبور جدید (اختیاری)")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("user_dialog_password")
                )

                Text("سطح نقش (Role):", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UserRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = {
                                role = r
                                val defaults = UserPermissions.defaultForRole(r)
                                allowedDevices = defaults.allowedDeviceIds
                                canAckAlarms = defaults.canAcknowledgeAlarms
                                canManageAlarmSettings = defaults.canManageAlarmSettings
                            },
                            label = {
                                Text(
                                    when (r) {
                                        UserRole.ADMIN -> "مدیر"
                                        UserRole.STANDARD -> "کاربر"
                                        UserRole.VIEWER -> "بیننده"
                                    }
                                )
                            }
                        )
                    }
                }

                if (existingUser != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("وضعیت فعال بودن حساب")
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }

                HorizontalDivider(color = ind.panelBorderSubtle)
                Text("مجوز کنترل تجهیزات اختصاصی:", style = MaterialTheme.typography.labelLarge)

                allDevices.forEach { dev ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = allowedDevices.contains(dev.id),
                            enabled = role != UserRole.VIEWER,
                            onCheckedChange = { checked ->
                                allowedDevices = if (checked) allowedDevices + dev.id else allowedDevices - dev.id
                            }
                        )
                        Text(dev.nameFa, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = canAckAlarms,
                        onCheckedChange = { canAckAlarms = it }
                    )
                    Text("مجوز تأیید مشاهده هشدارها", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = canManageAlarmSettings,
                        onCheckedChange = { canManageAlarmSettings = it }
                    )
                    Text("مجوز مدیریت تنظیمات حیاتی هشدار", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val perms = UserPermissions(
                        allowedDeviceIds = if (role == UserRole.VIEWER) emptySet() else allowedDevices,
                        canAcknowledgeAlarms = canAckAlarms,
                        canManageAlarmSettings = canManageAlarmSettings || role == UserRole.ADMIN,
                        canManageUsers = role == UserRole.ADMIN,
                        canManageConfig = role == UserRole.ADMIN
                    )
                    onConfirm(username, password, role, isActive, perms)
                },
                enabled = username.isNotBlank() && (existingUser != null || password.length >= 4),
                modifier = Modifier.testTag("user_dialog_save")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

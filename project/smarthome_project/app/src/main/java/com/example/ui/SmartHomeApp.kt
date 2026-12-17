package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.UserRole
import com.example.ui.screens.AlarmsScreen
import com.example.ui.screens.BluetoothScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MandatoryPasswordChangeDialog
import com.example.ui.screens.SensorsScreen
import com.example.ui.screens.ServerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SystemInfoScreen
import com.example.ui.screens.UsersScreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIndustrialColors
import kotlinx.coroutines.launch

enum class SmartHomeRoute(
    val route: String,
    val titleFa: String,
    val icon: ImageVector,
    val showInBottomBar: Boolean = false
) {
    DASHBOARD("dashboard", "داشبورد اصلی", Icons.Filled.Dashboard, true),
    SENSORS("sensors", "پایش سنسورها", Icons.Filled.Sensors, true),
    DEVICES("devices", "کنترل تجهیزات", Icons.Filled.Devices, true),
    ALARMS("alarms", "تاریخچه هشدارها", Icons.Filled.NotificationsActive, true),
    BLUETOOTH("bluetooth", "اتصال بلوتوث", Icons.Filled.Bluetooth),
    SERVER("server", "اتصال سرور", Icons.Filled.Dns),
    USERS("users", "مدیریت کاربران", Icons.Filled.SupervisorAccount),
    SETTINGS("settings", "تنظیمات برنامه", Icons.Filled.Settings),
    SYSTEM_INFO("system_info", "اطلاعات سیستم", Icons.Filled.Info)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartHomeApp(viewModel: SmartHomeViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ind = LocalIndustrialColors.current

    // Request POST_NOTIFICATIONS runtime permission on Android 13+ once authenticated
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission handled gracefully by AlarmNotificationHelper */ }

    LaunchedEffect(uiState.isAuthenticated) {
        if (uiState.isAuthenticated &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !viewModel.notificationHelper.hasNotificationPermission()
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(uiState.bannerFeedback) {
        uiState.bannerFeedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBannerFeedback()
        }
    }

    // Screen 1: Login Page (before authentication)
    if (!uiState.isAuthenticated || uiState.currentUser == null) {
        LoginScreen(
            uiState = uiState,
            onLoginProduction = viewModel::loginProduction,
            onLoginSimulation = { role -> viewModel.loginSimulation(role, requireFirstPasswordChange = false) },
            onUpdateServerConfig = viewModel::updateServerConfig,
            onTestServer = viewModel::testServerConnection
        )
        return
    }

    // Mandatory First-Login Password Change Guard (Section 5)
    if (uiState.currentUser?.mustChangePassword == true) {
        MandatoryPasswordChangeDialog(
            isSimulated = uiState.serverConfig.simulationModeEnabled,
            errorText = uiState.passwordChangeError,
            onSubmit = viewModel::changePassword,
            onLogout = viewModel::logout
        )
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SmartHomeRoute.DASHBOARD.route
    val currentScreen = SmartHomeRoute.entries.firstOrNull { it.route == currentRoute } ?: SmartHomeRoute.DASHBOARD
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val navigateTo: (SmartHomeRoute) -> Unit = { dest ->
        if (currentRoute != dest.route) {
            navController.navigate(dest.route) {
                popUpTo(SmartHomeRoute.DASHBOARD.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedLayout = maxWidth >= 840.dp

        val mainContent: @Composable () -> Unit = {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = currentScreen.titleFa,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${uiState.currentUser?.username ?: ""} • ${uiState.currentUser?.role?.persianLabel ?: ""}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ind.cyanAccent
                                )
                            }
                        },
                        navigationIcon = {
                            if (!isExpandedLayout) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_nav_drawer")
                                ) {
                                    Icon(Icons.Filled.Menu, contentDescription = "منوی ناوبری")
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { navigateTo(SmartHomeRoute.ALARMS) },
                                modifier = Modifier.testTag("topbar_alarms_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (uiState.activeAlarms.isNotEmpty()) {
                                            Badge(containerColor = ind.dangerRed) {
                                                Text(uiState.activeAlarms.size.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = "هشدارها",
                                        tint = if (uiState.activeAlarms.isNotEmpty()) ind.dangerRed else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = ind.panelBackground,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                },
                bottomBar = {
                    if (!isExpandedLayout) {
                        NavigationBar(containerColor = ind.panelBackground) {
                            SmartHomeRoute.entries.filter { it.showInBottomBar }.forEach { item ->
                                NavigationBarItem(
                                    selected = currentScreen == item,
                                    onClick = { navigateTo(item) },
                                    icon = {
                                        Icon(item.icon, contentDescription = item.titleFa)
                                    },
                                    label = {
                                        Text(
                                            text = when (item) {
                                                SmartHomeRoute.DASHBOARD -> "داشبورد"
                                                SmartHomeRoute.SENSORS -> "سنسورها"
                                                SmartHomeRoute.DEVICES -> "تجهیزات"
                                                SmartHomeRoute.ALARMS -> "هشدارها"
                                                else -> item.titleFa
                                            },
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("bottom_nav_${item.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = SmartHomeRoute.DASHBOARD.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable(SmartHomeRoute.DASHBOARD.route) {
                        DashboardScreen(
                            uiState = uiState,
                            onNavigateToSensors = { navigateTo(SmartHomeRoute.SENSORS) },
                            onNavigateToDevices = { navigateTo(SmartHomeRoute.DEVICES) },
                            onNavigateToAlarms = { navigateTo(SmartHomeRoute.ALARMS) },
                            onNavigateToServer = { navigateTo(SmartHomeRoute.SERVER) },
                            onNavigateToBluetooth = { navigateTo(SmartHomeRoute.BLUETOOTH) },
                            onQuickDeviceCommand = viewModel::sendDeviceCommand,
                            onTriggerSimulatedAlarm = viewModel::triggerSimulatedAlarm,
                            onClearSimulatedAlarms = viewModel::clearSimulatedAlarms
                        )
                    }
                    composable(SmartHomeRoute.SENSORS.route) {
                        SensorsScreen(
                            uiState = uiState,
                            onToggleMonitoring = viewModel::setSensorMonitoring
                        )
                    }
                    composable(SmartHomeRoute.DEVICES.route) {
                        DevicesScreen(
                            uiState = uiState,
                            onSendCommand = viewModel::sendDeviceCommand
                        )
                    }
                    composable(SmartHomeRoute.BLUETOOTH.route) {
                        BluetoothScreen(
                            uiState = uiState,
                            bluetoothManager = viewModel.bluetoothManager,
                            onSelectMode = viewModel::setBluetoothMode,
                            onToggleAutoReconnect = viewModel::setBluetoothAutoReconnect,
                            onStartScan = viewModel::startBluetoothScan,
                            onStopScan = viewModel::stopBluetoothScan,
                            onConnect = viewModel::connectBluetooth,
                            onDisconnect = viewModel::disconnectBluetooth
                        )
                    }
                    composable(SmartHomeRoute.SERVER.route) {
                        ServerScreen(
                            uiState = uiState,
                            onSaveConfig = viewModel::updateServerConfig,
                            onTestConnection = viewModel::testServerConnection,
                            onRefreshData = viewModel::refreshProductionData
                        )
                    }
                    composable(SmartHomeRoute.USERS.route) {
                        UsersScreen(
                            uiState = uiState,
                            onCreateUser = viewModel::createUser,
                            onUpdateUser = viewModel::updateUser,
                            onDeleteUser = viewModel::deleteUser
                        )
                    }
                    composable(SmartHomeRoute.ALARMS.route) {
                        AlarmsScreen(
                            uiState = uiState,
                            onAcknowledgeAlarm = viewModel::acknowledgeAlarm,
                            onTriggerSimulatedAlarm = viewModel::triggerSimulatedAlarm,
                            onClearSimulatedAlarms = viewModel::clearSimulatedAlarms
                        )
                    }
                    composable(SmartHomeRoute.SETTINGS.route) {
                        SettingsScreen(
                            uiState = uiState,
                            onUpdateConfig = viewModel::updateServerConfig,
                            onClearCache = viewModel::clearLocalCache,
                            onLogout = viewModel::logout
                        )
                    }
                    composable(SmartHomeRoute.SYSTEM_INFO.route) {
                        SystemInfoScreen(uiState = uiState)
                    }
                }
            }
        }

        if (isExpandedLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = ind.panelBackground,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SmartHomeRoute.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = currentScreen == dest,
                                onClick = { navigateTo(dest) },
                                icon = { Icon(dest.icon, contentDescription = dest.titleFa) },
                                label = { Text(dest.titleFa, maxLines = 1) },
                                modifier = Modifier.testTag("rail_nav_${dest.route}")
                            )
                        }
                    }
                }
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    mainContent()
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = ind.panelBackground,
                        modifier = Modifier.width(290.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        ) {
                            Text(
                                text = "SmartHome",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.headlineSmall,
                                color = ind.cyanAccent
                            )
                            Text(
                                text = "مرکز کنترل صنعتی خانه هوشمند",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = ind.panelBorderSubtle)
                            Spacer(modifier = Modifier.height(10.dp))

                            SmartHomeRoute.entries.forEach { dest ->
                                NavigationDrawerItem(
                                    label = { Text(dest.titleFa) },
                                    selected = currentScreen == dest,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        navigateTo(dest)
                                    },
                                    icon = { Icon(dest.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .testTag("drawer_nav_${dest.route}")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = ind.panelBorderSubtle)
                            Spacer(modifier = Modifier.height(10.dp))

                            if (uiState.serverConfig.simulationModeEnabled) {
                                Text(
                                    text = "تغییر سریع نقش کاربری (حالت نمایشی):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ind.warningOrange
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    UserRole.entries.forEach { role ->
                                        FilterChip(
                                            selected = uiState.currentUser?.role == role,
                                            onClick = {
                                                viewModel.switchDemoRole(role)
                                                scope.launch { drawerState.close() }
                                            },
                                            label = {
                                                Text(
                                                    when (role) {
                                                        UserRole.ADMIN -> "مدیر"
                                                        UserRole.STANDARD -> "کاربر"
                                                        UserRole.VIEWER -> "بیننده"
                                                    },
                                                    maxLines = 1
                                                )
                                            },
                                            modifier = Modifier.testTag("drawer_demo_role_${role.apiValue}")
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            NavigationDrawerItem(
                                label = { Text("مشاهده صفحه ورود (Login)") },
                                selected = false,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    viewModel.logout()
                                },
                                icon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                modifier = Modifier.testTag("drawer_open_login")
                            )
                        }
                    }
                },
                content = mainContent
            )
        }
    }
}

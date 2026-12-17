package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarms.AlarmNotificationHelper
import com.example.data.bluetooth.Esp32BluetoothManager
import com.example.data.local.AlarmEventEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.CachedDeviceEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SmartHomeDatabase
import com.example.data.network.AlarmDto
import com.example.data.network.ChangePasswordRequest
import com.example.data.network.CreateUserRequest
import com.example.data.network.DeviceCommandRequest
import com.example.data.network.DeviceStatusDto
import com.example.data.network.LoginRequest
import com.example.data.network.SensorMonitoringUpdateRequest
import com.example.data.network.SensorsSnapshotDto
import com.example.data.network.SmartHomeApiFactory
import com.example.data.network.SmartHomeApiService
import com.example.data.network.SmartHomeWebSocketClient
import com.example.data.network.UpdateUserRequest
import com.example.data.network.UserDto
import com.example.data.network.UserPermissionsDto
import com.example.data.network.WsRealtimeEvent
import com.example.data.simulation.SmartHomeSimulationEngine
import com.example.domain.model.AlarmEvent
import com.example.domain.model.AlarmType
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.BluetoothLinkState
import com.example.domain.model.BluetoothProtocolMode
import com.example.domain.model.BluetoothStatus
import com.example.domain.model.CommandAckState
import com.example.domain.model.CommunicationHealth
import com.example.domain.model.ConnectionMode
import com.example.domain.model.DeviceIds
import com.example.domain.model.DiscoveredBluetoothDevice
import com.example.domain.model.FlameSensorState
import com.example.domain.model.Mq9GasSensorState
import com.example.domain.model.SensorsSnapshot
import com.example.domain.model.ServerConfig
import com.example.domain.model.SmartDevice
import com.example.domain.model.SmartHome3DVisualState
import com.example.domain.model.SystemHealthSnapshot
import com.example.domain.model.UserAccount
import com.example.domain.model.UserPermissions
import com.example.domain.model.UserRole
import com.example.domain.model.W1209ThermostatState
import com.example.domain.model.defaultDeviceList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

data class SmartHomeUiState(
    val isAuthenticated: Boolean = false,
    val currentUser: UserAccount? = null,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val passwordChangeError: String? = null,
    val passwordChangeSuccess: String? = null,
    val serverConfig: ServerConfig = ServerConfig(),
    val systemHealth: SystemHealthSnapshot = SystemHealthSnapshot(),
    val sensors: SensorsSnapshot = SensorsSnapshot(),
    val devices: List<SmartDevice> = defaultDeviceList(isSimulated = false),
    val alarms: List<AlarmEvent> = emptyList(),
    val users: List<UserAccount> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList(),
    val bluetoothStatus: BluetoothStatus = BluetoothStatus(),
    val serverTestMessage: String? = null,
    val serverTestSuccess: Boolean? = null,
    val isTestingServer: Boolean = false,
    val bannerFeedback: String? = null
) {
    val activeAlarms: List<AlarmEvent> get() = alarms.filter { it.isActive }
    val visual3DState: SmartHome3DVisualState
        get() {
            val map = devices.associateBy { it.id }
            return SmartHome3DVisualState(
                mainLightOn = map[DeviceIds.MAIN_LIGHT]?.currentState == "ON",
                yardLightsOn = map[DeviceIds.YARD_LIGHTS]?.currentState == "ON",
                ceilingLightsOn = map[DeviceIds.CEILING_LIGHTS]?.currentState == "ON",
                gasDangerActive = sensors.mq9.isDanger,
                flameDetectedActive = sensors.flame.isFlameDetected,
                mainDoorOpen = map[DeviceIds.MAIN_DOOR_SERVO]?.currentState == "OPEN",
                rollerShutterState = map[DeviceIds.ROLLER_SHUTTER]?.currentState ?: "UNKNOWN",
                waterPumpRunning = map[DeviceIds.WATER_PUMP]?.currentState == "ON",
                activeAlarmCount = activeAlarms.size,
                isLiveTelemetryFresh = !systemHealth.isStale,
                isSimulated = serverConfig.simulationModeEnabled
            )
        }
}

class SmartHomeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesRepository(application)
    private val database = SmartHomeDatabase.getInstance(application)
    private val apiFactory = SmartHomeApiFactory()
    private val wsClient = SmartHomeWebSocketClient(apiFactory.moshi, viewModelScope)
    val bluetoothManager = Esp32BluetoothManager(application, viewModelScope)
    val notificationHelper = AlarmNotificationHelper(application)
    private val simulationEngine = SmartHomeSimulationEngine()

    private val _uiState = MutableStateFlow(SmartHomeUiState())
    val uiState: StateFlow<SmartHomeUiState> = _uiState.asStateFlow()

    private var accessToken: String? = null
    private var apiService: SmartHomeApiService? = null
    private var simulationTickerJob: Job? = null
    private var watchdogJob: Job? = null
    private var cacheObserveJob: Job? = null

    init {
        observePreferences()
        observeBluetooth()
        observeWebSocketEvents()
        startHealthWatchdog()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            val initialConfig = prefs.serverConfigFlow.first()
            val btMode = prefs.bluetoothModeFlow.first()
            val btAuto = prefs.bluetoothAutoReconnectFlow.first()
            bluetoothManager.setProtocolMode(btMode)
            bluetoothManager.setAutoReconnect(btAuto)
            bluetoothManager.configureBleUuids(
                initialConfig.bleServiceUuid,
                initialConfig.bleTxCharUuid,
                initialConfig.bleRxCharUuid
            )
            applyConfigState(initialConfig)

            prefs.serverConfigFlow.collect { config ->
                applyConfigState(config)
            }
        }
    }

    private fun applyConfigState(config: ServerConfig) {
        val prevSim = _uiState.value.serverConfig.simulationModeEnabled
        _uiState.update { it.copy(serverConfig = config) }
        apiService = runCatching {
            apiFactory.createService(config.activeBaseUrl) { accessToken }
        }.getOrNull()

        bluetoothManager.configureBleUuids(
            config.bleServiceUuid,
            config.bleTxCharUuid,
            config.bleRxCharUuid
        )

        if (prevSim != config.simulationModeEnabled || cacheObserveJob == null) {
            observeRoomCache(config.simulationModeEnabled)
        }

        if (config.simulationModeEnabled) {
            wsClient.disconnect()
            val currentUser = _uiState.value.currentUser
            if (!_uiState.value.isAuthenticated || currentUser == null) {
                val demoAdmin = simulationEngine.loginSimulatedRole(UserRole.ADMIN, requireFirstPasswordChange = false)
                _uiState.update {
                    it.copy(
                        isAuthenticated = true,
                        currentUser = demoAdmin,
                        sensors = simulationEngine.getSensors(),
                        devices = simulationEngine.getDevices(),
                        alarms = simulationEngine.getAlarms(),
                        users = simulationEngine.getUsers(),
                        auditLogs = simulationEngine.getAuditLogs()
                    )
                }
            }
            startSimulationTicker()
        } else {
            simulationTickerJob?.cancel()
            if (prevSim) {
                // Strictly isolate real production state from simulated state
                _uiState.update {
                    it.copy(
                        isAuthenticated = false,
                        currentUser = null,
                        sensors = SensorsSnapshot(),
                        devices = defaultDeviceList(isSimulated = false),
                        alarms = emptyList(),
                        users = emptyList(),
                        auditLogs = emptyList(),
                        systemHealth = SystemHealthSnapshot(
                            wifiConnected = checkWifiConnected(),
                            bluetoothConnected = bluetoothManager.status.value.linkState == BluetoothLinkState.CONNECTED
                        )
                    )
                }
            }
        }
    }

    private fun observeRoomCache(isSimulated: Boolean) {
        cacheObserveJob?.cancel()
        cacheObserveJob = viewModelScope.launch {
            launch {
                database.alarmEventDao().observeAlarms(isSimulated).collect { entities ->
                    if (!isSimulated || _uiState.value.alarms.isEmpty()) {
                        _uiState.update { state ->
                            state.copy(alarms = entities.map { it.toDomain() })
                        }
                    }
                }
            }
            launch {
                database.auditLogDao().observeLogs(isSimulated).collect { entities ->
                    if (!isSimulated) {
                        _uiState.update { state ->
                            state.copy(auditLogs = entities.map { it.toDomain() })
                        }
                    }
                }
            }
        }
    }

    private fun observeBluetooth() {
        viewModelScope.launch {
            bluetoothManager.status.collect { btStatus ->
                if (_uiState.value.serverConfig.simulationModeEnabled) return@collect
                val btConnected = btStatus.linkState == BluetoothLinkState.CONNECTED
                _uiState.update { state ->
                    state.copy(
                        bluetoothStatus = btStatus,
                        systemHealth = state.systemHealth.copy(
                            bluetoothConnected = btConnected,
                            esp32Online = if (btConnected) true else state.systemHealth.esp32Online
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            bluetoothManager.incomingFrames.collect { json ->
                if (!_uiState.value.serverConfig.simulationModeEnabled) {
                    handleDirectBluetoothFrame(json)
                }
            }
        }
    }

    private fun observeWebSocketEvents() {
        viewModelScope.launch {
            wsClient.isConnected.collect { connected ->
                _uiState.update { state ->
                    state.copy(
                        systemHealth = state.systemHealth.copy(
                            webSocketConnected = connected,
                            serverOnline = if (connected) true else state.systemHealth.serverOnline
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            wsClient.events.collect { event ->
                if (_uiState.value.serverConfig.simulationModeEnabled) return@collect
                when (event) {
                    is WsRealtimeEvent.SensorsUpdate -> applyServerSensors(event.sensors)
                    is WsRealtimeEvent.DevicesUpdate -> applyServerDevices(event.devices)
                    is WsRealtimeEvent.CommandAck -> applyCommandAck(
                        deviceId = event.ack.deviceId,
                        status = event.ack.status,
                        message = event.ack.message,
                        newState = event.ack.currentState
                    )
                    is WsRealtimeEvent.AlarmTriggered -> {
                        val alarm = event.alarm.toDomain(isSimulated = false)
                        database.alarmEventDao().upsert(alarm.toEntity())
                        if (alarm.isActive) {
                            notificationHelper.showAlarmNotification(
                                alarm,
                                _uiState.value.serverConfig.notificationsEnabled
                            )
                        }
                    }
                    is WsRealtimeEvent.HealthUpdate -> {
                        val now = System.currentTimeMillis()
                        _uiState.update { state ->
                            state.copy(
                                systemHealth = state.systemHealth.copy(
                                    serverOnline = event.health.serverOnline,
                                    esp32Online = event.health.esp32Online,
                                    mqttBrokerOnline = event.health.mqttBrokerOnline,
                                    lastUpdateMillis = now,
                                    isStale = false,
                                    esp32FirmwareStatus = if (event.health.esp32FirmwareVerified) {
                                        "فریمور ESP32 تطبیق داده شده و فعال است"
                                    } else {
                                        "در انتظار بررسی و نگاشت فریمور موجود ESP32"
                                    }
                                )
                            )
                        }
                    }
                    is WsRealtimeEvent.LatencySample -> {
                        _uiState.update { state ->
                            state.copy(
                                systemHealth = state.systemHealth.copy(latencyMs = event.latencyMs)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startHealthWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val state = _uiState.value
                val wifiOk = checkWifiConnected()
                val btConnected = state.bluetoothStatus.linkState == BluetoothLinkState.CONNECTED
                if (state.serverConfig.simulationModeEnabled) {
                    _uiState.update {
                        it.copy(
                            systemHealth = it.systemHealth.copy(
                                wifiConnected = wifiOk,
                                bluetoothConnected = btConnected,
                                serverOnline = true,
                                webSocketConnected = true,
                                esp32Online = true,
                                mqttBrokerOnline = true,
                                isStale = false,
                                communicationHealth = CommunicationHealth.SIMULATION,
                                esp32FirmwareStatus = "حالت شبیه‌سازی (بدون سخت‌افزار واقعی)"
                            )
                        )
                    }
                } else {
                    val now = System.currentTimeMillis()
                    val thresholdMs = state.serverConfig.staleTimeoutSeconds * 1000L
                    val lastUpdate = state.systemHealth.lastUpdateMillis
                    val isStale = lastUpdate == 0L || (now - lastUpdate) > thresholdMs
                    val health = when {
                        !state.systemHealth.serverOnline && !btConnected -> CommunicationHealth.DISCONNECTED
                        isStale -> CommunicationHealth.STALE
                        (state.systemHealth.latencyMs ?: 0L) > 1500L -> CommunicationHealth.DEGRADED
                        else -> CommunicationHealth.OPTIMAL
                    }
                    _uiState.update {
                        it.copy(
                            systemHealth = it.systemHealth.copy(
                                wifiConnected = wifiOk,
                                bluetoothConnected = btConnected,
                                isStale = isStale,
                                communicationHealth = health
                            )
                        )
                    }
                }
            }
        }
    }

    private fun startSimulationTicker() {
        simulationTickerJob?.cancel()
        simulationTickerJob = viewModelScope.launch {
            while (isActive && _uiState.value.serverConfig.simulationModeEnabled) {
                val snapshot = simulationEngine.tickTelemetry()
                _uiState.update { state ->
                    state.copy(
                        sensors = snapshot,
                        devices = simulationEngine.getDevices(),
                        alarms = simulationEngine.getAlarms(),
                        users = simulationEngine.getUsers(),
                        auditLogs = simulationEngine.getAuditLogs(),
                        systemHealth = state.systemHealth.copy(
                            lastUpdateMillis = snapshot.lastUpdatedMillis,
                            latencyMs = 18L,
                            isStale = false,
                            communicationHealth = CommunicationHealth.SIMULATION
                        )
                    )
                }
                delay(1000)
            }
        }
    }

    // --- Authentication ---

    fun loginProduction(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(authError = "نام کاربری و رمز عبور الزامی است.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthLoading = true, authError = null) }
            try {
                val service = apiService ?: apiFactory.createService(_uiState.value.serverConfig.activeBaseUrl) { accessToken }
                apiService = service
                val response = service.login(LoginRequest(username.trim(), password))
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    accessToken = body.accessToken
                    val user = body.user.toDomain()
                    prefs.saveSession(body.accessToken, user.username, user.role.apiValue, user.mustChangePassword)
                    _uiState.update {
                        it.copy(
                            isAuthenticated = true,
                            currentUser = user,
                            isAuthLoading = false,
                            authError = null,
                            systemHealth = it.systemHealth.copy(
                                serverOnline = true,
                                lastUpdateMillis = System.currentTimeMillis(),
                                isStale = false
                            )
                        )
                    }
                    wsClient.connect(_uiState.value.serverConfig.activeWebSocketUrl, body.accessToken)
                    refreshProductionData()
                } else {
                    val errText = when (response.code()) {
                        401 -> "نام کاربری یا رمز عبور اشتباه است."
                        403 -> "حساب کاربری غیرفعال است."
                        429 -> "تعداد تلاش‌های ورود بیش از حد مجاز است. لطفاً کمی صبر کنید."
                        else -> "خطای سرور (${response.code()}). اتصال سرور لپ‌تاپ را بررسی کنید."
                    }
                    _uiState.update { it.copy(isAuthLoading = false, authError = errText) }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = "اتصال به سرور لپ‌تاپ (${_uiState.value.serverConfig.activeBaseUrl}) برقرار نشد. آدرس IP یا Tailscale را بررسی کنید، یا برای تست بدون سخت‌افزار حالت شبیه‌سازی را فعال نمایید."
                    )
                }
            }
        }
    }

    fun loginSimulation(role: UserRole, requireFirstPasswordChange: Boolean = false) {
        viewModelScope.launch {
            val updatedConfig = _uiState.value.serverConfig.copy(simulationModeEnabled = true)
            prefs.updateServerConfig(updatedConfig)
            val user = simulationEngine.loginSimulatedRole(role, requireFirstPasswordChange)
            _uiState.update {
                it.copy(
                    isAuthenticated = true,
                    currentUser = user,
                    authError = null,
                    isAuthLoading = false,
                    serverConfig = updatedConfig,
                    sensors = simulationEngine.getSensors(),
                    devices = simulationEngine.getDevices(),
                    alarms = simulationEngine.getAlarms(),
                    users = simulationEngine.getUsers(),
                    auditLogs = simulationEngine.getAuditLogs(),
                    bannerFeedback = "نقش نمایشی به «${role.persianLabel}» تغییر یافت."
                )
            }
            startSimulationTicker()
        }
    }

    fun switchDemoRole(role: UserRole) {
        if (!_uiState.value.serverConfig.simulationModeEnabled) return
        loginSimulation(role, requireFirstPasswordChange = false)
    }

    fun changePassword(currentPassword: String, newPassword: String, confirmPassword: String) {
        if (newPassword.length < 8) {
            _uiState.update { it.copy(passwordChangeError = "رمز عبور جدید باید حداقل ۸ کاراکتر باشد.") }
            return
        }
        if (newPassword != confirmPassword) {
            _uiState.update { it.copy(passwordChangeError = "تکرار رمز عبور جدید مطابقت ندارد.") }
            return
        }
        val state = _uiState.value
        val currentUser = state.currentUser ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(passwordChangeError = null, passwordChangeSuccess = null) }
            if (state.serverConfig.simulationModeEnabled) {
                val updated = simulationEngine.completeSimulatedPasswordChange(currentUser.id)
                _uiState.update {
                    it.copy(
                        currentUser = updated,
                        users = simulationEngine.getUsers(),
                        passwordChangeSuccess = "رمز عبور در حالت شبیه‌سازی به‌روزرسانی شد."
                    )
                }
                return@launch
            }
            try {
                val res = apiService?.changePassword(ChangePasswordRequest(currentPassword, newPassword))
                if (res != null && res.isSuccessful) {
                    val updatedUser = currentUser.copy(mustChangePassword = false)
                    accessToken?.let { token ->
                        prefs.saveSession(token, updatedUser.username, updatedUser.role.apiValue, false)
                    }
                    _uiState.update {
                        it.copy(
                            currentUser = updatedUser,
                            passwordChangeSuccess = "رمز عبور با موفقیت تغییر یافت."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(passwordChangeError = "رمز عبور فعلی اشتباه است یا درخواست رد شد.")
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(passwordChangeError = "خطا در برقراری ارتباط با سرور.") }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            if (!_uiState.value.serverConfig.simulationModeEnabled) {
                runCatching { apiService?.logout() }
            }
            wsClient.disconnect()
            accessToken = null
            prefs.clearSession()
            _uiState.update {
                it.copy(
                    isAuthenticated = false,
                    currentUser = null,
                    authError = null,
                    passwordChangeError = null,
                    passwordChangeSuccess = null
                )
            }
        }
    }

    // --- Data Sync & Server Health ---

    fun refreshProductionData() {
        if (_uiState.value.serverConfig.simulationModeEnabled) return
        val service = apiService ?: return
        viewModelScope.launch {
            runCatching { service.getSensors() }.getOrNull()?.body()?.let { applyServerSensors(it) }
            runCatching { service.getDevices() }.getOrNull()?.body()?.let { applyServerDevices(it) }
            runCatching { service.getAlarms() }.getOrNull()?.body()?.let { list ->
                database.alarmEventDao().upsertAll(list.map { it.toDomain(false).toEntity() })
            }
            runCatching { service.getSystemHealth() }.getOrNull()?.body()?.let { health ->
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    state.copy(
                        systemHealth = state.systemHealth.copy(
                            serverOnline = health.serverOnline,
                            esp32Online = health.esp32Online,
                            mqttBrokerOnline = health.mqttBrokerOnline,
                            lastUpdateMillis = now,
                            isStale = false,
                            esp32FirmwareStatus = if (health.esp32FirmwareVerified) {
                                "فریمور ESP32 تایید و متصل است"
                            } else {
                                "در انتظار بررسی فریمور موجود ESP32"
                            }
                        )
                    )
                }
            }
            if (_uiState.value.currentUser?.role == UserRole.ADMIN) {
                runCatching { service.listUsers() }.getOrNull()?.body()?.let { usersDto ->
                    _uiState.update { it.copy(users = usersDto.map { u -> u.toDomain() }) }
                }
                runCatching { service.getAuditLogs() }.getOrNull()?.body()?.let { logs ->
                    logs.forEach { log ->
                        database.auditLogDao().insert(
                            AuditLogEntity(
                                id = log.id,
                                username = log.username,
                                action = log.action,
                                target = log.target,
                                timestampMillis = log.timestampMs,
                                success = log.success,
                                isSimulated = false
                            )
                        )
                    }
                }
            }
        }
    }

    fun testServerConnection() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingServer = true, serverTestMessage = null, serverTestSuccess = null) }
            if (_uiState.value.serverConfig.simulationModeEnabled) {
                delay(350)
                val modeName = _uiState.value.serverConfig.activeConnectionMode.persianLabel
                _uiState.update {
                    it.copy(
                        isTestingServer = false,
                        serverTestSuccess = true,
                        serverTestMessage = "[حالت نمایشی] اتصال موفق (14ms) از طریق $modeName — نسخه سرور 1.0.0 | MQTT: آنلاین | ESP32: آنلاین",
                        systemHealth = it.systemHealth.copy(
                            serverOnline = true,
                            mqttBrokerOnline = true,
                            esp32Online = true,
                            latencyMs = 14L,
                            lastUpdateMillis = System.currentTimeMillis(),
                            isStale = false
                        )
                    )
                }
                return@launch
            }
            val start = System.currentTimeMillis()
            try {
                val service = apiFactory.createService(_uiState.value.serverConfig.activeBaseUrl) { accessToken }
                val res = service.getSystemHealth()
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                if (res.isSuccessful && res.body() != null) {
                    val h = res.body()!!
                    _uiState.update {
                        it.copy(
                            isTestingServer = false,
                            serverTestSuccess = true,
                            serverTestMessage = "اتصال موفق (${latency}ms) — نسخه سرور ${h.serverVersion} | MQTT: ${if (h.mqttBrokerOnline) "آنلاین" else "آفلاین"} | ESP32: ${if (h.esp32Online) "آنلاین" else "آفلاین"}",
                            systemHealth = it.systemHealth.copy(
                                serverOnline = true,
                                mqttBrokerOnline = h.mqttBrokerOnline,
                                esp32Online = h.esp32Online,
                                latencyMs = latency,
                                lastUpdateMillis = System.currentTimeMillis(),
                                isStale = false
                            )
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isTestingServer = false,
                            serverTestSuccess = false,
                            serverTestMessage = "سرور پاسخ داد اما با کد خطا: ${res.code()}"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isTestingServer = false,
                        serverTestSuccess = false,
                        serverTestMessage = "پاسخی از ${_uiState.value.serverConfig.activeBaseUrl} دریافت نشد. اجرای سرور روی لپ‌تاپ و اتصال شبکه/Tailscale را بررسی کنید."
                    )
                }
            }
        }
    }

    // --- Device Commands ---

    fun sendDeviceCommand(deviceId: String, command: String) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        if (!user.canControlDevice(deviceId)) {
            _uiState.update { it.copy(bannerFeedback = "شما مجوز کنترل این تجهیز را ندارید.") }
            return
        }

        // Simulation Mode
        if (state.serverConfig.simulationModeEnabled) {
            markDeviceAck(deviceId, CommandAckState.PENDING, "در حال ارسال فرمان شبیه‌سازی...")
            viewModelScope.launch {
                delay(350)
                simulationEngine.applyDeviceCommand(deviceId, command, user.username)
                _uiState.update {
                    it.copy(
                        devices = simulationEngine.getDevices(),
                        auditLogs = simulationEngine.getAuditLogs()
                    )
                }
            }
            return
        }

        val requestId = UUID.randomUUID().toString().take(8)
        markDeviceAck(deviceId, CommandAckState.PENDING, "ارسال فرمان و انتظار برای ACK...")

        // Direct Bluetooth Control when Bluetooth is connected and server mode is Bluetooth or offline
        if (state.bluetoothStatus.linkState == BluetoothLinkState.CONNECTED &&
            (state.serverConfig.activeConnectionMode == ConnectionMode.BLUETOOTH_DIRECT || !state.systemHealth.serverOnline)
        ) {
            val payload = JSONObject()
                .put("type", "command")
                .put("device_id", deviceId)
                .put("command", command)
                .put("request_id", requestId)
                .toString()
            val sent = bluetoothManager.sendRawCommand(payload)
            if (!sent) {
                markDeviceAck(deviceId, CommandAckState.FAILED, "ارسال از طریق بلوتوث ناموفق بود.")
            } else {
                scheduleAckTimeout(deviceId, requestId)
            }
            return
        }

        // Laptop Server API + MQTT
        viewModelScope.launch {
            try {
                val res = apiService?.sendDeviceCommand(
                    deviceId = deviceId,
                    request = DeviceCommandRequest(command = command, requestId = requestId)
                )
                if (res != null && res.isSuccessful && res.body() != null) {
                    val body = res.body()!!
                    applyCommandAck(body.deviceId, body.status, body.message, body.currentState)
                    if (body.status == "pending_ack") {
                        scheduleAckTimeout(deviceId, requestId)
                    }
                } else if (res?.code() == 403) {
                    markDeviceAck(deviceId, CommandAckState.FAILED, "سرور دسترسی شما را برای این تجهیز رد کرد.")
                } else {
                    markDeviceAck(deviceId, CommandAckState.FAILED, "خطای سرور در اجرای فرمان.")
                }
            } catch (e: Exception) {
                markDeviceAck(deviceId, CommandAckState.FAILED, "ارتباط با سرور لپ‌تاپ برقرار نیست.")
            }
        }
    }

    private fun scheduleAckTimeout(deviceId: String, requestId: String) {
        viewModelScope.launch {
            delay(5000)
            val current = _uiState.value.devices.firstOrNull { it.id == deviceId }
            if (current?.ackState == CommandAckState.PENDING) {
                markDeviceAck(
                    deviceId,
                    CommandAckState.TIMEOUT,
                    "پاسخ تأیید (ACK) از ESP32 برای درخواست $requestId دریافت نشد."
                )
            }
        }
    }

    private fun markDeviceAck(deviceId: String, ackState: CommandAckState, message: String) {
        _uiState.update { state ->
            state.copy(
                devices = state.devices.map { dev ->
                    if (dev.id == deviceId) dev.copy(ackState = ackState, ackMessage = message) else dev
                }
            )
        }
    }

    private fun applyCommandAck(deviceId: String, status: String, message: String, newState: String?) {
        val ackEnum = when (status.lowercase()) {
            "confirmed", "ok" -> CommandAckState.CONFIRMED
            "pending_ack" -> CommandAckState.PENDING
            "firmware_unverified" -> CommandAckState.FIRMWARE_UNVERIFIED
            "timeout" -> CommandAckState.TIMEOUT
            else -> CommandAckState.FAILED
        }
        _uiState.update { state ->
            state.copy(
                devices = state.devices.map { dev ->
                    if (dev.id == deviceId) {
                        dev.copy(
                            currentState = newState ?: dev.currentState,
                            ackState = ackEnum,
                            ackMessage = message,
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    } else dev
                }
            )
        }
    }

    // --- Sensor Monitoring & Alarms ---

    fun setSensorMonitoring(sensorId: String, active: Boolean) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        if (user.role != UserRole.ADMIN && !user.permissions.canManageAlarmSettings) {
            _uiState.update { it.copy(bannerFeedback = "فقط کاربران مجاز می‌توانند وضعیت پایش ایمنی را تغییر دهند.") }
            return
        }
        if (state.serverConfig.simulationModeEnabled) {
            val updated = simulationEngine.toggleSensorMonitoring(sensorId, active, user.username)
            _uiState.update {
                it.copy(
                    sensors = updated,
                    auditLogs = simulationEngine.getAuditLogs()
                )
            }
            return
        }
        viewModelScope.launch {
            runCatching {
                apiService?.setSensorMonitoring(sensorId, SensorMonitoringUpdateRequest(active))
            }.onSuccess { res ->
                if (res?.isSuccessful == true) {
                    refreshProductionData()
                } else {
                    _uiState.update { it.copy(bannerFeedback = "تغییر وضعیت پایش توسط سرور رد شد.") }
                }
            }.onFailure {
                _uiState.update { it.copy(bannerFeedback = "خطا در ارتباط با سرور برای تغییر تنظیمات پایش.") }
            }
        }
    }

    fun acknowledgeAlarm(alarmId: String) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        if (user.role == UserRole.VIEWER && !user.permissions.canAcknowledgeAlarms) {
            _uiState.update { it.copy(bannerFeedback = "کاربران فقط‌خواندنی امکان تأیید هشدار را ندارند.") }
            return
        }
        if (state.serverConfig.simulationModeEnabled) {
            simulationEngine.acknowledgeAlarm(alarmId, user.username)
            _uiState.update {
                it.copy(
                    alarms = simulationEngine.getAlarms(),
                    auditLogs = simulationEngine.getAuditLogs()
                )
            }
            return
        }
        viewModelScope.launch {
            runCatching { apiService?.acknowledgeAlarm(alarmId) }.onSuccess { res ->
                if (res?.isSuccessful == true) {
                    database.alarmEventDao().markAcknowledged(alarmId, user.username, System.currentTimeMillis())
                }
            }
        }
    }

    fun triggerSimulatedAlarm(type: AlarmType) {
        if (!_uiState.value.serverConfig.simulationModeEnabled) return
        val event = simulationEngine.triggerSimulatedAlarm(type)
        notificationHelper.showAlarmNotification(event, _uiState.value.serverConfig.notificationsEnabled)
        _uiState.update {
            it.copy(
                sensors = simulationEngine.getSensors(),
                devices = simulationEngine.getDevices(),
                alarms = simulationEngine.getAlarms()
            )
        }
    }

    fun clearSimulatedAlarms() {
        if (!_uiState.value.serverConfig.simulationModeEnabled) return
        simulationEngine.clearSimulatedAlarms()
        _uiState.update {
            it.copy(
                sensors = simulationEngine.getSensors(),
                devices = simulationEngine.getDevices(),
                alarms = simulationEngine.getAlarms()
            )
        }
    }

    // --- User Management (Admin Only) ---

    fun createUser(username: String, password: String, role: UserRole, permissions: UserPermissions) {
        val state = _uiState.value
        if (state.currentUser?.role != UserRole.ADMIN) return
        if (state.serverConfig.simulationModeEnabled) {
            simulationEngine.addUser(username, role, permissions)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            users = simulationEngine.getUsers(),
                            auditLogs = simulationEngine.getAuditLogs(),
                            bannerFeedback = "کاربر جدید در حالت شبیه‌سازی ایجاد شد."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerFeedback = err.message) }
                }
            return
        }
        viewModelScope.launch {
            runCatching {
                apiService?.createUser(
                    CreateUserRequest(
                        username = username.trim(),
                        password = password,
                        role = role.apiValue,
                        isActive = true,
                        permissions = permissions.toDto()
                    )
                )
            }.onSuccess { res ->
                if (res?.isSuccessful == true) {
                    refreshProductionData()
                    _uiState.update { it.copy(bannerFeedback = "کاربر جدید با موفقیت ایجاد شد.") }
                } else {
                    _uiState.update { it.copy(bannerFeedback = "ایجاد کاربر ناموفق بود (نام تکراری یا خطای اعتبارسنجی).") }
                }
            }.onFailure {
                _uiState.update { it.copy(bannerFeedback = "خطا در ارتباط با سرور.") }
            }
        }
    }

    fun updateUser(
        userId: Int,
        username: String,
        newPassword: String?,
        role: UserRole,
        isActive: Boolean,
        permissions: UserPermissions
    ) {
        val state = _uiState.value
        if (state.currentUser?.role != UserRole.ADMIN) return
        if (state.serverConfig.simulationModeEnabled) {
            val existing = state.users.firstOrNull { it.id == userId } ?: return
            val updated = existing.copy(
                username = username.trim(),
                role = role,
                isActive = isActive,
                permissions = permissions
            )
            simulationEngine.updateUser(updated)
            _uiState.update {
                it.copy(
                    users = simulationEngine.getUsers(),
                    auditLogs = simulationEngine.getAuditLogs(),
                    bannerFeedback = "اطلاعات کاربر به‌روزرسانی شد."
                )
            }
            return
        }
        viewModelScope.launch {
            runCatching {
                apiService?.updateUser(
                    userId = userId,
                    request = UpdateUserRequest(
                        username = username.trim(),
                        password = newPassword?.takeIf { it.isNotBlank() },
                        role = role.apiValue,
                        isActive = isActive,
                        permissions = permissions.toDto()
                    )
                )
            }.onSuccess { res ->
                if (res?.isSuccessful == true) {
                    refreshProductionData()
                    _uiState.update { it.copy(bannerFeedback = "تغییرات کاربر روی سرور ذخیره شد.") }
                } else {
                    _uiState.update { it.copy(bannerFeedback = "خطا در ویرایش کاربر.") }
                }
            }
        }
    }

    fun deleteUser(userId: Int) {
        val state = _uiState.value
        if (state.currentUser?.role != UserRole.ADMIN) return
        if (state.serverConfig.simulationModeEnabled) {
            simulationEngine.deleteUser(userId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            users = simulationEngine.getUsers(),
                            auditLogs = simulationEngine.getAuditLogs(),
                            bannerFeedback = "کاربر حذف شد."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerFeedback = err.message) }
                }
            return
        }
        viewModelScope.launch {
            runCatching { apiService?.deleteUser(userId) }.onSuccess { res ->
                if (res?.isSuccessful == true) {
                    refreshProductionData()
                    _uiState.update { it.copy(bannerFeedback = "کاربر از سرور حذف شد.") }
                } else {
                    _uiState.update { it.copy(bannerFeedback = "حذف کاربر ممکن نشد.") }
                }
            }
        }
    }

    // --- Settings & Bluetooth Actions ---

    fun updateServerConfig(config: ServerConfig) {
        viewModelScope.launch {
            prefs.updateServerConfig(config)
            if (!config.simulationModeEnabled && _uiState.value.isAuthenticated && accessToken != null) {
                wsClient.connect(config.activeWebSocketUrl, accessToken!!)
            }
        }
    }

    fun setBluetoothMode(mode: BluetoothProtocolMode) {
        if (_uiState.value.serverConfig.simulationModeEnabled) {
            _uiState.update { state ->
                state.copy(
                    bluetoothStatus = state.bluetoothStatus.copy(
                        selectedMode = mode,
                        discoveredDevices = emptyList(),
                        linkState = BluetoothLinkState.DISCONNECTED,
                        connectedDeviceName = null,
                        connectedDeviceAddress = null,
                        recentLogs = (listOf("[نمایشی] تغییر حالت بلوتوث به ${mode.persianLabel}") + state.bluetoothStatus.recentLogs).take(20)
                    )
                )
            }
        } else {
            bluetoothManager.setProtocolMode(mode)
        }
        viewModelScope.launch { prefs.setBluetoothMode(mode) }
    }

    fun setBluetoothAutoReconnect(enabled: Boolean) {
        if (_uiState.value.serverConfig.simulationModeEnabled) {
            _uiState.update { it.copy(bluetoothStatus = it.bluetoothStatus.copy(autoReconnect = enabled)) }
        } else {
            bluetoothManager.setAutoReconnect(enabled)
        }
        viewModelScope.launch { prefs.setBluetoothAutoReconnect(enabled) }
    }

    fun startBluetoothScan() {
        if (_uiState.value.serverConfig.simulationModeEnabled) {
            val mode = _uiState.value.bluetoothStatus.selectedMode
            _uiState.update { state ->
                state.copy(
                    bluetoothStatus = state.bluetoothStatus.copy(
                        linkState = BluetoothLinkState.SCANNING,
                        errorMessage = null,
                        recentLogs = (listOf("[نمایشی] شروع اسکن ${mode.shortTag} برای یافتن ESP32...") + state.bluetoothStatus.recentLogs).take(20)
                    )
                )
            }
            viewModelScope.launch {
                delay(650)
                val demoDevices = listOf(
                    DiscoveredBluetoothDevice(
                        name = "ESP32-WROOM-SmartHome (Demo)",
                        address = "24:6F:28:AA:10:42",
                        rssi = -54,
                        isBonded = true,
                        protocolMode = mode
                    ),
                    DiscoveredBluetoothDevice(
                        name = "ESP32-SmartHome-Node2 (Demo)",
                        address = "30:AE:A4:19:7C:08",
                        rssi = -71,
                        isBonded = false,
                        protocolMode = mode
                    )
                )
                _uiState.update { state ->
                    state.copy(
                        bluetoothStatus = state.bluetoothStatus.copy(
                            linkState = if (state.bluetoothStatus.connectedDeviceAddress != null) {
                                BluetoothLinkState.CONNECTED
                            } else BluetoothLinkState.DISCONNECTED,
                            discoveredDevices = demoDevices,
                            recentLogs = (listOf("[نمایشی] ۲ دستگاه ESP32 یافت شد.") + state.bluetoothStatus.recentLogs).take(20)
                        )
                    )
                }
            }
            return
        }
        bluetoothManager.startDiscovery()
    }

    fun stopBluetoothScan() {
        if (_uiState.value.serverConfig.simulationModeEnabled) {
            _uiState.update { state ->
                state.copy(
                    bluetoothStatus = state.bluetoothStatus.copy(
                        linkState = if (state.bluetoothStatus.connectedDeviceAddress != null) {
                            BluetoothLinkState.CONNECTED
                        } else BluetoothLinkState.DISCONNECTED
                    )
                )
            }
            return
        }
        bluetoothManager.stopDiscovery()
    }

    fun connectBluetooth(device: DiscoveredBluetoothDevice) {
        if (_uiState.value.serverConfig.simulationModeEnabled) {
            _uiState.update { state ->
                state.copy(
                    bluetoothStatus = state.bluetoothStatus.copy(
                        linkState = BluetoothLinkState.CONNECTING,
                        errorMessage = null,
                        recentLogs = (listOf("[نمایشی] در حال اتصال به ${device.name}...") + state.bluetoothStatus.recentLogs).take(20)
                    )
                )
            }
            viewModelScope.launch {
                delay(550)
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    state.copy(
                        bluetoothStatus = state.bluetoothStatus.copy(
                            linkState = BluetoothLinkState.CONNECTED,
                            connectedDeviceName = device.name,
                            connectedDeviceAddress = device.address,
                            lastSuccessMillis = now,
                            recentLogs = (listOf(
                                "[نمایشی] فریم دریافتی: {\"type\":\"sensors\",\"mq9_digital\":1,\"flame_digital\":1}",
                                "[نمایشی] اتصال ${device.protocolMode.shortTag} به ${device.name} برقرار شد."
                            ) + state.bluetoothStatus.recentLogs).take(20)
                        ),
                        systemHealth = state.systemHealth.copy(bluetoothConnected = true, esp32Online = true)
                    )
                }
            }
            return
        }
        bluetoothManager.connect(device)
    }

    fun disconnectBluetooth() {
        if (_uiState.value.serverConfig.simulationModeEnabled) {
            _uiState.update { state ->
                state.copy(
                    bluetoothStatus = state.bluetoothStatus.copy(
                        linkState = BluetoothLinkState.DISCONNECTED,
                        connectedDeviceName = null,
                        connectedDeviceAddress = null,
                        recentLogs = (listOf("[نمایشی] اتصال بلوتوث توسط کاربر قطع شد.") + state.bluetoothStatus.recentLogs).take(20)
                    ),
                    systemHealth = state.systemHealth.copy(bluetoothConnected = false)
                )
            }
            return
        }
        bluetoothManager.disconnect(manual = true)
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            val isSim = _uiState.value.serverConfig.simulationModeEnabled
            database.deviceCacheDao().clearByMode(isSim)
            database.alarmEventDao().clearByMode(isSim)
            database.auditLogDao().clearByMode(isSim)
            _uiState.update { it.copy(bannerFeedback = "حافظه کش محلی پاکسازی شد.") }
        }
    }

    fun dismissBannerFeedback() {
        _uiState.update { it.copy(bannerFeedback = null) }
    }

    // --- Internal Frame & DTO Mapping ---

    private fun handleDirectBluetoothFrame(json: JSONObject) {
        val now = System.currentTimeMillis()
        when (json.optString("type")) {
            "sensors" -> {
                val mq9Val = if (json.has("mq9_digital")) json.optInt("mq9_digital") else null
                val flameVal = if (json.has("flame_digital")) json.optInt("flame_digital") else null
                val w1209Active = if (json.has("w1209_active")) json.optBoolean("w1209_active") else null
                val w1209Temp = if (json.has("w1209_temp") && !json.isNull("w1209_temp")) json.optDouble("w1209_temp") else null
                _uiState.update { state ->
                    state.copy(
                        sensors = SensorsSnapshot(
                            mq9 = state.sensors.mq9.copy(
                                digitalValue = mq9Val,
                                alarmActive = mq9Val == 0,
                                isOnline = true,
                                lastUpdatedMillis = now,
                                isSimulated = false
                            ),
                            flame = state.sensors.flame.copy(
                                digitalValue = flameVal,
                                alarmActive = flameVal == 0,
                                isOnline = true,
                                lastUpdatedMillis = now,
                                isSimulated = false
                            ),
                            thermostat = state.sensors.thermostat.copy(
                                isActive = w1209Active,
                                reportedTemperatureC = w1209Temp,
                                isOnline = true,
                                lastUpdatedMillis = now,
                                isSimulated = false
                            ),
                            lastUpdatedMillis = now,
                            isSimulated = false
                        ),
                        systemHealth = state.systemHealth.copy(
                            esp32Online = true,
                            lastUpdateMillis = now,
                            isStale = false
                        )
                    )
                }
            }
            "ack" -> {
                val deviceId = json.optString("device_id")
                val status = json.optString("status", "confirmed")
                val stateVal = json.optString("state").takeIf { it.isNotBlank() }
                if (deviceId.isNotBlank()) {
                    applyCommandAck(deviceId, status, "تأیید مستقیم بلوتوث ESP32", stateVal)
                }
            }
        }
    }

    private fun applyServerSensors(dto: SensorsSnapshotDto) {
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            state.copy(
                sensors = SensorsSnapshot(
                    mq9 = Mq9GasSensorState(
                        digitalValue = dto.mq9.digitalValue,
                        monitoringActive = dto.mq9.monitoringActive,
                        alarmActive = dto.mq9.alarmActive,
                        isOnline = dto.mq9.isOnline,
                        lastUpdatedMillis = dto.mq9.updatedAtMs.takeIf { it > 0 } ?: now,
                        isSimulated = false
                    ),
                    flame = FlameSensorState(
                        digitalValue = dto.flame.digitalValue,
                        monitoringActive = dto.flame.monitoringActive,
                        alarmActive = dto.flame.alarmActive,
                        isOnline = dto.flame.isOnline,
                        lastUpdatedMillis = dto.flame.updatedAtMs.takeIf { it > 0 } ?: now,
                        isSimulated = false
                    ),
                    thermostat = W1209ThermostatState(
                        isActive = dto.w1209.isActive,
                        reportedTemperatureC = dto.w1209.temperatureC,
                        highTempWarning = dto.w1209.highTempWarning,
                        statusTextFa = dto.w1209.statusText,
                        isOnline = dto.w1209.isOnline,
                        lastUpdatedMillis = dto.w1209.updatedAtMs.takeIf { it > 0 } ?: now,
                        isSimulated = false
                    ),
                    lastUpdatedMillis = dto.updatedAtMs.takeIf { it > 0 } ?: now,
                    isSimulated = false
                ),
                systemHealth = state.systemHealth.copy(
                    lastUpdateMillis = now,
                    isStale = false
                )
            )
        }
    }

    private fun applyServerDevices(dtos: List<DeviceStatusDto>) {
        val byId = dtos.associateBy { it.id }
        val merged = defaultDeviceList(isSimulated = false).map { base ->
            val remote = byId[base.id]
            if (remote != null) {
                base.copy(
                    currentState = remote.currentState,
                    lcdLine1 = remote.lcdLine1,
                    lcdLine2 = remote.lcdLine2,
                    isOnline = remote.isOnline,
                    firmwareCommandVerified = remote.firmwareCommandVerified,
                    lastUpdatedMillis = remote.updatedAtMs
                )
            } else base
        }
        _uiState.update { it.copy(devices = merged) }
        viewModelScope.launch {
            database.deviceCacheDao().upsertAll(
                merged.map { d ->
                    CachedDeviceEntity(
                        id = d.id,
                        nameFa = d.nameFa,
                        subtitleFa = d.subtitleFa,
                        controlType = d.controlType.name,
                        currentState = d.currentState,
                        lcdLine1 = d.lcdLine1,
                        lcdLine2 = d.lcdLine2,
                        isOnline = d.isOnline,
                        firmwareCommandVerified = d.firmwareCommandVerified,
                        lastUpdatedMillis = d.lastUpdatedMillis,
                        isSimulated = false
                    )
                }
            )
        }
    }

    private fun checkWifiConnected(): Boolean {
        val cm = getApplication<Application>()
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    override fun onCleared() {
        super.onCleared()
        wsClient.disconnect()
        bluetoothManager.disconnect(manual = true)
    }
}

private fun UserDto.toDomain(): UserAccount = UserAccount(
    id = id,
    username = username,
    role = UserRole.fromApi(role),
    isActive = isActive,
    mustChangePassword = mustChangePassword,
    permissions = UserPermissions(
        allowedDeviceIds = permissions.allowedDeviceIds.toSet(),
        canAcknowledgeAlarms = permissions.canAcknowledgeAlarms,
        canManageAlarmSettings = permissions.canManageAlarmSettings,
        canManageUsers = permissions.canManageUsers,
        canManageConfig = permissions.canManageConfig
    ),
    lastLoginAt = lastLoginAt,
    createdAt = createdAt
)

private fun UserPermissions.toDto(): UserPermissionsDto = UserPermissionsDto(
    allowedDeviceIds = allowedDeviceIds.toList(),
    canAcknowledgeAlarms = canAcknowledgeAlarms,
    canManageAlarmSettings = canManageAlarmSettings,
    canManageUsers = canManageUsers,
    canManageConfig = canManageConfig
)

private fun AlarmDto.toDomain(isSimulated: Boolean): AlarmEvent = AlarmEvent(
    id = id,
    type = AlarmType.fromApi(alarmType),
    sensorNameFa = sensorName,
    timestampMillis = timestampMs,
    isActive = isActive,
    isAcknowledged = isAcknowledged,
    acknowledgedBy = acknowledgedBy,
    acknowledgedAtMillis = acknowledgedAtMs,
    details = details,
    isSimulated = isSimulated
)

private fun AlarmEvent.toEntity(): AlarmEventEntity = AlarmEventEntity(
    id = id,
    alarmType = type.apiValue,
    sensorNameFa = sensorNameFa,
    timestampMillis = timestampMillis,
    isActive = isActive,
    isAcknowledged = isAcknowledged,
    acknowledgedBy = acknowledgedBy,
    acknowledgedAtMillis = acknowledgedAtMillis,
    details = details,
    isSimulated = isSimulated
)

private fun AlarmEventEntity.toDomain(): AlarmEvent = AlarmEvent(
    id = id,
    type = AlarmType.fromApi(alarmType),
    sensorNameFa = sensorNameFa,
    timestampMillis = timestampMillis,
    isActive = isActive,
    isAcknowledged = isAcknowledged,
    acknowledgedBy = acknowledgedBy,
    acknowledgedAtMillis = acknowledgedAtMillis,
    details = details,
    isSimulated = isSimulated
)

private fun AuditLogEntity.toDomain(): AuditLogEntry = AuditLogEntry(
    id = id,
    username = username,
    action = action,
    target = target,
    timestampMillis = timestampMillis,
    success = success
)

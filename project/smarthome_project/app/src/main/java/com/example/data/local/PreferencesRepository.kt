package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.BluetoothProtocolMode
import com.example.domain.model.ConnectionMode
import com.example.domain.model.ServerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.smartHomeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "smarthome_prefs"
)

data class StoredSession(
    val accessToken: String? = null,
    val username: String? = null,
    val roleApiValue: String? = null,
    val mustChangePassword: Boolean = false
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val LOCAL_HOST = stringPreferencesKey("local_host")
        val LOCAL_PORT = intPreferencesKey("local_port")
        val TAILSCALE_HOST = stringPreferencesKey("tailscale_host")
        val TAILSCALE_PORT = intPreferencesKey("tailscale_port")
        val USE_HTTPS = booleanPreferencesKey("use_https")
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
        val BT_MODE = stringPreferencesKey("bt_mode")
        val BT_AUTO_RECONNECT = booleanPreferencesKey("bt_auto_reconnect")
        val BLE_SERVICE_UUID = stringPreferencesKey("ble_service_uuid")
        val BLE_TX_UUID = stringPreferencesKey("ble_tx_uuid")
        val BLE_RX_UUID = stringPreferencesKey("ble_rx_uuid")
        val STALE_TIMEOUT_SEC = intPreferencesKey("stale_timeout_sec")
        val SIMULATION_MODE = booleanPreferencesKey("simulation_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val ALARM_SOUND_ENABLED = booleanPreferencesKey("alarm_sound_enabled")

        // Auth session token (never stores raw password)
        val ACCESS_TOKEN = stringPreferencesKey("session_access_token")
        val USERNAME = stringPreferencesKey("session_username")
        val ROLE = stringPreferencesKey("session_role")
        val MUST_CHANGE_PASSWORD = booleanPreferencesKey("session_must_change_password")
    }

    val serverConfigFlow: Flow<ServerConfig> = context.smartHomeDataStore.data.map { prefs ->
        val modeName = prefs[Keys.CONNECTION_MODE] ?: ConnectionMode.LOCAL_LAN.name
        val mode = ConnectionMode.entries.firstOrNull { it.name == modeName } ?: ConnectionMode.LOCAL_LAN
        ServerConfig(
            localHost = prefs[Keys.LOCAL_HOST] ?: "192.168.1.100",
            localPort = prefs[Keys.LOCAL_PORT] ?: 8000,
            tailscaleHost = prefs[Keys.TAILSCALE_HOST] ?: "100.64.0.10",
            tailscalePort = prefs[Keys.TAILSCALE_PORT] ?: 8000,
            useHttps = prefs[Keys.USE_HTTPS] ?: false,
            activeConnectionMode = mode,
            bleServiceUuid = prefs[Keys.BLE_SERVICE_UUID] ?: "4fafc201-1fb5-459e-8fcc-c5c9c331914b",
            bleTxCharUuid = prefs[Keys.BLE_TX_UUID] ?: "beb5483e-36e1-4688-b7f5-ea07361b26a8",
            bleRxCharUuid = prefs[Keys.BLE_RX_UUID] ?: "beb5483e-36e1-4688-b7f5-ea07361b26a9",
            staleTimeoutSeconds = prefs[Keys.STALE_TIMEOUT_SEC] ?: 5,
            simulationModeEnabled = prefs[Keys.SIMULATION_MODE] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            alarmSoundEnabled = prefs[Keys.ALARM_SOUND_ENABLED] ?: true
        )
    }

    val bluetoothModeFlow: Flow<BluetoothProtocolMode> = context.smartHomeDataStore.data.map { prefs ->
        val raw = prefs[Keys.BT_MODE] ?: BluetoothProtocolMode.CLASSIC_SPP.name
        BluetoothProtocolMode.entries.firstOrNull { it.name == raw } ?: BluetoothProtocolMode.CLASSIC_SPP
    }

    val bluetoothAutoReconnectFlow: Flow<Boolean> = context.smartHomeDataStore.data.map { prefs ->
        prefs[Keys.BT_AUTO_RECONNECT] ?: true
    }

    val storedSessionFlow: Flow<StoredSession> = context.smartHomeDataStore.data.map { prefs ->
        StoredSession(
            accessToken = prefs[Keys.ACCESS_TOKEN],
            username = prefs[Keys.USERNAME],
            roleApiValue = prefs[Keys.ROLE],
            mustChangePassword = prefs[Keys.MUST_CHANGE_PASSWORD] ?: false
        )
    }

    suspend fun updateServerConfig(config: ServerConfig) {
        context.smartHomeDataStore.edit { prefs ->
            prefs[Keys.LOCAL_HOST] = config.localHost.trim()
            prefs[Keys.LOCAL_PORT] = config.localPort
            prefs[Keys.TAILSCALE_HOST] = config.tailscaleHost.trim()
            prefs[Keys.TAILSCALE_PORT] = config.tailscalePort
            prefs[Keys.USE_HTTPS] = config.useHttps
            prefs[Keys.CONNECTION_MODE] = config.activeConnectionMode.name
            prefs[Keys.BLE_SERVICE_UUID] = config.bleServiceUuid.trim()
            prefs[Keys.BLE_TX_UUID] = config.bleTxCharUuid.trim()
            prefs[Keys.BLE_RX_UUID] = config.bleRxCharUuid.trim()
            prefs[Keys.STALE_TIMEOUT_SEC] = config.staleTimeoutSeconds.coerceIn(3, 60)
            prefs[Keys.SIMULATION_MODE] = config.simulationModeEnabled
            prefs[Keys.NOTIFICATIONS_ENABLED] = config.notificationsEnabled
            prefs[Keys.ALARM_SOUND_ENABLED] = config.alarmSoundEnabled
        }
    }

    suspend fun setBluetoothMode(mode: BluetoothProtocolMode) {
        context.smartHomeDataStore.edit { it[Keys.BT_MODE] = mode.name }
    }

    suspend fun setBluetoothAutoReconnect(enabled: Boolean) {
        context.smartHomeDataStore.edit { it[Keys.BT_AUTO_RECONNECT] = enabled }
    }

    suspend fun saveSession(
        accessToken: String,
        username: String,
        roleApiValue: String,
        mustChangePassword: Boolean
    ) {
        context.smartHomeDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = accessToken
            prefs[Keys.USERNAME] = username
            prefs[Keys.ROLE] = roleApiValue
            prefs[Keys.MUST_CHANGE_PASSWORD] = mustChangePassword
        }
    }

    suspend fun clearSession() {
        context.smartHomeDataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.ROLE)
            prefs.remove(Keys.MUST_CHANGE_PASSWORD)
        }
    }
}

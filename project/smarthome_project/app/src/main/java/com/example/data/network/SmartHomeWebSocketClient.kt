package com.example.data.network

import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.min

sealed interface WsRealtimeEvent {
    data class SensorsUpdate(val sensors: SensorsSnapshotDto) : WsRealtimeEvent
    data class DevicesUpdate(val devices: List<DeviceStatusDto>) : WsRealtimeEvent
    data class CommandAck(val ack: DeviceCommandResponse) : WsRealtimeEvent
    data class AlarmTriggered(val alarm: AlarmDto) : WsRealtimeEvent
    data class HealthUpdate(val health: SystemHealthDto) : WsRealtimeEvent
    data class LatencySample(val latencyMs: Long) : WsRealtimeEvent
}

class SmartHomeWebSocketClient(
    private val moshi: Moshi,
    private val scope: CoroutineScope
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _events = MutableSharedFlow<WsRealtimeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<WsRealtimeEvent> = _events.asSharedFlow()

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var shouldStayConnected = false
    private var currentUrl: String? = null
    private var currentToken: String? = null
    private var retryAttempt = 0
    private var lastPingSentAt = 0L

    private val sensorsAdapter = moshi.adapter(SensorsSnapshotDto::class.java)
    private val deviceAdapter = moshi.adapter(DeviceStatusDto::class.java)
    private val ackAdapter = moshi.adapter(DeviceCommandResponse::class.java)
    private val alarmAdapter = moshi.adapter(AlarmDto::class.java)
    private val healthAdapter = moshi.adapter(SystemHealthDto::class.java)

    fun connect(wsUrl: String, token: String) {
        disconnect()
        shouldStayConnected = true
        currentUrl = wsUrl
        currentToken = token
        retryAttempt = 0
        openSocket()
    }

    fun disconnect() {
        shouldStayConnected = false
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        webSocket?.close(1000, "Client disconnected")
        webSocket = null
        _isConnected.value = false
    }

    private fun openSocket() {
        val url = currentUrl ?: return
        val token = currentToken ?: return
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                retryAttempt = 0
                _isConnected.value = true
                startHeartbeatLoop(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                _isConnected.value = false
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _isConnected.value = false
                heartbeatJob?.cancel()
                if (shouldStayConnected) scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _isConnected.value = false
                heartbeatJob?.cancel()
                if (shouldStayConnected) scheduleReconnect()
            }
        })
    }

    private fun startHeartbeatLoop(socket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && _isConnected.value) {
                lastPingSentAt = System.currentTimeMillis()
                socket.send("""{"type":"ping","ts":$lastPingSentAt}""")
                delay(5000)
            }
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val backoffMs = min(15_000L, 1_000L * (1L shl retryAttempt.coerceAtMost(4)))
            retryAttempt++
            delay(backoffMs)
            if (shouldStayConnected) openSocket()
        }
    }

    private fun handleIncomingMessage(raw: String) {
        runCatching {
            val json = JSONObject(raw)
            when (json.optString("type")) {
                "pong" -> {
                    val now = System.currentTimeMillis()
                    if (lastPingSentAt > 0L) {
                        _events.tryEmit(WsRealtimeEvent.LatencySample((now - lastPingSentAt).coerceAtLeast(1L)))
                    }
                }
                "telemetry" -> {
                    json.optJSONObject("sensors")?.let { obj ->
                        sensorsAdapter.fromJson(obj.toString())?.let {
                            _events.tryEmit(WsRealtimeEvent.SensorsUpdate(it))
                        }
                    }
                    json.optJSONArray("devices")?.let { arr ->
                        val parsed = mutableListOf<DeviceStatusDto>()
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.toString()?.let { item ->
                                deviceAdapter.fromJson(item)?.let(parsed::add)
                            }
                        }
                        if (parsed.isNotEmpty()) {
                            _events.tryEmit(WsRealtimeEvent.DevicesUpdate(parsed))
                        }
                    }
                    json.optJSONObject("health")?.let { obj ->
                        healthAdapter.fromJson(obj.toString())?.let {
                            _events.tryEmit(WsRealtimeEvent.HealthUpdate(it))
                        }
                    }
                }
                "device_ack" -> {
                    json.optJSONObject("payload")?.let { obj ->
                        ackAdapter.fromJson(obj.toString())?.let {
                            _events.tryEmit(WsRealtimeEvent.CommandAck(it))
                        }
                    }
                }
                "alarm" -> {
                    json.optJSONObject("payload")?.let { obj ->
                        alarmAdapter.fromJson(obj.toString())?.let {
                            _events.tryEmit(WsRealtimeEvent.AlarmTriggered(it))
                        }
                    }
                }
                "system_health" -> {
                    json.optJSONObject("payload")?.let { obj ->
                        healthAdapter.fromJson(obj.toString())?.let {
                            _events.tryEmit(WsRealtimeEvent.HealthUpdate(it))
                        }
                    }
                }
            }
        }
    }
}

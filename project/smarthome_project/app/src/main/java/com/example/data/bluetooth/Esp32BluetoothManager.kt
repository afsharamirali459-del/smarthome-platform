package com.example.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.domain.model.BluetoothLinkState
import com.example.domain.model.BluetoothProtocolMode
import com.example.domain.model.BluetoothStatus
import com.example.domain.model.DiscoveredBluetoothDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

/**
 * Direct ESP32 Bluetooth communication manager.
 * Completely independent from the laptop server network layer.
 * Supports either Bluetooth Classic SPP OR BLE GATT depending on the active firmware mode.
 */
class Esp32BluetoothManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val COMM_TIMEOUT_MS = 8_000L
    }

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _status = MutableStateFlow(BluetoothStatus())
    val status: StateFlow<BluetoothStatus> = _status.asStateFlow()

    private val _incomingFrames = MutableSharedFlow<JSONObject>(extraBufferCapacity = 64)
    val incomingFrames: SharedFlow<JSONObject> = _incomingFrames.asSharedFlow()

    private var sppSocket: BluetoothSocket? = null
    private var sppReadJob: Job? = null
    private var bluetoothGatt: BluetoothGatt? = null
    private var bleTxChar: BluetoothGattCharacteristic? = null
    private var bleServiceUuid: UUID = UUID.fromString("4fafc201-1fb5-459e-8fcc-c5c9c331914b")
    private var bleTxUuid: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
    private var bleRxUuid: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a9")

    private var lastTargetDevice: DiscoveredBluetoothDevice? = null
    private var reconnectJob: Job? = null
    private var timeoutWatchdogJob: Job? = null
    private var classicReceiverRegistered = false
    private var activeBleScanCallback: ScanCallback? = null

    private val classicDiscoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == BluetoothDevice.ACTION_FOUND) {
                val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    .takeIf { it != Short.MIN_VALUE.toInt() }
                if (device != null && hasBluetoothPermissions()) {
                    addDiscoveredDevice(
                        DiscoveredBluetoothDevice(
                            name = device.name ?: "دستگاه ناشناس ESP32",
                            address = device.address,
                            rssi = rssi,
                            isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
                            protocolMode = BluetoothProtocolMode.CLASSIC_SPP
                        )
                    )
                }
            }
        }
    }

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun hasBluetoothPermissions(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun isBluetoothAvailableAndEnabled(): Boolean = adapter?.isEnabled == true

    fun configureBleUuids(serviceUuid: String, txUuid: String, rxUuid: String) {
        runCatching {
            bleServiceUuid = UUID.fromString(serviceUuid)
            bleTxUuid = UUID.fromString(txUuid)
            bleRxUuid = UUID.fromString(rxUuid)
        }
    }

    fun setProtocolMode(mode: BluetoothProtocolMode) {
        if (_status.value.selectedMode != mode) {
            disconnect(manual = true)
            _status.update {
                it.copy(
                    selectedMode = mode,
                    discoveredDevices = emptyList(),
                    errorMessage = null
                )
            }
            appendLog("حالت بلوتوث به ${mode.persianLabel} تغییر یافت (تک‌حالته)")
        }
    }

    fun setAutoReconnect(enabled: Boolean) {
        _status.update { it.copy(autoReconnect = enabled) }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        if (!hasBluetoothPermissions()) {
            _status.update {
                it.copy(
                    linkState = BluetoothLinkState.ERROR,
                    errorMessage = "مجوزهای بلوتوث صادر نشده‌اند."
                )
            }
            return
        }
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _status.update {
                it.copy(
                    linkState = BluetoothLinkState.ERROR,
                    errorMessage = "بلوتوث گوشی خاموش است یا پشتیبانی نمی‌شود."
                )
            }
            return
        }

        stopDiscovery()
        _status.update {
            it.copy(
                linkState = BluetoothLinkState.SCANNING,
                errorMessage = null,
                discoveredDevices = emptyList()
            )
        }

        // Load already paired devices first
        btAdapter.bondedDevices?.forEach { bonded ->
            addDiscoveredDevice(
                DiscoveredBluetoothDevice(
                    name = bonded.name ?: "دستگاه جفت‌شده",
                    address = bonded.address,
                    isBonded = true,
                    protocolMode = _status.value.selectedMode
                )
            )
        }

        when (_status.value.selectedMode) {
            BluetoothProtocolMode.CLASSIC_SPP -> {
                if (!classicReceiverRegistered) {
                    context.registerReceiver(
                        classicDiscoveryReceiver,
                        IntentFilter(BluetoothDevice.ACTION_FOUND)
                    )
                    classicReceiverRegistered = true
                }
                btAdapter.startDiscovery()
                appendLog("شروع اسکن بلوتوث کلاسیک SPP...")
            }
            BluetoothProtocolMode.BLE_GATT -> {
                val scanner = btAdapter.bluetoothLeScanner
                if (scanner == null) {
                    _status.update {
                        it.copy(
                            linkState = BluetoothLinkState.ERROR,
                            errorMessage = "اسکنر BLE روی این دستگاه در دسترس نیست."
                        )
                    }
                    return
                }
                val callback = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, result: ScanResult) {
                        val dev = result.device ?: return
                        addDiscoveredDevice(
                            DiscoveredBluetoothDevice(
                                name = dev.name ?: result.scanRecord?.deviceName ?: "دستگاه BLE",
                                address = dev.address,
                                rssi = result.rssi,
                                isBonded = dev.bondState == BluetoothDevice.BOND_BONDED,
                                protocolMode = BluetoothProtocolMode.BLE_GATT
                            )
                        )
                    }
                }
                activeBleScanCallback = callback
                scanner.startScan(callback)
                appendLog("شروع اسکن بلوتوث کم‌مصرف BLE...")
            }
        }

        scope.launch {
            delay(10_000)
            if (_status.value.linkState == BluetoothLinkState.SCANNING) {
                stopDiscovery()
                _status.update {
                    if (it.connectedDeviceAddress == null) it.copy(linkState = BluetoothLinkState.DISCONNECTED)
                    else it.copy(linkState = BluetoothLinkState.CONNECTED)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        runCatching {
            if (hasBluetoothPermissions()) {
                adapter?.cancelDiscovery()
                activeBleScanCallback?.let { adapter?.bluetoothLeScanner?.stopScan(it) }
            }
            activeBleScanCallback = null
            if (classicReceiverRegistered) {
                context.unregisterReceiver(classicDiscoveryReceiver)
                classicReceiverRegistered = false
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(target: DiscoveredBluetoothDevice) {
        if (!hasBluetoothPermissions()) {
            _status.update { it.copy(linkState = BluetoothLinkState.ERROR, errorMessage = "مجوز بلوتوث تایید نشده است.") }
            return
        }
        val btAdapter = adapter ?: return
        stopDiscovery()
        lastTargetDevice = target
        reconnectJob?.cancel()
        _status.update {
            it.copy(
                linkState = BluetoothLinkState.CONNECTING,
                errorMessage = null
            )
        }
        appendLog("در حال اتصال به ${target.name} (${target.address})...")

        val remote = runCatching { btAdapter.getRemoteDevice(target.address) }.getOrNull()
        if (remote == null) {
            _status.update { it.copy(linkState = BluetoothLinkState.ERROR, errorMessage = "آدرس MAC نامعتبر است.") }
            return
        }

        when (_status.value.selectedMode) {
            BluetoothProtocolMode.CLASSIC_SPP -> connectClassicSpp(remote, target)
            BluetoothProtocolMode.BLE_GATT -> connectBleGatt(remote, target)
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectClassicSpp(remote: BluetoothDevice, target: DiscoveredBluetoothDevice) {
        sppReadJob?.cancel()
        sppReadJob = scope.launch(Dispatchers.IO) {
            try {
                val socket = remote.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                sppSocket = socket
                val now = System.currentTimeMillis()
                _status.update {
                    it.copy(
                        linkState = BluetoothLinkState.CONNECTED,
                        connectedDeviceName = target.name,
                        connectedDeviceAddress = target.address,
                        lastSuccessMillis = now,
                        errorMessage = null
                    )
                }
                appendLog("اتصال SPP به ${target.name} برقرار شد.")
                startTimeoutWatchdog()

                val reader = BufferedReader(InputStreamReader(socket.inputStream))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    handleRawLine(line)
                }
                handleUnexpectedDisconnect("ارتباط SPP بسته شد.")
            } catch (e: Exception) {
                handleUnexpectedDisconnect("خطای اتصال SPP: ${e.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectBleGatt(remote: BluetoothDevice, target: DiscoveredBluetoothDevice) {
        bluetoothGatt?.close()
        bluetoothGatt = remote.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    appendLog("اتصال BLE به ${target.name} برقرار شد. در حال کشف سرویس‌ها...")
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    handleUnexpectedDisconnect("ارتباط BLE قطع شد (کد $status).")
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    handleUnexpectedDisconnect("کشف سرویس‌های BLE ناموفق بود.")
                    return
                }
                val service = gatt.getService(bleServiceUuid)
                if (service == null) {
                    handleUnexpectedDisconnect("سرویس GATT مطابق فریمور ESP32 یافت نشد.")
                    return
                }
                bleTxChar = service.getCharacteristic(bleTxUuid)
                val rxChar = service.getCharacteristic(bleRxUuid)
                if (rxChar != null) {
                    gatt.setCharacteristicNotification(rxChar, true)
                    rxChar.getDescriptor(CCCD_UUID)?.let { desc ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(desc)
                        }
                    }
                }
                _status.update {
                    it.copy(
                        linkState = BluetoothLinkState.CONNECTED,
                        connectedDeviceName = target.name,
                        connectedDeviceAddress = target.address,
                        lastSuccessMillis = System.currentTimeMillis(),
                        errorMessage = null
                    )
                }
                startTimeoutWatchdog()
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleRawLine(value.decodeToString())
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun sendRawCommand(payloadJson: String): Boolean {
        val state = _status.value
        if (state.linkState != BluetoothLinkState.CONNECTED) return false
        return runCatching {
            when (state.selectedMode) {
                BluetoothProtocolMode.CLASSIC_SPP -> {
                    val out = sppSocket?.outputStream ?: return false
                    out.write((payloadJson.trim() + "\n").toByteArray(Charsets.UTF_8))
                    out.flush()
                    appendLog("ارسال SPP: $payloadJson")
                    true
                }
                BluetoothProtocolMode.BLE_GATT -> {
                    val gatt = bluetoothGatt ?: return false
                    val tx = bleTxChar ?: return false
                    val bytes = (payloadJson.trim() + "\n").toByteArray(Charsets.UTF_8)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeCharacteristic(
                            tx,
                            bytes,
                            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        tx.value = bytes
                        @Suppress("DEPRECATION")
                        gatt.writeCharacteristic(tx)
                    }
                    appendLog("ارسال BLE: $payloadJson")
                    true
                }
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun disconnect(manual: Boolean = true) {
        if (manual) {
            lastTargetDevice = null
        }
        reconnectJob?.cancel()
        timeoutWatchdogJob?.cancel()
        sppReadJob?.cancel()
        runCatching { sppSocket?.close() }
        sppSocket = null
        runCatching { bluetoothGatt?.close() }
        bluetoothGatt = null
        bleTxChar = null
        stopDiscovery()
        _status.update {
            it.copy(
                linkState = BluetoothLinkState.DISCONNECTED,
                connectedDeviceName = null,
                connectedDeviceAddress = null
            )
        }
        if (manual) appendLog("اتصال بلوتوث توسط کاربر قطع شد.")
    }

    private fun handleRawLine(line: String) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return
        val now = System.currentTimeMillis()
        _status.update {
            it.copy(
                linkState = BluetoothLinkState.CONNECTED,
                lastSuccessMillis = now,
                errorMessage = null
            )
        }
        runCatching {
            val json = JSONObject(trimmed)
            _incomingFrames.tryEmit(json)
        }.onFailure {
            appendLog("داده خام دریافتی (غیر JSON): $trimmed")
        }
    }

    private fun startTimeoutWatchdog() {
        timeoutWatchdogJob?.cancel()
        timeoutWatchdogJob = scope.launch {
            while (isActive) {
                delay(2000)
                val current = _status.value
                if (current.linkState == BluetoothLinkState.CONNECTED && current.lastSuccessMillis > 0L) {
                    val elapsed = System.currentTimeMillis() - current.lastSuccessMillis
                    if (elapsed > COMM_TIMEOUT_MS) {
                        _status.update {
                            it.copy(
                                linkState = BluetoothLinkState.TIMEOUT,
                                errorMessage = "بیش از ۸ ثانیه داده‌ای از ESP32 دریافت نشد."
                            )
                        }
                    }
                }
            }
        }
    }

    private fun handleUnexpectedDisconnect(reason: String) {
        timeoutWatchdogJob?.cancel()
        runCatching { sppSocket?.close() }
        sppSocket = null
        runCatching { bluetoothGatt?.close() }
        bluetoothGatt = null
        appendLog(reason)

        val target = lastTargetDevice
        if (_status.value.autoReconnect && target != null) {
            _status.update {
                it.copy(
                    linkState = BluetoothLinkState.RECONNECTING,
                    errorMessage = reason
                )
            }
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                delay(3500)
                if (_status.value.autoReconnect && lastTargetDevice != null) {
                    connect(target)
                }
            }
        } else {
            _status.update {
                it.copy(
                    linkState = BluetoothLinkState.DISCONNECTED,
                    connectedDeviceName = null,
                    connectedDeviceAddress = null,
                    errorMessage = reason
                )
            }
        }
    }

    private fun addDiscoveredDevice(device: DiscoveredBluetoothDevice) {
        _status.update { current ->
            val filtered = current.discoveredDevices.filterNot { it.address == device.address }
            current.copy(discoveredDevices = (filtered + device).sortedByDescending { it.isBonded })
        }
    }

    private fun appendLog(message: String) {
        _status.update { current ->
            current.copy(recentLogs = (listOf(message) + current.recentLogs).take(25))
        }
    }
}

package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.model.BluetoothKind
import com.example.model.Esp32Config
import com.example.model.NearbyDevice
import com.example.model.RadioStatus
import com.example.model.TransportMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

sealed interface BluetoothConnectionEvent {
    data class Connected(val address: String, val name: String, val detail: String) : BluetoothConnectionEvent
    data class Disconnected(val address: String?, val reason: String?) : BluetoothConnectionEvent
    data class Error(val address: String?, val message: String) : BluetoothConnectionEvent
}

class BluetoothEsp32Client(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onConnectionEvent: (BluetoothConnectionEvent) -> Unit
) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _devices = MutableStateFlow<List<NearbyDevice>>(emptyList())
    val devices: StateFlow<List<NearbyDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val deviceMap = LinkedHashMap<String, NearbyDevice>()
    private val rawDeviceMap = HashMap<String, BluetoothDevice>()

    private var activeGatt: BluetoothGatt? = null
    private var writableCharacteristic: BluetoothGattCharacteristic? = null
    private var activeSppSocket: BluetoothSocket? = null
    private var sppOutputStream: OutputStream? = null
    private var currentConfig: Esp32Config = Esp32Config()
    private var connectingAddress: String? = null
    private var scanTimeoutJob: Job? = null
    private var isDiscoveryReceiverRegistered = false

    private val leScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!hasScanPermission()) return
            val device = result.device ?: return
            val address = device.address ?: return
            rawDeviceMap[address] = device
            val name = safeDeviceName(device) ?: result.scanRecord?.deviceName ?: "ESP32 / BLE Device"
            val kind = mapBluetoothKind(device.type)
            val subtitle = buildSubtitle(kind, isPaired = isBonded(device), rssiDbm = result.rssi)
            upsertDevice(
                NearbyDevice(
                    id = address,
                    name = name,
                    subtitle = subtitle,
                    transport = TransportMode.BLUETOOTH,
                    rssiDbm = result.rssi,
                    isPaired = isBonded(device),
                    bluetoothKind = kind
                )
            )
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "BLE scan failed with code $errorCode")
        }
    }

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    if (!hasScanPermission()) return
                    val device = IntentCompat.getParcelableExtra(
                        intent,
                        BluetoothDevice.EXTRA_DEVICE,
                        BluetoothDevice::class.java
                    ) ?: return
                    val address = device.address ?: return
                    rawDeviceMap[address] = device
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    val name = safeDeviceName(device) ?: return
                    val kind = mapBluetoothKind(device.type)
                    upsertDevice(
                        NearbyDevice(
                            id = address,
                            name = name,
                            subtitle = buildSubtitle(kind, isPaired = isBonded(device), rssiDbm = rssi),
                            transport = TransportMode.BLUETOOTH,
                            rssiDbm = rssi,
                            isPaired = isBonded(device),
                            bluetoothKind = kind
                        )
                    )
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    // Wait until BLE timeout job stops scan, or reflect finished if no BLE scanner
                    if (adapter?.bluetoothLeScanner == null) {
                        _isScanning.value = false
                    }
                }
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device?.address
            val name = safeDeviceName(gatt.device) ?: "Bike ESP32"
            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                closeGatt()
                connectingAddress = null
                onConnectionEvent(
                    BluetoothConnectionEvent.Error(
                        address = address,
                        message = "BLE connection failed (status $status)"
                    )
                )
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (hasConnectPermission()) {
                        gatt.discoverServices()
                    } else {
                        closeGatt()
                        onConnectionEvent(
                            BluetoothConnectionEvent.Error(address, "Bluetooth connect permission missing")
                        )
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    closeGatt()
                    val wasConnecting = connectingAddress == address
                    connectingAddress = null
                    if (wasConnecting) {
                        onConnectionEvent(BluetoothConnectionEvent.Error(address, "Connection dropped"))
                    } else {
                        onConnectionEvent(BluetoothConnectionEvent.Disconnected(address, "Disconnected"))
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val address = gatt.device?.address ?: return
            val name = safeDeviceName(gatt.device) ?: "Bike ESP32"
            connectingAddress = null
            if (status != BluetoothGatt.GATT_SUCCESS) {
                closeGatt()
                onConnectionEvent(
                    BluetoothConnectionEvent.Error(address, "Failed to discover BLE services")
                )
                return
            }

            val targetChar = findWritableCharacteristic(gatt, currentConfig)
            if (targetChar == null) {
                closeGatt()
                onConnectionEvent(
                    BluetoothConnectionEvent.Error(
                        address,
                        "No writable BLE characteristic found. Check UUIDs in Settings."
                    )
                )
                return
            }

            activeGatt = gatt
            writableCharacteristic = targetChar
            onConnectionEvent(
                BluetoothConnectionEvent.Connected(
                    address = address,
                    name = name,
                    detail = "BLE • ${shortUuid(targetChar.uuid)}"
                )
            )
        }
    }

    fun getRadioStatus(): RadioStatus {
        val btAdapter = adapter ?: return RadioStatus.UNAVAILABLE
        if (!hasRequiredPermissions()) return RadioStatus.PERMISSION_REQUIRED
        return try {
            if (btAdapter.isEnabled) RadioStatus.READY else RadioStatus.DISABLED
        } catch (_: SecurityException) {
            RadioStatus.PERMISSION_REQUIRED
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasRequiredPermissions(): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun loadPairedDevices() {
        val btAdapter = adapter ?: return
        if (!hasConnectPermission()) return
        try {
            btAdapter.bondedDevices?.forEach { device ->
                val address = device.address ?: return@forEach
                rawDeviceMap[address] = device
                val kind = mapBluetoothKind(device.type)
                val name = safeDeviceName(device) ?: address
                upsertDevice(
                    NearbyDevice(
                        id = address,
                        name = name,
                        subtitle = buildSubtitle(kind, isPaired = true, rssiDbm = null),
                        transport = TransportMode.BLUETOOTH,
                        isPaired = true,
                        bluetoothKind = kind
                    )
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to read bonded devices", e)
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val btAdapter = adapter ?: return
        if (!hasRequiredPermissions() || !btAdapter.isEnabled) return

        stopScan()
        loadPairedDevices()
        registerDiscoveryReceiverIfNeeded()

        _isScanning.value = true
        try {
            val scanner = btAdapter.bluetoothLeScanner
            if (scanner != null) {
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build()
                scanner.startScan(null, settings, leScanCallback)
            }
        } catch (e: Exception) {
            Log.w(TAG, "BLE startScan error", e)
        }

        try {
            if (!btAdapter.isDiscovering) {
                btAdapter.startDiscovery()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Classic BT discovery error", e)
        }

        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(SCAN_DURATION_MS)
            stopScan()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        val btAdapter = adapter
        if (btAdapter != null && hasScanPermission()) {
            try {
                btAdapter.bluetoothLeScanner?.stopScan(leScanCallback)
            } catch (_: Exception) {
            }
            try {
                if (btAdapter.isDiscovering) {
                    btAdapter.cancelDiscovery()
                }
            } catch (_: Exception) {
            }
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun connect(device: NearbyDevice, config: Esp32Config) {
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            onConnectionEvent(BluetoothConnectionEvent.Error(device.id, "Bluetooth is off"))
            return
        }
        if (!hasConnectPermission()) {
            onConnectionEvent(BluetoothConnectionEvent.Error(device.id, "Bluetooth permission required"))
            return
        }

        currentConfig = config
        stopScan()
        disconnect(notify = false)
        connectingAddress = device.id

        val btDevice = rawDeviceMap[device.id] ?: runCatching {
            btAdapter.getRemoteDevice(device.id)
        }.getOrNull()

        if (btDevice == null) {
            connectingAddress = null
            onConnectionEvent(BluetoothConnectionEvent.Error(device.id, "Device no longer available"))
            return
        }

        val kind = device.bluetoothKind.takeIf { it != BluetoothKind.UNKNOWN }
            ?: mapBluetoothKind(btDevice.type)

        if (kind == BluetoothKind.CLASSIC) {
            connectClassicSpp(btDevice, device.name)
        } else {
            connectBleGatt(btDevice)
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectBleGatt(btDevice: BluetoothDevice) {
        try {
            activeGatt = btDevice.connectGatt(
                context,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
        } catch (e: SecurityException) {
            connectingAddress = null
            onConnectionEvent(
                BluetoothConnectionEvent.Error(btDevice.address, "Permission denied for BLE connect")
            )
        } catch (e: Exception) {
            connectingAddress = null
            onConnectionEvent(
                BluetoothConnectionEvent.Error(btDevice.address, e.message ?: "Unable to connect BLE")
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectClassicSpp(btDevice: BluetoothDevice, displayName: String) {
        scope.launch(Dispatchers.IO) {
            val address = btDevice.address
            try {
                val uuid = UUID.fromString(Esp32Config.SPP_UUID)
                val socket = btDevice.createRfcommSocketToServiceRecord(uuid)
                socket.connect()
                activeSppSocket = socket
                sppOutputStream = socket.outputStream
                connectingAddress = null
                withContext(Dispatchers.Main) {
                    onConnectionEvent(
                        BluetoothConnectionEvent.Connected(
                            address = address,
                            name = displayName,
                            detail = "Bluetooth SPP"
                        )
                    )
                }
            } catch (e: IOException) {
                closeSpp()
                connectingAddress = null
                withContext(Dispatchers.Main) {
                    onConnectionEvent(
                        BluetoothConnectionEvent.Error(
                            address,
                            "SPP connect failed. Ensure ESP32 SerialBT is running."
                        )
                    )
                }
            } catch (e: SecurityException) {
                closeSpp()
                connectingAddress = null
                withContext(Dispatchers.Main) {
                    onConnectionEvent(
                        BluetoothConnectionEvent.Error(address, "Bluetooth connect permission denied")
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendCommand(command: String): Result<Unit> = withContext(Dispatchers.IO) {
        val payload = "$command\n".toByteArray(Charsets.UTF_8)

        // Try Classic SPP socket first if open
        sppOutputStream?.let { out ->
            return@withContext try {
                out.write(payload)
                out.flush()
                Result.success(Unit)
            } catch (e: IOException) {
                closeSpp()
                withContext(Dispatchers.Main) {
                    onConnectionEvent(BluetoothConnectionEvent.Disconnected(null, "SPP connection lost"))
                }
                Result.failure(e)
            }
        }

        // Otherwise BLE GATT write
        val gatt = activeGatt
        val ch = writableCharacteristic
        if (gatt == null || ch == null) {
            return@withContext Result.failure(IllegalStateException("Bluetooth not connected"))
        }
        if (!hasConnectPermission()) {
            return@withContext Result.failure(SecurityException("Bluetooth connect permission missing"))
        }

        val writeType = if (
            ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
        ) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val status = gatt.writeCharacteristic(ch, payload, writeType)
                if (status == android.bluetooth.BluetoothStatusCodes.SUCCESS) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("BLE write status $status"))
                }
            } else {
                @Suppress("DEPRECATION")
                ch.writeType = writeType
                @Suppress("DEPRECATION")
                ch.value = payload
                @Suppress("DEPRECATION")
                val ok = gatt.writeCharacteristic(ch)
                if (ok) Result.success(Unit) else Result.failure(IOException("BLE write rejected"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun disconnect(notify: Boolean = true) {
        val hadConnection = activeGatt != null || activeSppSocket != null || connectingAddress != null
        connectingAddress = null
        closeGatt()
        closeSpp()
        if (notify && hadConnection) {
            onConnectionEvent(BluetoothConnectionEvent.Disconnected(null, null))
        }
    }

    fun release() {
        stopScan()
        disconnect(notify = false)
        unregisterDiscoveryReceiverIfNeeded()
    }

    @SuppressLint("MissingPermission")
    private fun closeGatt() {
        writableCharacteristic = null
        val gatt = activeGatt
        activeGatt = null
        if (gatt != null) {
            try {
                if (hasConnectPermission()) {
                    gatt.disconnect()
                }
                gatt.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun closeSpp() {
        try {
            sppOutputStream?.close()
        } catch (_: Exception) {
        }
        sppOutputStream = null
        try {
            activeSppSocket?.close()
        } catch (_: Exception) {
        }
        activeSppSocket = null
    }

    private fun findWritableCharacteristic(
        gatt: BluetoothGatt,
        config: Esp32Config
    ): BluetoothGattCharacteristic? {
        val configuredServiceUuid = parseUuidOrNull(config.bleServiceUuid)
        val configuredCharUuid = parseUuidOrNull(config.bleTxCharUuid)

        if (configuredServiceUuid != null && configuredCharUuid != null) {
            val exact = gatt.getService(configuredServiceUuid)?.getCharacteristic(configuredCharUuid)
            if (exact != null && isWritable(exact)) return exact
        }

        val fallbackUartService = UUID.fromString(Esp32Config.DEFAULT_BLE_SERVICE_UUID)
        val fallbackUartChar = UUID.fromString(Esp32Config.DEFAULT_BLE_TX_CHAR_UUID)
        gatt.getService(fallbackUartService)?.getCharacteristic(fallbackUartChar)?.let {
            if (isWritable(it)) return it
        }

        return gatt.services
            .flatMap { it.characteristics.orEmpty() }
            .firstOrNull { isWritable(it) }
    }

    private fun isWritable(ch: BluetoothGattCharacteristic): Boolean {
        val props = ch.properties
        return (props and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) ||
            (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)
    }

    private fun parseUuidOrNull(raw: String): UUID? = runCatching {
        UUID.fromString(raw.trim())
    }.getOrNull()

    private fun shortUuid(uuid: UUID): String {
        val text = uuid.toString().uppercase()
        return if (text.length >= 8) text.substring(0, 8) else text
    }

    private fun upsertDevice(device: NearbyDevice) {
        deviceMap[device.id] = device
        val sorted = deviceMap.values.sortedWith(
            compareByDescending<NearbyDevice> { it.looksLikeEsp32 }
                .thenByDescending { it.isPaired }
                .thenByDescending { it.rssiDbm ?: -200 }
                .thenBy { it.name.lowercase() }
        )
        _devices.value = sorted
    }

    private fun mapBluetoothKind(deviceType: Int): BluetoothKind = when (deviceType) {
        BluetoothDevice.DEVICE_TYPE_LE -> BluetoothKind.LE
        BluetoothDevice.DEVICE_TYPE_CLASSIC -> BluetoothKind.CLASSIC
        BluetoothDevice.DEVICE_TYPE_DUAL -> BluetoothKind.DUAL
        else -> BluetoothKind.UNKNOWN
    }

    private fun buildSubtitle(kind: BluetoothKind, isPaired: Boolean, rssiDbm: Int?): String {
        val typeLabel = when (kind) {
            BluetoothKind.LE -> "Bluetooth LE"
            BluetoothKind.CLASSIC -> "Bluetooth"
            BluetoothKind.DUAL -> "Bluetooth Dual"
            BluetoothKind.UNKNOWN -> "Bluetooth"
        }
        val parts = mutableListOf(typeLabel)
        if (isPaired) parts.add("Paired")
        if (rssiDbm != null) parts.add("$rssiDbm dBm")
        return parts.joinToString(" • ")
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice?): String? {
        if (device == null || !hasConnectPermission()) return null
        return try {
            device.name?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun isBonded(device: BluetoothDevice): Boolean {
        if (!hasConnectPermission()) return false
        return try {
            device.bondState == BluetoothDevice.BOND_BONDED
        } catch (_: SecurityException) {
            false
        }
    }

    private fun registerDiscoveryReceiverIfNeeded() {
        if (isDiscoveryReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(
            context,
            discoveryReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isDiscoveryReceiverRegistered = true
    }

    private fun unregisterDiscoveryReceiverIfNeeded() {
        if (!isDiscoveryReceiverRegistered) return
        try {
            context.unregisterReceiver(discoveryReceiver)
        } catch (_: Exception) {
        }
        isDiscoveryReceiverRegistered = false
    }

    companion object {
        private const val TAG = "BluetoothEsp32Client"
        private const val SCAN_DURATION_MS = 10_000L
    }
}

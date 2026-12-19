package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BluetoothConnectionEvent
import com.example.data.BluetoothEsp32Client
import com.example.data.Esp32ConfigStore
import com.example.data.WifiConnectionEvent
import com.example.data.WifiEsp32Client
import com.example.model.BikeUiState
import com.example.model.CommandLogEntry
import com.example.model.ConnectionState
import com.example.model.Esp32Config
import com.example.model.IndicatorMode
import com.example.model.NearbyDevice
import com.example.model.RadioStatus
import com.example.model.TransportMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BikeControlViewModel(application: Application) : AndroidViewModel(application) {

    private val configStore = Esp32ConfigStore(application)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(
        BikeUiState(config = configStore.load())
    )
    val uiState: StateFlow<BikeUiState> = _uiState.asStateFlow()

    private val bluetoothClient = BluetoothEsp32Client(
        context = application,
        scope = viewModelScope,
        onConnectionEvent = ::handleBluetoothEvent
    )

    private val wifiClient = WifiEsp32Client(
        context = application,
        scope = viewModelScope,
        onConnectionEvent = ::handleWifiEvent
    )

    private var transientMessageJob: Job? = null

    init {
        viewModelScope.launch {
            bluetoothClient.devices.collect { list ->
                _uiState.update { it.copy(bluetoothDevices = list) }
            }
        }
        viewModelScope.launch {
            wifiClient.devices.collect { list ->
                _uiState.update { it.copy(wifiDevices = list) }
            }
        }
        viewModelScope.launch {
            bluetoothClient.isScanning.collect { btScanning ->
                _uiState.update { state ->
                    if (state.selectedTransport == TransportMode.BLUETOOTH) {
                        state.copy(isScanning = btScanning)
                    } else state
                }
            }
        }
        viewModelScope.launch {
            wifiClient.isScanning.collect { wifiScanning ->
                _uiState.update { state ->
                    if (state.selectedTransport == TransportMode.WIFI) {
                        state.copy(isScanning = wifiScanning)
                    } else state
                }
            }
        }

        refreshRadioStatuses()
        if (bluetoothClient.getRadioStatus() == RadioStatus.READY) {
            bluetoothClient.loadPairedDevices()
        }
        if (wifiClient.getRadioStatus() == RadioStatus.READY) {
            wifiClient.refreshScanResults()
        }
    }

    fun refreshRadioStatuses() {
        _uiState.update {
            it.copy(
                bluetoothStatus = bluetoothClient.getRadioStatus(),
                wifiStatus = wifiClient.getRadioStatus()
            )
        }
    }

    fun requiredPermissionsFor(mode: TransportMode): Array<String> = when (mode) {
        TransportMode.BLUETOOTH -> bluetoothClient.requiredPermissions()
        TransportMode.WIFI -> wifiClient.requiredPermissions()
    }

    fun selectTransport(mode: TransportMode) {
        refreshRadioStatuses()
        val scanning = when (mode) {
            TransportMode.BLUETOOTH -> bluetoothClient.isScanning.value
            TransportMode.WIFI -> wifiClient.isScanning.value
        }
        _uiState.update {
            it.copy(
                selectedTransport = mode,
                isScanning = scanning
            )
        }
        if (mode == TransportMode.BLUETOOTH && bluetoothClient.getRadioStatus() == RadioStatus.READY) {
            bluetoothClient.loadPairedDevices()
        } else if (mode == TransportMode.WIFI && wifiClient.getRadioStatus() == RadioStatus.READY) {
            wifiClient.refreshScanResults()
        }
    }

    fun onPermissionsResult() {
        refreshRadioStatuses()
        val state = _uiState.value
        if (state.activeRadioStatus == RadioStatus.READY) {
            startScan()
        }
    }

    fun startScan() {
        refreshRadioStatuses()
        val mode = _uiState.value.selectedTransport
        when (mode) {
            TransportMode.BLUETOOTH -> {
                if (bluetoothClient.getRadioStatus() == RadioStatus.READY) {
                    bluetoothClient.startScan()
                }
            }

            TransportMode.WIFI -> {
                if (wifiClient.getRadioStatus() == RadioStatus.READY) {
                    wifiClient.startScan()
                }
            }
        }
    }

    fun connectToDevice(device: NearbyDevice) {
        val current = _uiState.value.connectionState
        if (current is ConnectionState.Connected && current.deviceId == device.id) {
            disconnect()
            return
        }

        val config = _uiState.value.config
        when (device.transport) {
            TransportMode.BLUETOOTH -> {
                wifiClient.disconnect(notify = false)
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Connecting(
                            deviceId = device.id,
                            deviceName = device.name,
                            transport = TransportMode.BLUETOOTH
                        )
                    )
                }
                bluetoothClient.connect(device, config)
            }

            TransportMode.WIFI -> {
                if (device.isCurrentWifi || device.isOpenWifi) {
                    bluetoothClient.disconnect(notify = false)
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.Connecting(
                                deviceId = device.id,
                                deviceName = device.name,
                                transport = TransportMode.WIFI
                            )
                        )
                    }
                    wifiClient.connectToWifiDevice(device, password = "", config = config)
                } else {
                    _uiState.update { it.copy(pendingWifiPasswordDevice = device) }
                }
            }
        }
    }

    fun submitWifiPassword(device: NearbyDevice, password: String) {
        bluetoothClient.disconnect(notify = false)
        _uiState.update {
            it.copy(
                pendingWifiPasswordDevice = null,
                connectionState = ConnectionState.Connecting(
                    deviceId = device.id,
                    deviceName = device.name,
                    transport = TransportMode.WIFI
                )
            )
        }
        wifiClient.connectToWifiDevice(device, password = password, config = _uiState.value.config)
    }

    fun dismissWifiPasswordDialog() {
        _uiState.update { it.copy(pendingWifiPasswordDevice = null) }
    }

    fun showDirectIpDialog() {
        _uiState.update { it.copy(showDirectIpDialog = true) }
    }

    fun dismissDirectIpDialog() {
        _uiState.update { it.copy(showDirectIpDialog = false) }
    }

    fun connectDirectIp(ip: String, port: Int) {
        val cleanedIp = ip.trim().ifBlank { Esp32Config.DEFAULT_WIFI_IP }
        val validPort = port.takeIf { it in 1..65535 } ?: Esp32Config.DEFAULT_WIFI_PORT
        val updatedConfig = _uiState.value.config.copy(wifiIp = cleanedIp, wifiPort = validPort)
        saveConfig(updatedConfig)

        bluetoothClient.disconnect(notify = false)
        _uiState.update {
            it.copy(
                showDirectIpDialog = false,
                connectionState = ConnectionState.Connecting(
                    deviceId = "ip:$cleanedIp:$validPort",
                    deviceName = cleanedIp,
                    transport = TransportMode.WIFI
                )
            )
        }
        wifiClient.connectDirectIp(updatedConfig)
    }

    fun disconnect() {
        // Safety: stop horn immediately before closing link
        if (_uiState.value.isHornPressed) {
            sendCommand(_uiState.value.config.cmdHornOff)
        }
        bluetoothClient.disconnect(notify = false)
        wifiClient.disconnect(notify = false)
        _uiState.update {
            it.copy(
                isHornPressed = false,
                connectionState = ConnectionState.Disconnected
            )
        }
    }

    fun togglePower(enabled: Boolean) {
        val config = _uiState.value.config
        if (enabled) {
            _uiState.update { it.copy(isPowerOn = true) }
            sendCommand(config.cmdPowerOn)
        } else {
            val wasHorn = _uiState.value.isHornPressed
            val wasIndicator = _uiState.value.indicatorMode != IndicatorMode.OFF
            val wasHeadlight = _uiState.value.isHeadlightOn
            _uiState.update {
                it.copy(
                    isPowerOn = false,
                    indicatorMode = IndicatorMode.OFF,
                    isHeadlightOn = false,
                    isHornPressed = false
                )
            }
            if (wasHorn) sendCommand(config.cmdHornOff)
            if (wasIndicator) sendCommand(config.cmdIndicatorOff)
            if (wasHeadlight) sendCommand(config.cmdHeadlightOff)
            sendCommand(config.cmdPowerOff)
        }
    }

    fun toggleIndicator(mode: IndicatorMode) {
        val state = _uiState.value
        if (!state.isPowerOn) {
            showTransientMessage("Turn Power ON to use indicators")
            return
        }
        val next = if (state.indicatorMode == mode) IndicatorMode.OFF else mode
        _uiState.update { it.copy(indicatorMode = next) }
        val cmd = when (next) {
            IndicatorMode.OFF -> state.config.cmdIndicatorOff
            IndicatorMode.LEFT -> state.config.cmdIndicatorLeft
            IndicatorMode.RIGHT -> state.config.cmdIndicatorRight
            IndicatorMode.HAZARD -> state.config.cmdIndicatorHazard
        }
        sendCommand(cmd)
    }

    fun toggleHeadlight() {
        val state = _uiState.value
        if (!state.isPowerOn) {
            showTransientMessage("Turn Power ON to use headlight")
            return
        }
        val next = !state.isHeadlightOn
        _uiState.update { it.copy(isHeadlightOn = next) }
        sendCommand(if (next) state.config.cmdHeadlightOn else state.config.cmdHeadlightOff)
    }

    fun setHornPressed(pressed: Boolean) {
        val state = _uiState.value
        if (pressed && !state.isPowerOn) {
            showTransientMessage("Power on to use the horn")
            return
        }
        if (state.isHornPressed == pressed) return
        _uiState.update { it.copy(isHornPressed = pressed) }
        sendCommand(if (pressed) state.config.cmdHornOn else state.config.cmdHornOff)
    }

    fun onAppPaused() {
        // Safety interlock: never allow horn to remain latched when screen pauses
        if (_uiState.value.isHornPressed) {
            setHornPressed(false)
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettingsSheet = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun saveConfig(config: Esp32Config) {
        configStore.save(config)
        _uiState.update { it.copy(config = config) }
        showTransientMessage("ESP32 settings saved")
    }

    fun resetConfigDefaults() {
        val defaults = Esp32Config()
        configStore.save(defaults)
        _uiState.update { it.copy(config = defaults) }
    }

    private fun sendCommand(command: String) {
        val conn = _uiState.value.connectionState
        if (conn !is ConnectionState.Connected) {
            appendLog(command, delivered = false, note = "Local only (not connected)")
            return
        }
        viewModelScope.launch {
            val result = when (conn.transport) {
                TransportMode.BLUETOOTH -> bluetoothClient.sendCommand(command)
                TransportMode.WIFI -> wifiClient.sendCommand(command)
            }
            result.fold(
                onSuccess = {
                    appendLog(command, delivered = true, note = "Sent via ${conn.transport.name}")
                },
                onFailure = { err ->
                    appendLog(command, delivered = false, note = err.message ?: "Send failed")
                    showTransientMessage("Command failed: ${err.message ?: "check ESP32"}")
                }
            )
        }
    }

    private fun appendLog(command: String, delivered: Boolean, note: String) {
        val entry = CommandLogEntry(
            timestampLabel = timeFormat.format(Date()),
            command = command,
            delivered = delivered,
            note = note
        )
        _uiState.update { state ->
            state.copy(commandLog = (listOf(entry) + state.commandLog).take(MAX_LOG_ENTRIES))
        }
    }

    private fun showTransientMessage(message: String) {
        transientMessageJob?.cancel()
        _uiState.update { it.copy(transientMessage = message) }
        transientMessageJob = viewModelScope.launch {
            delay(2_400L)
            _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun handleBluetoothEvent(event: BluetoothConnectionEvent) {
        when (event) {
            is BluetoothConnectionEvent.Connected -> {
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(
                            deviceId = event.address,
                            deviceName = event.name,
                            transport = TransportMode.BLUETOOTH,
                            detail = event.detail
                        )
                    )
                }
                showTransientMessage("Connected to ${event.name}")
            }

            is BluetoothConnectionEvent.Disconnected -> {
                _uiState.update {
                    it.copy(
                        isHornPressed = false,
                        connectionState = ConnectionState.Disconnected
                    )
                }
                event.reason?.let(::showTransientMessage)
            }

            is BluetoothConnectionEvent.Error -> {
                _uiState.update {
                    it.copy(
                        isHornPressed = false,
                        connectionState = ConnectionState.Error(
                            message = event.message,
                            deviceId = event.address
                        )
                    )
                }
                showTransientMessage(event.message)
            }
        }
    }

    private fun handleWifiEvent(event: WifiConnectionEvent) {
        when (event) {
            is WifiConnectionEvent.Connected -> {
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(
                            deviceId = event.id,
                            deviceName = event.name,
                            transport = TransportMode.WIFI,
                            detail = event.detail
                        )
                    )
                }
                showTransientMessage("Connected to ${event.name}")
            }

            is WifiConnectionEvent.Disconnected -> {
                _uiState.update {
                    it.copy(
                        isHornPressed = false,
                        connectionState = ConnectionState.Disconnected
                    )
                }
                event.reason?.let(::showTransientMessage)
            }

            is WifiConnectionEvent.Error -> {
                _uiState.update {
                    it.copy(
                        isHornPressed = false,
                        connectionState = ConnectionState.Error(
                            message = event.message,
                            deviceId = event.id
                        )
                    )
                }
                showTransientMessage(event.message)
            }
        }
    }

    override fun onCleared() {
        bluetoothClient.release()
        wifiClient.release()
        super.onCleared()
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 12
    }
}

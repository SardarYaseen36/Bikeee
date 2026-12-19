package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BluetoothConnectionEvent
import com.example.data.BluetoothEsp32Client
import com.example.data.Esp32ConfigStore
import com.example.data.WifiConnectionEvent
import com.example.data.WifiEsp32Client
import com.example.model.BikeStatusResponse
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
        onConnectionEvent = ::handleWifiEvent,
        onBikeStatusUpdate = ::handleBikeStatusUpdate
    )

    private var transientMessageJob: Job? = null
    private var hornPulseJob: Job? = null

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
        if (wifiClient.getRadioStatus() == RadioStatus.READY) {
            wifiClient.refreshScanResults()
        }
        if (bluetoothClient.getRadioStatus() == RadioStatus.READY) {
            bluetoothClient.loadPairedDevices()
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
                // If it is CD70_SMART_BIKE or already connected or open, auto connect
                if (device.isCd70DefaultSsid || device.isCurrentWifi || device.isOpenWifi) {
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
                    val pass = if (device.isCd70DefaultSsid) config.wifiPassword else ""
                    wifiClient.connectToWifiDevice(device, password = pass, config = config)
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

    fun submitPin(pin: String) {
        val cleanPin = pin.trim()
        if (cleanPin.isEmpty()) return
        val updatedConfig = _uiState.value.config.copy(dashboardPin = cleanPin)
        configStore.save(updatedConfig)
        _uiState.update { it.copy(config = updatedConfig, showPinLoginDialog = false) }

        viewModelScope.launch {
            val result = wifiClient.loginPin(cleanPin, updatedConfig)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isAuthenticated = true) }
                    showTransientMessage("PIN Verified • Dashboard Connected")
                    wifiClient.fetchStatus()
                },
                onFailure = { err ->
                    showTransientMessage("Incorrect PIN. Please try again.")
                    _uiState.update { it.copy(showPinLoginDialog = true) }
                }
            )
        }
    }

    fun dismissPinDialog() {
        _uiState.update { it.copy(showPinLoginDialog = false) }
    }

    fun promptPinDialog() {
        _uiState.update { it.copy(showPinLoginDialog = true) }
    }

    fun disconnect() {
        hornPulseJob?.cancel()
        hornPulseJob = null
        bluetoothClient.disconnect(notify = false)
        wifiClient.disconnect(notify = false)
        _uiState.update {
            it.copy(
                isHornPressed = false,
                isAuthenticated = false,
                connectionState = ConnectionState.Disconnected
            )
        }
    }

    // ---------------- RELAY CONTROL ACTIONS ----------------

    fun togglePower(enabled: Boolean) {
        val state = _uiState.value
        _uiState.update { it.copy(isPowerOn = enabled) }

        val conn = state.connectionState
        if (conn is ConnectionState.Connected && conn.transport == TransportMode.WIFI) {
            viewModelScope.launch {
                val res = wifiClient.setPower(enabled)
                res.fold(
                    onSuccess = { status ->
                        appendLog("/api/power?state=${if (enabled) 1 else 0}", delivered = true, note = "HTTP 200")
                    },
                    onFailure = { err ->
                        appendLog("/api/power", delivered = false, note = err.message ?: "Failed")
                        showTransientMessage("Power command failed: ${err.message}")
                    }
                )
            }
        } else {
            sendCommand(if (enabled) state.config.cmdPowerOn else state.config.cmdPowerOff)
        }
    }

    fun toggleKillSwitch() {
        val state = _uiState.value
        val next = !state.isKillSwitchActive
        _uiState.update { it.copy(isKillSwitchActive = next) }

        val conn = state.connectionState
        if (conn is ConnectionState.Connected && conn.transport == TransportMode.WIFI) {
            viewModelScope.launch {
                val res = wifiClient.setKillSwitch(next)
                res.fold(
                    onSuccess = {
                        appendLog("/api/killSwitch?state=${if (next) 1 else 0}", delivered = true, note = "HTTP 200")
                        showTransientMessage(if (next) "Engine Kill Switch Engaged" else "Kill Switch Disengaged (RUN)")
                    },
                    onFailure = { err ->
                        appendLog("/api/killSwitch", delivered = false, note = err.message ?: "Failed")
                        showTransientMessage("Kill switch failed: ${err.message}")
                    }
                )
            }
        } else {
            sendCommand(if (next) state.config.cmdKillSwitchOn else state.config.cmdKillSwitchOff)
            showTransientMessage(if (next) "Engine Kill Switch Engaged" else "Kill Switch Disengaged (RUN)")
        }
    }

    fun toggleIndicator(mode: IndicatorMode) {
        val state = _uiState.value
        val next = if (state.indicatorMode == mode) IndicatorMode.OFF else mode
        _uiState.update { it.copy(indicatorMode = next) }

        val conn = state.connectionState
        if (conn is ConnectionState.Connected && conn.transport == TransportMode.WIFI) {
            viewModelScope.launch {
                when (next) {
                    IndicatorMode.OFF -> {
                        wifiClient.setLeftIndicator(false)
                        wifiClient.setRightIndicator(false)
                        wifiClient.setHazard(false)
                        appendLog("/api/indicators -> OFF", delivered = true, note = "HTTP 200")
                    }
                    IndicatorMode.LEFT -> {
                        wifiClient.setLeftIndicator(true)
                        appendLog("/api/left?state=1", delivered = true, note = "HTTP 200")
                    }
                    IndicatorMode.RIGHT -> {
                        wifiClient.setRightIndicator(true)
                        appendLog("/api/right?state=1", delivered = true, note = "HTTP 200")
                    }
                    IndicatorMode.HAZARD -> {
                        wifiClient.setHazard(true)
                        appendLog("/api/hazard?state=1", delivered = true, note = "HTTP 200")
                    }
                }
            }
        } else {
            val cmd = when (next) {
                IndicatorMode.OFF -> state.config.cmdIndicatorOff
                IndicatorMode.LEFT -> state.config.cmdIndicatorLeft
                IndicatorMode.RIGHT -> state.config.cmdIndicatorRight
                IndicatorMode.HAZARD -> state.config.cmdIndicatorHazard
            }
            sendCommand(cmd)
        }
    }

    fun toggleHeadlight() {
        val state = _uiState.value
        val next = !state.isHeadlightOn
        _uiState.update { it.copy(isHeadlightOn = next) }

        val conn = state.connectionState
        if (conn is ConnectionState.Connected && conn.transport == TransportMode.WIFI) {
            viewModelScope.launch {
                val res = wifiClient.setHeadlight(next)
                res.fold(
                    onSuccess = {
                        appendLog("/api/headlight?state=${if (next) 1 else 0}", delivered = true, note = "HTTP 200")
                    },
                    onFailure = { err ->
                        appendLog("/api/headlight", delivered = false, note = err.message ?: "Failed")
                        showTransientMessage("Headlight failed: ${err.message}")
                    }
                )
            }
        } else {
            sendCommand(if (next) state.config.cmdHeadlightOn else state.config.cmdHeadlightOff)
        }
    }

    fun toggleParkingLight() {
        val state = _uiState.value
        val next = !state.isParkingLightOn
        _uiState.update { it.copy(isParkingLightOn = next) }

        val conn = state.connectionState
        if (conn is ConnectionState.Connected && conn.transport == TransportMode.WIFI) {
            viewModelScope.launch {
                val res = wifiClient.setParkingLight(next)
                res.fold(
                    onSuccess = {
                        appendLog("/api/parkingLight?state=${if (next) 1 else 0}", delivered = true, note = "HTTP 200")
                    },
                    onFailure = { err ->
                        appendLog("/api/parkingLight", delivered = false, note = err.message ?: "Failed")
                        showTransientMessage("Parking light failed: ${err.message}")
                    }
                )
            }
        } else {
            sendCommand(if (next) state.config.cmdParkingLightOn else state.config.cmdParkingLightOff)
        }
    }

    fun setHornPressed(pressed: Boolean) {
        val state = _uiState.value
        if (state.isHornPressed == pressed) return
        _uiState.update { it.copy(isHornPressed = pressed) }

        hornPulseJob?.cancel()
        hornPulseJob = null

        val conn = state.connectionState
        if (pressed) {
            if (conn is ConnectionState.Connected && conn.transport == TransportMode.WIFI) {
                // Sound horn immediately
                viewModelScope.launch {
                    wifiClient.triggerHorn()
                    appendLog("/api/horn?state=1", delivered = true, note = "Horn ON")
                }
                // If held longer than 1300ms, pulse again before the 1500ms ESP32 timeout
                hornPulseJob = viewModelScope.launch {
                    while (true) {
                        delay(1200L)
                        if (!_uiState.value.isHornPressed) break
                        wifiClient.triggerHorn()
                    }
                }
            } else {
                sendCommand(state.config.cmdHornOn)
            }
        } else {
            if (conn is ConnectionState.Connected && conn.transport != TransportMode.WIFI) {
                sendCommand(state.config.cmdHornOff)
            }
        }
    }

    fun onAppPaused() {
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
        showTransientMessage("Settings saved")
    }

    fun uploadSettingsToEsp32(ssid: String, wifiPass: String, loginPin: String) {
        val conn = _uiState.value.connectionState
        if (conn !is ConnectionState.Connected || conn.transport != TransportMode.WIFI) {
            showTransientMessage("Must be connected to CD70 WiFi to push settings")
            return
        }

        viewModelScope.launch {
            val res = wifiClient.updateSettingsOnEsp32(ssid, wifiPass, loginPin)
            res.fold(
                onSuccess = {
                    val updated = _uiState.value.config.copy(
                        wifiSsid = ssid,
                        wifiPassword = wifiPass,
                        dashboardPin = loginPin
                    )
                    saveConfig(updated)
                    showTransientMessage("Settings saved to ESP32. Bike is restarting Wi-Fi.")
                    disconnect()
                },
                onFailure = { err ->
                    showTransientMessage("Failed to save to ESP32: ${err.message}")
                }
            )
        }
    }

    fun resetConfigDefaults() {
        val defaults = Esp32Config()
        configStore.save(defaults)
        _uiState.update { it.copy(config = defaults) }
        showTransientMessage("Reset to CD70 defaults")
    }

    private fun handleBikeStatusUpdate(status: BikeStatusResponse) {
        _uiState.update { state ->
            val nextIndicator = when {
                status.hazard -> IndicatorMode.HAZARD
                status.left -> IndicatorMode.LEFT
                status.right -> IndicatorMode.RIGHT
                else -> IndicatorMode.OFF
            }
            state.copy(
                isPowerOn = status.power,
                isKillSwitchActive = status.killSwitch,
                isHeadlightOn = status.headlight,
                isParkingLightOn = status.parkingLight,
                indicatorMode = nextIndicator,
                isAuthenticated = true
            )
        }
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
                            detail = event.detail,
                            isAuthenticated = true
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
                            detail = event.detail,
                            isAuthenticated = event.isAuthenticated
                        ),
                        isAuthenticated = event.isAuthenticated
                    )
                }
                showTransientMessage("Connected to ${event.name}")
            }

            is WifiConnectionEvent.AuthRequired -> {
                _uiState.update {
                    it.copy(
                        isAuthenticated = false,
                        showPinLoginDialog = true
                    )
                }
            }

            is WifiConnectionEvent.Disconnected -> {
                _uiState.update {
                    it.copy(
                        isHornPressed = false,
                        isAuthenticated = false,
                        connectionState = ConnectionState.Disconnected
                    )
                }
                event.reason?.let(::showTransientMessage)
            }

            is WifiConnectionEvent.Error -> {
                _uiState.update {
                    it.copy(
                        isHornPressed = false,
                        isAuthenticated = false,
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
        hornPulseJob?.cancel()
        bluetoothClient.release()
        wifiClient.release()
        super.onCleared()
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 12
    }
}

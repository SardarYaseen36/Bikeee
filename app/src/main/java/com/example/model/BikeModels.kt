package com.example.model

enum class TransportMode {
    BLUETOOTH,
    WIFI
}

enum class IndicatorMode {
    OFF,
    LEFT,
    RIGHT,
    HAZARD
}

enum class WifiProtocol {
    HTTP_GET,
    TCP_SOCKET
}

enum class RadioStatus {
    READY,
    DISABLED,
    UNAVAILABLE,
    PERMISSION_REQUIRED
}

enum class BluetoothKind {
    LE,
    CLASSIC,
    DUAL,
    UNKNOWN
}

data class NearbyDevice(
    val id: String,
    val name: String,
    val subtitle: String,
    val transport: TransportMode,
    val rssiDbm: Int? = null,
    val isPaired: Boolean = false,
    val isCurrentWifi: Boolean = false,
    val isOpenWifi: Boolean = false,
    val bluetoothKind: BluetoothKind = BluetoothKind.UNKNOWN
) {
    val looksLikeEsp32: Boolean
        get() {
            val lower = name.lowercase()
            return lower.contains("cd70") ||
                lower.contains("smart_bike") ||
                lower.contains("esp32") ||
                lower.contains("esp") ||
                lower.contains("bike") ||
                lower.contains("moto") ||
                lower.contains("scooter")
        }

    val isCd70DefaultSsid: Boolean
        get() = name.equals("CD70_SMART_BIKE", ignoreCase = true)
}

data class BikeStatusResponse(
    val left: Boolean = false,
    val right: Boolean = false,
    val hazard: Boolean = false,
    val horn: Boolean = false,
    val headlight: Boolean = false,
    val parkingLight: Boolean = false,
    val killSwitch: Boolean = false,
    val power: Boolean = false
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(
        val deviceId: String,
        val deviceName: String,
        val transport: TransportMode
    ) : ConnectionState
    data class Connected(
        val deviceId: String,
        val deviceName: String,
        val transport: TransportMode,
        val detail: String,
        val isAuthenticated: Boolean = false
    ) : ConnectionState
    data class Error(
        val message: String,
        val deviceId: String? = null
    ) : ConnectionState
}

data class Esp32Config(
    val wifiSsid: String = DEFAULT_WIFI_SSID,
    val wifiPassword: String = DEFAULT_WIFI_PASSWORD,
    val dashboardPin: String = DEFAULT_DASHBOARD_PIN,
    val wifiIp: String = DEFAULT_WIFI_IP,
    val wifiPort: Int = DEFAULT_WIFI_PORT,
    val wifiProtocol: WifiProtocol = WifiProtocol.HTTP_GET,
    val httpPath: String = DEFAULT_HTTP_PATH,
    val bleServiceUuid: String = DEFAULT_BLE_SERVICE_UUID,
    val bleTxCharUuid: String = DEFAULT_BLE_TX_CHAR_UUID,
    val cmdPowerOn: String = "PWR:1",
    val cmdPowerOff: String = "PWR:0",
    val cmdKillSwitchOn: String = "KILL:1",
    val cmdKillSwitchOff: String = "KILL:0",
    val cmdIndicatorLeft: String = "IND:L",
    val cmdIndicatorRight: String = "IND:R",
    val cmdIndicatorHazard: String = "IND:H",
    val cmdIndicatorOff: String = "IND:0",
    val cmdHeadlightOn: String = "HL:1",
    val cmdHeadlightOff: String = "HL:0",
    val cmdParkingLightOn: String = "PARK:1",
    val cmdParkingLightOff: String = "PARK:0",
    val cmdHornOn: String = "HORN:1",
    val cmdHornOff: String = "HORN:0"
) {
    companion object {
        const val DEFAULT_WIFI_SSID = "CD70_SMART_BIKE"
        const val DEFAULT_WIFI_PASSWORD = "CD70Bike2026"
        const val DEFAULT_DASHBOARD_PIN = "123456"
        const val DEFAULT_WIFI_IP = "192.168.4.1"
        const val DEFAULT_WIFI_PORT = 80
        const val DEFAULT_HTTP_PATH = "/api/status"
        const val DEFAULT_BLE_SERVICE_UUID = "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
        const val DEFAULT_BLE_TX_CHAR_UUID = "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
        const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
    }
}

data class CommandLogEntry(
    val timestampLabel: String,
    val command: String,
    val delivered: Boolean,
    val note: String
)

data class BikeUiState(
    val selectedTransport: TransportMode = TransportMode.WIFI,
    val isScanning: Boolean = false,
    val bluetoothStatus: RadioStatus = RadioStatus.READY,
    val wifiStatus: RadioStatus = RadioStatus.READY,
    val bluetoothDevices: List<NearbyDevice> = emptyList(),
    val wifiDevices: List<NearbyDevice> = emptyList(),
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val isPowerOn: Boolean = false,
    val isKillSwitchActive: Boolean = false,
    val indicatorMode: IndicatorMode = IndicatorMode.OFF,
    val isHeadlightOn: Boolean = false,
    val isParkingLightOn: Boolean = false,
    val isHornPressed: Boolean = false,
    val isAuthenticated: Boolean = false,
    val config: Esp32Config = Esp32Config(),
    val commandLog: List<CommandLogEntry> = emptyList(),
    val transientMessage: String? = null,
    val showSettingsSheet: Boolean = false,
    val pendingWifiPasswordDevice: NearbyDevice? = null,
    val showDirectIpDialog: Boolean = false,
    val showPinLoginDialog: Boolean = false
) {
    val activeDevices: List<NearbyDevice>
        get() = when (selectedTransport) {
            TransportMode.BLUETOOTH -> bluetoothDevices
            TransportMode.WIFI -> wifiDevices
        }

    val activeRadioStatus: RadioStatus
        get() = when (selectedTransport) {
            TransportMode.BLUETOOTH -> bluetoothStatus
            TransportMode.WIFI -> wifiStatus
        }

    val isConnected: Boolean
        get() = connectionState is ConnectionState.Connected

    val isConnecting: Boolean
        get() = connectionState is ConnectionState.Connecting
}

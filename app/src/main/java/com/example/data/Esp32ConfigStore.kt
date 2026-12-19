package com.example.data

import android.content.Context
import com.example.model.Esp32Config
import com.example.model.WifiProtocol

class Esp32ConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): Esp32Config {
        val protocolName = prefs.getString(KEY_WIFI_PROTOCOL, WifiProtocol.HTTP_GET.name)
        val protocol = runCatching { WifiProtocol.valueOf(protocolName ?: WifiProtocol.HTTP_GET.name) }
            .getOrDefault(WifiProtocol.HTTP_GET)
        return Esp32Config(
            wifiSsid = prefs.getString(KEY_WIFI_SSID, Esp32Config.DEFAULT_WIFI_SSID)
                .orEmpty().ifBlank { Esp32Config.DEFAULT_WIFI_SSID },
            wifiPassword = prefs.getString(KEY_WIFI_PASS, Esp32Config.DEFAULT_WIFI_PASSWORD)
                .orEmpty().ifBlank { Esp32Config.DEFAULT_WIFI_PASSWORD },
            dashboardPin = prefs.getString(KEY_DASHBOARD_PIN, Esp32Config.DEFAULT_DASHBOARD_PIN)
                .orEmpty().ifBlank { Esp32Config.DEFAULT_DASHBOARD_PIN },
            wifiIp = prefs.getString(KEY_WIFI_IP, Esp32Config.DEFAULT_WIFI_IP)
                .orEmpty().ifBlank { Esp32Config.DEFAULT_WIFI_IP },
            wifiPort = prefs.getInt(KEY_WIFI_PORT, Esp32Config.DEFAULT_WIFI_PORT)
                .takeIf { it in 1..65535 } ?: Esp32Config.DEFAULT_WIFI_PORT,
            wifiProtocol = protocol,
            httpPath = prefs.getString(KEY_HTTP_PATH, Esp32Config.DEFAULT_HTTP_PATH)
                .orEmpty().ifBlank { Esp32Config.DEFAULT_HTTP_PATH },
            bleServiceUuid = prefs.getString(KEY_BLE_SERVICE, Esp32Config.DEFAULT_BLE_SERVICE_UUID)
                .orEmpty().ifBlank { Esp32Config.DEFAULT_BLE_SERVICE_UUID },
            bleTxCharUuid = prefs.getString(KEY_BLE_TX, Esp32Config.DEFAULT_BLE_TX_CHAR_UUID)
                .orEmpty().ifBlank { Esp32Config.DEFAULT_BLE_TX_CHAR_UUID },
            cmdPowerOn = prefs.getString(KEY_CMD_PWR_ON, "PWR:1").orEmpty().ifBlank { "PWR:1" },
            cmdPowerOff = prefs.getString(KEY_CMD_PWR_OFF, "PWR:0").orEmpty().ifBlank { "PWR:0" },
            cmdKillSwitchOn = prefs.getString(KEY_CMD_KILL_ON, "KILL:1").orEmpty().ifBlank { "KILL:1" },
            cmdKillSwitchOff = prefs.getString(KEY_CMD_KILL_OFF, "KILL:0").orEmpty().ifBlank { "KILL:0" },
            cmdIndicatorLeft = prefs.getString(KEY_CMD_IND_L, "IND:L").orEmpty().ifBlank { "IND:L" },
            cmdIndicatorRight = prefs.getString(KEY_CMD_IND_R, "IND:R").orEmpty().ifBlank { "IND:R" },
            cmdIndicatorHazard = prefs.getString(KEY_CMD_IND_H, "IND:H").orEmpty().ifBlank { "IND:H" },
            cmdIndicatorOff = prefs.getString(KEY_CMD_IND_0, "IND:0").orEmpty().ifBlank { "IND:0" },
            cmdHeadlightOn = prefs.getString(KEY_CMD_HL_ON, "HL:1").orEmpty().ifBlank { "HL:1" },
            cmdHeadlightOff = prefs.getString(KEY_CMD_HL_OFF, "HL:0").orEmpty().ifBlank { "HL:0" },
            cmdParkingLightOn = prefs.getString(KEY_CMD_PARK_ON, "PARK:1").orEmpty().ifBlank { "PARK:1" },
            cmdParkingLightOff = prefs.getString(KEY_CMD_PARK_OFF, "PARK:0").orEmpty().ifBlank { "PARK:0" },
            cmdHornOn = prefs.getString(KEY_CMD_HORN_ON, "HORN:1").orEmpty().ifBlank { "HORN:1" },
            cmdHornOff = prefs.getString(KEY_CMD_HORN_OFF, "HORN:0").orEmpty().ifBlank { "HORN:0" }
        )
    }

    fun save(config: Esp32Config) {
        prefs.edit()
            .putString(KEY_WIFI_SSID, config.wifiSsid.trim())
            .putString(KEY_WIFI_PASS, config.wifiPassword)
            .putString(KEY_DASHBOARD_PIN, config.dashboardPin.trim())
            .putString(KEY_WIFI_IP, config.wifiIp.trim())
            .putInt(KEY_WIFI_PORT, config.wifiPort)
            .putString(KEY_WIFI_PROTOCOL, config.wifiProtocol.name)
            .putString(KEY_HTTP_PATH, config.httpPath.trim())
            .putString(KEY_BLE_SERVICE, config.bleServiceUuid.trim())
            .putString(KEY_BLE_TX, config.bleTxCharUuid.trim())
            .putString(KEY_CMD_PWR_ON, config.cmdPowerOn.trim())
            .putString(KEY_CMD_PWR_OFF, config.cmdPowerOff.trim())
            .putString(KEY_CMD_KILL_ON, config.cmdKillSwitchOn.trim())
            .putString(KEY_CMD_KILL_OFF, config.cmdKillSwitchOff.trim())
            .putString(KEY_CMD_IND_L, config.cmdIndicatorLeft.trim())
            .putString(KEY_CMD_IND_R, config.cmdIndicatorRight.trim())
            .putString(KEY_CMD_IND_H, config.cmdIndicatorHazard.trim())
            .putString(KEY_CMD_IND_0, config.cmdIndicatorOff.trim())
            .putString(KEY_CMD_HL_ON, config.cmdHeadlightOn.trim())
            .putString(KEY_CMD_HL_OFF, config.cmdHeadlightOff.trim())
            .putString(KEY_CMD_PARK_ON, config.cmdParkingLightOn.trim())
            .putString(KEY_CMD_PARK_OFF, config.cmdParkingLightOff.trim())
            .putString(KEY_CMD_HORN_ON, config.cmdHornOn.trim())
            .putString(KEY_CMD_HORN_OFF, config.cmdHornOff.trim())
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "esp32_bike_config"
        private const val KEY_WIFI_SSID = "wifi_ssid"
        private const val KEY_WIFI_PASS = "wifi_password"
        private const val KEY_DASHBOARD_PIN = "dashboard_pin"
        private const val KEY_WIFI_IP = "wifi_ip"
        private const val KEY_WIFI_PORT = "wifi_port"
        private const val KEY_WIFI_PROTOCOL = "wifi_protocol"
        private const val KEY_HTTP_PATH = "http_path"
        private const val KEY_BLE_SERVICE = "ble_service_uuid"
        private const val KEY_BLE_TX = "ble_tx_uuid"
        private const val KEY_CMD_PWR_ON = "cmd_pwr_on"
        private const val KEY_CMD_PWR_OFF = "cmd_pwr_off"
        private const val KEY_CMD_KILL_ON = "cmd_kill_on"
        private const val KEY_CMD_KILL_OFF = "cmd_kill_off"
        private const val KEY_CMD_IND_L = "cmd_ind_l"
        private const val KEY_CMD_IND_R = "cmd_ind_r"
        private const val KEY_CMD_IND_H = "cmd_ind_h"
        private const val KEY_CMD_IND_0 = "cmd_ind_0"
        private const val KEY_CMD_HL_ON = "cmd_hl_on"
        private const val KEY_CMD_HL_OFF = "cmd_hl_off"
        private const val KEY_CMD_PARK_ON = "cmd_park_on"
        private const val KEY_CMD_PARK_OFF = "cmd_park_off"
        private const val KEY_CMD_HORN_ON = "cmd_horn_on"
        private const val KEY_CMD_HORN_OFF = "cmd_horn_off"
    }
}

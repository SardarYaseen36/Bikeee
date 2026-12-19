package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.BikeStatusResponse
import com.example.model.Esp32Config
import com.example.model.NearbyDevice
import com.example.model.RadioStatus
import com.example.model.TransportMode
import com.example.model.WifiProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

sealed interface WifiConnectionEvent {
    data class Connected(
        val id: String,
        val name: String,
        val detail: String,
        val isAuthenticated: Boolean
    ) : WifiConnectionEvent
    data class Disconnected(val id: String?, val reason: String?) : WifiConnectionEvent
    data class Error(val id: String?, val message: String) : WifiConnectionEvent
    data class AuthRequired(val id: String?) : WifiConnectionEvent
}

class WifiEsp32Client(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onConnectionEvent: (WifiConnectionEvent) -> Unit,
    private val onBikeStatusUpdate: (BikeStatusResponse) -> Unit
) {
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _devices = MutableStateFlow<List<NearbyDevice>>(emptyList())
    val devices: StateFlow<List<NearbyDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var boundNetwork: Network? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var tcpSocket: Socket? = null
    private var tcpOut: OutputStream? = null
    private var activeConfig: Esp32Config = Esp32Config()
    private var activeEndpointId: String? = null
    private var isReceiverRegistered = false
    private var scanTimeoutJob: Job? = null
    private var statusPollingJob: Job? = null

    // Cookie session authentication for CD70 Smart Bike ("bikeAuth=CD70OK")
    private var authCookie: String? = "bikeAuth=CD70OK"

    private val baseOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(3500, TimeUnit.MILLISECONDS)
        .writeTimeout(3500, TimeUnit.MILLISECONDS)
        .build()

    private val wifiScanReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                refreshScanResults()
                scanTimeoutJob?.cancel()
                _isScanning.value = false
            }
        }
    }

    fun getRadioStatus(): RadioStatus {
        val wm = wifiManager ?: return RadioStatus.UNAVAILABLE
        if (!hasRequiredPermissions()) return RadioStatus.PERMISSION_REQUIRED
        return if (wm.isWifiEnabled) RadioStatus.READY else RadioStatus.DISABLED
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.NEARBY_WIFI_DEVICES,
                Manifest.permission.ACCESS_FINE_LOCATION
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

    fun startScan() {
        val wm = wifiManager ?: return
        if (!hasRequiredPermissions() || !wm.isWifiEnabled) return

        registerReceiverIfNeeded()
        _isScanning.value = true
        refreshScanResults()

        try {
            @Suppress("DEPRECATION")
            wm.startScan()
        } catch (e: Exception) {
            Log.w(TAG, "WiFi startScan error", e)
        }

        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(SCAN_TIMEOUT_MS)
            refreshScanResults()
            _isScanning.value = false
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshScanResults() {
        val wm = wifiManager ?: return
        if (!hasRequiredPermissions()) return

        val currentSsid = getCurrentSsid(wm)
        val rawResults: List<ScanResult> = try {
            wm.scanResults.orEmpty()
        } catch (e: SecurityException) {
            emptyList()
        }

        val deduped = LinkedHashMap<String, NearbyDevice>()

        if (!currentSsid.isNullOrBlank()) {
            val isCd70 = currentSsid.equals(Esp32Config.DEFAULT_WIFI_SSID, ignoreCase = true)
            deduped[currentSsid] = NearbyDevice(
                id = "wifi:$currentSsid",
                name = currentSsid,
                subtitle = if (isCd70) "CD70 Smart Bike • Current WiFi" else "Current WiFi",
                transport = TransportMode.WIFI,
                isCurrentWifi = true,
                isOpenWifi = false
            )
        }

        rawResults.forEach { result ->
            val ssid = extractSsid(result)
            if (ssid.isBlank()) return@forEach
            val existing = deduped[ssid]
            if (existing != null && existing.rssiDbm != null && existing.rssiDbm >= result.level) {
                return@forEach
            }
            val isOpen = isOpenSecurity(result.capabilities.orEmpty())
            val isCurrent = ssid == currentSsid
            val isCd70 = ssid.equals(Esp32Config.DEFAULT_WIFI_SSID, ignoreCase = true)
            val subtitleParts = mutableListOf<String>()
            when {
                isCurrent -> subtitleParts.add(if (isCd70) "CD70 Bike • Connected" else "Current WiFi")
                isCd70 -> subtitleParts.add("CD70 Smart Bike • WiFi")
                isOpen -> subtitleParts.add("WiFi • Open")
                else -> subtitleParts.add("WiFi")
            }
            subtitleParts.add("${result.level} dBm")

            deduped[ssid] = NearbyDevice(
                id = "wifi:$ssid",
                name = ssid,
                subtitle = subtitleParts.joinToString(" • "),
                transport = TransportMode.WIFI,
                rssiDbm = result.level,
                isCurrentWifi = isCurrent,
                isOpenWifi = isOpen
            )
        }

        val sorted = deduped.values.sortedWith(
            compareByDescending<NearbyDevice> { it.isCd70DefaultSsid }
                .thenByDescending { it.looksLikeEsp32 }
                .thenByDescending { it.isCurrentWifi }
                .thenByDescending { it.rssiDbm ?: -200 }
                .thenBy { it.name.lowercase() }
        )
        _devices.value = sorted
    }

    fun connectDirectIp(config: Esp32Config) {
        activeConfig = config
        disconnect(notify = false)
        activeEndpointId = "ip:${config.wifiIp}:${config.wifiPort}"

        scope.launch(Dispatchers.IO) {
            when (config.wifiProtocol) {
                WifiProtocol.TCP_SOCKET -> {
                    val result = openTcpSocket(config.wifiIp, config.wifiPort, network = null)
                    withContext(Dispatchers.Main) {
                        result.fold(
                            onSuccess = {
                                onConnectionEvent(
                                    WifiConnectionEvent.Connected(
                                        id = activeEndpointId.orEmpty(),
                                        name = config.wifiIp,
                                        detail = "TCP • ${config.wifiIp}:${config.wifiPort}",
                                        isAuthenticated = true
                                    )
                                )
                            },
                            onFailure = { err ->
                                activeEndpointId = null
                                onConnectionEvent(
                                    WifiConnectionEvent.Error(
                                        null,
                                        err.message ?: "Could not reach ${config.wifiIp}:${config.wifiPort}"
                                    )
                                )
                            }
                        )
                    }
                }

                WifiProtocol.HTTP_GET -> {
                    // Test connection & authenticate via PIN if needed
                    val authResult = loginPin(config.dashboardPin, config)
                    withContext(Dispatchers.Main) {
                        authResult.fold(
                            onSuccess = {
                                onConnectionEvent(
                                    WifiConnectionEvent.Connected(
                                        id = activeEndpointId.orEmpty(),
                                        name = config.wifiSsid.ifBlank { config.wifiIp },
                                        detail = "HTTP • ${config.wifiIp}:${config.wifiPort}",
                                        isAuthenticated = true
                                    )
                                )
                                startStatusPolling()
                            },
                            onFailure = { err ->
                                if (err.message?.contains("PIN") == true || err.message?.contains("401") == true) {
                                    onConnectionEvent(
                                        WifiConnectionEvent.Connected(
                                            id = activeEndpointId.orEmpty(),
                                            name = config.wifiSsid.ifBlank { config.wifiIp },
                                            detail = "PIN Required • ${config.wifiIp}",
                                            isAuthenticated = false
                                        )
                                    )
                                    onConnectionEvent(WifiConnectionEvent.AuthRequired(activeEndpointId))
                                } else {
                                    activeEndpointId = null
                                    onConnectionEvent(
                                        WifiConnectionEvent.Error(
                                            null,
                                            "Cannot reach CD70 ESP32 at ${config.wifiIp}:${config.wifiPort}"
                                        )
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    fun connectToWifiDevice(device: NearbyDevice, password: String, config: Esp32Config) {
        activeConfig = config
        disconnect(notify = false)

        // If already on this WiFi network, directly link to ESP32 IP:port
        if (device.isCurrentWifi) {
            connectDirectIp(config)
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onConnectionEvent(
                WifiConnectionEvent.Error(
                    device.id,
                    "Join ${device.name} in Android WiFi settings, then tap Direct IP."
                )
            )
            return
        }

        val cm = connectivityManager ?: run {
            onConnectionEvent(WifiConnectionEvent.Error(device.id, "Connectivity service unavailable"))
            return
        }

        val effectivePassword = if (password.isNotBlank()) {
            password
        } else if (device.isCd70DefaultSsid) {
            config.wifiPassword.ifBlank { Esp32Config.DEFAULT_WIFI_PASSWORD }
        } else {
            ""
        }

        val specifierBuilder = WifiNetworkSpecifier.Builder().setSsid(device.name)
        if (!device.isOpenWifi && effectivePassword.isNotBlank()) {
            specifierBuilder.setWpa2Passphrase(effectivePassword)
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .setNetworkSpecifier(specifierBuilder.build())
            .build()

        activeEndpointId = device.id
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                boundNetwork = network
                scope.launch(Dispatchers.IO) {
                    val authResult = loginPin(config.dashboardPin, config)
                    withContext(Dispatchers.Main) {
                        authResult.fold(
                            onSuccess = {
                                onConnectionEvent(
                                    WifiConnectionEvent.Connected(
                                        id = device.id,
                                        name = device.name,
                                        detail = "HTTP • ${config.wifiIp}",
                                        isAuthenticated = true
                                    )
                                )
                                startStatusPolling()
                            },
                            onFailure = {
                                onConnectionEvent(
                                    WifiConnectionEvent.Connected(
                                        id = device.id,
                                        name = device.name,
                                        detail = "PIN Required • ${config.wifiIp}",
                                        isAuthenticated = false
                                    )
                                )
                                onConnectionEvent(WifiConnectionEvent.AuthRequired(device.id))
                            }
                        )
                    }
                }
            }

            override fun onUnavailable() {
                cleanupNetworkCallback()
                activeEndpointId = null
                scope.launch(Dispatchers.Main) {
                    onConnectionEvent(
                        WifiConnectionEvent.Error(
                            device.id,
                            "Could not join ${device.name}. Check password or range."
                        )
                    )
                }
            }

            override fun onLost(network: Network) {
                if (boundNetwork == network) {
                    disconnect(notify = true)
                }
            }
        }

        networkCallback = callback
        try {
            cm.requestNetwork(request, callback, 15_000)
        } catch (e: SecurityException) {
            cleanupNetworkCallback()
            activeEndpointId = null
            onConnectionEvent(
                WifiConnectionEvent.Error(device.id, "WiFi connection permission denied")
            )
        }
    }

    // ---------------- ESP32 CD70 API CALLS ----------------

    suspend fun loginPin(pin: String, config: Esp32Config = activeConfig): Result<Unit> = withContext(Dispatchers.IO) {
        val url = "http://${config.wifiIp}:${config.wifiPort}/login"
        val client = getHttpClient()

        val formBody = FormBody.Builder()
            .add("pin", pin.trim())
            .build()

        val request = Request.Builder()
            .url(url)
            .post(formBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val code = response.code
                // Successful login redirects to / with 303 or responds with Set-Cookie: bikeAuth=CD70OK
                if (code == 303 || code == 200 || code == 302) {
                    val cookie = response.header("Set-Cookie") ?: "bikeAuth=CD70OK"
                    authCookie = cookie.split(";").firstOrNull() ?: "bikeAuth=CD70OK"
                    Result.success(Unit)
                } else if (code == 401) {
                    Result.failure(IllegalStateException("Incorrect PIN ($pin)"))
                } else {
                    Result.failure(IOException("Login failed with HTTP $code"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchStatus(): Result<BikeStatusResponse> = withContext(Dispatchers.IO) {
        val config = activeConfig
        val url = "http://${config.wifiIp}:${config.wifiPort}/api/status"
        val client = getHttpClient()

        val reqBuilder = Request.Builder().url(url).get()
        authCookie?.let { reqBuilder.addHeader("Cookie", it) }

        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    // Try auto login once with configured PIN
                    val reauth = loginPin(config.dashboardPin, config)
                    if (reauth.isSuccess) {
                        return@withContext fetchStatus()
                    }
                    withContext(Dispatchers.Main) {
                        onConnectionEvent(WifiConnectionEvent.AuthRequired(activeEndpointId))
                    }
                    return@withContext Result.failure(IllegalStateException("Login required (401)"))
                }

                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("Status error: HTTP ${resp.code}"))
                }

                val body = resp.body?.string().orEmpty()
                val parsed = parseStatusJson(body)
                withContext(Dispatchers.Main) {
                    onBikeStatusUpdate(parsed)
                }
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setPower(state: Boolean): Result<BikeStatusResponse> =
        callControlEndpoint("/api/power", state)

    suspend fun setKillSwitch(state: Boolean): Result<BikeStatusResponse> =
        callControlEndpoint("/api/killSwitch", state)

    suspend fun setLeftIndicator(state: Boolean): Result<BikeStatusResponse> =
        callControlEndpoint("/api/left", state)

    suspend fun setRightIndicator(state: Boolean): Result<BikeStatusResponse> =
        callControlEndpoint("/api/right", state)

    suspend fun setHazard(state: Boolean): Result<BikeStatusResponse> =
        callControlEndpoint("/api/hazard", state)

    suspend fun setHeadlight(state: Boolean): Result<BikeStatusResponse> =
        callControlEndpoint("/api/headlight", state)

    suspend fun setParkingLight(state: Boolean): Result<BikeStatusResponse> =
        callControlEndpoint("/api/parkingLight", state)

    suspend fun triggerHorn(): Result<BikeStatusResponse> = withContext(Dispatchers.IO) {
        val config = activeConfig
        val url = "http://${config.wifiIp}:${config.wifiPort}/api/horn?state=1"
        val client = getHttpClient()

        val reqBuilder = Request.Builder().url(url).get()
        authCookie?.let { reqBuilder.addHeader("Cookie", it) }

        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    loginPin(config.dashboardPin, config)
                    return@withContext triggerHorn()
                }
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("Horn error HTTP ${resp.code}"))
                }
                val body = resp.body?.string().orEmpty()
                val status = parseStatusJson(body)
                withContext(Dispatchers.Main) {
                    onBikeStatusUpdate(status)
                }
                Result.success(status)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateSettingsOnEsp32(ssid: String, wifiPass: String, loginPin: String): Result<Unit> = withContext(Dispatchers.IO) {
        val config = activeConfig
        val url = "http://${config.wifiIp}:${config.wifiPort}/api/settings"
        val client = getHttpClient()

        val formBody = FormBody.Builder()
            .add("ssid", ssid.trim())
            .add("wifiPass", wifiPass)
            .add("loginPIN", loginPin.trim())
            .build()

        val reqBuilder = Request.Builder().url(url).post(formBody)
        authCookie?.let { reqBuilder.addHeader("Cookie", it) }

        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    loginPin(config.dashboardPin, config)
                    return@withContext updateSettingsOnEsp32(ssid, wifiPass, loginPin)
                }
                if (resp.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("Settings failed HTTP ${resp.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun callControlEndpoint(path: String, state: Boolean): Result<BikeStatusResponse> = withContext(Dispatchers.IO) {
        val config = activeConfig
        val stateParam = if (state) "1" else "0"
        val url = "http://${config.wifiIp}:${config.wifiPort}$path?state=$stateParam"
        val client = getHttpClient()

        val reqBuilder = Request.Builder().url(url).get()
        authCookie?.let { reqBuilder.addHeader("Cookie", it) }

        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    val relogin = loginPin(config.dashboardPin, config)
                    if (relogin.isSuccess) {
                        return@withContext callControlEndpoint(path, state)
                    }
                    withContext(Dispatchers.Main) {
                        onConnectionEvent(WifiConnectionEvent.AuthRequired(activeEndpointId))
                    }
                    return@withContext Result.failure(IllegalStateException("Login required (401)"))
                }

                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP ${resp.code} on $path"))
                }

                val body = resp.body?.string().orEmpty()
                val parsed = parseStatusJson(body)
                withContext(Dispatchers.Main) {
                    onBikeStatusUpdate(parsed)
                }
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseStatusJson(raw: String): BikeStatusResponse = runCatching {
        val obj = JSONObject(raw)
        BikeStatusResponse(
            left = obj.optBoolean("left", false),
            right = obj.optBoolean("right", false),
            hazard = obj.optBoolean("hazard", false),
            horn = obj.optBoolean("horn", false),
            headlight = obj.optBoolean("headlight", false),
            parkingLight = obj.optBoolean("parkingLight", obj.optBoolean("parking", false)),
            killSwitch = obj.optBoolean("killSwitch", false),
            power = obj.optBoolean("power", false)
        )
    }.getOrDefault(BikeStatusResponse())

    private fun startStatusPolling() {
        statusPollingJob?.cancel()
        statusPollingJob = scope.launch(Dispatchers.IO) {
            while (isActive && activeEndpointId != null) {
                delay(1500L)
                try {
                    fetchStatus()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun getHttpClient(): OkHttpClient {
        return boundNetwork?.let { network ->
            baseOkHttpClient.newBuilder().socketFactory(network.socketFactory).build()
        } ?: baseOkHttpClient
    }

    suspend fun sendCommand(command: String): Result<Unit> = withContext(Dispatchers.IO) {
        val config = activeConfig
        when (config.wifiProtocol) {
            WifiProtocol.HTTP_GET -> {
                // If it's a standard CD70 command, map to REST endpoint
                when (command) {
                    config.cmdPowerOn -> setPower(true).map { }
                    config.cmdPowerOff -> setPower(false).map { }
                    config.cmdKillSwitchOn -> setKillSwitch(true).map { }
                    config.cmdKillSwitchOff -> setKillSwitch(false).map { }
                    config.cmdIndicatorLeft -> setLeftIndicator(true).map { }
                    config.cmdIndicatorRight -> setRightIndicator(true).map { }
                    config.cmdIndicatorHazard -> setHazard(true).map { }
                    config.cmdIndicatorOff -> {
                        setLeftIndicator(false)
                        setRightIndicator(false)
                        setHazard(false).map { }
                    }
                    config.cmdHeadlightOn -> setHeadlight(true).map { }
                    config.cmdHeadlightOff -> setHeadlight(false).map { }
                    config.cmdParkingLightOn -> setParkingLight(true).map { }
                    config.cmdParkingLightOff -> setParkingLight(false).map { }
                    config.cmdHornOn -> triggerHorn().map { }
                    config.cmdHornOff -> Result.success(Unit)
                    else -> fetchStatus().map { }
                }
            }
            WifiProtocol.TCP_SOCKET -> sendTcpCommand(command, config)
        }
    }

    private fun sendTcpCommand(command: String, config: Esp32Config): Result<Unit> {
        if (tcpOut == null || tcpSocket?.isConnected != true) {
            val openResult = openTcpSocket(config.wifiIp, config.wifiPort, boundNetwork)
            if (openResult.isFailure) {
                return openResult
            }
        }
        return try {
            val out = tcpOut ?: return Result.failure(IOException("TCP stream closed"))
            out.write("$command\n".toByteArray(Charsets.UTF_8))
            out.flush()
            Result.success(Unit)
        } catch (e: IOException) {
            closeTcp()
            Result.failure(e)
        }
    }

    private fun openTcpSocket(ip: String, port: Int, network: Network?): Result<Unit> {
        closeTcp()
        return try {
            val socket = network?.socketFactory?.createSocket() ?: Socket()
            socket.connect(InetSocketAddress(ip, port), 2500)
            tcpSocket = socket
            tcpOut = socket.getOutputStream()
            Result.success(Unit)
        } catch (e: Exception) {
            closeTcp()
            Result.failure(e)
        }
    }

    fun disconnect(notify: Boolean = true) {
        statusPollingJob?.cancel()
        statusPollingJob = null
        val had = activeEndpointId != null || tcpSocket != null || networkCallback != null
        activeEndpointId = null
        closeTcp()
        cleanupNetworkCallback()
        if (notify && had) {
            onConnectionEvent(WifiConnectionEvent.Disconnected(null, null))
        }
    }

    fun release() {
        scanTimeoutJob?.cancel()
        disconnect(notify = false)
        unregisterReceiverIfNeeded()
    }

    private fun closeTcp() {
        try {
            tcpOut?.close()
        } catch (_: Exception) {
        }
        tcpOut = null
        try {
            tcpSocket?.close()
        } catch (_: Exception) {
        }
        tcpSocket = null
    }

    private fun cleanupNetworkCallback() {
        val cb = networkCallback
        networkCallback = null
        boundNetwork = null
        if (cb != null) {
            try {
                connectivityManager?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getCurrentSsid(wm: WifiManager): String? {
        return try {
            @Suppress("DEPRECATION")
            val info = wm.connectionInfo ?: return null
            val raw = info.ssid?.removePrefix("\"")?.removeSuffix("\"")
            if (raw.isNullOrBlank() || raw == "<unknown ssid>") null else raw
        } catch (_: Exception) {
            null
        }
    }

    private fun extractSsid(result: ScanResult): String {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.wifiSsid?.toString()
        } else {
            @Suppress("DEPRECATION")
            result.SSID
        }
        return raw.orEmpty().removePrefix("\"").removeSuffix("\"").trim()
    }

    private fun isOpenSecurity(capabilities: String): Boolean {
        val upper = capabilities.uppercase()
        return !upper.contains("WPA") && !upper.contains("WEP") && !upper.contains("EAP")
    }

    private fun registerReceiverIfNeeded() {
        if (isReceiverRegistered) return
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        ContextCompat.registerReceiver(
            context,
            wifiScanReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isReceiverRegistered = true
    }

    private fun unregisterReceiverIfNeeded() {
        if (!isReceiverRegistered) return
        try {
            context.unregisterReceiver(wifiScanReceiver)
        } catch (_: Exception) {
        }
        isReceiverRegistered = false
    }

    companion object {
        private const val TAG = "WifiEsp32Client"
        private const val SCAN_TIMEOUT_MS = 6_000L
    }
}

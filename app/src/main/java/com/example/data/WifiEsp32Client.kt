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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed interface WifiConnectionEvent {
    data class Connected(val id: String, val name: String, val detail: String) : WifiConnectionEvent
    data class Disconnected(val id: String?, val reason: String?) : WifiConnectionEvent
    data class Error(val id: String?, val message: String) : WifiConnectionEvent
}

class WifiEsp32Client(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onConnectionEvent: (WifiConnectionEvent) -> Unit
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

    private val baseOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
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
            deduped[currentSsid] = NearbyDevice(
                id = "wifi:$currentSsid",
                name = currentSsid,
                subtitle = "Current WiFi",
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
            val subtitleParts = mutableListOf<String>()
            when {
                isCurrent -> subtitleParts.add("Current WiFi")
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
            compareByDescending<NearbyDevice> { it.looksLikeEsp32 }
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
                                        detail = "TCP • ${config.wifiIp}:${config.wifiPort}"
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
                    val reachable = checkTcpReachable(config.wifiIp, config.wifiPort, network = null)
                    withContext(Dispatchers.Main) {
                        if (reachable) {
                            onConnectionEvent(
                                WifiConnectionEvent.Connected(
                                    id = activeEndpointId.orEmpty(),
                                    name = config.wifiIp,
                                    detail = "HTTP • ${config.wifiIp}:${config.wifiPort}"
                                )
                            )
                        } else {
                            activeEndpointId = null
                            onConnectionEvent(
                                WifiConnectionEvent.Error(
                                    null,
                                    "Cannot reach ESP32 at ${config.wifiIp}:${config.wifiPort}"
                                )
                            )
                        }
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

        val specifierBuilder = WifiNetworkSpecifier.Builder().setSsid(device.name)
        if (!device.isOpenWifi && password.isNotBlank()) {
            specifierBuilder.setWpa2Passphrase(password)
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
                    val detail = when (config.wifiProtocol) {
                        WifiProtocol.HTTP_GET -> "HTTP • ${config.wifiIp}:${config.wifiPort}"
                        WifiProtocol.TCP_SOCKET -> {
                            openTcpSocket(config.wifiIp, config.wifiPort, network)
                            "TCP • ${config.wifiIp}:${config.wifiPort}"
                        }
                    }
                    withContext(Dispatchers.Main) {
                        onConnectionEvent(
                            WifiConnectionEvent.Connected(
                                id = device.id,
                                name = device.name,
                                detail = detail
                            )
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

    suspend fun sendCommand(command: String): Result<Unit> = withContext(Dispatchers.IO) {
        val config = activeConfig
        when (config.wifiProtocol) {
            WifiProtocol.HTTP_GET -> sendHttpCommand(command, config)
            WifiProtocol.TCP_SOCKET -> sendTcpCommand(command, config)
        }
    }

    private fun sendHttpCommand(command: String, config: Esp32Config): Result<Unit> {
        val encoded = URLEncoder.encode(command, Charsets.UTF_8.name())
        val path = if (config.httpPath.startsWith("/")) config.httpPath else "/${config.httpPath}"
        val url = "http://${config.wifiIp}:${config.wifiPort}$path?v=$encoded"
        val client = boundNetwork?.let { network ->
            baseOkHttpClient.newBuilder().socketFactory(network.socketFactory).build()
        } ?: baseOkHttpClient

        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("HTTP ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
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

    private fun checkTcpReachable(ip: String, port: Int, network: Network?): Boolean {
        return try {
            val socket = network?.socketFactory?.createSocket() ?: Socket()
            socket.use {
                it.connect(InetSocketAddress(ip, port), 2000)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun disconnect(notify: Boolean = true) {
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

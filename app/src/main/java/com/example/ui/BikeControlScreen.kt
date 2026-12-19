package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BikeUiState
import com.example.model.ConnectionState
import com.example.model.Esp32Config
import com.example.model.IndicatorMode
import com.example.model.NearbyDevice
import com.example.model.TransportMode
import com.example.ui.components.DirectIpDialog
import com.example.ui.components.Esp32SettingsSheet
import com.example.ui.components.HeadlightControlCard
import com.example.ui.components.HornHoldButton
import com.example.ui.components.IndicatorControlRow
import com.example.ui.components.KillSwitchControlCard
import com.example.ui.components.NearbyDevicesBox
import com.example.ui.components.ParkingLightControlCard
import com.example.ui.components.PinLoginDialog
import com.example.ui.components.PowerControlCard
import com.example.ui.components.WifiPasswordDialog
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BikeControlScreen(
    uiState: BikeUiState,
    onSelectTransport: (TransportMode) -> Unit,
    onScanClick: () -> Unit,
    onDeviceAction: (NearbyDevice) -> Unit,
    onGrantPermission: () -> Unit,
    onEnableRadio: () -> Unit,
    onTogglePower: (Boolean) -> Unit,
    onToggleKillSwitch: () -> Unit,
    onToggleIndicator: (IndicatorMode) -> Unit,
    onToggleHeadlight: () -> Unit,
    onToggleParkingLight: () -> Unit,
    onHornPressedChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onSaveConfig: (Esp32Config) -> Unit,
    onPushSettingsToEsp32: (String, String, String) -> Unit,
    onResetConfigDefaults: () -> Unit,
    onSubmitWifiPassword: (NearbyDevice, String) -> Unit,
    onDismissWifiPassword: () -> Unit,
    onOpenDirectIp: () -> Unit,
    onDismissDirectIp: () -> Unit,
    onConnectDirectIp: (String, Int) -> Unit,
    onSubmitPin: (String) -> Unit,
    onDismissPinDialog: () -> Unit,
    onPromptPin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glowColor = when {
        uiState.isPowerOn -> TealPrimary.copy(alpha = 0.085f)
        uiState.isConnected -> TealPrimary.copy(alpha = 0.055f)
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .drawBehind {
                if (glowColor != Color.Transparent) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.85f),
                            radius = size.maxDimension * 0.6f
                        )
                    )
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ConnectionStatusLine(
                        connectionState = uiState.connectionState,
                        onPromptPin = onPromptPin
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Box containing nearby Bluetooth / WiFi devices
            NearbyDevicesBox(
                selectedTransport = uiState.selectedTransport,
                isScanning = uiState.isScanning,
                radioStatus = uiState.activeRadioStatus,
                devices = uiState.activeDevices,
                connectionState = uiState.connectionState,
                config = uiState.config,
                onSelectTransport = onSelectTransport,
                onScanClick = onScanClick,
                onDeviceAction = onDeviceAction,
                onGrantPermission = onGrantPermission,
                onEnableRadio = onEnableRadio,
                onOpenDirectIp = onOpenDirectIp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Power ON/OFF Switch Card (BIKE_RELAY_2 GPIO 19)
            PowerControlCard(
                isPowerOn = uiState.isPowerOn,
                onToggle = onTogglePower
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Kill Switch Card (BIKE_RELAY_1 GPIO 18)
            KillSwitchControlCard(
                isKillSwitchActive = uiState.isKillSwitchActive,
                onToggle = onToggleKillSwitch
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Left | Hazard | Right indicator switches (RELAY_LEFT GPIO 25, RELAY_RIGHT GPIO 26)
            IndicatorControlRow(
                isPowerOn = uiState.isPowerOn,
                indicatorMode = uiState.indicatorMode,
                onSelectIndicator = onToggleIndicator
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Headlight switch row (RELAY_HEADLIGHT GPIO 33)
            HeadlightControlCard(
                isPowerOn = uiState.isPowerOn,
                isHeadlightOn = uiState.isHeadlightOn,
                onToggle = onToggleHeadlight
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Parking Light switch card
            ParkingLightControlCard(
                isParkingLightOn = uiState.isParkingLightOn,
                onToggle = onToggleParkingLight
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Hold-to-use Horn button (RELAY_HORN GPIO 27)
            HornHoldButton(
                isPowerOn = uiState.isPowerOn,
                isHornPressed = uiState.isHornPressed,
                onHornPressedChange = onHornPressedChange
            )

            // Transient subtle status toast pill
            Spacer(modifier = Modifier.height(12.dp))
            AnimatedVisibility(
                visible = uiState.transientMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SlateSurfaceElevated
                ) {
                    Text(
                        text = uiState.transientMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TealPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // Dialogs & Settings Sheet
    uiState.pendingWifiPasswordDevice?.let { device ->
        WifiPasswordDialog(
            device = device,
            onDismiss = onDismissWifiPassword,
            onConnect = { password -> onSubmitWifiPassword(device, password) }
        )
    }

    if (uiState.showPinLoginDialog) {
        PinLoginDialog(
            initialPin = uiState.config.dashboardPin,
            onDismiss = onDismissPinDialog,
            onLogin = onSubmitPin
        )
    }

    if (uiState.showDirectIpDialog) {
        DirectIpDialog(
            initialIp = uiState.config.wifiIp,
            initialPort = uiState.config.wifiPort,
            onDismiss = onDismissDirectIp,
            onConnect = onConnectDirectIp
        )
    }

    if (uiState.showSettingsSheet) {
        Esp32SettingsSheet(
            config = uiState.config,
            commandLog = uiState.commandLog,
            onSave = onSaveConfig,
            onPushToEsp32 = onPushSettingsToEsp32,
            onResetDefaults = onResetConfigDefaults,
            onDismiss = onCloseSettings
        )
    }
}

@Composable
private fun ConnectionStatusLine(
    connectionState: ConnectionState,
    onPromptPin: () -> Unit
) {
    val dotColor: Color?
    val statusText: String
    val textColor: Color
    val isNeedsPin = connectionState is ConnectionState.Connected && !connectionState.isAuthenticated

    when (connectionState) {
        ConnectionState.Disconnected -> {
            dotColor = TextDisabled
            statusText = stringResource(R.string.status_not_connected)
            textColor = TextSecondary
        }

        is ConnectionState.Connecting -> {
            dotColor = TealPrimary.copy(alpha = 0.7f)
            statusText = stringResource(R.string.status_connecting, connectionState.deviceName)
            textColor = TealPrimary
        }

        is ConnectionState.Connected -> {
            if (!connectionState.isAuthenticated) {
                dotColor = DangerCoral
                statusText = "PIN Required • Tap to unlock"
                textColor = DangerCoral
            } else {
                dotColor = TealPrimary
                statusText = stringResource(
                    R.string.status_connected_via,
                    connectionState.deviceName,
                    connectionState.detail
                )
                textColor = TealPrimary
            }
        }

        is ConnectionState.Error -> {
            dotColor = DangerCoral
            statusText = connectionState.message
            textColor = DangerCoral
        }
    }

    Row(
        modifier = if (isNeedsPin) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onPromptPin) else Modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        if (isNeedsPin) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = DangerCoral,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyLarge,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

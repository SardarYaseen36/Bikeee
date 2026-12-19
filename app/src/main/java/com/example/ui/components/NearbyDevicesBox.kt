package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionState
import com.example.model.Esp32Config
import com.example.model.NearbyDevice
import com.example.model.RadioStatus
import com.example.model.TransportMode
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun NearbyDevicesBox(
    selectedTransport: TransportMode,
    isScanning: Boolean,
    radioStatus: RadioStatus,
    devices: List<NearbyDevice>,
    connectionState: ConnectionState,
    config: Esp32Config,
    onSelectTransport: (TransportMode) -> Unit,
    onScanClick: () -> Unit,
    onDeviceAction: (NearbyDevice) -> Unit,
    onGrantPermission: () -> Unit,
    onEnableRadio: () -> Unit,
    onOpenDirectIp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("nearby_devices_box"),
        shape = RoundedCornerShape(24.dp),
        color = SlateSurface,
        border = BorderStroke(1.5.dp, HairlineBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Top segmented controls: Bluetooth | WiFi | Scan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportPillButton(
                    label = stringResource(R.string.tab_bluetooth),
                    selected = selectedTransport == TransportMode.BLUETOOTH,
                    onClick = { onSelectTransport(TransportMode.BLUETOOTH) },
                    modifier = Modifier
                        .weight(1.15f)
                        .testTag("tab_bluetooth")
                )
                TransportPillButton(
                    label = stringResource(R.string.tab_wifi),
                    selected = selectedTransport == TransportMode.WIFI,
                    onClick = { onSelectTransport(TransportMode.WIFI) },
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("tab_wifi")
                )
                ScanPillButton(
                    isScanning = isScanning,
                    onClick = onScanClick,
                    modifier = Modifier
                        .weight(0.92f)
                        .testTag("scan_devices_button")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Device rows or honest radio/permission/empty state
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 228.dp)
            ) {
                when {
                    devices.isNotEmpty() -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(
                                items = devices,
                                key = { _, item -> item.id }
                            ) { index, device ->
                                NearbyDeviceRow(
                                    device = device,
                                    connectionState = connectionState,
                                    onActionClick = { onDeviceAction(device) }
                                )
                                if (index < devices.lastIndex) {
                                    HorizontalDivider(
                                        color = HairlineDivider,
                                        thickness = 1.dp
                                    )
                                }
                            }
                        }
                    }

                    radioStatus == RadioStatus.PERMISSION_REQUIRED -> {
                        val isBt = selectedTransport == TransportMode.BLUETOOTH
                        DeviceBoxStatusState(
                            icon = if (isBt) Icons.Rounded.Lock else Icons.Rounded.WifiFind,
                            title = stringResource(
                                if (isBt) R.string.permission_bt_title else R.string.permission_wifi_title
                            ),
                            subtitle = stringResource(
                                if (isBt) R.string.permission_bt_subtitle else R.string.permission_wifi_subtitle
                            ),
                            actionLabel = stringResource(R.string.action_grant_permission),
                            onAction = onGrantPermission,
                            actionTestTag = "grant_permission_button"
                        )
                    }

                    radioStatus == RadioStatus.DISABLED -> {
                        val isBt = selectedTransport == TransportMode.BLUETOOTH
                        DeviceBoxStatusState(
                            icon = if (isBt) Icons.Rounded.BluetoothDisabled else Icons.Rounded.WifiOff,
                            title = stringResource(
                                if (isBt) R.string.bt_disabled_title else R.string.wifi_disabled_title
                            ),
                            subtitle = stringResource(
                                if (isBt) R.string.bt_disabled_subtitle else R.string.wifi_disabled_subtitle
                            ),
                            actionLabel = stringResource(R.string.action_enable_bt).takeIf { isBt },
                            onAction = onEnableRadio,
                            actionTestTag = "enable_radio_button"
                        )
                    }

                    radioStatus == RadioStatus.UNAVAILABLE -> {
                        val isBt = selectedTransport == TransportMode.BLUETOOTH
                        DeviceBoxStatusState(
                            icon = if (isBt) Icons.Rounded.BluetoothDisabled else Icons.Rounded.WifiOff,
                            title = stringResource(
                                if (isBt) R.string.bt_unavailable_title else R.string.wifi_unavailable_title
                            ),
                            subtitle = stringResource(
                                if (isBt) R.string.bt_unavailable_subtitle else R.string.wifi_unavailable_subtitle
                            ),
                            actionLabel = if (!isBt) stringResource(R.string.action_direct_ip) else null,
                            onAction = onOpenDirectIp,
                            actionTestTag = "unavailable_direct_ip_button"
                        )
                    }

                    else -> {
                        val isBt = selectedTransport == TransportMode.BLUETOOTH
                        DeviceBoxStatusState(
                            icon = if (isBt) Icons.Rounded.BluetoothSearching else Icons.Rounded.WifiFind,
                            title = stringResource(
                                if (isBt) R.string.empty_bt_title else R.string.empty_wifi_title
                            ),
                            subtitle = stringResource(
                                if (isBt) R.string.empty_bt_subtitle else R.string.empty_wifi_subtitle
                            ),
                            isLoading = isScanning,
                            actionLabel = if (!isBt) stringResource(R.string.action_direct_ip) else null,
                            onAction = onOpenDirectIp,
                            actionTestTag = "empty_direct_ip_button"
                        )
                    }
                }
            }

            // Quick Direct IP footer inside WiFi tab for direct ESP32 AP/LAN links
            if (selectedTransport == TransportMode.WIFI) {
                HorizontalDivider(
                    color = HairlineDivider,
                    thickness = 1.dp,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenDirectIp)
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                        .testTag("wifi_direct_ip_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lan,
                            contentDescription = null,
                            tint = TealPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Direct ESP32 IP",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "${config.wifiIp}:${config.wifiPort}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TealPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun TransportPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) TealPrimary else HairlineBorder
    val containerColor = if (selected) TealContainer else SlateSurfaceElevated
    val textColor = if (selected) TealPrimary else TextPrimary

    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.6.dp else 1.2.dp, borderColor)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ScanPillButton(
    isScanning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "scan_spin")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan_angle"
    )

    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (isScanning) TealContainer.copy(alpha = 0.7f) else SlateSurfaceElevated,
        border = BorderStroke(1.2.dp, if (isScanning) TealPrimary.copy(alpha = 0.7f) else HairlineBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            if (isScanning) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = TealPrimary,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(angle)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = stringResource(if (isScanning) R.string.action_scanning else R.string.action_scan),
                style = MaterialTheme.typography.labelLarge,
                color = if (isScanning) TealPrimary else TextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NearbyDeviceRow(
    device: NearbyDevice,
    connectionState: ConnectionState,
    onActionClick: () -> Unit
) {
    val isConnected = connectionState is ConnectionState.Connected && connectionState.deviceId == device.id
    val isConnecting = connectionState is ConnectionState.Connecting && connectionState.deviceId == device.id

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isConnected || device.looksLikeEsp32) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) TealPrimary else TealPrimary.copy(alpha = 0.55f))
                    )
                }
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isConnected) TealPrimary else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = device.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val buttonBorder = when {
            isConnected -> DangerCoral.copy(alpha = 0.7f)
            isConnecting -> TealPrimary.copy(alpha = 0.7f)
            else -> HairlineBorder
        }
        val buttonBg = when {
            isConnected -> DangerCoral.copy(alpha = 0.12f)
            isConnecting -> TealContainer
            else -> SlateSurfaceElevated
        }
        val buttonText = when {
            isConnected -> stringResource(R.string.action_disconnect)
            isConnecting -> stringResource(R.string.action_connecting)
            else -> stringResource(R.string.action_connect)
        }
        val buttonTextColor = when {
            isConnected -> DangerCoral
            isConnecting -> TealPrimary
            else -> TextPrimary
        }

        Surface(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = !isConnecting, onClick = onActionClick)
                .testTag("device_action_${device.id}"),
            shape = RoundedCornerShape(16.dp),
            color = buttonBg,
            border = BorderStroke(1.2.dp, buttonBorder)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 18.dp)
            ) {
                if (isConnecting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = TealPrimary
                        )
                        Text(
                            text = buttonText,
                            style = MaterialTheme.typography.labelLarge,
                            color = buttonTextColor,
                            maxLines = 1
                        )
                    }
                } else {
                    Text(
                        text = buttonText,
                        style = MaterialTheme.typography.labelLarge,
                        color = buttonTextColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceBoxStatusState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isLoading: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    actionTestTag: String = "status_state_action"
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.5.dp,
                color = TealPrimary
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextDisabled,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(TealContainer)
                    .border(1.2.dp, TealPrimary, RoundedCornerShape(14.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .testTag(actionTestTag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = TealPrimary
                )
            }
        }
    }
}

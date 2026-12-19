package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.CommandLogEntry
import com.example.model.Esp32Config
import com.example.model.NearbyDevice
import com.example.model.WifiProtocol
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
private fun darkTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TealPrimary,
    unfocusedBorderColor = HairlineBorder,
    focusedLabelColor = TealPrimary,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = TealPrimary,
    focusedContainerColor = SlateSurfaceElevated,
    unfocusedContainerColor = SlateSurfaceElevated
)

@Composable
fun PinLoginDialog(
    initialPin: String,
    onDismiss: () -> Unit,
    onLogin: (String) -> Unit
) {
    var pin by remember(initialPin) { mutableStateOf(initialPin.ifBlank { Esp32Config.DEFAULT_DASHBOARD_PIN }) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, HairlineBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = TealPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.dialog_pin_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.dialog_pin_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value -> pin = value.filter { it.isDigit() } },
                    label = { Text(stringResource(R.string.dialog_pin_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_pin_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = darkTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_login_input")
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel), color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onLogin(pin) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TealPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("pin_login_button")
                    ) {
                        Text(stringResource(R.string.dialog_pin_login))
                    }
                }
            }
        }
    }
}

@Composable
fun WifiPasswordDialog(
    device: NearbyDevice,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit
) {
    var password by remember(device.id) {
        mutableStateOf(
            if (device.isCd70DefaultSsid) Esp32Config.DEFAULT_WIFI_PASSWORD else ""
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, HairlineBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = stringResource(R.string.dialog_wifi_password_title, device.name),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.dialog_wifi_password_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.dialog_wifi_password_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = darkTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wifi_password_input")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel), color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConnect(password) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TealPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("wifi_password_connect_button")
                    ) {
                        Text(stringResource(R.string.dialog_connect))
                    }
                }
            }
        }
    }
}

@Composable
fun DirectIpDialog(
    initialIp: String,
    initialPort: Int,
    onDismiss: () -> Unit,
    onConnect: (String, Int) -> Unit
) {
    var ip by remember(initialIp) { mutableStateOf(initialIp) }
    var portText by remember(initialPort) { mutableStateOf(initialPort.toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, HairlineBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = "Direct ESP32 WiFi Link",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Connect directly to CD70 ESP32 SoftAP (default 192.168.4.1:80).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text(stringResource(R.string.settings_wifi_ip)) },
                    singleLine = true,
                    colors = darkTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_ip_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = portText,
                    onValueChange = { value -> portText = value.filter { it.isDigit() } },
                    label = { Text(stringResource(R.string.settings_wifi_port)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = darkTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_port_input")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel), color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onConnect(ip, portText.toIntOrNull() ?: Esp32Config.DEFAULT_WIFI_PORT)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TealPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("direct_ip_connect_button")
                    ) {
                        Text(stringResource(R.string.dialog_connect))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Esp32SettingsSheet(
    config: Esp32Config,
    commandLog: List<CommandLogEntry>,
    onSave: (Esp32Config) -> Unit,
    onPushToEsp32: (String, String, String) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var cd70Ssid by remember(config) { mutableStateOf(config.wifiSsid) }
    var cd70Pass by remember(config) { mutableStateOf(config.wifiPassword) }
    var cd70Pin by remember(config) { mutableStateOf(config.dashboardPin) }

    var wifiIp by remember(config) { mutableStateOf(config.wifiIp) }
    var wifiPort by remember(config) { mutableStateOf(config.wifiPort.toString()) }
    var wifiProtocol by remember(config) { mutableStateOf(config.wifiProtocol) }

    var showConfirmPushDialog by remember { mutableStateOf(false) }

    if (showConfirmPushDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmPushDialog = false },
            title = { Text("Push Settings to Bike ESP32?") },
            text = {
                Text(
                    "This calls /api/settings on the ESP32. The ESP32 will write the new Wi-Fi SSID, Password, and PIN to Preferences and restart."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmPushDialog = false
                        onPushToEsp32(cd70Ssid, cd70Pass, cd70Pin)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealPrimary,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text("Push & Restart ESP32")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmPushDialog = false }) {
                    Text("Cancel")
                }
            },
            containerColor = SlateSurfaceElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // CD70 Firmware Credentials Section
            SectionHeading(stringResource(R.string.settings_section_cd70))
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = cd70Ssid,
                onValueChange = { cd70Ssid = it },
                label = { Text(stringResource(R.string.settings_cd70_ssid)) },
                singleLine = true,
                colors = darkTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = cd70Pass,
                onValueChange = { cd70Pass = it },
                label = { Text(stringResource(R.string.settings_cd70_pass)) },
                singleLine = true,
                colors = darkTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = cd70Pin,
                onValueChange = { value -> cd70Pin = value.filter { it.isDigit() } },
                label = { Text(stringResource(R.string.settings_cd70_pin)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors = darkTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showConfirmPushDialog = true },
                border = BorderStroke(1.4.dp, TealPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = TealPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_push_to_esp),
                        color = TealPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            SectionHeading(stringResource(R.string.settings_section_wifi))
            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProtocolChip(
                    label = stringResource(R.string.settings_protocol_http),
                    selected = wifiProtocol == WifiProtocol.HTTP_GET,
                    onClick = { wifiProtocol = WifiProtocol.HTTP_GET },
                    modifier = Modifier.weight(1f)
                )
                ProtocolChip(
                    label = stringResource(R.string.settings_protocol_tcp),
                    selected = wifiProtocol == WifiProtocol.TCP_SOCKET,
                    onClick = { wifiProtocol = WifiProtocol.TCP_SOCKET },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = wifiIp,
                    onValueChange = { wifiIp = it },
                    label = { Text(stringResource(R.string.settings_wifi_ip)) },
                    singleLine = true,
                    colors = darkTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.7f)
                )
                OutlinedTextField(
                    value = wifiPort,
                    onValueChange = { wifiPort = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.settings_wifi_port)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = darkTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.9f)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onResetDefaults,
                    border = BorderStroke(1.2.dp, HairlineBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(stringResource(R.string.settings_reset_defaults), color = TextSecondary)
                }
                Button(
                    onClick = {
                        onSave(
                            config.copy(
                                wifiSsid = cd70Ssid.trim().ifBlank { Esp32Config.DEFAULT_WIFI_SSID },
                                wifiPassword = cd70Pass.ifBlank { Esp32Config.DEFAULT_WIFI_PASSWORD },
                                dashboardPin = cd70Pin.trim().ifBlank { Esp32Config.DEFAULT_DASHBOARD_PIN },
                                wifiIp = wifiIp.trim().ifBlank { Esp32Config.DEFAULT_WIFI_IP },
                                wifiPort = wifiPort.toIntOrNull()?.takeIf { it in 1..65535 }
                                    ?: Esp32Config.DEFAULT_WIFI_PORT,
                                wifiProtocol = wifiProtocol
                            )
                        )
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealPrimary,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_save_button")
                ) {
                    Text(stringResource(R.string.dialog_save))
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(color = HairlineDivider)
            Spacer(modifier = Modifier.height(14.dp))
            SectionHeading(stringResource(R.string.settings_last_command))
            Spacer(modifier = Modifier.height(8.dp))

            if (commandLog.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_no_commands),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SlateSurfaceElevated)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    commandLog.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.timestampLabel}  ${entry.command}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (entry.delivered) SuccessGreen else TextPrimary
                            )
                            Text(
                                text = entry.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (entry.delivered) SuccessGreen.copy(alpha = 0.85f) else DangerCoral.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = TealPrimary
    )
}

@Composable
private fun ProtocolChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) TealContainer else SlateSurfaceElevated,
        border = BorderStroke(1.2.dp, if (selected) TealPrimary else HairlineBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) TealPrimary else TextSecondary
            )
        }
    }
}

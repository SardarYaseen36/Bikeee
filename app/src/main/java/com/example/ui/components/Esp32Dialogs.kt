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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
fun WifiPasswordDialog(
    device: NearbyDevice,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit
) {
    var password by remember(device.id) { mutableStateOf("") }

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
                    text = "Connect directly to your ESP32 hotspot or LAN address (default 192.168.4.1).",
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
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var wifiIp by remember(config) { mutableStateOf(config.wifiIp) }
    var wifiPort by remember(config) { mutableStateOf(config.wifiPort.toString()) }
    var wifiProtocol by remember(config) { mutableStateOf(config.wifiProtocol) }
    var httpPath by remember(config) { mutableStateOf(config.httpPath) }
    var bleService by remember(config) { mutableStateOf(config.bleServiceUuid) }
    var bleTx by remember(config) { mutableStateOf(config.bleTxCharUuid) }
    var cmdPwrOn by remember(config) { mutableStateOf(config.cmdPowerOn) }
    var cmdPwrOff by remember(config) { mutableStateOf(config.cmdPowerOff) }
    var cmdIndL by remember(config) { mutableStateOf(config.cmdIndicatorLeft) }
    var cmdIndR by remember(config) { mutableStateOf(config.cmdIndicatorRight) }
    var cmdIndH by remember(config) { mutableStateOf(config.cmdIndicatorHazard) }
    var cmdInd0 by remember(config) { mutableStateOf(config.cmdIndicatorOff) }
    var cmdHlOn by remember(config) { mutableStateOf(config.cmdHeadlightOn) }
    var cmdHlOff by remember(config) { mutableStateOf(config.cmdHeadlightOff) }
    var cmdHornOn by remember(config) { mutableStateOf(config.cmdHornOn) }
    var cmdHornOff by remember(config) { mutableStateOf(config.cmdHornOff) }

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
            if (wifiProtocol == WifiProtocol.HTTP_GET) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = httpPath,
                    onValueChange = { httpPath = it },
                    label = { Text(stringResource(R.string.settings_wifi_path)) },
                    singleLine = true,
                    colors = darkTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            SectionHeading(stringResource(R.string.settings_section_ble))
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = bleService,
                onValueChange = { bleService = it },
                label = { Text(stringResource(R.string.settings_ble_service)) },
                singleLine = true,
                colors = darkTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = bleTx,
                onValueChange = { bleTx = it },
                label = { Text(stringResource(R.string.settings_ble_tx)) },
                singleLine = true,
                colors = darkTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(18.dp))
            SectionHeading(stringResource(R.string.settings_section_commands))
            Spacer(modifier = Modifier.height(8.dp))

            CommandPairRow("Power ON", cmdPwrOn, { cmdPwrOn = it }, "Power OFF", cmdPwrOff, { cmdPwrOff = it })
            Spacer(modifier = Modifier.height(8.dp))
            CommandPairRow("Left", cmdIndL, { cmdIndL = it }, "Right", cmdIndR, { cmdIndR = it })
            Spacer(modifier = Modifier.height(8.dp))
            CommandPairRow("Hazard", cmdIndH, { cmdIndH = it }, "Ind OFF", cmdInd0, { cmdInd0 = it })
            Spacer(modifier = Modifier.height(8.dp))
            CommandPairRow("Headlight ON", cmdHlOn, { cmdHlOn = it }, "Headlight OFF", cmdHlOff, { cmdHlOff = it })
            Spacer(modifier = Modifier.height(8.dp))
            CommandPairRow("Horn Hold", cmdHornOn, { cmdHornOn = it }, "Horn Release", cmdHornOff, { cmdHornOff = it })

            Spacer(modifier = Modifier.height(18.dp))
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
                            Esp32Config(
                                wifiIp = wifiIp.trim().ifBlank { Esp32Config.DEFAULT_WIFI_IP },
                                wifiPort = wifiPort.toIntOrNull()?.takeIf { it in 1..65535 }
                                    ?: Esp32Config.DEFAULT_WIFI_PORT,
                                wifiProtocol = wifiProtocol,
                                httpPath = httpPath.trim().ifBlank { Esp32Config.DEFAULT_HTTP_PATH },
                                bleServiceUuid = bleService.trim().ifBlank { Esp32Config.DEFAULT_BLE_SERVICE_UUID },
                                bleTxCharUuid = bleTx.trim().ifBlank { Esp32Config.DEFAULT_BLE_TX_CHAR_UUID },
                                cmdPowerOn = cmdPwrOn.trim().ifBlank { "PWR:1" },
                                cmdPowerOff = cmdPwrOff.trim().ifBlank { "PWR:0" },
                                cmdIndicatorLeft = cmdIndL.trim().ifBlank { "IND:L" },
                                cmdIndicatorRight = cmdIndR.trim().ifBlank { "IND:R" },
                                cmdIndicatorHazard = cmdIndH.trim().ifBlank { "IND:H" },
                                cmdIndicatorOff = cmdInd0.trim().ifBlank { "IND:0" },
                                cmdHeadlightOn = cmdHlOn.trim().ifBlank { "HL:1" },
                                cmdHeadlightOff = cmdHlOff.trim().ifBlank { "HL:0" },
                                cmdHornOn = cmdHornOn.trim().ifBlank { "HORN:1" },
                                cmdHornOff = cmdHornOff.trim().ifBlank { "HORN:0" }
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

@Composable
private fun CommandPairRow(
    leftLabel: String,
    leftValue: String,
    onLeftChange: (String) -> Unit,
    rightLabel: String,
    rightValue: String,
    onRightChange: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = leftValue,
            onValueChange = onLeftChange,
            label = { Text(leftLabel) },
            singleLine = true,
            colors = darkTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = rightValue,
            onValueChange = onRightChange,
            label = { Text(rightLabel) },
            singleLine = true,
            colors = darkTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
            modifier = Modifier.weight(1f)
        )
    }
}

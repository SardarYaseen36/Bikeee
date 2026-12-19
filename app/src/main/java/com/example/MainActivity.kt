package com.example

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.RadioStatus
import com.example.model.TransportMode
import com.example.ui.BikeControlScreen
import com.example.ui.BikeControlViewModel
import com.example.ui.theme.BikeControlTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BikeControlViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            BikeControlTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val lifecycleOwner = LocalLifecycleOwner.current

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    viewModel.onPermissionsResult()
                }

                val enableBluetoothLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    viewModel.refreshRadioStatuses()
                    if (viewModel.uiState.value.bluetoothStatus == RadioStatus.READY) {
                        viewModel.startScan()
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> viewModel.refreshRadioStatuses()
                            Lifecycle.Event.ON_PAUSE -> viewModel.onAppPaused()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                BikeControlScreen(
                    uiState = uiState,
                    onSelectTransport = viewModel::selectTransport,
                    onScanClick = {
                        when (uiState.activeRadioStatus) {
                            RadioStatus.PERMISSION_REQUIRED -> {
                                permissionLauncher.launch(
                                    viewModel.requiredPermissionsFor(uiState.selectedTransport)
                                )
                            }

                            RadioStatus.DISABLED -> {
                                if (uiState.selectedTransport == TransportMode.BLUETOOTH) {
                                    enableBluetoothLauncher.launch(
                                        Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                    )
                                }
                            }

                            else -> viewModel.startScan()
                        }
                    },
                    onDeviceAction = viewModel::connectToDevice,
                    onGrantPermission = {
                        permissionLauncher.launch(
                            viewModel.requiredPermissionsFor(uiState.selectedTransport)
                        )
                    },
                    onEnableRadio = {
                        if (uiState.selectedTransport == TransportMode.BLUETOOTH) {
                            enableBluetoothLauncher.launch(
                                Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                            )
                        }
                    },
                    onTogglePower = viewModel::togglePower,
                    onToggleKillSwitch = viewModel::toggleKillSwitch,
                    onToggleIndicator = viewModel::toggleIndicator,
                    onToggleHeadlight = viewModel::toggleHeadlight,
                    onToggleParkingLight = viewModel::toggleParkingLight,
                    onHornPressedChange = viewModel::setHornPressed,
                    onOpenSettings = viewModel::openSettings,
                    onCloseSettings = viewModel::closeSettings,
                    onSaveConfig = viewModel::saveConfig,
                    onPushSettingsToEsp32 = viewModel::uploadSettingsToEsp32,
                    onResetConfigDefaults = viewModel::resetConfigDefaults,
                    onSubmitWifiPassword = viewModel::submitWifiPassword,
                    onDismissWifiPassword = viewModel::dismissWifiPasswordDialog,
                    onOpenDirectIp = viewModel::showDirectIpDialog,
                    onDismissDirectIp = viewModel::dismissDirectIpDialog,
                    onConnectDirectIp = viewModel::connectDirectIp,
                    onSubmitPin = viewModel::submitPin,
                    onDismissPinDialog = viewModel::dismissPinDialog,
                    onPromptPin = viewModel::promptPinDialog
                )
            }
        }
    }
}

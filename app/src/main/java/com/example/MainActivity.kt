package com.example

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.DualSenseScreen
import com.example.ui.GamepadViewModel
import com.example.ui.theme.DualPadTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GamepadViewModel by viewModels()

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            viewModel.onPermissionsResult()
        }

    private val enableBluetoothLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            viewModel.refreshBluetooth()
        }

    private val discoverableLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode > 0) {
                viewModel.startDiscoverableCountdown(result.resultCode)
            } else {
                viewModel.refreshBluetooth()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        applyImmersiveMode(enabled = true)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isFullscreen) {
                applyImmersiveMode(uiState.isFullscreen)
            }

            // Prompt Bluetooth runtime permissions proactively on first launch (Android 12+)
            LaunchedEffect(Unit) {
                val needed = viewModel.hidController.requiredRuntimePermissions()
                if (needed.isNotEmpty() &&
                    (!viewModel.hidController.hasConnectPermission() ||
                        !viewModel.hidController.hasAdvertisePermission())
                ) {
                    bluetoothPermissionLauncher.launch(needed)
                }
            }

            DualPadTheme {
                DualSenseScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onRequestPermissions = { requestBluetoothPermissions() },
                    onEnableBluetooth = { launchEnableBluetooth() },
                    onMakeDiscoverable = { launchDiscoverable() },
                    onOpenBluetoothSettings = { openBluetoothSettings() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshBluetooth()
        applyImmersiveMode(viewModel.uiState.value.isFullscreen)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveMode(viewModel.uiState.value.isFullscreen)
        }
    }

    private fun applyImmersiveMode(enabled: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun requestBluetoothPermissions() {
        val perms = viewModel.hidController.requiredRuntimePermissions()
        if (perms.isNotEmpty()) {
            bluetoothPermissionLauncher.launch(perms)
        } else {
            viewModel.refreshBluetooth()
        }
    }

    private fun launchEnableBluetooth() {
        if (!viewModel.hidController.hasConnectPermission()) {
            requestBluetoothPermissions()
            return
        }
        runCatching {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
    }

    private fun launchDiscoverable() {
        if (!viewModel.hidController.hasConnectPermission() ||
            !viewModel.hidController.hasAdvertisePermission()
        ) {
            requestBluetoothPermissions()
            return
        }
        runCatching {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
            }
            discoverableLauncher.launch(intent)
        }
    }

    private fun openBluetoothSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }
}

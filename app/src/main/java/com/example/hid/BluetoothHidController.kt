package com.example.hid

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class BondedDeviceItem(
    val address: String,
    val name: String,
    val isConnected: Boolean,
)

sealed interface HidStatus {
    data object Unsupported : HidStatus
    data object MissingPermission : HidStatus
    data object BluetoothOff : HidStatus
    data object Initializing : HidStatus
    data object Ready : HidStatus
    data class Connecting(val deviceName: String) : HidStatus
    data class Connected(val deviceName: String, val address: String) : HidStatus
    data class Disconnecting(val deviceName: String) : HidStatus
    data class Error(val detail: String? = null) : HidStatus
}

@Immutable
data class BluetoothSnapshot(
    val status: HidStatus = HidStatus.Initializing,
    val isAppRegistered: Boolean = false,
    val isDiscoverable: Boolean = false,
    val hasConnectPermission: Boolean = false,
    val hasAdvertisePermission: Boolean = false,
    val bondedDevices: List<BondedDeviceItem> = emptyList(),
)

/**
 * Manages the Android [BluetoothHidDevice] profile (API 28+) so the phone advertises
 * and behaves as a standard wireless HID Gamepad over Bluetooth Classic.
 */
class BluetoothHidController(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val executor = Executors.newSingleThreadExecutor()

    private val _snapshot = MutableStateFlow(BluetoothSnapshot())
    val snapshot: StateFlow<BluetoothSnapshot> = _snapshot.asStateFlow()

    private var hidDevice: BluetoothHidDevice? = null
    private var connectedDevice: BluetoothDevice? = null
    private var isReceiverRegistered = false

    @Volatile
    private var lastReportBytes: ByteArray = HidDescriptor.NEUTRAL_REPORT

    @Volatile
    private var lastAnalogSendMs: Long = 0L

    private var serviceListener: BluetoothProfile.ServiceListener? = null

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_STATE,
                        BluetoothAdapter.ERROR,
                    )
                    when (state) {
                        BluetoothAdapter.STATE_ON -> refreshAndStart()
                        BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> {
                            connectedDevice = null
                            _snapshot.update {
                                it.copy(
                                    status = HidStatus.BluetoothOff,
                                    isAppRegistered = false,
                                    bondedDevices = emptyList(),
                                )
                            }
                        }
                    }
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refreshBondedDevices()
                }

                BluetoothAdapter.ACTION_SCAN_MODE_CHANGED -> {
                    val mode = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_SCAN_MODE,
                        BluetoothAdapter.SCAN_MODE_NONE,
                    )
                    _snapshot.update {
                        it.copy(isDiscoverable = mode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE)
                    }
                }
            }
        }
    }

    init {
        registerReceiverIfNeeded()
        refreshAndStart()
    }

    fun requiredRuntimePermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE,
            )
        } else {
            emptyArray()
        }
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_ADVERTISE,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun refreshAndStart() {
        val connectGranted = hasConnectPermission()
        val advertiseGranted = hasAdvertisePermission()

        val adapter = bluetoothAdapter
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || adapter == null) {
            _snapshot.update {
                it.copy(
                    status = HidStatus.Unsupported,
                    hasConnectPermission = connectGranted,
                    hasAdvertisePermission = advertiseGranted,
                    isAppRegistered = false,
                )
            }
            return
        }

        if (!connectGranted) {
            _snapshot.update {
                it.copy(
                    status = HidStatus.MissingPermission,
                    hasConnectPermission = false,
                    hasAdvertisePermission = advertiseGranted,
                    isAppRegistered = false,
                    bondedDevices = emptyList(),
                )
            }
            return
        }

        val btEnabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!btEnabled) {
            _snapshot.update {
                it.copy(
                    status = HidStatus.BluetoothOff,
                    hasConnectPermission = true,
                    hasAdvertisePermission = advertiseGranted,
                    isAppRegistered = false,
                    bondedDevices = emptyList(),
                )
            }
            return
        }

        val isDiscoverable = runCatching {
            @SuppressLint("MissingPermission")
            val mode = adapter.scanMode
            mode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE
        }.getOrDefault(false)

        _snapshot.update {
            it.copy(
                hasConnectPermission = true,
                hasAdvertisePermission = advertiseGranted,
                isDiscoverable = isDiscoverable,
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ensureHidProxy()
        }
        refreshBondedDevices()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun ensureHidProxy() {
        val existing = hidDevice
        if (existing != null) {
            if (!_snapshot.value.isAppRegistered) {
                registerHidApp(existing)
            }
            return
        }

        val adapter = bluetoothAdapter ?: return
        _snapshot.update { it.copy(status = HidStatus.Initializing) }

        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile != BluetoothProfile.HID_DEVICE) return
                val device = proxy as? BluetoothHidDevice ?: return
                hidDevice = device
                registerHidApp(device)
                refreshBondedDevices()
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile != BluetoothProfile.HID_DEVICE) return
                hidDevice = null
                connectedDevice = null
                _snapshot.update {
                    it.copy(
                        status = HidStatus.Ready,
                        isAppRegistered = false,
                        bondedDevices = it.bondedDevices.map { d -> d.copy(isConnected = false) },
                    )
                }
            }
        }
        serviceListener = listener

        runCatching {
            adapter.getProfileProxy(appContext, listener, BluetoothProfile.HID_DEVICE)
        }.onFailure { err ->
            Log.e(TAG, "Failed to get HID_DEVICE proxy", err)
            _snapshot.update { it.copy(status = HidStatus.Error(err.localizedMessage)) }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun registerHidApp(hid: BluetoothHidDevice) {
        if (!hasConnectPermission()) return

        val sdpSettings = BluetoothHidDeviceAppSdpSettings(
            "DualPad Wireless",
            "Controller Bluetooth HID standard con layout DualSense",
            "DualPad",
            HidDescriptor.SUBCLASS_GAMEPAD,
            HidDescriptor.REPORT_DESCRIPTOR,
        )

        val outQos = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
            800,
            9,
            0,
            11250,
            BluetoothHidDeviceAppQosSettings.MAX,
        )

        val callback = object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                _snapshot.update { current ->
                    val nextStatus = when {
                        !registered -> HidStatus.Error("Registrazione profilo HID fallita")
                        connectedDevice != null -> current.status
                        else -> HidStatus.Ready
                    }
                    current.copy(isAppRegistered = registered, status = nextStatus)
                }
                if (registered) {
                    refreshBondedDevices()
                }
            }

            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                val deviceName = safeDeviceName(device)
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        connectedDevice = device
                        _snapshot.update {
                            it.copy(
                                status = HidStatus.Connected(deviceName, device.address),
                            )
                        }
                        // Send initial neutral report so host calibrates cleanly.
                        sendReportBytes(lastReportBytes)
                    }

                    BluetoothProfile.STATE_CONNECTING -> {
                        _snapshot.update {
                            it.copy(status = HidStatus.Connecting(deviceName))
                        }
                    }

                    BluetoothProfile.STATE_DISCONNECTING -> {
                        _snapshot.update {
                            it.copy(status = HidStatus.Disconnecting(deviceName))
                        }
                    }

                    BluetoothProfile.STATE_DISCONNECTED -> {
                        if (connectedDevice?.address == device.address) {
                            connectedDevice = null
                        }
                        _snapshot.update {
                            it.copy(
                                status = if (it.isAppRegistered) HidStatus.Ready else HidStatus.Initializing,
                            )
                        }
                    }
                }
                refreshBondedDevices()
            }

            override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
                if (type == BluetoothHidDevice.REPORT_TYPE_INPUT) {
                    runCatching {
                        hid.replyReport(device, type, id, lastReportBytes)
                    }
                } else {
                    runCatching {
                        hid.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
                    }
                }
            }

            override fun onSetProtocol(device: BluetoothDevice, protocol: Byte) {
                // Report protocol accepted by default.
                Log.d(TAG, "onSetProtocol($protocol) from ${device.address}")
            }

            override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray?) {
                runCatching {
                    hid.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
                }
            }

            override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray?) {
                // Optional rumble/lightbar output reports from hosts can be handled here.
                Log.d(TAG, "onInterruptData id=$reportId len=${data?.size ?: 0}")
            }
        }

        try {
            val invoked = hid.registerApp(sdpSettings, null, outQos, executor, callback)
            if (!invoked) {
                _snapshot.update {
                    it.copy(
                        isAppRegistered = false,
                        status = HidStatus.Error("Impossibile avviare HID_DEVICE"),
                    )
                }
            }
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException registering HID app", se)
            _snapshot.update {
                it.copy(
                    status = HidStatus.MissingPermission,
                    hasConnectPermission = false,
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Error registering HID app", t)
            _snapshot.update { it.copy(status = HidStatus.Error(t.localizedMessage)) }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        val adapter = bluetoothAdapter
        if (!hasConnectPermission() || adapter == null) {
            _snapshot.update { it.copy(bondedDevices = emptyList()) }
            return
        }
        val items = runCatching {
            adapter.bondedDevices.orEmpty().map { dev ->
                BondedDeviceItem(
                    address = dev.address,
                    name = safeDeviceName(dev),
                    isConnected = connectedDevice?.address == dev.address,
                )
            }.sortedWith(
                compareByDescending<BondedDeviceItem> { it.isConnected }
                    .thenBy { it.name.lowercase() },
            )
        }.getOrDefault(emptyList())

        _snapshot.update { it.copy(bondedDevices = items) }
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (!hasConnectPermission()) {
            _snapshot.update { it.copy(status = HidStatus.MissingPermission) }
            return
        }
        val hid = hidDevice ?: run {
            ensureHidProxy()
            return
        }
        val device = runCatching { bluetoothAdapter?.getRemoteDevice(address) }.getOrNull() ?: return
        runCatching {
            val current = connectedDevice
            if (current != null && current.address != address) {
                hid.disconnect(current)
            }
            hid.connect(device)
        }.onFailure { err ->
            Log.e(TAG, "Failed to connect to $address", err)
            _snapshot.update { it.copy(status = HidStatus.Error(err.localizedMessage)) }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectCurrent() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (!hasConnectPermission()) return
        val hid = hidDevice ?: return
        val device = connectedDevice ?: return
        runCatching {
            hid.disconnect(device)
        }.onFailure { err ->
            Log.e(TAG, "Failed to disconnect", err)
        }
    }

    fun sendGamepadState(state: GamepadState, forceImmediate: Boolean) {
        val bytes = state.toHidReportBytes()
        val prev = lastReportBytes
        if (prev.contentEquals(bytes)) return

        val now = SystemClock.elapsedRealtime()
        if (!forceImmediate && (now - lastAnalogSendMs) < ANALOG_MIN_INTERVAL_MS) {
            lastReportBytes = bytes
            return
        }
        lastAnalogSendMs = now
        lastReportBytes = bytes
        sendReportBytes(bytes)
    }

    @SuppressLint("MissingPermission")
    private fun sendReportBytes(payload: ByteArray) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (!hasConnectPermission()) return
        val hid = hidDevice ?: return
        val target = connectedDevice ?: return

        runCatching {
            hid.sendReport(target, HidDescriptor.REPORT_ID, payload)
        }.onFailure { err ->
            Log.w(TAG, "sendReport failed", err)
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String {
        return runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: device.address
    }

    private fun registerReceiverIfNeeded() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                btReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isReceiverRegistered = true
        }
    }

    fun release() {
        if (isReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(btReceiver) }
            isReceiverRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val hid = hidDevice
            if (hid != null && hasConnectPermission()) {
                runCatching {
                    @SuppressLint("MissingPermission")
                    hid.unregisterApp()
                }
                runCatching {
                    bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
                }
            }
        }
        hidDevice = null
        connectedDevice = null
        executor.shutdownNow()
    }

    companion object {
        private const val TAG = "DualPadHID"
        private const val ANALOG_MIN_INTERVAL_MS = 8L // ~125 Hz max report cadence
    }
}

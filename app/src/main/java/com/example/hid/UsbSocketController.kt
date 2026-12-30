package com.example.hid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

enum class ConnectionTransport {
    BLUETOOTH,
    USB,
}

sealed interface UsbStatus {
    data object Stopped : UsbStatus
    data object Listening : UsbStatus
    data class Connected(val clientCount: Int) : UsbStatus
    data class Error(val detail: String? = null) : UsbStatus
}

@Immutable
data class UsbSnapshot(
    val status: UsbStatus = UsbStatus.Stopped,
    val isRunning: Boolean = false,
    val isCableConnected: Boolean = false,
    val isAdbConnected: Boolean = false,
    val connectedClients: Int = 0,
    val packetsSent: Long = 0L,
    val lastPayloadHex: String = "00 00 08 80 80 80 80 00 00",
    val localSocketActive: Boolean = false,
    val tcpSocketActive: Boolean = false,
)

/**
 * Low-latency USB/ADB socket transport streaming standard 9-byte DualPad HID Gamepad reports
 * to a PC companion bridge via `adb forward`.
 *
 * Exposes two loopback-only endpoints simultaneously:
 * - Abstract local socket: `localabstract:dualpad_hid`
 * - Loopback TCP socket:   `127.0.0.1:27183`
 *
 * Default wire frame is 13 bytes:
 * `[0xD5, 0x50, REPORT_ID(0x01), <9 HID payload bytes>, <XOR checksum>]`.
 * If a connected client sends `"JSON\n"`, that client switches to newline-delimited JSON.
 */
class UsbSocketController(context: Context) {

    private val appContext = context.applicationContext
    private val _snapshot = MutableStateFlow(UsbSnapshot())
    val snapshot: StateFlow<UsbSnapshot> = _snapshot.asStateFlow()

    private val clients = CopyOnWriteArrayList<ClientSession>()
    private val running = AtomicBoolean(false)
    private val packetCounter = AtomicLong(0L)

    @Volatile
    private var localServer: LocalServerSocket? = null

    @Volatile
    private var tcpServer: ServerSocket? = null

    @Volatile
    private var acceptExecutor: ExecutorService? = null

    @Volatile
    private var writeExecutor: ExecutorService? = null

    @Volatile
    private var lastReportBytes: ByteArray = HidDescriptor.NEUTRAL_REPORT

    @Volatile
    private var lastState: GamepadState = GamepadState()

    @Volatile
    private var lastAnalogSendMs: Long = 0L

    private var isReceiverRegistered = false

    private class ClientSession(
        val label: String,
        val output: OutputStream,
        val input: InputStream,
        val closeAction: () -> Unit,
        @Volatile var useJson: Boolean = false,
    )

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                    val usbPlugged = (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0
                    _snapshot.update { it.copy(isCableConnected = usbPlugged || it.isAdbConnected) }
                }

                ACTION_USB_STATE -> {
                    val connected = intent.getBooleanExtra("connected", false)
                    val adb = intent.getBooleanExtra("adb", false)
                    _snapshot.update {
                        it.copy(
                            isCableConnected = connected,
                            isAdbConnected = adb,
                        )
                    }
                }
            }
        }
    }

    init {
        registerUsbReceiver()
        updateInitialCableState()
    }

    fun startServer() {
        if (running.getAndSet(true)) return

        val accepts = Executors.newCachedThreadPool()
        val writer = Executors.newSingleThreadExecutor()
        acceptExecutor = accepts
        writeExecutor = writer

        var localOk = false
        var tcpOk = false
        var lastError: String? = null

        try {
            val lss = LocalServerSocket(LOCAL_SOCKET_NAME)
            localServer = lss
            localOk = true
            accepts.execute { acceptLocalLoop(lss) }
        } catch (t: Throwable) {
            Log.w(TAG, "LocalServerSocket bind failed", t)
            lastError = t.localizedMessage
        }

        try {
            val tcp = ServerSocket(TCP_PORT, 4, InetAddress.getLoopbackAddress()).apply {
                reuseAddress = true
            }
            tcpServer = tcp
            tcpOk = true
            accepts.execute { acceptTcpLoop(tcp) }
        } catch (t: Throwable) {
            Log.w(TAG, "TCP loopback bind failed", t)
            lastError = lastError ?: t.localizedMessage
        }

        if (!localOk && !tcpOk) {
            running.set(false)
            accepts.shutdownNow()
            writer.shutdownNow()
            acceptExecutor = null
            writeExecutor = null
            _snapshot.update {
                it.copy(
                    status = UsbStatus.Error(lastError),
                    isRunning = false,
                    localSocketActive = false,
                    tcpSocketActive = false,
                )
            }
            return
        }

        _snapshot.update {
            it.copy(
                status = if (clients.isNotEmpty()) UsbStatus.Connected(clients.size) else UsbStatus.Listening,
                isRunning = true,
                localSocketActive = localOk,
                tcpSocketActive = tcpOk,
            )
        }
    }

    fun stopServer() {
        if (!running.getAndSet(false)) return
        disconnectAllClients()

        runCatching { localServer?.close() }
        runCatching { tcpServer?.close() }
        localServer = null
        tcpServer = null

        acceptExecutor?.shutdownNow()
        writeExecutor?.shutdownNow()
        acceptExecutor = null
        writeExecutor = null

        _snapshot.update {
            it.copy(
                status = UsbStatus.Stopped,
                isRunning = false,
                connectedClients = 0,
                localSocketActive = false,
                tcpSocketActive = false,
            )
        }
    }

    fun disconnectAllClients() {
        val snapshotClients = clients.toList()
        clients.clear()
        for (client in snapshotClients) {
            runCatching { client.closeAction() }
        }
        refreshClientStatus()
    }

    fun sendGamepadState(state: GamepadState, forceImmediate: Boolean) {
        val payload = state.toHidReportBytes()
        val prev = lastReportBytes
        lastState = state
        if (prev.contentEquals(payload)) return

        val now = SystemClock.elapsedRealtime()
        if (!forceImmediate && (now - lastAnalogSendMs) < ANALOG_MIN_INTERVAL_MS) {
            lastReportBytes = payload
            return
        }
        lastAnalogSendMs = now
        lastReportBytes = payload

        if (!running.get() || clients.isEmpty()) return
        val writer = writeExecutor ?: return
        val frame = buildBinaryFrame(payload)
        val hex = payload.joinToString(" ") { "%02X".format(it) }
        val jsonBytes = if (clients.any { it.useJson }) {
            buildJsonLine(state, payload).toByteArray(Charsets.UTF_8)
        } else {
            null
        }

        writer.execute {
            var delivered = false
            val dead = mutableListOf<ClientSession>()
            for (client in clients) {
                try {
                    val bytes = if (client.useJson && jsonBytes != null) jsonBytes else frame
                    client.output.write(bytes)
                    client.output.flush()
                    delivered = true
                } catch (_: Throwable) {
                    dead.add(client)
                }
            }
            if (dead.isNotEmpty()) {
                for (d in dead) {
                    clients.remove(d)
                    runCatching { d.closeAction() }
                }
                refreshClientStatus()
            }
            if (delivered) {
                val total = packetCounter.incrementAndGet()
                _snapshot.update {
                    it.copy(
                        packetsSent = total,
                        lastPayloadHex = hex,
                    )
                }
            }
        }
    }

    private fun acceptLocalLoop(server: LocalServerSocket) {
        while (running.get()) {
            val socket: LocalSocket = try {
                server.accept()
            } catch (_: Throwable) {
                break
            }
            val session = ClientSession(
                label = "localabstract",
                output = socket.outputStream,
                input = socket.inputStream,
                closeAction = { runCatching { socket.close() } },
            )
            registerClient(session)
        }
    }

    private fun acceptTcpLoop(server: ServerSocket) {
        while (running.get()) {
            val socket: Socket = try {
                server.accept().apply { tcpNoDelay = true }
            } catch (_: Throwable) {
                break
            }
            val session = ClientSession(
                label = socket.inetAddress?.hostAddress ?: "tcp",
                output = socket.getOutputStream(),
                input = socket.getInputStream(),
                closeAction = { runCatching { socket.close() } },
            )
            registerClient(session)
        }
    }

    private fun registerClient(session: ClientSession) {
        clients.add(session)
        refreshClientStatus()

        // Send initial neutral/current snapshot so the host calibrates immediately
        writeExecutor?.execute {
            runCatching {
                session.output.write(buildBinaryFrame(lastReportBytes))
                session.output.flush()
            }.onFailure {
                clients.remove(session)
                runCatching { session.closeAction() }
                refreshClientStatus()
            }
        }

        // Listen for optional control commands ("JSON", "PING") and detect EOF cleanly
        acceptExecutor?.execute {
            try {
                val reader = BufferedReader(InputStreamReader(session.input, Charsets.UTF_8))
                while (running.get()) {
                    val line = reader.readLine() ?: break
                    when (line.trim().uppercase()) {
                        "JSON" -> {
                            session.useJson = true
                            val bytes = buildJsonLine(lastState, lastReportBytes).toByteArray(Charsets.UTF_8)
                            writeExecutor?.execute {
                                runCatching {
                                    session.output.write(bytes)
                                    session.output.flush()
                                }
                            }
                        }

                        "BIN", "BINARY" -> session.useJson = false

                        "PING" -> {
                            writeExecutor?.execute {
                                runCatching {
                                    session.output.write("DUALPAD_HID_V1\n".toByteArray(Charsets.UTF_8))
                                    session.output.flush()
                                }
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // Socket closed or reset by PC bridge
            } finally {
                clients.remove(session)
                runCatching { session.closeAction() }
                refreshClientStatus()
            }
        }
    }

    private fun refreshClientStatus() {
        val count = clients.size
        _snapshot.update { current ->
            val nextStatus = when {
                !current.isRunning -> UsbStatus.Stopped
                count > 0 -> UsbStatus.Connected(count)
                else -> UsbStatus.Listening
            }
            current.copy(
                status = nextStatus,
                connectedClients = count,
            )
        }
    }

    /**
     * 13-byte frame: `[0xD5, 0x50, 0x01, b0..b8, xor(0x01, b0..b8)]`
     */
    private fun buildBinaryFrame(payload: ByteArray): ByteArray {
        val frame = ByteArray(13)
        frame[0] = FRAME_MAGIC_0
        frame[1] = FRAME_MAGIC_1
        frame[2] = HidDescriptor.REPORT_ID.toByte()
        var xor = frame[2].toInt() and 0xFF
        for (i in 0 until 9) {
            val b = payload.getOrElse(i) { 0 }
            frame[3 + i] = b
            xor = xor xor (b.toInt() and 0xFF)
        }
        frame[12] = xor.toByte()
        return frame
    }

    private fun buildJsonLine(state: GamepadState, payload: ByteArray): String {
        val btnMask = (payload[0].toInt() and 0xFF) or ((payload[1].toInt() and 0xFF) shl 8)
        val hex = payload.joinToString("") { "%02X".format(it) }
        val lx = (state.leftStickX * 1000f).roundToInt() / 1000f
        val ly = (state.leftStickY * 1000f).roundToInt() / 1000f
        val rx = (state.rightStickX * 1000f).roundToInt() / 1000f
        val ry = (state.rightStickY * 1000f).roundToInt() / 1000f
        val l2 = (state.l2Analog * 1000f).roundToInt() / 1000f
        val r2 = (state.r2Analog * 1000f).roundToInt() / 1000f
        return "{\"id\":1,\"buttons\":$btnMask,\"hat\":${state.dPad.hatValue}," +
            "\"lx\":$lx,\"ly\":$ly,\"rx\":$rx,\"ry\":$ry,\"l2\":$l2,\"r2\":$r2,\"hex\":\"$hex\"}\n"
    }

    private fun registerUsbReceiver() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ACTION_USB_STATE)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isReceiverRegistered = true
        }
    }

    private fun updateInitialCableState() {
        val sticky = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val usbPlugged = (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0
        _snapshot.update { it.copy(isCableConnected = usbPlugged) }
    }

    fun release() {
        stopServer()
        if (isReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(usbReceiver) }
            isReceiverRegistered = false
        }
    }

    companion object {
        private const val TAG = "DualPadUSB"
        private const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
        const val LOCAL_SOCKET_NAME = "dualpad_hid"
        const val TCP_PORT = 27183
        const val ADB_LOCAL_COMMAND = "adb forward tcp:$TCP_PORT localabstract:$LOCAL_SOCKET_NAME"
        const val ADB_TCP_COMMAND = "adb forward tcp:$TCP_PORT tcp:$TCP_PORT"
        private const val FRAME_MAGIC_0: Byte = 0xD5.toByte()
        private const val FRAME_MAGIC_1: Byte = 0x50.toByte()
        private const val ANALOG_MIN_INTERVAL_MS = 8L
    }
}

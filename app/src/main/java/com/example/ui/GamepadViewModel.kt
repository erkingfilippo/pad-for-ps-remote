package com.example.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.haptics.GamepadHaptics
import com.example.haptics.HapticCue
import com.example.hid.BluetoothHidController
import com.example.hid.BluetoothSnapshot
import com.example.hid.ConnectionTransport
import com.example.hid.DPadDirection
import com.example.hid.GamepadButton
import com.example.hid.GamepadState
import com.example.hid.TouchPointNormalized
import com.example.hid.UsbSnapshot
import com.example.hid.UsbSocketController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class GamepadUiState(
    val gamepad: GamepadState = GamepadState(),
    val bluetooth: BluetoothSnapshot = BluetoothSnapshot(),
    val usb: UsbSnapshot = UsbSnapshot(),
    val activeTransport: ConnectionTransport = ConnectionTransport.BLUETOOTH,
    val hapticsEnabled: Boolean = true,
    val isFullscreen: Boolean = true,
    val isPairingSheetOpen: Boolean = false,
    val discoverableSecondsLeft: Int = 0,
)

class GamepadViewModel(application: Application) : AndroidViewModel(application) {

    private val haptics = GamepadHaptics(application)
    val hidController = BluetoothHidController(application)
    val usbController = UsbSocketController(application)

    private val _uiState = MutableStateFlow(
        GamepadUiState(
            bluetooth = hidController.snapshot.value,
            usb = usbController.snapshot.value,
        ),
    )
    val uiState: StateFlow<GamepadUiState> = _uiState.asStateFlow()

    private var discoverableTimerJob: Job? = null
    private var l2DetentCrossed = false
    private var r2DetentCrossed = false

    init {
        viewModelScope.launch {
            hidController.snapshot.collect { snap ->
                _uiState.update { it.copy(bluetooth = snap) }
            }
        }
        viewModelScope.launch {
            usbController.snapshot.collect { snap ->
                _uiState.update { it.copy(usb = snap) }
            }
        }
    }

    fun onPermissionsResult() {
        hidController.refreshAndStart()
    }

    fun refreshBluetooth() {
        hidController.refreshAndStart()
    }

    fun selectTransport(transport: ConnectionTransport) {
        haptics.trigger(HapticCue.DPAD_TICK)
        if (transport == ConnectionTransport.USB && !_uiState.value.usb.isRunning) {
            usbController.startServer()
        }
        _uiState.update { it.copy(activeTransport = transport) }
    }

    fun toggleUsbServer() {
        haptics.trigger(HapticCue.BUTTON_PRESS)
        if (_uiState.value.usb.isRunning) {
            usbController.stopServer()
        } else {
            usbController.startServer()
        }
    }

    fun disconnectUsbClients() {
        haptics.trigger(HapticCue.BUTTON_RELEASE)
        usbController.disconnectAllClients()
    }

    fun setPairingSheetOpen(open: Boolean, initialTransport: ConnectionTransport? = null) {
        if (open) {
            hidController.refreshBondedDevices()
            if (initialTransport == ConnectionTransport.USB && !_uiState.value.usb.isRunning) {
                usbController.startServer()
            }
        }
        _uiState.update { current ->
            current.copy(
                isPairingSheetOpen = open,
                activeTransport = initialTransport ?: current.activeTransport,
            )
        }
    }

    fun toggleHaptics() {
        val next = !_uiState.value.hapticsEnabled
        haptics.enabled = next
        _uiState.update { it.copy(hapticsEnabled = next) }
        if (next) {
            haptics.trigger(HapticCue.BUTTON_PRESS)
        }
    }

    fun toggleFullscreen() {
        haptics.trigger(HapticCue.DPAD_TICK)
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun startDiscoverableCountdown(seconds: Int = 120) {
        discoverableTimerJob?.cancel()
        discoverableTimerJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                _uiState.update { it.copy(discoverableSecondsLeft = remaining) }
                delay(1000L)
                remaining -= 1
            }
            _uiState.update { it.copy(discoverableSecondsLeft = 0) }
        }
    }

    fun connectDevice(address: String) {
        haptics.trigger(HapticCue.BUTTON_PRESS)
        hidController.connectToDevice(address)
    }

    fun disconnectDevice() {
        haptics.trigger(HapticCue.BUTTON_RELEASE)
        hidController.disconnectCurrent()
    }

    private fun dispatchGamepadState(nextGamepad: GamepadState, forceImmediate: Boolean) {
        hidController.sendGamepadState(nextGamepad, forceImmediate = forceImmediate)
        usbController.sendGamepadState(nextGamepad, forceImmediate = forceImmediate)
    }

    fun setButtonPressed(button: GamepadButton, pressed: Boolean) {
        val current = _uiState.value.gamepad
        val alreadyPressed = current.isPressed(button)
        if (alreadyPressed == pressed) return

        val cue = when {
            !pressed -> HapticCue.BUTTON_RELEASE
            button == GamepadButton.L1 || button == GamepadButton.R1 -> HapticCue.BUMPER_CLICK
            button == GamepadButton.L3 || button == GamepadButton.R3 -> HapticCue.STICK_CLICK
            button == GamepadButton.TOUCHPAD_CLICK -> HapticCue.TOUCHPAD_TAP
            else -> HapticCue.BUTTON_PRESS
        }
        haptics.trigger(cue)

        val updatedButtons = if (pressed) {
            current.pressedButtons + button
        } else {
            current.pressedButtons - button
        }
        val nextGamepad = current.copy(pressedButtons = updatedButtons)
        _uiState.update { it.copy(gamepad = nextGamepad) }
        dispatchGamepadState(nextGamepad, forceImmediate = true)
    }

    fun setFaceButtonsPressed(activeFaceButtons: Set<GamepadButton>) {
        val faceMask = setOf(
            GamepadButton.TRIANGLE,
            GamepadButton.CIRCLE,
            GamepadButton.CROSS,
            GamepadButton.SQUARE,
        )
        val current = _uiState.value.gamepad
        val oldActive = current.pressedButtons.intersect(faceMask)
        if (oldActive == activeFaceButtons) return

        val newlyPressed = activeFaceButtons - oldActive
        val newlyReleased = oldActive - activeFaceButtons
        if (newlyPressed.isNotEmpty()) {
            haptics.trigger(HapticCue.BUTTON_PRESS)
        } else if (newlyReleased.isNotEmpty()) {
            haptics.trigger(HapticCue.BUTTON_RELEASE)
        }

        val updated = (current.pressedButtons - faceMask) + activeFaceButtons
        val nextGamepad = current.copy(pressedButtons = updated)
        _uiState.update { it.copy(gamepad = nextGamepad) }
        dispatchGamepadState(nextGamepad, forceImmediate = true)
    }

    fun setDPad(direction: DPadDirection) {
        val current = _uiState.value.gamepad
        if (current.dPad == direction) return

        if (direction != DPadDirection.NEUTRAL) {
            haptics.trigger(HapticCue.DPAD_TICK)
        }
        val nextGamepad = current.copy(dPad = direction)
        _uiState.update { it.copy(gamepad = nextGamepad) }
        dispatchGamepadState(nextGamepad, forceImmediate = true)
    }

    fun setLeftStick(x: Float, y: Float, forceImmediate: Boolean = false) {
        val cx = x.coerceIn(-1f, 1f)
        val cy = y.coerceIn(-1f, 1f)
        val nextGamepad = _uiState.value.gamepad.copy(leftStickX = cx, leftStickY = cy)
        _uiState.update { it.copy(gamepad = nextGamepad) }
        dispatchGamepadState(nextGamepad, forceImmediate = forceImmediate)
    }

    fun setRightStick(x: Float, y: Float, forceImmediate: Boolean = false) {
        val cx = x.coerceIn(-1f, 1f)
        val cy = y.coerceIn(-1f, 1f)
        val nextGamepad = _uiState.value.gamepad.copy(rightStickX = cx, rightStickY = cy)
        _uiState.update { it.copy(gamepad = nextGamepad) }
        dispatchGamepadState(nextGamepad, forceImmediate = forceImmediate)
    }

    fun setL2Analog(value: Float, forceImmediate: Boolean = false) {
        val v = value.coerceIn(0f, 1f)
        if (v >= 0.45f && !l2DetentCrossed) {
            l2DetentCrossed = true
            haptics.trigger(HapticCue.TRIGGER_DETENT)
        } else if (v < 0.25f) {
            l2DetentCrossed = false
        }
        val nextGamepad = _uiState.value.gamepad.copy(l2Analog = v)
        _uiState.update { it.copy(gamepad = nextGamepad) }
        dispatchGamepadState(nextGamepad, forceImmediate = forceImmediate)
    }

    fun setR2Analog(value: Float, forceImmediate: Boolean = false) {
        val v = value.coerceIn(0f, 1f)
        if (v >= 0.45f && !r2DetentCrossed) {
            r2DetentCrossed = true
            haptics.trigger(HapticCue.TRIGGER_DETENT)
        } else if (v < 0.25f) {
            r2DetentCrossed = false
        }
        val nextGamepad = _uiState.value.gamepad.copy(r2Analog = v)
        _uiState.update { it.copy(gamepad = nextGamepad) }
        dispatchGamepadState(nextGamepad, forceImmediate = forceImmediate)
    }

    fun updateTouchpad(touches: List<TouchPointNormalized>) {
        val current = _uiState.value.gamepad
        val wasTouched = current.touchpadTouches.isNotEmpty()
        val isTouched = touches.isNotEmpty()

        val nextButtons = if (isTouched) {
            current.pressedButtons + GamepadButton.TOUCHPAD_CLICK
        } else {
            current.pressedButtons - GamepadButton.TOUCHPAD_CLICK
        }

        if (!wasTouched && isTouched) {
            haptics.trigger(HapticCue.TOUCHPAD_TAP)
        } else if (touches.size > current.touchpadTouches.size) {
            haptics.trigger(HapticCue.DPAD_TICK)
        }

        val nextGamepad = current.copy(
            touchpadTouches = touches,
            pressedButtons = nextButtons,
        )
        _uiState.update { it.copy(gamepad = nextGamepad) }
        if (wasTouched != isTouched) {
            dispatchGamepadState(nextGamepad, forceImmediate = true)
        }
    }

    override fun onCleared() {
        discoverableTimerJob?.cancel()
        hidController.release()
        usbController.release()
        super.onCleared()
    }
}

package com.example.hid

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

enum class GamepadButton(val bitIndex: Int) {
    CROSS(0),
    CIRCLE(1),
    SQUARE(2),
    TRIANGLE(3),
    L1(4),
    R1(5),
    L2_DIGITAL(6),
    R2_DIGITAL(7),
    CREATE(8),
    OPTIONS(9),
    L3(10),
    R3(11),
    PS_HOME(12),
    TOUCHPAD_CLICK(13),
    MUTE(14),
}

enum class DPadDirection(val hatValue: Int) {
    NEUTRAL(8),
    UP(0),
    UP_RIGHT(1),
    RIGHT(2),
    DOWN_RIGHT(3),
    DOWN(4),
    DOWN_LEFT(5),
    LEFT(6),
    UP_LEFT(7);

    companion object {
        fun fromAxes(up: Boolean, down: Boolean, left: Boolean, right: Boolean): DPadDirection {
            val v = (if (up) -1 else 0) + (if (down) 1 else 0)
            val h = (if (left) -1 else 0) + (if (right) 1 else 0)
            return when {
                v < 0 && h == 0 -> UP
                v < 0 && h > 0 -> UP_RIGHT
                v == 0 && h > 0 -> RIGHT
                v > 0 && h > 0 -> DOWN_RIGHT
                v > 0 && h == 0 -> DOWN
                v > 0 && h < 0 -> DOWN_LEFT
                v == 0 && h < 0 -> LEFT
                v < 0 && h < 0 -> UP_LEFT
                else -> NEUTRAL
            }
        }
    }
}

@Immutable
data class TouchPointNormalized(
    val id: Long,
    val x: Float,
    val y: Float,
)

@Immutable
data class GamepadState(
    val pressedButtons: Set<GamepadButton> = emptySet(),
    val dPad: DPadDirection = DPadDirection.NEUTRAL,
    val leftStickX: Float = 0f,
    val leftStickY: Float = 0f,
    val rightStickX: Float = 0f,
    val rightStickY: Float = 0f,
    val l2Analog: Float = 0f,
    val r2Analog: Float = 0f,
    val touchpadTouches: List<TouchPointNormalized> = emptyList(),
) {
    fun isPressed(button: GamepadButton): Boolean = pressedButtons.contains(button)

    /**
     * Converts current state into a standard 9-byte HID Gamepad payload matching [HidDescriptor.REPORT_DESCRIPTOR].
     *
     * Byte 0..1: 16-bit button bitmask (little-endian)
     * Byte 2:    4-bit hat switch (0..7 = N..NW, 8 = neutral) + 4-bit zero padding
     * Byte 3:    Left Stick X  (0..255, neutral 128)
     * Byte 4:    Left Stick Y  (0..255, neutral 128)
     * Byte 5:    Right Stick X (0..255, neutral 128)
     * Byte 6:    Right Stick Y (0..255, neutral 128)
     * Byte 7:    L2 Analog Rx  (0..255, released 0)
     * Byte 8:    R2 Analog Ry  (0..255, released 0)
     */
    fun toHidReportBytes(): ByteArray {
        var mask = 0
        for (button in pressedButtons) {
            mask = mask or (1 shl button.bitIndex)
        }
        if (l2Analog > 0.35f) {
            mask = mask or (1 shl GamepadButton.L2_DIGITAL.bitIndex)
        }
        if (r2Analog > 0.35f) {
            mask = mask or (1 shl GamepadButton.R2_DIGITAL.bitIndex)
        }

        return byteArrayOf(
            (mask and 0xFF).toByte(),
            ((mask ushr 8) and 0xFF).toByte(),
            (dPad.hatValue and 0x0F).toByte(),
            axisToByte(leftStickX),
            axisToByte(leftStickY),
            axisToByte(rightStickX),
            axisToByte(rightStickY),
            triggerToByte(l2Analog),
            triggerToByte(r2Analog),
        )
    }

    private fun axisToByte(value: Float): Byte {
        val clamped = value.coerceIn(-1f, 1f)
        val scaled = if (kotlin.math.abs(clamped) < 0.03f) {
            128
        } else {
            ((clamped + 1f) * 0.5f * 255f).roundToInt().coerceIn(0, 255)
        }
        return scaled.toByte()
    }

    private fun triggerToByte(value: Float): Byte {
        return (value.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toByte()
    }
}

object HidDescriptor {
    const val REPORT_ID: Int = 0x01

    /**
     * Bluetooth Class of Device minor subclass for Peripheral -> Gamepad (0x08).
     */
    const val SUBCLASS_GAMEPAD: Byte = 0x08

    /**
     * Standard USB/Bluetooth HID Game Pad Report Descriptor.
     * Exposes 16 buttons, 8-way Hat Switch (D-Pad), 4 analog stick axes (X, Y, Z, Rz),
     * and 2 analog trigger axes (Rx, Ry).
     */
    val REPORT_DESCRIPTOR: ByteArray = byteArrayOf(
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x05,       // Usage (Game Pad)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), REPORT_ID.toByte(), // Report ID (1)

        // 16 Digital Buttons
        0x05, 0x09,       // Usage Page (Button)
        0x19, 0x01,       // Usage Minimum (Button 1)
        0x29, 0x10,       // Usage Maximum (Button 16)
        0x15, 0x00,       // Logical Minimum (0)
        0x25, 0x01,       // Logical Maximum (1)
        0x75, 0x01,       // Report Size (1)
        0x95.toByte(), 0x10, // Report Count (16)
        0x81.toByte(), 0x02, // Input (Data, Var, Abs)

        // 4-bit Hat Switch (D-Pad) + 4-bit Padding
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x39,       // Usage (Hat switch)
        0x15, 0x00,       // Logical Minimum (0)
        0x25, 0x07,       // Logical Maximum (7)
        0x35, 0x00,       // Physical Minimum (0)
        0x46, 0x3B, 0x01, // Physical Maximum (315)
        0x65, 0x14,       // Unit (Eng Rot: Angular Pos)
        0x75, 0x04,       // Report Size (4)
        0x95.toByte(), 0x01, // Report Count (1)
        0x81.toByte(), 0x42, // Input (Data, Var, Abs, Null State)
        0x65, 0x00,       // Unit (None)
        0x75, 0x04,       // Report Size (4)
        0x95.toByte(), 0x01, // Report Count (1)
        0x81.toByte(), 0x03, // Input (Const, Var, Abs) - Padding

        // 4 Analog Stick Axes: X, Y, Z, Rz (0..255)
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x30,       // Usage (X) - Left Stick X
        0x09, 0x31,       // Usage (Y) - Left Stick Y
        0x09, 0x32,       // Usage (Z) - Right Stick X
        0x09, 0x35,       // Usage (Rz) - Right Stick Y
        0x15, 0x00,       // Logical Minimum (0)
        0x26, 0xFF.toByte(), 0x00, // Logical Maximum (255)
        0x75, 0x08,       // Report Size (8)
        0x95.toByte(), 0x04, // Report Count (4)
        0x81.toByte(), 0x02, // Input (Data, Var, Abs)

        // 2 Analog Trigger Axes: Rx (L2), Ry (R2) (0..255)
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x33,       // Usage (Rx) - L2 Trigger
        0x09, 0x34,       // Usage (Ry) - R2 Trigger
        0x15, 0x00,       // Logical Minimum (0)
        0x26, 0xFF.toByte(), 0x00, // Logical Maximum (255)
        0x75, 0x08,       // Report Size (8)
        0x95.toByte(), 0x02, // Report Count (2)
        0x81.toByte(), 0x02, // Input (Data, Var, Abs)

        0xC0.toByte(),    // End Collection
    )

    val NEUTRAL_REPORT: ByteArray = GamepadState().toHidReportBytes()
}

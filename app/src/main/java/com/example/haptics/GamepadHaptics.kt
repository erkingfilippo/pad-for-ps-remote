package com.example.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class HapticCue {
    BUTTON_PRESS,
    BUTTON_RELEASE,
    DPAD_TICK,
    BUMPER_CLICK,
    TRIGGER_DETENT,
    STICK_CLICK,
    TOUCHPAD_TAP,
}

class GamepadHaptics(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    @Volatile
    var enabled: Boolean = true

    fun trigger(cue: HapticCue) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = when (cue) {
                    HapticCue.BUTTON_PRESS ->
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    HapticCue.BUTTON_RELEASE ->
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    HapticCue.DPAD_TICK ->
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    HapticCue.BUMPER_CLICK ->
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    HapticCue.TRIGGER_DETENT ->
                        VibrationEffect.createOneShot(18L, 140)
                    HapticCue.STICK_CLICK ->
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    HapticCue.TOUCHPAD_TAP ->
                        VibrationEffect.createOneShot(14L, 100)
                }
                vib.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val (durationMs, amplitude) = legacyParams(cue)
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(legacyParams(cue).first)
            }
        }
    }

    private fun legacyParams(cue: HapticCue): Pair<Long, Int> = when (cue) {
        HapticCue.BUTTON_PRESS -> 18L to 150
        HapticCue.BUTTON_RELEASE -> 8L to 65
        HapticCue.DPAD_TICK -> 12L to 110
        HapticCue.BUMPER_CLICK -> 24L to 190
        HapticCue.TRIGGER_DETENT -> 18L to 140
        HapticCue.STICK_CLICK -> 28L to 210
        HapticCue.TOUCHPAD_TAP -> 14L to 100
    }
}

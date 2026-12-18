package com.example.fitnessapp.ui

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HapticEvent {
    TAP,
    LOG_WORKOUT,
    WINDOW_COMPLETE,
    LEVEL_UP,
    UNDO_RESET,
    BLOCKED
}

object HapticsManager {

    private const val PREFS_NAME = "unrust_haptics_prefs"
    private const val KEY_ENABLED = "haptics_enabled"

    private val _enabledFlow = MutableStateFlow(true)
    private var loaded = false

    fun observeEnabled(context: Context): StateFlow<Boolean> {
        ensureLoaded(context)
        return _enabledFlow.asStateFlow()
    }

    fun isEnabled(context: Context): Boolean {
        ensureLoaded(context)
        return _enabledFlow.value
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        _enabledFlow.value = enabled
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _enabledFlow.value = prefs.getBoolean(KEY_ENABLED, true)
        loaded = true
    }

    fun perform(context: Context, event: HapticEvent, ignoreToggle: Boolean = false) {
        if (!ignoreToggle && !isEnabled(context)) return

        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        val effect = buildEffect(vibrator, event) ?: return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_TOUCH)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                vibrator.vibrate(effect)
            }
        }
    }

    private fun buildEffect(vibrator: Vibrator, event: HapticEvent): VibrationEffect? {
        val hasAmp = vibrator.hasAmplitudeControl()
        return when (event) {
            HapticEvent.TAP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                } else {
                    oneShot(durationMs = 14L, amplitude = 90, hasAmp = hasAmp)
                }
            }

            HapticEvent.LOG_WORKOUT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                } else {
                    oneShot(durationMs = 24L, amplitude = 180, hasAmp = hasAmp)
                }
            }

            HapticEvent.WINDOW_COMPLETE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
                } else {
                    waveform(
                        timings = longArrayOf(0L, 28L, 65L, 40L),
                        amplitudes = intArrayOf(0, 175, 0, 235),
                        hasAmp = hasAmp
                    )
                }
            }

            HapticEvent.LEVEL_UP -> {
                // Rising 3-pulse celebration burst
                waveform(
                    timings = longArrayOf(0L, 35L, 55L, 45L, 60L, 95L),
                    amplitudes = intArrayOf(0, 130, 0, 195, 0, 255),
                    hasAmp = hasAmp
                )
            }

            HapticEvent.UNDO_RESET -> {
                // Soft muted double-tap
                waveform(
                    timings = longArrayOf(0L, 20L, 45L, 18L),
                    amplitudes = intArrayOf(0, 130, 0, 80),
                    hasAmp = hasAmp
                )
            }

            HapticEvent.BLOCKED -> {
                // Short flat reject double-thud
                waveform(
                    timings = longArrayOf(0L, 32L, 45L, 32L),
                    amplitudes = intArrayOf(0, 210, 0, 210),
                    hasAmp = hasAmp
                )
            }
        }
    }

    private fun oneShot(durationMs: Long, amplitude: Int, hasAmp: Boolean): VibrationEffect {
        val amp = if (hasAmp) amplitude else VibrationEffect.DEFAULT_AMPLITUDE
        return VibrationEffect.createOneShot(durationMs, amp)
    }

    private fun waveform(timings: LongArray, amplitudes: IntArray, hasAmp: Boolean): VibrationEffect {
        return if (hasAmp) {
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        } else {
            VibrationEffect.createWaveform(timings, -1)
        }
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(context: Context): Vibrator? {
        val appContext = context.applicationContext
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
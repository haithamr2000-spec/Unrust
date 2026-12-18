package com.example.fitnessapp.data

import android.content.Context
import com.example.fitnessapp.domain.FitnessConfig

object WindowPrefsStore {

    private const val PREFS_NAME = "fitness_window_prefs"
    private const val KEY_WORKOUT_WINDOW_MS = "workout_window_ms"

    const val MIN_DURATION_MS: Long = 1L * 60L * 60L * 1_000L          // 1 hour
    const val MAX_DURATION_MS: Long = 30L * 24L * 60L * 60L * 1_000L   // 30 days

    val PRESET_HOURS: List<Int> = listOf(12, 24, 48, 72, 96, 120, 168, 240)

    fun loadDurationMs(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getLong(KEY_WORKOUT_WINDOW_MS, FitnessConfig.DEFAULT_WORKOUT_WINDOW_MS)
        return saved.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
    }

    fun saveDurationMs(context: Context, durationMs: Long): Long {
        val clamped = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_WORKOUT_WINDOW_MS, clamped)
            .apply()
        FitnessConfig.WORKOUT_WINDOW_MS = clamped
        return clamped
    }

    fun applyToConfig(context: Context) {
        FitnessConfig.WORKOUT_WINDOW_MS = loadDurationMs(context)
    }

    fun formatShort(ms: Long): String {
        val totalHours = (ms / 3_600_000L).coerceAtLeast(1L)
        val days = totalHours / 24L
        val hours = totalHours % 24L
        return when {
            days > 0L && hours == 0L -> "${days}d"
            days > 0L -> "${days}d ${hours}h"
            else -> "${hours}h"
        }
    }
}
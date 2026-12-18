package com.example.fitnessapp.data

import android.content.Context
import com.example.fitnessapp.domain.StatType
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WorkoutPreset(
    val id: String,
    val name: String,
    val statType: StatType,
    val xpGain: Float,
    val estimatedCaloriesOut: Int
)

object WorkoutPresetsStore {

    private const val PREFS_NAME = "fitness_presets_prefs"
    private const val KEY_PRESETS_JSON = "presets_json"

    val DEFAULT_PRESETS: List<WorkoutPreset> = listOf(
        WorkoutPreset("def_upper", "Upper Body (Tubes)", StatType.STRENGTH, 34f, 220),
        WorkoutPreset("def_lower", "Lower Body (Tubes)", StatType.STRENGTH, 34f, 260),
        WorkoutPreset("def_quick_str", "Quick Set", StatType.STRENGTH, 15f, 90),
        WorkoutPreset("def_jump_rope", "Jump Rope (15m)", StatType.CARDIO, 20f, 180),
        WorkoutPreset("def_padel", "Padel Match", StatType.CARDIO, 34f, 420),
        WorkoutPreset("def_walk", "Brisk Walk (30m)", StatType.CARDIO, 14f, 150),
        WorkoutPreset("def_study", "Deep Study (60m)", StatType.FOCUS, 25f, 0),
        WorkoutPreset("def_reading", "Reading / Chess", StatType.FOCUS, 15f, 0)
    )

    fun loadPresets(context: Context): List<WorkoutPreset> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PRESETS_JSON, null)
        if (raw == null) {
            savePresets(context, DEFAULT_PRESETS)
            return DEFAULT_PRESETS
        }

        return runCatching {
            val array = JSONArray(raw)
            val list = mutableListOf<WorkoutPreset>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    WorkoutPreset(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        statType = StatType.valueOf(obj.getString("statType")),
                        xpGain = obj.getDouble("xpGain").toFloat().coerceIn(1f, 50f),
                        estimatedCaloriesOut = obj.optInt("estimatedCaloriesOut", 0).coerceIn(0, 3000)
                    )
                )
            }
            list
        }.getOrElse {
            savePresets(context, DEFAULT_PRESETS)
            DEFAULT_PRESETS
        }
    }

    fun addPreset(
        context: Context,
        name: String,
        statType: StatType,
        xpGain: Float,
        estimatedCaloriesOut: Int
    ): List<WorkoutPreset> {
        val cleanName = name.trim().take(28)
        if (cleanName.isEmpty()) return loadPresets(context)

        val current = loadPresets(context).toMutableList()
        current.add(
            WorkoutPreset(
                id = "custom_${UUID.randomUUID()}",
                name = cleanName,
                statType = statType,
                xpGain = xpGain.coerceIn(1f, 50f),
                estimatedCaloriesOut = estimatedCaloriesOut.coerceIn(0, 3000)
            )
        )
        savePresets(context, current)
        return current
    }

    fun deletePreset(context: Context, id: String): List<WorkoutPreset> {
        val updated = loadPresets(context).filterNot { it.id == id }
        savePresets(context, updated)
        return updated
    }

    fun restoreDefaults(context: Context): List<WorkoutPreset> {
        savePresets(context, DEFAULT_PRESETS)
        return DEFAULT_PRESETS
    }
    fun replaceAll(context: Context, presets: List<WorkoutPreset>): List<WorkoutPreset> {
        val sanitized = presets.mapNotNull { preset ->
            val cleanName = preset.name.trim().take(28)
            if (cleanName.isEmpty()) return@mapNotNull null
            preset.copy(
                id = preset.id.ifBlank { "custom_${UUID.randomUUID()}" },
                name = cleanName,
                xpGain = preset.xpGain.coerceIn(1f, 50f),
                estimatedCaloriesOut = preset.estimatedCaloriesOut.coerceIn(0, 3000)
            )
        }
        savePresets(context, sanitized)
        return sanitized
    }
    private fun savePresets(context: Context, presets: List<WorkoutPreset>) {
        val array = JSONArray()
        for (preset in presets) {
            array.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("statType", preset.statType.name)
                    put("xpGain", preset.xpGain.toDouble())
                    put("estimatedCaloriesOut", preset.estimatedCaloriesOut)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRESETS_JSON, array.toString())
            .apply()
    }
}
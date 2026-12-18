package com.example.fitnessapp.data

import android.content.Context
import android.net.Uri
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.HabitModifiers
import com.example.fitnessapp.domain.StatState
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import com.example.fitnessapp.notifications.NotificationPreferences
import com.example.fitnessapp.notifications.NotificationPrefsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

data class ParsedBackup(
    val exportedAtMs: Long,
    val profile: FitnessProfile,
    val logs: List<ActivityLogEntity>,
    val snapshots: List<DailySnapshot>?,
    val streaks: StreakStats?,
    val presets: List<WorkoutPreset>?,
    val openWindowDurationMs: Long?,
    val notificationPrefs: NotificationPreferences?
)

object BackupManager {

    const val SCHEMA_VERSION = 1
    private const val UTF8_BOM = "\uFEFF"

    fun suggestedFileName(prefix: String, extension: String): String {
        val dateTag = LocalDate.now().toString()
        return "${prefix}_${dateTag}.$extension"
    }

    suspend fun exportFullJsonToUri(
        context: Context,
        uri: Uri,
        profile: FitnessProfile,
        logs: List<ActivityLogEntity>,
        trends: TrendsState,
        presets: List<WorkoutPreset>,
        openWindowDurationMs: Long,
        notificationPrefs: NotificationPreferences
    ): String {
        val json = buildFullJson(
            profile = profile,
            logs = logs,
            trends = trends,
            presets = presets,
            openWindowDurationMs = openWindowDurationMs,
            notificationPrefs = notificationPrefs
        )
        writeTextToUri(context, uri, json)
        return "Saved JSON backup (${logs.size} logs, ${trends.snapshots.size} trend days, ${presets.size} presets)."
    }

    suspend fun exportHistoryCsvToUri(
        context: Context,
        uri: Uri,
        logs: List<ActivityLogEntity>
    ): String {
        val csv = buildHistoryCsv(logs)
        writeTextToUri(context, uri, csv)
        return "Saved History CSV (${logs.size} entries)."
    }

    suspend fun exportTrendsCsvToUri(
        context: Context,
        uri: Uri,
        snapshots: List<DailySnapshot>
    ): String {
        val csv = buildTrendsCsv(snapshots)
        writeTextToUri(context, uri, csv)
        return "Saved Trends CSV (${snapshots.size} days)."
    }

    suspend fun exportPresetsCsvToUri(
        context: Context,
        uri: Uri,
        presets: List<WorkoutPreset>
    ): String {
        val csv = buildPresetsCsv(presets)
        writeTextToUri(context, uri, csv)
        return "Saved Presets CSV (${presets.size} presets)."
    }

    suspend fun readAndParseJsonBackup(
        context: Context,
        uri: Uri
    ): ParsedBackup {
        val raw = readTextFromUri(context, uri)
        if (raw.isBlank()) {
            throw IllegalArgumentException("The selected file is empty.")
        }
        return parseFullJson(raw)
    }

    private fun buildFullJson(
        profile: FitnessProfile,
        logs: List<ActivityLogEntity>,
        trends: TrendsState,
        presets: List<WorkoutPreset>,
        openWindowDurationMs: Long,
        notificationPrefs: NotificationPreferences,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

        val statsArray = JSONArray()
        for (type in StatType.entries) {
            val stat = profile.stats[type] ?: continue
            statsArray.put(
                JSONObject().apply {
                    put("type", stat.type.name)
                    put("level", stat.level)
                    put("progress", stat.progress.toDouble())
                    put("tempBoost", stat.tempBoost.toDouble())
                    put("tempBoostExpiresAtMs", stat.tempBoostExpiresAtMs ?: JSONObject.NULL)
                    put("windowStatus", stat.windowStatus.name)
                    put("windowGainedSoFar", stat.windowGainedSoFar.toDouble())
                    put("windowExpiresAtMs", stat.windowExpiresAtMs ?: JSONObject.NULL)
                    put("cooldownEndsAtMs", stat.cooldownEndsAtMs ?: JSONObject.NULL)
                    put("proteinUsedThisCooldown", stat.proteinUsedThisCooldown)
                }
            )
        }

        val logsArray = JSONArray()
        for (entry in logs) {
            logsArray.put(
                JSONObject().apply {
                    put("timestampMs", entry.timestampMs)
                    put("dateTime", dateFmt.format(Date(entry.timestampMs)))
                    put("statType", entry.statType?.name ?: JSONObject.NULL)
                    put("actionLabel", entry.actionLabel)
                    put("progressDelta", entry.progressDelta.toDouble())
                }
            )
        }

        val snapshotsArray = JSONArray()
        trends.snapshots.forEach { snapshotsArray.put(TrendsStore.encodeSnapshot(it)) }

        val presetsArray = JSONArray()
        for (preset in presets) {
            presetsArray.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("statType", preset.statType.name)
                    put("xpGain", preset.xpGain.toDouble())
                    put("estimatedCaloriesOut", preset.estimatedCaloriesOut)
                }
            )
        }

        val root = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtMs", nowMs)
            put("exportedAt", dateFmt.format(Date(nowMs)))
            put(
                "profile",
                JSONObject().apply {
                    put("isHungry", profile.modifiers.isHungry)
                    put("isSleepDeprived", profile.modifiers.isSleepDeprived)
                    put("dailyCaloriesIn", profile.dailyCaloriesIn)
                    put("dailyCaloriesOut", profile.dailyCaloriesOut)
                    put("bodyWeightKg", profile.bodyWeightKg.toDouble())
                    put("muscleScore", profile.muscleScore.toDouble())
                    put("bodyFatScore", profile.bodyFatScore.toDouble())
                    put("lastUpdatedMs", profile.lastUpdatedMs)
                }
            )
            put("stats", statsArray)
            put("activityLogs", logsArray)
            put(
                "trends",
                JSONObject().apply {
                    put("snapshots", snapshotsArray)
                    put("streaks", TrendsStore.encodeStreaks(trends.streaks))
                }
            )
            put("presets", presetsArray)
            put(
                "settings",
                JSONObject().apply {
                    put("openWindowDurationMs", openWindowDurationMs)
                    put(
                        "notifications",
                        JSONObject().apply {
                            put("windowWarningEnabled", notificationPrefs.windowWarningEnabled)
                            put("warningLeadHours", notificationPrefs.warningLeadHours)
                            put("windowExpiredEnabled", notificationPrefs.windowExpiredEnabled)
                            put("recoveryCompleteEnabled", notificationPrefs.recoveryCompleteEnabled)
                            put("strengthAlertsEnabled", notificationPrefs.strengthAlertsEnabled)
                            put("cardioAlertsEnabled", notificationPrefs.cardioAlertsEnabled)
                        }
                    )
                }
            )
        }
        return root.toString(2)
    }

    private fun parseFullJson(raw: String): ParsedBackup {
        val root = JSONObject(raw)
        val version = root.optInt("schemaVersion", -1)
        if (version != SCHEMA_VERSION) {
            throw IllegalArgumentException("This file isn't a supported Unrust backup (version=$version).")
        }

        val profileObj = root.optJSONObject("profile")
            ?: throw IllegalArgumentException("Backup is missing profile data.")
        val statsArray = root.optJSONArray("stats")
            ?: throw IllegalArgumentException("Backup is missing stats data.")

        val statsMap = mutableMapOf<StatType, StatState>()
        for (i in 0 until statsArray.length()) {
            val s = statsArray.getJSONObject(i)
            val type = runCatching { StatType.valueOf(s.getString("type")) }.getOrNull() ?: continue
            val windowStatus = runCatching { WindowStatus.valueOf(s.getString("windowStatus")) }
                .getOrDefault(if (type.hasWorkoutWindow) WindowStatus.OPEN else WindowStatus.NO_WINDOW)
            statsMap[type] = StatState(
                type = type,
                level = s.optInt("level", 1).coerceIn(1, 4),
                progress = s.safeFloat("progress", 0f).coerceIn(0f, 100f),
                tempBoost = s.safeFloat("tempBoost", 0f).coerceAtLeast(0f),
                tempBoostExpiresAtMs = s.optNullableLong("tempBoostExpiresAtMs"),
                windowStatus = windowStatus,
                windowGainedSoFar = s.safeFloat("windowGainedSoFar", 0f).coerceAtLeast(0f),
                windowExpiresAtMs = s.optNullableLong("windowExpiresAtMs"),
                cooldownEndsAtMs = s.optNullableLong("cooldownEndsAtMs"),
                proteinUsedThisCooldown = s.optBoolean("proteinUsedThisCooldown", false)
            )
        }
        // Guarantee all stat keys exist so dashboard lookups stay null-safe
        for (type in StatType.entries) {
            if (!statsMap.containsKey(type)) {
                statsMap[type] = StatState(type = type)
            }
        }

        val profile = FitnessProfile(
            stats = statsMap,
            modifiers = HabitModifiers(
                isHungry = profileObj.optBoolean("isHungry", false),
                isSleepDeprived = profileObj.optBoolean("isSleepDeprived", false)
            ),
            dailyCaloriesIn = profileObj.optInt("dailyCaloriesIn", 0).coerceAtLeast(0),
            dailyCaloriesOut = profileObj.optInt("dailyCaloriesOut", 0).coerceAtLeast(0),
            bodyWeightKg = profileObj.safeFloat("bodyWeightKg", 75f).coerceIn(20f, 300f),
            muscleScore = profileObj.safeFloat("muscleScore", 50f).coerceIn(0f, 100f),
            bodyFatScore = profileObj.safeFloat("bodyFatScore", 20f).coerceIn(0f, 100f),
            lastUpdatedMs = profileObj.optLong("lastUpdatedMs", System.currentTimeMillis())
        )

        val logs = mutableListOf<ActivityLogEntity>()
        val logsArray = root.optJSONArray("activityLogs")
        if (logsArray != null) {
            for (i in 0 until logsArray.length()) {
                val obj = logsArray.getJSONObject(i)
                val statTypeRaw = if (obj.has("statType") && !obj.isNull("statType")) {
                    obj.optString("statType")
                } else ""
                val statType = if (statTypeRaw.isBlank()) {
                    null
                } else {
                    runCatching { StatType.valueOf(statTypeRaw) }.getOrNull()
                }
                logs.add(
                    ActivityLogEntity(
                        statType = statType,
                        actionLabel = obj.optString("actionLabel", "Logged activity"),
                        progressDelta = obj.safeFloat("progressDelta", 0f),
                        timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                    )
                )
            }
        }

        var snapshots: List<DailySnapshot>? = null
        var streaks: StreakStats? = null
        val trendsObj = root.optJSONObject("trends")
        if (trendsObj != null) {
            val snapArray = trendsObj.optJSONArray("snapshots")
            if (snapArray != null) {
                val list = mutableListOf<DailySnapshot>()
                for (i in 0 until snapArray.length()) {
                    list.add(TrendsStore.decodeSnapshot(snapArray.getJSONObject(i)))
                }
                snapshots = list
            }
            val streaksObj = trendsObj.optJSONObject("streaks")
            if (streaksObj != null) {
                streaks = TrendsStore.decodeStreaks(streaksObj)
            }
        }

        var presets: List<WorkoutPreset>? = null
        val presetsArray = root.optJSONArray("presets")
        if (presetsArray != null) {
            val list = mutableListOf<WorkoutPreset>()
            for (i in 0 until presetsArray.length()) {
                val obj = presetsArray.getJSONObject(i)
                val type = runCatching { StatType.valueOf(obj.getString("statType")) }.getOrNull()
                    ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                list.add(
                    WorkoutPreset(
                        id = obj.optString("id", ""),
                        name = name,
                        statType = type,
                        xpGain = obj.safeFloat("xpGain", 20f).coerceIn(1f, 50f),
                        estimatedCaloriesOut = obj.optInt("estimatedCaloriesOut", 0).coerceIn(0, 3000)
                    )
                )
            }
            presets = list
        }

        val settingsObj = root.optJSONObject("settings")
        val openWindowDurationMs = settingsObj?.optNullableLong("openWindowDurationMs")
            ?.coerceIn(WindowPrefsStore.MIN_DURATION_MS, WindowPrefsStore.MAX_DURATION_MS)

        val notifObj = settingsObj?.optJSONObject("notifications")
        val notificationPrefs = notifObj?.let { n ->
            val rawLead = n.optInt("warningLeadHours", 12)
            val safeLead = if (rawLead in NotificationPrefsStore.LEAD_TIME_OPTIONS_HOURS) rawLead else 12
            NotificationPreferences(
                windowWarningEnabled = n.optBoolean("windowWarningEnabled", true),
                warningLeadHours = safeLead,
                windowExpiredEnabled = n.optBoolean("windowExpiredEnabled", true),
                recoveryCompleteEnabled = n.optBoolean("recoveryCompleteEnabled", true),
                strengthAlertsEnabled = n.optBoolean("strengthAlertsEnabled", true),
                cardioAlertsEnabled = n.optBoolean("cardioAlertsEnabled", true)
            )
        }

        return ParsedBackup(
            exportedAtMs = root.optLong("exportedAtMs", 0L),
            profile = profile,
            logs = logs,
            snapshots = snapshots,
            streaks = streaks,
            presets = presets,
            openWindowDurationMs = openWindowDurationMs,
            notificationPrefs = notificationPrefs
        )
    }

    private fun buildHistoryCsv(logs: List<ActivityLogEntity>): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.appendLine("TimestampMs,DateTime,StatType,ActionLabel,ProgressDelta")
        for (entry in logs) {
            sb.append(entry.timestampMs).append(',')
            sb.append(csvField(dateFmt.format(Date(entry.timestampMs)))).append(',')
            sb.append(csvField(entry.statType?.name ?: "GENERAL")).append(',')
            sb.append(csvField(entry.actionLabel)).append(',')
            sb.append(String.format(Locale.US, "%.2f", entry.progressDelta))
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun buildTrendsCsv(snapshots: List<DailySnapshot>): String {
        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.appendLine("Date,CaloriesIn,CaloriesOut,NetCalories,Steps,BodyWeightKg,MuscleScore,BodyFatPct,WorkoutsLogged,XpGained,ActiveDay")
        for (snap in snapshots.sortedBy { it.dateKey }) {
            val net = snap.caloriesIn - snap.caloriesOut
            sb.append(csvField(snap.dateKey)).append(',')
            sb.append(snap.caloriesIn).append(',')
            sb.append(snap.caloriesOut).append(',')
            sb.append(net).append(',')
            sb.append(snap.steps).append(',')
            sb.append(String.format(Locale.US, "%.1f", snap.bodyWeightKg)).append(',')
            sb.append(String.format(Locale.US, "%.1f", snap.muscleScore)).append(',')
            sb.append(String.format(Locale.US, "%.1f", snap.bodyFatScore)).append(',')
            sb.append(snap.workoutsLogged).append(',')
            sb.append(String.format(Locale.US, "%.1f", snap.xpGained)).append(',')
            sb.append(snap.isActiveDay)
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun buildPresetsCsv(presets: List<WorkoutPreset>): String {
        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.appendLine("Id,Name,StatType,XpGain,EstimatedCaloriesOut")
        for (preset in presets) {
            sb.append(csvField(preset.id)).append(',')
            sb.append(csvField(preset.name)).append(',')
            sb.append(csvField(preset.statType.name)).append(',')
            sb.append(String.format(Locale.US, "%.1f", preset.xpGain)).append(',')
            sb.append(preset.estimatedCaloriesOut)
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun csvField(value: String): String {
        return if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private suspend fun writeTextToUri(context: Context, uri: Uri, content: String) {
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Could not open file for writing.")
            stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(content)
            }
        }
    }

    private suspend fun readTextFromUri(context: Context, uri: Uri): String {
        return withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open selected file.")
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }

    private fun JSONObject.safeFloat(key: String, fallback: Float): Float {
        if (!has(key) || isNull(key)) return fallback
        val value = optDouble(key, fallback.toDouble())
        return if (value.isFinite()) value.toFloat() else fallback
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        return if (has(key) && !isNull(key)) optLong(key) else null
    }
}
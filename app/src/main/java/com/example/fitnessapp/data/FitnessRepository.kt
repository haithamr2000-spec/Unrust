package com.example.fitnessapp.data

import android.content.Context
import android.content.SharedPreferences
import com.example.fitnessapp.domain.EngineResult
import com.example.fitnessapp.domain.FitnessConfig
import com.example.fitnessapp.domain.FitnessEngine
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.HabitModifiers
import com.example.fitnessapp.domain.StatState
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class FitnessRepository(
    private val dao: FitnessDao,
    context: Context? = null
) {

    private val appContext: Context? = context?.applicationContext

    init {
        if (appContext != null) {
            WindowPrefsStore.applyToConfig(appContext)
            TrendsStore.ensureLoaded(appContext)
            ensureUndoLoaded(appContext)
        }
    }

    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    val profileFlow: Flow<FitnessProfile?> = combine(
        dao.observeProfile(),
        dao.observeStats()
    ) { profileEntity, statEntities ->
        if (profileEntity == null || statEntities.isEmpty()) {
            null
        } else {
            profileEntity.toDomain(statEntities)
        }
    }

    val recentLogsFlow: Flow<List<ActivityLogEntity>> = dao.observeRecentLogs()

    suspend fun ensureInitializedAndTick(nowMs: Long = System.currentTimeMillis()): EngineResult {
        val existingProfile = dao.getProfileOnce()
        val existingStats = dao.getStatsOnce()
        val hadExisting = existingProfile != null && existingStats.isNotEmpty()

        val baseProfile = if (!hadExisting) {
            FitnessProfile.initial(nowMs)
        } else {
            existingProfile.toDomain(existingStats)
        }

        val result = FitnessEngine.tick(baseProfile, nowMs)
        persist(result.updatedProfile)

        if (appContext != null) {
            if (hadExisting) {
                for (type in StatType.entries) {
                    if (!type.hasWorkoutWindow) continue
                    val before = baseProfile.stats[type] ?: continue
                    val after = result.updatedProfile.stats[type] ?: continue
                    val expired = before.windowStatus == WindowStatus.OPEN &&
                            before.windowExpiresAtMs != null &&
                            nowMs >= before.windowExpiresAtMs &&
                            after.windowExpiresAtMs != before.windowExpiresAtMs
                    if (expired) {
                        TrendsStore.recordWindowMissed(appContext, type)
                    }
                }
            }
            TrendsStore.syncTodayFromProfile(appContext, result.updatedProfile)
        }

        return result
    }

    suspend fun logActivity(
        statType: StatType,
        baseGain: Float,
        actionLabel: String,
        caloriesOutDelta: Int = 0,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val prevSnapshot = appContext?.let { TrendsStore.getOrCreateTodaySnapshot(it, current) }
        val prevStreaks = appContext?.let { TrendsStore.getStreaks(it) }

        val result = FitnessEngine.logActivity(current, statType, baseGain, nowMs)

        val statBefore = current.stats[statType]
        val statAfter = result.updatedProfile.stats[statType]
        val workoutWindowAllowed = statBefore == null ||
                statBefore.windowStatus == WindowStatus.OPEN ||
                statBefore.windowStatus == WindowStatus.NO_WINDOW
        val xpDelta = statAfter.totalProgress() - statBefore.totalProgress()
        val workoutAccepted = workoutWindowAllowed &&
                (xpDelta > 0f || (statBefore?.level ?: 1) >= 4)

        val appliedCalories = if (workoutAccepted && caloriesOutDelta > 0) caloriesOutDelta else 0
        val finalProfile = if (appliedCalories > 0) {
            result.updatedProfile.copy(
                dailyCaloriesOut = (result.updatedProfile.dailyCaloriesOut + appliedCalories).coerceAtLeast(0),
                lastUpdatedMs = nowMs
            )
        } else {
            result.updatedProfile
        }

        val logLabel = if (appliedCalories > 0) {
            "$actionLabel (+$appliedCalories kcal)"
        } else {
            actionLabel
        }

        val logId = persist(
            finalProfile,
            ActivityLogEntity(
                statType = statType,
                actionLabel = logLabel,
                progressDelta = xpDelta,
                timestampMs = nowMs
            )
        )

        if (appContext != null && workoutAccepted) {
            val isStepMilestone = actionLabel.contains("steps milestone", ignoreCase = true)
            TrendsStore.recordWorkout(
                context = appContext,
                profile = finalProfile,
                xpDelta = xpDelta.coerceAtLeast(0f),
                countAsWorkout = !isStepMilestone
            )
            if (statBefore?.windowStatus == WindowStatus.OPEN &&
                statAfter?.windowStatus == WindowStatus.COOLDOWN
            ) {
                TrendsStore.recordWindowHit(appContext, statType)
            }
        }

        pushUndo(current, logId, prevSnapshot, prevStreaks)

        val events = when {
            appliedCalories > 0 && result.events.isNotEmpty() -> {
                result.events.dropLast(1) + "${result.events.last()} · +$appliedCalories kcal out"
            }
            appliedCalories > 0 -> listOf("$actionLabel · +$appliedCalories kcal out")
            else -> result.events
        }
        return EngineResult(finalProfile, events)
    }

    suspend fun logProtein(nowMs: Long = System.currentTimeMillis()): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val result = FitnessEngine.logProtein(current, nowMs)
        val logId = persist(
            result.updatedProfile,
            ActivityLogEntity(
                statType = null,
                actionLabel = "Protein Shake (50% cooldown cut)",
                progressDelta = 0f,
                timestampMs = nowMs
            )
        )
        pushUndo(current, logId)
        return result
    }

    suspend fun setPauseMode(paused: Boolean, nowMs: Long = System.currentTimeMillis()): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val result = FitnessEngine.setPauseMode(current, paused, nowMs)
        val logId = persist(result.updatedProfile)
        pushUndo(current, logId)
        return result
    }

    suspend fun logCalories(
        caloriesInDelta: Int,
        caloriesOutDelta: Int,
        label: String,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val prevSnapshot = appContext?.let { TrendsStore.getOrCreateTodaySnapshot(it, current) }
        val updated = current.copy(
            dailyCaloriesIn = (current.dailyCaloriesIn + caloriesInDelta).coerceAtLeast(0),
            dailyCaloriesOut = (current.dailyCaloriesOut + caloriesOutDelta).coerceAtLeast(0),
            lastUpdatedMs = nowMs
        )
        val logId = persist(
            updated,
            ActivityLogEntity(
                statType = null,
                actionLabel = label,
                progressDelta = 0f,
                timestampMs = nowMs
            )
        )
        appContext?.let { TrendsStore.syncTodayFromProfile(it, updated) }
        pushUndo(current, logId, prevSnapshot)
        return EngineResult(updated, listOf("Logged: $label"))
    }

    suspend fun resetDailyCalories(nowMs: Long = System.currentTimeMillis()): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val prevSnapshot = appContext?.let { TrendsStore.getOrCreateTodaySnapshot(it, current) }
        val updated = current.copy(
            dailyCaloriesIn = 0,
            dailyCaloriesOut = 0,
            lastUpdatedMs = nowMs
        )
        val logId = persist(
            updated,
            ActivityLogEntity(
                statType = null,
                actionLabel = "Reset daily calories",
                progressDelta = 0f,
                timestampMs = nowMs
            )
        )
        appContext?.let { TrendsStore.syncTodayFromProfile(it, updated) }
        pushUndo(current, logId, prevSnapshot)
        return EngineResult(updated, listOf("Daily calories reset to 0."))
    }

    suspend fun setHabitModifiers(
        isHungry: Boolean,
        isSleepDeprived: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val updated = current.copy(
            modifiers = HabitModifiers(
                isHungry = isHungry,
                isSleepDeprived = isSleepDeprived
            ),
            lastUpdatedMs = nowMs
        )
        val logId = persist(updated)
        pushUndo(current, logId)
        val pct = (updated.modifiers.multiplier * 100).toInt()
        return EngineResult(updated, listOf("Training efficiency: $pct%"))
    }

    suspend fun updateBodyComposition(
        weightKg: Float,
        muscleScore: Float,
        bodyFatScore: Float,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val prevSnapshot = appContext?.let { TrendsStore.getOrCreateTodaySnapshot(it, current) }
        val safeWeight = weightKg.coerceIn(20f, 300f)
        val safeMuscle = muscleScore.coerceIn(0f, 100f)
        val safeFat = bodyFatScore.coerceIn(0f, 100f)

        val updated = current.copy(
            bodyWeightKg = safeWeight,
            muscleScore = safeMuscle,
            bodyFatScore = safeFat,
            lastUpdatedMs = nowMs
        )
        val label = "Body Check-in: ${String.format(Locale.US, "%.1f", safeWeight)} kg · Muscle ${safeMuscle.toInt()} · Fat ${safeFat.toInt()}%"
        val logId = persist(
            updated,
            ActivityLogEntity(
                statType = null,
                actionLabel = label,
                progressDelta = 0f,
                timestampMs = nowMs
            )
        )
        appContext?.let { TrendsStore.syncTodayFromProfile(it, updated) }
        pushUndo(current, logId, prevSnapshot)
        return EngineResult(updated, listOf("Saved body check-in."))
    }
    suspend fun applyHealthConnectSnapshot(
        caloriesIn: Int?,
        caloriesOut: Int?,
        weightKg: Float?,
        bodyFatPct: Float?,
        leanBodyMassKg: Float?,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult? {
        val current = ensureInitializedAndTick(nowMs).updatedProfile

        val newCalIn = if (caloriesIn != null && caloriesIn > 0) caloriesIn else current.dailyCaloriesIn
        val newCalOut = if (caloriesOut != null && caloriesOut > 0) caloriesOut else current.dailyCaloriesOut
        val newWeight = if (weightKg != null && weightKg in 20f..300f) weightKg else current.bodyWeightKg
        val newFat = if (bodyFatPct != null && bodyFatPct in 0f..100f) bodyFatPct else current.bodyFatScore
        val newMuscle = if (leanBodyMassKg != null && leanBodyMassKg > 0f && newWeight > 0f) {
            ((leanBodyMassKg / newWeight) * 100f).coerceIn(0f, 100f)
        } else {
            current.muscleScore
        }

        val caloriesChanged = newCalIn != current.dailyCaloriesIn || newCalOut != current.dailyCaloriesOut
        val bodyChanged = kotlin.math.abs(newWeight - current.bodyWeightKg) >= 0.05f ||
                kotlin.math.abs(newFat - current.bodyFatScore) >= 0.1f ||
                kotlin.math.abs(newMuscle - current.muscleScore) >= 0.1f

        if (!caloriesChanged && !bodyChanged) return null

        val updated = current.copy(
            dailyCaloriesIn = newCalIn,
            dailyCaloriesOut = newCalOut,
            bodyWeightKg = newWeight,
            bodyFatScore = newFat,
            muscleScore = newMuscle,
            lastUpdatedMs = nowMs
        )

        // Only log body-composition changes to keep Recent Activity clean during auto-syncs
        val logEntry = if (bodyChanged) {
            val label = "Health Connect Body: ${String.format(Locale.US, "%.1f", newWeight)} kg · Muscle ${newMuscle.toInt()} · Fat ${newFat.toInt()}%"
            ActivityLogEntity(
                statType = null,
                actionLabel = label,
                progressDelta = 0f,
                timestampMs = nowMs
            )
        } else {
            null
        }

        persist(updated, logEntry)
        appContext?.let { TrendsStore.syncTodayFromProfile(it, updated) }
        return EngineResult(updated, listOf("Synced calories & body composition from Health Connect."))
    }
    suspend fun applyTempBoost(
        statType: StatType,
        boostAmount: Float,
        durationMs: Long,
        label: String,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val result = FitnessEngine.applyTempBoost(current, statType, boostAmount, durationMs, nowMs)
        val logId = persist(
            result.updatedProfile,
            ActivityLogEntity(
                statType = statType,
                actionLabel = label,
                progressDelta = 0f,
                timestampMs = nowMs
            )
        )
        pushUndo(current, logId)
        return result
    }

    suspend fun applyOpenWindowDuration(
        newDurationMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val updatedStats = current.stats.mapValues { (type, stat) ->
            if (type.hasWorkoutWindow && stat.windowStatus == WindowStatus.OPEN) {
                stat.copy(windowExpiresAtMs = nowMs + newDurationMs)
            } else {
                stat
            }
        }
        val updated = current.copy(stats = updatedStats, lastUpdatedMs = nowMs)
        val shortLabel = WindowPrefsStore.formatShort(newDurationMs)
        val logId = persist(
            updated,
            ActivityLogEntity(
                statType = null,
                actionLabel = "Open window set to $shortLabel (active timers updated)",
                progressDelta = 0f,
                timestampMs = nowMs
            )
        )
        pushUndo(current, logId)
        return EngineResult(updated, listOf("Open window time set to $shortLabel."))
    }

    suspend fun undoLastAction(): EngineResult? {
        val entry = synchronized(undoLock) {
            val popped = undoStack.removeLastOrNull() ?: return null
            _canUndo.value = undoStack.isNotEmpty()
            saveUndoStackLocked()
            popped
        }
        dao.restoreSnapshot(
            profile = entry.profile.toEntity(),
            stats = entry.profile.stats.values.map { it.toEntity() },
            logIdToDelete = entry.logRowId
        )
        if (appContext != null) {
            if (entry.previousTodaySnapshot != null) {
                TrendsStore.restoreSnapshot(appContext, entry.previousTodaySnapshot)
            } else {
                TrendsStore.syncTodayFromProfile(appContext, entry.profile)
            }
            if (entry.previousStreaks != null) {
                TrendsStore.restoreStreaks(appContext, entry.previousStreaks)
            }
        }
        return EngineResult(entry.profile, listOf("Undid last action."))
    }

    suspend fun resetWindowsOnly(nowMs: Long = System.currentTimeMillis()): EngineResult {
        val current = ensureInitializedAndTick(nowMs).updatedProfile
        val resetStats = current.stats.mapValues { (type, stat) ->
            if (!type.hasWorkoutWindow) {
                stat
            } else {
                stat.copy(
                    windowStatus = WindowStatus.OPEN,
                    windowGainedSoFar = 0f,
                    windowExpiresAtMs = nowMs + FitnessConfig.WORKOUT_WINDOW_MS,
                    cooldownEndsAtMs = null,
                    proteinUsedThisCooldown = false
                )
            }
        }
        val updated = current.copy(stats = resetStats, lastUpdatedMs = nowMs)
        val logId = persist(
            updated,
            ActivityLogEntity(
                statType = null,
                actionLabel = "Reset workout windows",
                progressDelta = 0f,
                timestampMs = nowMs
            )
        )
        pushUndo(current, logId)
        return EngineResult(updated, listOf("Strength & Cardio windows reset to OPEN."))
    }

    suspend fun fullReset(nowMs: Long = System.currentTimeMillis()): EngineResult {
        val fresh = FitnessProfile.initial(nowMs)
        dao.resetAll(
            profile = fresh.toEntity(),
            stats = fresh.stats.values.map { it.toEntity() }
        )
        if (appContext != null) {
            TrendsStore.clearAll(appContext)
            TrendsStore.syncTodayFromProfile(appContext, fresh)
        }
        synchronized(undoLock) {
            undoStack.clear()
            _canUndo.value = false
            saveUndoStackLocked()
        }
        return EngineResult(fresh, listOf("App reset to fresh start (Level 1, 0%)."))
    }
    suspend fun getAllLogsOnce(): List<ActivityLogEntity> = dao.getAllLogsOnce()

    suspend fun getCurrentProfileOnce(): FitnessProfile = ensureInitializedAndTick().updatedProfile

    suspend fun restoreBackupState(
        profile: FitnessProfile,
        logs: List<ActivityLogEntity>,
        snapshots: List<DailySnapshot>?,
        streaks: StreakStats?
    ): EngineResult {
        dao.replaceAllWithLogs(
            profile = profile.toEntity(),
            stats = profile.stats.values.map { it.toEntity() },
            logs = logs
        )
        if (appContext != null && snapshots != null && streaks != null) {
            TrendsStore.replaceAll(appContext, snapshots, streaks)
        }
        synchronized(undoLock) {
            undoStack.clear()
            _canUndo.value = false
            saveUndoStackLocked()
        }
        return EngineResult(profile, listOf("Backup restored."))
    }
    private fun pushUndo(
        previousProfile: FitnessProfile,
        logRowId: Long,
        previousTodaySnapshot: DailySnapshot? = null,
        previousStreaks: StreakStats? = null
    ) {
        synchronized(undoLock) {
            if (undoStack.size >= MAX_UNDO_STEPS) {
                undoStack.removeFirst()
            }
            undoStack.addLast(
                UndoEntry(
                    profile = previousProfile,
                    logRowId = logRowId,
                    previousTodaySnapshot = previousTodaySnapshot,
                    previousStreaks = previousStreaks
                )
            )
            _canUndo.value = true
            saveUndoStackLocked()
        }
    }

    private suspend fun persist(profile: FitnessProfile, log: ActivityLogEntity? = null): Long {
        return dao.saveFullState(
            profile = profile.toEntity(),
            stats = profile.stats.values.map { it.toEntity() },
            log = log
        )
    }

    private data class UndoEntry(
        val profile: FitnessProfile,
        val logRowId: Long,
        val previousTodaySnapshot: DailySnapshot? = null,
        val previousStreaks: StreakStats? = null
    )

    companion object {
        private const val MAX_UNDO_STEPS = 15
        private const val PREFS_NAME = "fitness_undo_prefs"
        private const val KEY_UNDO_STACK = "undo_stack_json"

        private val undoLock = Any()
        private val undoStack = ArrayDeque<UndoEntry>()
        private val _canUndo = MutableStateFlow(false)
        private var prefs: SharedPreferences? = null
        private var loadedFromPrefs = false

        private fun ensureUndoLoaded(appContext: Context) {
            synchronized(undoLock) {
                if (prefs == null) {
                    prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                }
                if (loadedFromPrefs) return
                loadedFromPrefs = true

                val raw = prefs?.getString(KEY_UNDO_STACK, null) ?: return
                runCatching {
                    val decoded = decodeUndoStack(raw)
                    undoStack.clear()
                    decoded.forEach { undoStack.addLast(it) }
                    _canUndo.value = undoStack.isNotEmpty()
                }.onFailure {
                    undoStack.clear()
                    _canUndo.value = false
                    prefs?.edit()?.remove(KEY_UNDO_STACK)?.apply()
                }
            }
        }

        private fun saveUndoStackLocked() {
            val encoded = runCatching { encodeUndoStack(undoStack) }.getOrNull() ?: return
            prefs?.edit()?.putString(KEY_UNDO_STACK, encoded)?.apply()
        }

        private fun encodeUndoStack(stack: ArrayDeque<UndoEntry>): String {
            val array = JSONArray()
            for (entry in stack) {
                array.put(
                    JSONObject().apply {
                        put("logRowId", entry.logRowId)
                        put("profile", encodeProfile(entry.profile))
                        if (entry.previousTodaySnapshot != null) {
                            put("todaySnapshot", TrendsStore.encodeSnapshot(entry.previousTodaySnapshot))
                        }
                        if (entry.previousStreaks != null) {
                            put("streaks", TrendsStore.encodeStreaks(entry.previousStreaks))
                        }
                    }
                )
            }
            return array.toString()
        }

        private fun decodeUndoStack(raw: String): List<UndoEntry> {
            val result = mutableListOf<UndoEntry>()
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val entryObj = array.getJSONObject(i)
                val logRowId = entryObj.optLong("logRowId", -1L)
                val profile = decodeProfile(entryObj.getJSONObject("profile"))
                val snapshot = if (entryObj.has("todaySnapshot") && !entryObj.isNull("todaySnapshot")) {
                    TrendsStore.decodeSnapshot(entryObj.getJSONObject("todaySnapshot"))
                } else null
                val streaks = if (entryObj.has("streaks") && !entryObj.isNull("streaks")) {
                    TrendsStore.decodeStreaks(entryObj.getJSONObject("streaks"))
                } else null
                result.add(
                    UndoEntry(
                        profile = profile,
                        logRowId = logRowId,
                        previousTodaySnapshot = snapshot,
                        previousStreaks = streaks
                    )
                )
            }
            return result
        }

        private fun encodeProfile(profile: FitnessProfile): JSONObject {
            val statsObj = JSONObject()
            profile.stats.forEach { (type, stat) ->
                statsObj.put(
                    type.name,
                    JSONObject().apply {
                        put("level", stat.level)
                        put("progress", stat.progress.toDouble())
                        put("tempBoost", stat.tempBoost.toDouble())
                        if (stat.tempBoostExpiresAtMs != null) {
                            put("tempBoostExpiresAtMs", stat.tempBoostExpiresAtMs)
                        }
                        put("windowStatus", stat.windowStatus.name)
                        put("windowGainedSoFar", stat.windowGainedSoFar.toDouble())
                        if (stat.windowExpiresAtMs != null) {
                            put("windowExpiresAtMs", stat.windowExpiresAtMs)
                        }
                        if (stat.cooldownEndsAtMs != null) {
                            put("cooldownEndsAtMs", stat.cooldownEndsAtMs)
                        }
                        put("proteinUsedThisCooldown", stat.proteinUsedThisCooldown)
                    }
                )
            }
            return JSONObject().apply {
                put("isHungry", profile.modifiers.isHungry)
                put("isSleepDeprived", profile.modifiers.isSleepDeprived)
                put("dailyCaloriesIn", profile.dailyCaloriesIn)
                put("dailyCaloriesOut", profile.dailyCaloriesOut)
                put("bodyWeightKg", profile.bodyWeightKg.toDouble())
                put("muscleScore", profile.muscleScore.toDouble())
                put("bodyFatScore", profile.bodyFatScore.toDouble())
                put("lastUpdatedMs", profile.lastUpdatedMs)
                put("stats", statsObj)
            }
        }

        private fun decodeProfile(obj: JSONObject): FitnessProfile {
            val statsObj = obj.getJSONObject("stats")
            val statsMap = mutableMapOf<StatType, StatState>()
            for (type in StatType.entries) {
                if (!statsObj.has(type.name)) continue
                val s = statsObj.getJSONObject(type.name)
                statsMap[type] = StatState(
                    type = type,
                    level = s.getInt("level"),
                    progress = s.getDouble("progress").toFloat(),
                    tempBoost = s.getDouble("tempBoost").toFloat(),
                    tempBoostExpiresAtMs = if (s.has("tempBoostExpiresAtMs") && !s.isNull("tempBoostExpiresAtMs")) {
                        s.getLong("tempBoostExpiresAtMs")
                    } else null,
                    windowStatus = WindowStatus.valueOf(s.getString("windowStatus")),
                    windowGainedSoFar = s.getDouble("windowGainedSoFar").toFloat(),
                    windowExpiresAtMs = if (s.has("windowExpiresAtMs") && !s.isNull("windowExpiresAtMs")) {
                        s.getLong("windowExpiresAtMs")
                    } else null,
                    cooldownEndsAtMs = if (s.has("cooldownEndsAtMs") && !s.isNull("cooldownEndsAtMs")) {
                        s.getLong("cooldownEndsAtMs")
                    } else null,
                    proteinUsedThisCooldown = s.getBoolean("proteinUsedThisCooldown")
                )
            }
            return FitnessProfile(
                stats = statsMap,
                modifiers = HabitModifiers(
                    isHungry = obj.getBoolean("isHungry"),
                    isSleepDeprived = obj.getBoolean("isSleepDeprived")
                ),
                dailyCaloriesIn = obj.getInt("dailyCaloriesIn"),
                dailyCaloriesOut = obj.getInt("dailyCaloriesOut"),
                bodyWeightKg = obj.getDouble("bodyWeightKg").toFloat(),
                muscleScore = obj.getDouble("muscleScore").toFloat(),
                bodyFatScore = obj.getDouble("bodyFatScore").toFloat(),
                lastUpdatedMs = obj.getLong("lastUpdatedMs")
            )
        }
    }
}

private fun StatState?.totalProgress(): Float {
    if (this == null) return 0f
    return (level - FitnessConfig.MIN_LEVEL) * FitnessConfig.PROGRESS_PER_LEVEL + progress
}

private fun FitnessProfileEntity.toDomain(stats: List<StatStateEntity>): FitnessProfile {
    return FitnessProfile(
        stats = stats.associate { it.type to it.toDomain() },
        modifiers = HabitModifiers(isHungry = isHungry, isSleepDeprived = isSleepDeprived),
        dailyCaloriesIn = dailyCaloriesIn,
        dailyCaloriesOut = dailyCaloriesOut,
        bodyWeightKg = bodyWeightKg,
        muscleScore = muscleScore,
        bodyFatScore = bodyFatScore,
        lastUpdatedMs = lastUpdatedMs
    )
}

private fun FitnessProfile.toEntity(): FitnessProfileEntity {
    return FitnessProfileEntity(
        id = 1,
        isHungry = modifiers.isHungry,
        isSleepDeprived = modifiers.isSleepDeprived,
        dailyCaloriesIn = dailyCaloriesIn,
        dailyCaloriesOut = dailyCaloriesOut,
        bodyWeightKg = bodyWeightKg,
        muscleScore = muscleScore,
        bodyFatScore = bodyFatScore,
        lastUpdatedMs = lastUpdatedMs
    )
}

private fun StatStateEntity.toDomain(): StatState {
    return StatState(
        type = type,
        level = level,
        progress = progress,
        tempBoost = tempBoost,
        tempBoostExpiresAtMs = tempBoostExpiresAtMs,
        windowStatus = windowStatus,
        windowGainedSoFar = windowGainedSoFar,
        windowExpiresAtMs = windowExpiresAtMs,
        cooldownEndsAtMs = cooldownEndsAtMs,
        proteinUsedThisCooldown = proteinUsedThisCooldown
    )
}

private fun StatState.toEntity(): StatStateEntity {
    return StatStateEntity(
        type = type,
        level = level,
        progress = progress,
        tempBoost = tempBoost,
        tempBoostExpiresAtMs = tempBoostExpiresAtMs,
        windowStatus = windowStatus,
        windowGainedSoFar = windowGainedSoFar,
        windowExpiresAtMs = windowExpiresAtMs,
        cooldownEndsAtMs = cooldownEndsAtMs,
        proteinUsedThisCooldown = proteinUsedThisCooldown
    )
}
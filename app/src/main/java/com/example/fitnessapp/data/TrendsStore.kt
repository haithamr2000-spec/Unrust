package com.example.fitnessapp.data

import android.content.Context
import android.content.SharedPreferences
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.StatType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

data class DailySnapshot(
    val dateKey: String,
    val caloriesIn: Int = 0,
    val caloriesOut: Int = 0,
    val steps: Long = 0L,
    val bodyWeightKg: Float = 0f,
    val muscleScore: Float = 0f,
    val bodyFatScore: Float = 0f,
    val workoutsLogged: Int = 0,
    val xpGained: Float = 0f
) {
    val isActiveDay: Boolean
        get() = workoutsLogged > 0 || steps >= TrendsStore.ACTIVE_DAY_STEP_GOAL
}

data class StreakStats(
    val strengthCurrent: Int = 0,
    val strengthBest: Int = 0,
    val strengthTotalHits: Int = 0,
    val strengthMisses: Int = 0,
    val cardioCurrent: Int = 0,
    val cardioBest: Int = 0,
    val cardioTotalHits: Int = 0,
    val cardioMisses: Int = 0,
    val activeDayCurrent: Int = 0,
    val activeDayBest: Int = 0
)

data class TrendsState(
    val snapshots: List<DailySnapshot> = emptyList(),
    val streaks: StreakStats = StreakStats()
)

object TrendsStore {

    private const val PREFS_NAME = "fitness_trends_prefs"
    private const val KEY_SNAPSHOTS = "daily_snapshots_json"
    private const val KEY_STREAKS = "streak_stats_json"
    private const val MAX_SNAPSHOT_DAYS = 180
    const val ACTIVE_DAY_STEP_GOAL = 5_000L

    private val lock = Any()
    private val _state = MutableStateFlow(TrendsState())
    private var prefs: SharedPreferences? = null
    private var loaded = false

    fun observe(context: Context): StateFlow<TrendsState> {
        ensureLoaded(context)
        return _state.asStateFlow()
    }

    fun ensureLoaded(context: Context) {
        synchronized(lock) {
            if (prefs == null) {
                prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
            if (loaded) return
            loaded = true

            val loadedSnapshots = loadSnapshotsLocked()
            val loadedStreaks = recomputeActiveDays(loadStreaksLocked(), loadedSnapshots)
            _state.value = TrendsState(snapshots = loadedSnapshots, streaks = loadedStreaks)
        }
    }

    fun getOrCreateTodaySnapshot(
        context: Context,
        profile: FitnessProfile,
        todayKey: String = LocalDate.now().toString()
    ): DailySnapshot {
        ensureLoaded(context)
        synchronized(lock) {
            val existing = _state.value.snapshots.find { it.dateKey == todayKey }
            return existing ?: DailySnapshot(
                dateKey = todayKey,
                caloriesIn = profile.dailyCaloriesIn,
                caloriesOut = profile.dailyCaloriesOut,
                bodyWeightKg = profile.bodyWeightKg,
                muscleScore = profile.muscleScore,
                bodyFatScore = profile.bodyFatScore
            )
        }
    }

    fun getStreaks(context: Context): StreakStats {
        ensureLoaded(context)
        return _state.value.streaks
    }

    fun syncTodayFromProfile(
        context: Context,
        profile: FitnessProfile,
        todayKey: String = LocalDate.now().toString()
    ) {
        ensureLoaded(context)
        synchronized(lock) {
            val existing = _state.value.snapshots.find { it.dateKey == todayKey }
            val updated = (existing ?: DailySnapshot(dateKey = todayKey)).copy(
                caloriesIn = profile.dailyCaloriesIn.coerceAtLeast(0),
                caloriesOut = profile.dailyCaloriesOut.coerceAtLeast(0),
                bodyWeightKg = profile.bodyWeightKg.coerceAtLeast(0f),
                muscleScore = profile.muscleScore.coerceAtLeast(0f),
                bodyFatScore = profile.bodyFatScore.coerceAtLeast(0f)
            )
            upsertSnapshotLocked(updated)
        }
    }

    fun recordWorkout(
        context: Context,
        profile: FitnessProfile,
        xpDelta: Float,
        countAsWorkout: Boolean,
        todayKey: String = LocalDate.now().toString()
    ) {
        ensureLoaded(context)
        synchronized(lock) {
            val existing = _state.value.snapshots.find { it.dateKey == todayKey }
            val updated = (existing ?: DailySnapshot(dateKey = todayKey)).copy(
                caloriesIn = profile.dailyCaloriesIn.coerceAtLeast(0),
                caloriesOut = profile.dailyCaloriesOut.coerceAtLeast(0),
                bodyWeightKg = profile.bodyWeightKg.coerceAtLeast(0f),
                muscleScore = profile.muscleScore.coerceAtLeast(0f),
                bodyFatScore = profile.bodyFatScore.coerceAtLeast(0f),
                workoutsLogged = (existing?.workoutsLogged ?: 0) + if (countAsWorkout) 1 else 0,
                xpGained = (existing?.xpGained ?: 0f) + xpDelta.coerceAtLeast(0f)
            )
            upsertSnapshotLocked(updated)
        }
    }

    fun updateTodaySteps(
        context: Context,
        steps: Long,
        todayKey: String = LocalDate.now().toString()
    ) {
        ensureLoaded(context)
        synchronized(lock) {
            val safeSteps = steps.coerceAtLeast(0L)
            val existing = _state.value.snapshots.find { it.dateKey == todayKey }
            if (existing != null && existing.steps == safeSteps) return
            if (existing == null && safeSteps == 0L) return

            val updated = (existing ?: DailySnapshot(dateKey = todayKey)).copy(steps = safeSteps)
            upsertSnapshotLocked(updated)
        }
    }

    fun recordWindowHit(context: Context, statType: StatType) {
        ensureLoaded(context)
        synchronized(lock) {
            val s = _state.value.streaks
            val updated = when (statType) {
                StatType.STRENGTH -> {
                    val next = s.strengthCurrent + 1
                    s.copy(
                        strengthCurrent = next,
                        strengthBest = max(s.strengthBest, next),
                        strengthTotalHits = s.strengthTotalHits + 1
                    )
                }
                StatType.CARDIO -> {
                    val next = s.cardioCurrent + 1
                    s.copy(
                        cardioCurrent = next,
                        cardioBest = max(s.cardioBest, next),
                        cardioTotalHits = s.cardioTotalHits + 1
                    )
                }
                StatType.FOCUS -> s
            }
            saveStreaksLocked(recomputeActiveDays(updated, _state.value.snapshots))
        }
    }

    fun recordWindowMissed(context: Context, statType: StatType) {
        ensureLoaded(context)
        synchronized(lock) {
            val s = _state.value.streaks
            val updated = when (statType) {
                StatType.STRENGTH -> s.copy(
                    strengthCurrent = 0,
                    strengthMisses = s.strengthMisses + 1
                )
                StatType.CARDIO -> s.copy(
                    cardioCurrent = 0,
                    cardioMisses = s.cardioMisses + 1
                )
                StatType.FOCUS -> s
            }
            saveStreaksLocked(recomputeActiveDays(updated, _state.value.snapshots))
        }
    }

    fun restoreSnapshot(context: Context, snapshot: DailySnapshot) {
        ensureLoaded(context)
        synchronized(lock) {
            upsertSnapshotLocked(snapshot)
        }
    }

    fun restoreStreaks(context: Context, streaks: StreakStats) {
        ensureLoaded(context)
        synchronized(lock) {
            saveStreaksLocked(recomputeActiveDays(streaks, _state.value.snapshots))
        }
    }
    fun replaceAll(
        context: Context,
        snapshots: List<DailySnapshot>,
        streaks: StreakStats
    ) {
        ensureLoaded(context)
        synchronized(lock) {
            val sorted = snapshots
                .associateBy { it.dateKey }
                .values
                .sortedBy { it.dateKey }
                .takeLast(MAX_SNAPSHOT_DAYS)

            val array = JSONArray()
            sorted.forEach { array.put(encodeSnapshot(it)) }
            val updatedStreaks = recomputeActiveDays(streaks, sorted)
            prefs?.edit()
                ?.putString(KEY_SNAPSHOTS, array.toString())
                ?.putString(KEY_STREAKS, encodeStreaks(updatedStreaks).toString())
                ?.apply()

            _state.value = TrendsState(snapshots = sorted, streaks = updatedStreaks)
        }
    }
    fun clearAll(context: Context) {
        ensureLoaded(context)
        synchronized(lock) {
            prefs?.edit()
                ?.remove(KEY_SNAPSHOTS)
                ?.remove(KEY_STREAKS)
                ?.apply()
            _state.value = TrendsState()
        }
    }

    fun buildPreviewState(anchorWeightKg: Float): TrendsState {
        val baseWeight = if (anchorWeightKg in 30f..250f) anchorWeightKg else 85f
        val today = LocalDate.now()
        val weightOffsets = listOf(
            1.4f, 1.3f, 1.1f, 1.2f, 0.9f, 0.8f, 0.7f,
            0.6f, 0.5f, 0.4f, 0.3f, 0.2f, 0.1f, 0.0f
        )
        val calInSeries = listOf(
            2350, 2100, 2450, 2000, 2200, 2550, 2050,
            2150, 2300, 1950, 2250, 2100, 2400, 2050
        )
        val calOutSeries = listOf(
            2600, 2500, 2300, 2650, 2550, 2250, 2700,
            2550, 2450, 2600, 2750, 2450, 2650, 2550
        )
        val stepSeries = listOf(
            6400L, 8200L, 4100L, 10600L, 7300L, 3800L, 11200L,
            9100L, 5400L, 10200L, 8700L, 4900L, 12100L, 7600L
        )
        val workoutSeries = listOf(1, 1, 0, 1, 1, 0, 2, 1, 0, 1, 1, 0, 1, 1)
        val xpSeries = listOf(34f, 20f, 0f, 34f, 34f, 0f, 54f, 34f, 0f, 20f, 34f, 0f, 34f, 20f)

        val snapshots = (0 until 14).map { idx ->
            val day = today.minusDays((13 - idx).toLong())
            DailySnapshot(
                dateKey = day.toString(),
                caloriesIn = calInSeries[idx],
                caloriesOut = calOutSeries[idx],
                steps = stepSeries[idx],
                bodyWeightKg = ((baseWeight + weightOffsets[idx]) * 10f).roundToInt() / 10f,
                muscleScore = 62f + idx * 0.25f,
                bodyFatScore = (22f - idx * 0.12f).coerceAtLeast(10f),
                workoutsLogged = workoutSeries[idx],
                xpGained = xpSeries[idx]
            )
        }
        val streaks = recomputeActiveDays(
            StreakStats(
                strengthCurrent = 4,
                strengthBest = 6,
                strengthTotalHits = 11,
                strengthMisses = 2,
                cardioCurrent = 3,
                cardioBest = 5,
                cardioTotalHits = 9,
                cardioMisses = 2
            ),
            snapshots
        )
        return TrendsState(snapshots = snapshots, streaks = streaks)
    }

    fun encodeSnapshot(s: DailySnapshot): JSONObject {
        return JSONObject().apply {
            put("dateKey", s.dateKey)
            put("caloriesIn", s.caloriesIn)
            put("caloriesOut", s.caloriesOut)
            put("steps", s.steps)
            put("bodyWeightKg", s.bodyWeightKg.toDouble())
            put("muscleScore", s.muscleScore.toDouble())
            put("bodyFatScore", s.bodyFatScore.toDouble())
            put("workoutsLogged", s.workoutsLogged)
            put("xpGained", s.xpGained.toDouble())
        }
    }

    fun decodeSnapshot(obj: JSONObject): DailySnapshot {
        return DailySnapshot(
            dateKey = obj.getString("dateKey"),
            caloriesIn = obj.optInt("caloriesIn", 0),
            caloriesOut = obj.optInt("caloriesOut", 0),
            steps = obj.optLong("steps", 0L),
            bodyWeightKg = obj.optDouble("bodyWeightKg", 0.0).toFloat(),
            muscleScore = obj.optDouble("muscleScore", 0.0).toFloat(),
            bodyFatScore = obj.optDouble("bodyFatScore", 0.0).toFloat(),
            workoutsLogged = obj.optInt("workoutsLogged", 0),
            xpGained = obj.optDouble("xpGained", 0.0).toFloat()
        )
    }

    fun encodeStreaks(s: StreakStats): JSONObject {
        return JSONObject().apply {
            put("strengthCurrent", s.strengthCurrent)
            put("strengthBest", s.strengthBest)
            put("strengthTotalHits", s.strengthTotalHits)
            put("strengthMisses", s.strengthMisses)
            put("cardioCurrent", s.cardioCurrent)
            put("cardioBest", s.cardioBest)
            put("cardioTotalHits", s.cardioTotalHits)
            put("cardioMisses", s.cardioMisses)
            put("activeDayCurrent", s.activeDayCurrent)
            put("activeDayBest", s.activeDayBest)
        }
    }

    fun decodeStreaks(obj: JSONObject): StreakStats {
        return StreakStats(
            strengthCurrent = obj.optInt("strengthCurrent", 0),
            strengthBest = obj.optInt("strengthBest", 0),
            strengthTotalHits = obj.optInt("strengthTotalHits", 0),
            strengthMisses = obj.optInt("strengthMisses", 0),
            cardioCurrent = obj.optInt("cardioCurrent", 0),
            cardioBest = obj.optInt("cardioBest", 0),
            cardioTotalHits = obj.optInt("cardioTotalHits", 0),
            cardioMisses = obj.optInt("cardioMisses", 0),
            activeDayCurrent = obj.optInt("activeDayCurrent", 0),
            activeDayBest = obj.optInt("activeDayBest", 0)
        )
    }

    private fun upsertSnapshotLocked(snapshot: DailySnapshot) {
        val map = _state.value.snapshots.associateBy { it.dateKey }.toMutableMap()
        map[snapshot.dateKey] = snapshot
        val sorted = map.values
            .sortedBy { it.dateKey }
            .takeLast(MAX_SNAPSHOT_DAYS)

        val array = JSONArray()
        sorted.forEach { array.put(encodeSnapshot(it)) }
        prefs?.edit()?.putString(KEY_SNAPSHOTS, array.toString())?.apply()

        val updatedStreaks = recomputeActiveDays(_state.value.streaks, sorted)
        val streaksObj = encodeStreaks(updatedStreaks)
        prefs?.edit()?.putString(KEY_STREAKS, streaksObj.toString())?.apply()

        _state.value = TrendsState(snapshots = sorted, streaks = updatedStreaks)
    }

    private fun saveStreaksLocked(streaks: StreakStats) {
        prefs?.edit()?.putString(KEY_STREAKS, encodeStreaks(streaks).toString())?.apply()
        _state.value = _state.value.copy(streaks = streaks)
    }

    private fun loadSnapshotsLocked(): List<DailySnapshot> {
        val raw = prefs?.getString(KEY_SNAPSHOTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val list = mutableListOf<DailySnapshot>()
            for (i in 0 until array.length()) {
                list.add(decodeSnapshot(array.getJSONObject(i)))
            }
            list.sortedBy { it.dateKey }.takeLast(MAX_SNAPSHOT_DAYS)
        }.getOrDefault(emptyList())
    }

    private fun loadStreaksLocked(): StreakStats {
        val raw = prefs?.getString(KEY_STREAKS, null) ?: return StreakStats()
        return runCatching {
            decodeStreaks(JSONObject(raw))
        }.getOrDefault(StreakStats())
    }

    private fun recomputeActiveDays(base: StreakStats, snapshots: List<DailySnapshot>): StreakStats {
        val activeDates = snapshots
            .filter { it.isActiveDay }
            .mapNotNull { runCatching { LocalDate.parse(it.dateKey) }.getOrNull() }
            .toSortedSet()

        if (activeDates.isEmpty()) {
            return base.copy(activeDayCurrent = 0, activeDayBest = max(base.activeDayBest, 0))
        }

        // Best consecutive active-day run across recorded history
        var best = 1
        var run = 1
        var prev: LocalDate? = null
        for (date in activeDates) {
            if (prev != null && prev.plusDays(1) == date) {
                run++
                if (run > best) best = run
            } else {
                run = 1
            }
            prev = date
        }

        // Current streak stays alive if today or yesterday was active
        val today = LocalDate.now()
        var cursor = if (activeDates.contains(today)) today else today.minusDays(1)
        var current = 0
        while (activeDates.contains(cursor)) {
            current++
            cursor = cursor.minusDays(1)
        }

        return base.copy(
            activeDayCurrent = current,
            activeDayBest = max(base.activeDayBest, best)
        )
    }
}
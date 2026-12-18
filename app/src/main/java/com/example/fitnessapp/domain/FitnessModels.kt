package com.example.fitnessapp.domain
/**
 * The three core stats mirroring the GTA 6 Fitness app.
 * - STRENGTH: Decays if workout windows are missed.
 * - CARDIO: Decays if workout windows are missed.
 * - FOCUS: Permanent — no workout window, never decays.
 */
enum class StatType(val hasWorkoutWindow: Boolean) {
    STRENGTH(hasWorkoutWindow = true),
    CARDIO(hasWorkoutWindow = true),
    FOCUS(hasWorkoutWindow = false)
}

/**
 * Tunable game-balance constants in one place so you can tweak them easily later.
 */
object FitnessConfig {
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 4

    // Progress inside a single level runs from 0f to 100f.
    const val PROGRESS_PER_LEVEL = 100f

    // White line cap: max base progress you can gain per workout window (~33% of a level).
    const val DAILY_GAIN_CAP = 33.3f

    // Default active Workout Window duration before decay triggers (4 days).
    const val DEFAULT_WORKOUT_WINDOW_MS: Long = 4L * 24L * 60L * 60L * 1_000L

    @Volatile
    var WORKOUT_WINDOW_MS: Long = DEFAULT_WORKOUT_WINDOW_MS

    // Default recovery cooldown after completing a window (24 hours).
    const val RECOVERY_COOLDOWN_MS = 24L * 60 * 60 * 1000

    // How much progress is lost if a Workout Window expires without completion.
    const val MISSED_WINDOW_DECAY = 15f

    // Penalty multipliers when hungry or sleep-deprived.
    const val HUNGRY_MULTIPLIER = 0.75f
    const val SLEEP_DEPRIVED_MULTIPLIER = 0.75f
}

/**
 * Represents the lifecycle of a single stat's Workout Window.
 */
enum class WindowStatus {
    NO_WINDOW,   // Used for Focus (always trainable, no decay)
    OPEN,        // Draining timer is active; training fills up to the white line
    COOLDOWN,    // White line reached; waiting for recovery before next window
    PAUSED       // Optional real-world "Vacation / Sick Day" pause
}

/**
 * Immutable snapshot of one stat (Strength, Cardio, or Focus).
 */
data class StatState(
    val type: StatType,
    val level: Int = FitnessConfig.MIN_LEVEL,
    val progress: Float = 0f, // 0f..100f within the current level

    // Temporary visual boost (e.g., coffee, shake, meal) that sits on top of base progress
    val tempBoost: Float = 0f,
    val tempBoostExpiresAtMs: Long? = null,

    // Window & cooldown tracking (ignored for FOCUS)
    val windowStatus: WindowStatus = if (type.hasWorkoutWindow) WindowStatus.OPEN else WindowStatus.NO_WINDOW,
    val windowGainedSoFar: Float = 0f, // Tracks progress toward the white line (DAILY_GAIN_CAP)
    val windowExpiresAtMs: Long? = null,
    val cooldownEndsAtMs: Long? = null,
    val proteinUsedThisCooldown: Boolean = false
) {
    /** Total progress shown visually in the ring (clamped to 100f). */
    val displayProgress: Float
        get() = (progress + tempBoost).coerceIn(0f, FitnessConfig.PROGRESS_PER_LEVEL)

    /** True if the user has already reached the white line for the current window. */
    val isDailyCapReached: Boolean
        get() = type.hasWorkoutWindow && windowGainedSoFar >= FitnessConfig.DAILY_GAIN_CAP
}

/**
 * Daily habit modifiers that affect training efficiency.
 */
data class HabitModifiers(
    val isHungry: Boolean = false,
    val isSleepDeprived: Boolean = false
) {
    val multiplier: Float
        get() {
            var mult = 1.0f
            if (isHungry) mult *= FitnessConfig.HUNGRY_MULTIPLIER
            if (isSleepDeprived) mult *= FitnessConfig.SLEEP_DEPRIVED_MULTIPLIER
            return mult
        }
}

/**
 * Full app state snapshot passed into and returned from FitnessEngine.
 */
data class FitnessProfile(
    val stats: Map<StatType, StatState>,
    val modifiers: HabitModifiers = HabitModifiers(),
    val dailyCaloriesIn: Int = 0,
    val dailyCaloriesOut: Int = 0,
    val bodyWeightKg: Float = 100f,
    val muscleScore: Float = 50f,
    val bodyFatScore: Float = 25f,
    val lastUpdatedMs: Long = System.currentTimeMillis()
) {
    val netCalories: Int
        get() = dailyCaloriesIn - dailyCaloriesOut

    companion object {
        fun initial(nowMs: Long = System.currentTimeMillis()): FitnessProfile {
            val defaultStats = mapOf(
                StatType.STRENGTH to StatState(
                    type = StatType.STRENGTH,
                    windowStatus = WindowStatus.OPEN,
                    windowExpiresAtMs = nowMs + FitnessConfig.WORKOUT_WINDOW_MS
                ),
                StatType.CARDIO to StatState(
                    type = StatType.CARDIO,
                    windowStatus = WindowStatus.OPEN,
                    windowExpiresAtMs = nowMs + FitnessConfig.WORKOUT_WINDOW_MS
                ),
                StatType.FOCUS to StatState(
                    type = StatType.FOCUS,
                    windowStatus = WindowStatus.NO_WINDOW
                )
            )
            return FitnessProfile(stats = defaultStats, lastUpdatedMs = nowMs)
        }
    }
}

/**
 * Result wrapper so your UI knows what happened (for toasts, haptics, or animations).
 */
data class EngineResult(
    val updatedProfile: FitnessProfile,
    val events: List<String> = emptyList()
)
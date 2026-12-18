package com.example.fitnessapp.domain
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin state machine for all GTA 6-style fitness calculations.
 * Every function returns a new immutable EngineResult without mutating input state.
 */
object FitnessEngine {

    /**
     * Call this whenever the app opens or resumes (or before any action)
     * to expire temp boosts, finish cooldowns, and apply decay for missed windows.
     */
    fun tick(profile: FitnessProfile, nowMs: Long = System.currentTimeMillis()): EngineResult {
        val events = mutableListOf<String>()
        val updatedStats = profile.stats.toMutableMap()

        updatedStats.forEach { (type, stat) ->
            var current = stat

            // 1. Clear expired temporary buffs (coffee/food/shakes)
            val boostExpiry = current.tempBoostExpiresAtMs
            if (current.tempBoost > 0f && boostExpiry != null && nowMs >= boostExpiry) {
                current = current.copy(tempBoost = 0f, tempBoostExpiresAtMs = null)
                events.add("${type.name} temporary boost expired.")
            }

            // Focus has no workout window or decay
            if (!type.hasWorkoutWindow || current.windowStatus == WindowStatus.PAUSED) {
                updatedStats[type] = current
                return@forEach
            }

            // 2. Check if recovery cooldown finished -> open a new Workout Window
            if (current.windowStatus == WindowStatus.COOLDOWN) {
                val cooldownEnd = current.cooldownEndsAtMs
                if (cooldownEnd != null && nowMs >= cooldownEnd) {
                    current = current.copy(
                        windowStatus = WindowStatus.OPEN,
                        windowGainedSoFar = 0f,
                        windowExpiresAtMs = nowMs + FitnessConfig.WORKOUT_WINDOW_MS,
                        cooldownEndsAtMs = null,
                        proteinUsedThisCooldown = false
                    )
                    events.add("${type.name} recovery complete! Workout window is now open.")
                }
            }

            // 3. Check if an OPEN Workout Window expired -> apply decay and open next window
            if (current.windowStatus == WindowStatus.OPEN) {
                val windowExpiry = current.windowExpiresAtMs
                if (windowExpiry != null && nowMs >= windowExpiry) {
                    val decayed = applyProgressDelta(current, -FitnessConfig.MISSED_WINDOW_DECAY)
                    current = decayed.copy(
                        windowGainedSoFar = 0f,
                        windowExpiresAtMs = nowMs + FitnessConfig.WORKOUT_WINDOW_MS
                    )
                    events.add("Missed ${type.name} window: -${FitnessConfig.MISSED_WINDOW_DECAY} progress.")
                }
            }

            updatedStats[type] = current
        }

        return EngineResult(
            updatedProfile = profile.copy(stats = updatedStats, lastUpdatedMs = nowMs),
            events = events
        )
    }

    /**
     * Logs a workout or activity for Strength, Cardio, or Focus.
     *
     * @param baseGain Raw progress points before hunger/sleep modifiers (e.g., 15f–35f).
     */
    fun logActivity(
        profile: FitnessProfile,
        statType: StatType,
        baseGain: Float,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        // First advance timers so cooldowns/expirations are up to date
        val ticked = tick(profile, nowMs)
        val currentProfile = ticked.updatedProfile
        val events = ticked.events.toMutableList()
        val stat = currentProfile.stats[statType] ?: return ticked

        if (baseGain <= 0f) return ticked

        // FOCUS never has a cooldown or white-line cap
        if (!statType.hasWorkoutWindow) {
            val modifiedGain = baseGain * currentProfile.modifiers.multiplier
            val updatedStat = applyProgressDelta(stat, modifiedGain)
            val newMap = currentProfile.stats.toMutableMap().apply { put(statType, updatedStat) }
            events.add("Logged ${statType.name}: +${"%.1f".format(modifiedGain)} progress.")
            return EngineResult(currentProfile.copy(stats = newMap, lastUpdatedMs = nowMs), events)
        }

        // Reject gains if currently on recovery cooldown
        if (stat.windowStatus == WindowStatus.COOLDOWN) {
            events.add("${statType.name} is still recovering. Drink protein or wait for the window to open.")
            return EngineResult(currentProfile, events)
        }

        if (stat.windowStatus == WindowStatus.PAUSED) {
            events.add("${statType.name} window is paused.")
            return EngineResult(currentProfile, events)
        }

        // Apply hunger/sleep modifier
        val modifiedGain = baseGain * currentProfile.modifiers.multiplier

        // Enforce the white line (DAILY_GAIN_CAP)
        val remainingCap = max(0f, FitnessConfig.DAILY_GAIN_CAP - stat.windowGainedSoFar)
        if (remainingCap <= 0f) {
            events.add("${statType.name} daily cap reached.")
            return EngineResult(currentProfile, events)
        }

        val actualGain = min(modifiedGain, remainingCap)
        var updatedStat = applyProgressDelta(stat, actualGain)
        val newWindowGain = stat.windowGainedSoFar + actualGain

        updatedStat = updatedStat.copy(windowGainedSoFar = newWindowGain)
        events.add("Logged ${statType.name}: +${"%.1f".format(actualGain)} progress.")

        // Once the white line is hit, transition immediately into COOLDOWN
        if (newWindowGain >= FitnessConfig.DAILY_GAIN_CAP) {
            updatedStat = updatedStat.copy(
                windowStatus = WindowStatus.COOLDOWN,
                windowExpiresAtMs = null,
                cooldownEndsAtMs = nowMs + FitnessConfig.RECOVERY_COOLDOWN_MS,
                proteinUsedThisCooldown = false
            )
            events.add("${statType.name} daily cap hit! Recovery cooldown started (24h).")
        }

        val newMap = currentProfile.stats.toMutableMap().apply { put(statType, updatedStat) }
        return EngineResult(currentProfile.copy(stats = newMap, lastUpdatedMs = nowMs), events)
    }

    /**
     * Applies the GTA 6 "Protein Shortcut":
     * Cuts the remaining recovery cooldown by 50% (once per cooldown cycle).
     */
    fun logProtein(
        profile: FitnessProfile,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val ticked = tick(profile, nowMs)
        val currentProfile = ticked.updatedProfile
        val events = ticked.events.toMutableList()
        val updatedStats = currentProfile.stats.toMutableMap()

        var reducedAny = false
        updatedStats.forEach { (type, stat) ->
            if (stat.windowStatus == WindowStatus.COOLDOWN && !stat.proteinUsedThisCooldown) {
                val cooldownEnd = stat.cooldownEndsAtMs ?: return@forEach
                val remainingMs = max(0L, cooldownEnd - nowMs)
                val newEndMs = nowMs + (remainingMs / 2L)

                updatedStats[type] = stat.copy(
                    cooldownEndsAtMs = newEndMs,
                    proteinUsedThisCooldown = true
                )
                events.add("Protein bonus: ${type.name} cooldown cut by 50%!")
                reducedAny = true
            }
        }

        if (!reducedAny) {
            events.add("Protein logged (no active eligible cooldown to cut).")
        }

        return EngineResult(
            updatedProfile = currentProfile.copy(stats = updatedStats, lastUpdatedMs = nowMs),
            events = events
        )
    }

    /**
     * Adds a temporary visual boost (e.g., coffee for Focus, meal/shake for Strength/Cardio).
     */
    fun applyTempBoost(
        profile: FitnessProfile,
        statType: StatType,
        boostAmount: Float,
        durationMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val stat = profile.stats[statType] ?: return EngineResult(profile)
        val updatedStat = stat.copy(
            tempBoost = boostAmount.coerceIn(0f, 30f),
            tempBoostExpiresAtMs = nowMs + durationMs
        )
        val newMap = profile.stats.toMutableMap().apply { put(statType, updatedStat) }
        return EngineResult(
            updatedProfile = profile.copy(stats = newMap, lastUpdatedMs = nowMs),
            events = listOf("Applied +${"%.0f".format(boostAmount)} temp boost to ${statType.name}.")
        )
    }

    /**
     * Toggles real-world pause mode (useful for sick days, travel, or busy weeks).
     */
    fun setPauseMode(
        profile: FitnessProfile,
        paused: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): EngineResult {
        val updatedStats = profile.stats.mapValues { (type, stat) ->
            if (!type.hasWorkoutWindow) return@mapValues stat
            if (paused) {
                stat.copy(windowStatus = WindowStatus.PAUSED)
            } else {
                stat.copy(
                    windowStatus = WindowStatus.OPEN,
                    windowExpiresAtMs = nowMs + FitnessConfig.WORKOUT_WINDOW_MS
                )
            }
        }
        return EngineResult(
            updatedProfile = profile.copy(stats = updatedStats, lastUpdatedMs = nowMs),
            events = listOf(if (paused) "Workout windows paused." else "Workout windows resumed.")
        )
    }

    /**
     * Handles leveling up (1 -> 4) and leveling down on decay.
     */
    private fun applyProgressDelta(stat: StatState, delta: Float): StatState {
        var level = stat.level
        var progress = stat.progress + delta

        // Level up if crossing 100f
        while (progress >= FitnessConfig.PROGRESS_PER_LEVEL && level < FitnessConfig.MAX_LEVEL) {
            progress -= FitnessConfig.PROGRESS_PER_LEVEL
            level += 1
        }

        // Cap progress at max level
        if (level == FitnessConfig.MAX_LEVEL && progress > FitnessConfig.PROGRESS_PER_LEVEL) {
            progress = FitnessConfig.PROGRESS_PER_LEVEL
        }

        // Level down if decaying below 0f
        while (progress < 0f && level > FitnessConfig.MIN_LEVEL) {
            level -= 1
            progress += FitnessConfig.PROGRESS_PER_LEVEL
        }

        // Floor at Level 1, 0 progress
        if (level == FitnessConfig.MIN_LEVEL && progress < 0f) {
            progress = 0f
        }

        return stat.copy(level = level, progress = progress)
    }
}
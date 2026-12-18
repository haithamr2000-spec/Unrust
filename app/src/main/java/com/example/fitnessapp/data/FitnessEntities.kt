package com.example.fitnessapp.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus

@Entity(tableName = "fitness_profile")
data class FitnessProfileEntity(
    @PrimaryKey val id: Int = 1,
    val isHungry: Boolean = false,
    val isSleepDeprived: Boolean = false,
    val dailyCaloriesIn: Int = 0,
    val dailyCaloriesOut: Int = 0,
    val bodyWeightKg: Float = 100f,
    val muscleScore: Float = 50f,
    val bodyFatScore: Float = 25f,
    val lastUpdatedMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "stat_states")
data class StatStateEntity(
    @PrimaryKey val type: StatType,
    val level: Int,
    val progress: Float,
    val tempBoost: Float,
    val tempBoostExpiresAtMs: Long?,
    val windowStatus: WindowStatus,
    val windowGainedSoFar: Float,
    val windowExpiresAtMs: Long?,
    val cooldownEndsAtMs: Long?,
    val proteinUsedThisCooldown: Boolean
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val statType: StatType?,
    val actionLabel: String,
    val progressDelta: Float,
    val timestampMs: Long = System.currentTimeMillis()
)
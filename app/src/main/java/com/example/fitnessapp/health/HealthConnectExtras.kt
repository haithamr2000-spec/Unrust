package com.example.fitnessapp.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class HealthConnectBodyCaloriesSnapshot(
    val caloriesIn: Int? = null,
    val caloriesOut: Int? = null,
    val caloriesOutIsTotal: Boolean = false,
    val weightKg: Float? = null,
    val bodyFatPct: Float? = null,
    val leanBodyMassKg: Float? = null,
    val grantedExtrasCount: Int = 0
) {
    val hasAnyData: Boolean
        get() = caloriesIn != null ||
                caloriesOut != null ||
                weightKg != null ||
                bodyFatPct != null ||
                leanBodyMassKg != null
}

object HealthConnectExtras {

    val PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(NutritionRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
        HealthPermission.getReadPermission(LeanBodyMassRecord::class)
    )

    suspend fun readTodayCaloriesAndLatestBody(context: Context): HealthConnectBodyCaloriesSnapshot {
        if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) {
            return HealthConnectBodyCaloriesSnapshot()
        }

        val client = HealthConnectClient.getOrCreate(context)
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())

        val hasNutrition = HealthPermission.getReadPermission(NutritionRecord::class) in granted
        val hasTotalCal = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted
        val hasActiveCal = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted
        val hasWeight = HealthPermission.getReadPermission(WeightRecord::class) in granted
        val hasBodyFat = HealthPermission.getReadPermission(BodyFatRecord::class) in granted
        val hasLeanMass = HealthPermission.getReadPermission(LeanBodyMassRecord::class) in granted

        val grantedExtrasCount = listOf(
            hasNutrition, hasTotalCal, hasActiveCal, hasWeight, hasBodyFat, hasLeanMass
        ).count { it }

        val now = Instant.now()
        val startOfDay = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
        val todayFilter = TimeRangeFilter.between(startOfDay, now)

        // Stay within the default 30-day history limit unless READ_HEALTH_DATA_HISTORY is granted
        val bodyFilter = TimeRangeFilter.between(now.minus(Duration.ofDays(29)), now)

        // 1. Calories In (NutritionRecord sum for today)
        val caloriesIn = if (hasNutrition) {
            runCatching {
                val agg = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(NutritionRecord.ENERGY_TOTAL),
                        timeRangeFilter = todayFilter
                    )
                )
                agg[NutritionRecord.ENERGY_TOTAL]?.inKilocalories?.roundToInt()?.takeIf { it > 0 }
            }.getOrNull()
        } else {
            null
        }

        // 2. Calories Out (prefer Total = Active + BMR; fall back to Active calories)
        var caloriesOut: Int? = null
        var caloriesOutIsTotal = false
        if (hasTotalCal) {
            caloriesOut = runCatching {
                val agg = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL),
                        timeRangeFilter = todayFilter
                    )
                )
                agg[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.roundToInt()?.takeIf { it > 0 }
            }.getOrNull()
            if (caloriesOut != null) {
                caloriesOutIsTotal = true
            }
        }
        if (caloriesOut == null && hasActiveCal) {
            caloriesOut = runCatching {
                val agg = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                        timeRangeFilter = todayFilter
                    )
                )
                agg[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt()?.takeIf { it > 0 }
            }.getOrNull()
        }

        // 3. Latest Weight (kg)
        val weightKg = if (hasWeight) {
            runCatching {
                val resp = client.readRecords(
                    ReadRecordsRequest(
                        recordType = WeightRecord::class,
                        timeRangeFilter = bodyFilter,
                        ascendingOrder = false,
                        pageSize = 1
                    )
                )
                resp.records.firstOrNull()?.weight?.inKilograms?.toFloat()
            }.getOrNull()
        } else {
            null
        }

        // 4. Latest Body Fat (%)
        val bodyFatPct = if (hasBodyFat) {
            runCatching {
                val resp = client.readRecords(
                    ReadRecordsRequest(
                        recordType = BodyFatRecord::class,
                        timeRangeFilter = bodyFilter,
                        ascendingOrder = false,
                        pageSize = 1
                    )
                )
                resp.records.firstOrNull()?.percentage?.value?.toFloat()
            }.getOrNull()
        } else {
            null
        }

        // 5. Latest Lean Body Mass (kg) — mapped to Muscle Score (0–100%) in repository
        val leanMassKg = if (hasLeanMass) {
            runCatching {
                val resp = client.readRecords(
                    ReadRecordsRequest(
                        recordType = LeanBodyMassRecord::class,
                        timeRangeFilter = bodyFilter,
                        ascendingOrder = false,
                        pageSize = 1
                    )
                )
                resp.records.firstOrNull()?.mass?.inKilograms?.toFloat()
            }.getOrNull()
        } else {
            null
        }

        return HealthConnectBodyCaloriesSnapshot(
            caloriesIn = caloriesIn,
            caloriesOut = caloriesOut,
            caloriesOutIsTotal = caloriesOutIsTotal,
            weightKg = weightKg,
            bodyFatPct = bodyFatPct,
            leanBodyMassKg = leanMassKg,
            grantedExtrasCount = grantedExtrasCount
        )
    }
}
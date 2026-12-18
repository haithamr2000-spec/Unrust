package com.example.fitnessapp.health

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.fitnessapp.data.FitnessRepository
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import com.example.fitnessapp.notifications.FitnessNotificationScheduler
import com.example.fitnessapp.widget.FitnessWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class HealthConnectStatus {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

data class StepMilestone(
    val steps: Int,
    val shortLabel: String,
    val xpGain: Float
)

data class HealthConnectUiState(
    val status: HealthConnectStatus = HealthConnectStatus.UNAVAILABLE,
    val grantedCount: Int = 0,
    val totalPermissions: Int = HealthConnectManager.REQUIRED_PERMISSIONS.size,
    val isSyncing: Boolean = false,
    val todaySteps: Long = 0L,
    val todayActiveCalories: Int = 0,
    val todayEstimatedStepCalories: Int = 0,
    val todayAutoCaloriesOutApplied: Int = 0,
    val usingEstimatedStepCalories: Boolean = false,
    val claimedStepMilestones: Set<Int> = emptySet(),
    val pendingStepMilestones: Set<Int> = emptySet(),
    val todaySleepMinutes: Long? = null,
    val lastSyncedWorkoutsCount: Int = 0,
    val lastSyncedAtMs: Long? = null,
    val lastSyncSource: String? = null,
    val autoSyncEnabled: Boolean = false,
    val autoSyncIntervalMinutes: Long = 60L,
    val backgroundSupported: Boolean = false,
    val backgroundPermissionGranted: Boolean = false,
    val lastBackgroundStatus: String? = null
)

data class SyncedWorkout(
    val recordId: String,
    val statType: StatType,
    val baseGain: Float,
    val label: String,
    val durationMinutes: Long
)

data class HealthSyncPayload(
    val dateKey: String,
    val stepsGranted: Boolean,
    val activeCaloriesGranted: Boolean,
    val sleepGranted: Boolean,
    val exerciseGranted: Boolean,
    val todaySteps: Long,
    val todayActiveCalories: Int,
    val previousAutoCaloriesOut: Int,
    val unclaimedStepMilestones: List<StepMilestone>,
    val sleepDataFound: Boolean,
    val todaySleepMinutes: Long?,
    val newWorkouts: List<SyncedWorkout>,
    val stepsDebugInfo: String = ""
)

data class SyncOutcome(
    val succeeded: Boolean,
    val message: String,
    val updatedProfile: FitnessProfile? = null,
    val retryLater: Boolean = false
)

object HealthConnectManager {

    private const val PREFS_NAME = "health_connect_sync_prefs"
    private const val KEY_LAST_DATE = "last_synced_date"
    private const val KEY_LAST_BALANCE_DATE = "last_calorie_balance_date"
    private const val KEY_LAST_STEPS = "last_synced_steps"
    private const val KEY_LAST_ACTIVE_KCAL = "last_synced_active_kcal"
    private const val KEY_LAST_EST_STEP_KCAL = "last_synced_est_step_kcal"
    private const val KEY_LAST_AUTO_KCAL_OUT = "last_auto_kcal_out_applied"
    private const val KEY_USING_EST_KCAL = "last_using_est_kcal"
    private const val KEY_CLAIMED_MILESTONES_JSON = "claimed_step_milestones_json"
    private const val KEY_LAST_SLEEP_MINUTES = "last_synced_sleep_minutes"
    private const val KEY_HAS_SLEEP = "last_synced_has_sleep"
    private const val KEY_LAST_WORKOUT_COUNT = "last_synced_workout_count"
    private const val KEY_LAST_SYNC_TIME = "last_synced_time_ms"
    private const val KEY_LAST_SYNC_SOURCE = "last_sync_source"
    private const val KEY_SYNCED_EXERCISE_IDS = "synced_exercise_ids_json"
    private const val KEY_AUTO_SYNC_ENABLED = "auto_sync_enabled"
    private const val KEY_AUTO_SYNC_INTERVAL_MIN = "auto_sync_interval_minutes"
    private const val KEY_LAST_BG_STATUS = "last_background_status"
    private const val MAX_STORED_IDS = 200
    private const val MIN_WORKOUT_MINUTES = 5L
    private const val MAX_RECORD_PAGES = 5
    private const val WALKING_KCAL_PER_STEP_PER_KG = 0.0004f
    const val LOW_SLEEP_THRESHOLD_MINUTES = 360L

    val AUTO_SYNC_INTERVAL_OPTIONS_MINUTES: List<Long> = listOf(30L, 60L, 120L, 240L)

    val STEP_MILESTONES: List<StepMilestone> = listOf(
        StepMilestone(steps = 5_000, shortLabel = "5k", xpGain = 10f),
        StepMilestone(steps = 8_000, shortLabel = "8k", xpGain = 12f),
        StepMilestone(steps = 10_000, shortLabel = "10k", xpGain = 12f)
    )

    val PERMISSION_STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)
    val PERMISSION_EXERCISE: String = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    val PERMISSION_SLEEP: String = HealthPermission.getReadPermission(SleepSessionRecord::class)
    val PERMISSION_ACTIVE_CALORIES: String = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    const val PERMISSION_READ_BACKGROUND: String = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

    val REQUIRED_PERMISSIONS: Set<String> = setOf(
        PERMISSION_STEPS,
        PERMISSION_EXERCISE,
        PERMISSION_SLEEP,
        PERMISSION_ACTIVE_CALORIES
    ) + HealthConnectExtras.PERMISSIONS

    private val syncMutex = Mutex()
    private val _syncVersion = MutableStateFlow(0L)
    val syncVersion: StateFlow<Long> = _syncVersion.asStateFlow()

    fun estimateStepCalories(steps: Long, bodyWeightKg: Float): Int {
        if (steps <= 0L) return 0
        val safeWeight = bodyWeightKg.coerceIn(30f, 250f)
        return (steps.toFloat() * safeWeight * WALKING_KCAL_PER_STEP_PER_KG).toInt().coerceAtLeast(0)
    }

    fun formatIntervalShort(minutes: Long): String {
        return when {
            minutes >= 60L && minutes % 60L == 0L -> "${minutes / 60L}h"
            else -> "${minutes}m"
        }
    }

    fun isAutoSyncEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SYNC_ENABLED, false)
    }

    fun getAutoSyncIntervalMinutes(context: Context): Long {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_AUTO_SYNC_INTERVAL_MIN, 60L)
        return if (saved in AUTO_SYNC_INTERVAL_OPTIONS_MINUTES) saved else 60L
    }

    fun setAutoSyncEnabled(context: Context, enabled: Boolean) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_SYNC_ENABLED, enabled)
        if (!enabled) {
            editor.remove(KEY_LAST_BG_STATUS)
        }
        editor.apply()
    }

    fun setAutoSyncIntervalMinutes(context: Context, intervalMinutes: Long) {
        val safe = if (intervalMinutes in AUTO_SYNC_INTERVAL_OPTIONS_MINUTES) intervalMinutes else 60L
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_AUTO_SYNC_INTERVAL_MIN, safe)
            .apply()
    }

    fun saveBackgroundStatus(context: Context, status: String?) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (status.isNullOrBlank()) {
            editor.remove(KEY_LAST_BG_STATUS)
        } else {
            editor.putString(KEY_LAST_BG_STATUS, status)
        }
        editor.apply()
    }

    fun shouldAutoRolloverCalories(
        context: Context,
        todayKey: String = LocalDate.now().toString()
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_LAST_BALANCE_DATE, null)
        if (savedDate == null) {
            prefs.edit().putString(KEY_LAST_BALANCE_DATE, todayKey).apply()
            return false
        }
        return savedDate != todayKey
    }

    fun markCaloriesRolledOver(
        context: Context,
        todayKey: String = LocalDate.now().toString()
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_BALANCE_DATE, todayKey)
            .apply()
    }

    fun getSdkStatus(context: Context): HealthConnectStatus {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.UPDATE_REQUIRED
            else -> HealthConnectStatus.UNAVAILABLE
        }
    }

    fun isBackgroundReadSupported(context: Context): Boolean {
        if (getSdkStatus(context) != HealthConnectStatus.AVAILABLE) return false
        return runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
    }

    fun createManagePermissionsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").apply {
                putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
            }
        } else {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        }
    }

    fun createSettingsIntent(): Intent {
        return Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
    }

    fun createInstallOrUpdateIntent(): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setPackage("com.android.vending")
            data = Uri.parse(
                "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"
            )
            putExtra("overlay", true)
            putExtra("callerId", "com.haitham.unrust")
        }
    }

    suspend fun getGrantedPermissions(context: Context): Set<String> {
        if (getSdkStatus(context) != HealthConnectStatus.AVAILABLE) return emptySet()
        val client = HealthConnectClient.getOrCreate(context)
        return client.permissionController.getGrantedPermissions()
    }

    suspend fun hasBackgroundReadPermission(context: Context): Boolean {
        if (!isBackgroundReadSupported(context)) return false
        return runCatching {
            getGrantedPermissions(context).contains(PERMISSION_READ_BACKGROUND)
        }.getOrDefault(false)
    }

    fun loadCachedUiState(
        context: Context,
        status: HealthConnectStatus,
        grantedCount: Int,
        backgroundSupported: Boolean = false,
        backgroundPermissionGranted: Boolean = false
    ): HealthConnectUiState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayKey = LocalDate.now().toString()
        val savedDate = prefs.getString(KEY_LAST_DATE, null)
        val isToday = savedDate == todayKey

        val lastSyncMs = prefs.getLong(KEY_LAST_SYNC_TIME, 0L).takeIf { it > 0L }
        val hasSleep = isToday && prefs.getBoolean(KEY_HAS_SLEEP, false)
        val sleepMinutes = if (hasSleep) prefs.getLong(KEY_LAST_SLEEP_MINUTES, 0L) else null
        val todaySteps = if (isToday) prefs.getLong(KEY_LAST_STEPS, 0L) else 0L
        val claimed = if (isToday) loadClaimedStepMilestones(prefs) else emptySet()
        val pending = if (isToday) {
            STEP_MILESTONES
                .filter { todaySteps >= it.steps && !claimed.contains(it.steps) }
                .map { it.steps }
                .toSet()
        } else {
            emptySet()
        }

        val activeKcal = if (isToday) prefs.getInt(KEY_LAST_ACTIVE_KCAL, 0) else 0
        val estKcal = if (isToday) prefs.getInt(KEY_LAST_EST_STEP_KCAL, 0) else 0
        val autoApplied = if (isToday) prefs.getInt(KEY_LAST_AUTO_KCAL_OUT, activeKcal) else 0
        val usingEst = isToday && prefs.getBoolean(KEY_USING_EST_KCAL, false)

        return HealthConnectUiState(
            status = status,
            grantedCount = grantedCount,
            todaySteps = todaySteps,
            todayActiveCalories = activeKcal,
            todayEstimatedStepCalories = estKcal,
            todayAutoCaloriesOutApplied = autoApplied,
            usingEstimatedStepCalories = usingEst,
            claimedStepMilestones = claimed,
            pendingStepMilestones = pending,
            todaySleepMinutes = sleepMinutes,
            lastSyncedWorkoutsCount = if (isToday) prefs.getInt(KEY_LAST_WORKOUT_COUNT, 0) else 0,
            lastSyncedAtMs = lastSyncMs,
            lastSyncSource = prefs.getString(KEY_LAST_SYNC_SOURCE, null),
            autoSyncEnabled = isAutoSyncEnabled(context),
            autoSyncIntervalMinutes = getAutoSyncIntervalMinutes(context),
            backgroundSupported = backgroundSupported,
            backgroundPermissionGranted = backgroundPermissionGranted,
            lastBackgroundStatus = prefs.getString(KEY_LAST_BG_STATUS, null)
        )
    }

    suspend fun performSync(
        context: Context,
        repository: FitnessRepository,
        isBackground: Boolean
    ): SyncOutcome = syncMutex.withLock {
        val app = context.applicationContext
        val status = getSdkStatus(app)
        if (status != HealthConnectStatus.AVAILABLE) {
            if (isBackground) {
                saveBackgroundStatus(app, "Health Connect unavailable.")
                _syncVersion.value++
            }
            return@withLock SyncOutcome(
                succeeded = false,
                message = "Health Connect is not available on this device."
            )
        }

        try {
            val allGranted = getGrantedPermissions(app)
            val relevantGranted = allGranted.intersect(REQUIRED_PERMISSIONS)
            if (relevantGranted.isEmpty()) {
                if (isBackground) {
                    saveBackgroundStatus(app, "Connect Health Connect first.")
                    _syncVersion.value++
                }
                return@withLock SyncOutcome(
                    succeeded = false,
                    message = "Tap Connect first to allow Health Connect access."
                )
            }

            if (isBackground) {
                if (!isBackgroundReadSupported(app)) {
                    saveBackgroundStatus(app, "Background reads aren't supported on this device.")
                    _syncVersion.value++
                    return@withLock SyncOutcome(
                        succeeded = false,
                        message = "Background reads aren't supported on this device."
                    )
                }
                if (!allGranted.contains(PERMISSION_READ_BACKGROUND)) {
                    saveBackgroundStatus(app, "Allow background access in Permissions to run automatically.")
                    _syncVersion.value++
                    return@withLock SyncOutcome(
                        succeeded = false,
                        message = "Background health permission not granted yet."
                    )
                }
            }

            // 1. Auto-rollover daily calories on a new calendar day
            val rolledOver = if (shouldAutoRolloverCalories(app)) {
                val current = repository.ensureInitializedAndTick().updatedProfile
                val hadCalories = current.dailyCaloriesIn > 0 || current.dailyCaloriesOut > 0
                if (hadCalories) {
                    repository.resetDailyCalories()
                }
                markCaloriesRolledOver(app)
                hadCalories
            } else {
                false
            }

            val payload = fetchTodayData(app, relevantGranted)

            // 2. Log any new workouts from today
            for (workout in payload.newWorkouts) {
                repository.logActivity(
                    statType = workout.statType,
                    baseGain = workout.baseGain,
                    actionLabel = workout.label
                )
            }

            // 3. Award newly crossed step milestones as batched Cardio XP (kept pending if Cardio is resting/paused)
            val postWorkoutProfile = repository.ensureInitializedAndTick().updatedProfile
            val cardioState = postWorkoutProfile.stats[StatType.CARDIO]
            val claimedNow = mutableListOf<Int>()
            var milestoneXpApplied = 0f
            var milestonesPendingRecovery = false

            if (payload.unclaimedStepMilestones.isNotEmpty()) {
                if (cardioState?.windowStatus == WindowStatus.OPEN) {
                    val totalXp = payload.unclaimedStepMilestones.sumOf { it.xpGain.toDouble() }.toFloat()
                    val tags = payload.unclaimedStepMilestones.joinToString("/") { it.shortLabel }
                    val formattedSteps = String.format(Locale.US, "%,d", payload.todaySteps)
                    val label = if (payload.unclaimedStepMilestones.size == 1) {
                        "HC: $tags steps milestone ($formattedSteps steps)"
                    } else {
                        "HC: Steps milestones ($tags · $formattedSteps steps)"
                    }
                    repository.logActivity(
                        statType = StatType.CARDIO,
                        baseGain = totalXp,
                        actionLabel = label
                    )
                    claimedNow.addAll(payload.unclaimedStepMilestones.map { it.steps })
                    milestoneXpApplied = totalXp
                } else {
                    milestonesPendingRecovery = true
                }
            }

            // 4. Auto-balance Calories Out using max(real active kcal, walking estimate from steps)
            val estimatedStepKcal = if (payload.stepsGranted) {
                estimateStepCalories(
                    steps = payload.todaySteps,
                    bodyWeightKg = postWorkoutProfile.bodyWeightKg
                )
            } else {
                0
            }
            val effectiveAutoKcalOut = maxOf(payload.todayActiveCalories, estimatedStepKcal)
            val usingEstimatedKcal = estimatedStepKcal > payload.todayActiveCalories
            val caloriesDelta = (effectiveAutoKcalOut - payload.previousAutoCaloriesOut).coerceAtLeast(0)

            if (caloriesDelta > 0) {
                val calLabel = if (usingEstimatedKcal) {
                    "HC: Step calories est. (+$caloriesDelta kcal burned)"
                } else {
                    "HC: Active calories (+$caloriesDelta kcal burned)"
                }
                repository.logCalories(
                    caloriesInDelta = 0,
                    caloriesOutDelta = caloriesDelta,
                    label = calLabel
                )
            }

            // 5. Auto-update Low Sleep modifier if sleep records ended today
            var sleepModifierChanged = false
            if (payload.sleepDataFound && payload.todaySleepMinutes != null) {
                val currentProfile = repository.ensureInitializedAndTick().updatedProfile
                val shouldBeLowSleep = payload.todaySleepMinutes < LOW_SLEEP_THRESHOLD_MINUTES
                if (currentProfile.modifiers.isSleepDeprived != shouldBeLowSleep) {
                    repository.setHabitModifiers(
                        isHungry = currentProfile.modifiers.isHungry,
                        isSleepDeprived = shouldBeLowSleep
                    )
                    sleepModifierChanged = true
                }
            }

            markSynced(
                context = app,
                payload = payload,
                syncedNewWorkoutIds = payload.newWorkouts.map { it.recordId },
                newlyClaimedMilestones = claimedNow,
                estimatedStepCalories = estimatedStepKcal,
                autoCaloriesOutApplied = effectiveAutoKcalOut,
                usingEstimatedCalories = usingEstimatedKcal,
                syncSource = if (isBackground) "Auto" else "Manual",
                clearBackgroundStatus = true
            )

            val latestProfile = repository.ensureInitializedAndTick().updatedProfile
            FitnessNotificationScheduler.scheduleAll(app, latestProfile)
            FitnessWidgetUpdater.updateAll(app, latestProfile)
            _syncVersion.value++

            val parts = mutableListOf<String>()
            if (rolledOver) parts.add("new day reset")
            if (payload.stepsGranted) {
                parts.add("${String.format(Locale.US, "%,d", payload.todaySteps)} steps")
            }
            if (milestoneXpApplied > 0f) {
                parts.add("+${milestoneXpApplied.toInt()} Cardio XP")
            } else if (milestonesPendingRecovery) {
                parts.add("${payload.unclaimedStepMilestones.size} step milestone(s) waiting for Cardio")
            }
            if (payload.newWorkouts.isNotEmpty()) parts.add("${payload.newWorkouts.size} new workout(s)")
            if (caloriesDelta > 0) {
                parts.add("+$caloriesDelta kcal out" + if (usingEstimatedKcal) " (est.)" else "")
            }
            if (payload.sleepDataFound && payload.todaySleepMinutes != null) {
                val h = payload.todaySleepMinutes / 60L
                val m = payload.todaySleepMinutes % 60L
                parts.add("sleep ${h}h ${m}m" + if (sleepModifierChanged) " (updated)" else "")
            }

            val summary = if (parts.isEmpty()) {
                "Health Connect synced (up to date)."
            } else {
                "Synced: ${parts.joinToString(" · ")}"
            }
            return@withLock SyncOutcome(
                succeeded = true,
                message = summary,
                updatedProfile = latestProfile
            )
        } catch (se: SecurityException) {
            if (isBackground) {
                saveBackgroundStatus(app, "Background permission needed — open Permissions.")
                _syncVersion.value++
            }
            return@withLock SyncOutcome(
                succeeded = false,
                message = "Background sync blocked: ${se.message ?: "permission missing"}",
                retryLater = false
            )
        } catch (e: Exception) {
            if (isBackground) {
                saveBackgroundStatus(app, "Last auto-sync failed: ${e.message ?: "unknown error"}")
                _syncVersion.value++
            }
            return@withLock SyncOutcome(
                succeeded = false,
                message = "Sync failed: ${e.message ?: "unknown error"}",
                retryLater = true
            )
        }
    }

    suspend fun fetchTodayData(
        context: Context,
        grantedPermissions: Set<String>,
        now: Instant = Instant.now()
    ): HealthSyncPayload {
        val client = HealthConnectClient.getOrCreate(context)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayKey = today.toString()
        val todayStart = today.atStartOfDay(zone).toInstant()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isSameDay = prefs.getString(KEY_LAST_DATE, null) == todayKey
        val previousAutoCaloriesOut = if (isSameDay) {
            prefs.getInt(KEY_LAST_AUTO_KCAL_OUT, prefs.getInt(KEY_LAST_ACTIVE_KCAL, 0))
        } else {
            0
        }

        val stepsGranted = grantedPermissions.contains(PERMISSION_STEPS)
        val caloriesGranted = grantedPermissions.contains(PERMISSION_ACTIVE_CALORIES)
        val sleepGranted = grantedPermissions.contains(PERMISSION_SLEEP)
        val exerciseGranted = grantedPermissions.contains(PERMISSION_EXERCISE)

        var todaySteps = if (isSameDay) prefs.getLong(KEY_LAST_STEPS, 0L) else 0L
        var todayActiveCalories = if (isSameDay) prefs.getInt(KEY_LAST_ACTIVE_KCAL, 0) else 0
        var stepsDebugInfo = ""

        if (stepsGranted && now.isAfter(todayStart)) {
            val aggSteps = runCatching {
                client.aggregate(
                    AggregateRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(todayStart, now)
                    )
                )[StepsRecord.COUNT_TOTAL] ?: 0L
            }.getOrElse { err ->
                stepsDebugInfo = "aggErr=${err.javaClass.simpleName}"
                0L
            }

            val todayRecords = runCatching {
                readAllStepRecords(client, todayStart, now)
            }.getOrDefault(emptyList())

            val perSource = mutableMapOf<String, Long>()
            for (rec in todayRecords) {
                val pkg = rec.metadata.dataOrigin.packageName
                val shortPkg = if (pkg.startsWith("com.android.healthconnect.phone")) {
                    "phone"
                } else {
                    pkg.substringAfterLast('.')
                }
                perSource[shortPkg] = (perSource[shortPkg] ?: 0L) + rec.count
            }

            val maxSourceTotal = perSource.values.maxOrNull() ?: 0L
            todaySteps = if (aggSteps > 0L) aggSteps else maxSourceTotal

            stepsDebugInfo = if (todayRecords.isEmpty()) {
                val recentCount = runCatching {
                    readAllStepRecords(client, now.minus(48, ChronoUnit.HOURS), now).size
                }.getOrDefault(0)
                "agg=$aggSteps, recs=0 (48h=$recentCount)"
            } else {
                val srcSummary = perSource.entries.joinToString(",") { "${it.key}=${it.value}" }
                "agg=$aggSteps, recs=${todayRecords.size}, $srcSummary"
            }
        }

        val alreadyClaimedMilestones = if (isSameDay) loadClaimedStepMilestones(prefs) else emptySet()
        val unclaimedStepMilestones = if (stepsGranted) {
            STEP_MILESTONES.filter { todaySteps >= it.steps && !alreadyClaimedMilestones.contains(it.steps) }
        } else {
            emptyList()
        }

        if (caloriesGranted && now.isAfter(todayStart)) {
            val aggKcal = runCatching {
                client.aggregate(
                    AggregateRequest(
                        metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(todayStart, now)
                    )
                )[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
            }.getOrNull()
            if (aggKcal != null) {
                todayActiveCalories = aggKcal.toInt().coerceAtLeast(0)
            }
        }

        var sleepDataFound = false
        var todaySleepMinutes: Long? = null
        if (sleepGranted) {
            val sleepWindowStart = todayStart.minus(12, ChronoUnit.HOURS)
            val sleepResponse = client.readRecords(
                ReadRecordsRequest(
                    recordType = SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(sleepWindowStart, now)
                )
            )
            val intervals = sleepResponse.records
                .filter { it.endTime.isAfter(todayStart) && it.endTime.isAfter(it.startTime) }
                .map { it.startTime to it.endTime }

            if (intervals.isNotEmpty()) {
                sleepDataFound = true
                todaySleepMinutes = mergeAndSumMinutes(intervals)
            }
        }

        val newWorkouts = mutableListOf<SyncedWorkout>()
        if (exerciseGranted && now.isAfter(todayStart)) {
            val alreadySyncedIds = loadSyncedExerciseIds(context)
            val exerciseResponse = client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(todayStart, now)
                )
            )

            for (session in exerciseResponse.records.sortedBy { it.startTime }) {
                val id = session.metadata.id
                if (id.isBlank() || alreadySyncedIds.contains(id)) continue

                val minutes = Duration.between(session.startTime, session.endTime).toMinutes()
                if (minutes < MIN_WORKOUT_MINUTES) continue

                val (statType, typeName) = mapExerciseType(session.exerciseType, session.title)
                val baseGain = when (statType) {
                    StatType.STRENGTH, StatType.CARDIO -> ((minutes / 30f) * 34f).coerceIn(10f, 34f)
                    StatType.FOCUS -> ((minutes / 30f) * 20f).coerceIn(8f, 30f)
                }

                newWorkouts.add(
                    SyncedWorkout(
                        recordId = id,
                        statType = statType,
                        baseGain = baseGain,
                        label = "HC: $typeName (${minutes}m)",
                        durationMinutes = minutes
                    )
                )
            }
        }

        return HealthSyncPayload(
            dateKey = todayKey,
            stepsGranted = stepsGranted,
            activeCaloriesGranted = caloriesGranted,
            sleepGranted = sleepGranted,
            exerciseGranted = exerciseGranted,
            todaySteps = todaySteps,
            todayActiveCalories = todayActiveCalories,
            previousAutoCaloriesOut = previousAutoCaloriesOut,
            unclaimedStepMilestones = unclaimedStepMilestones,
            sleepDataFound = sleepDataFound,
            todaySleepMinutes = todaySleepMinutes,
            newWorkouts = newWorkouts,
            stepsDebugInfo = stepsDebugInfo
        )
    }

    private suspend fun readAllStepRecords(
        client: HealthConnectClient,
        start: Instant,
        end: Instant
    ): List<StepsRecord> {
        val collected = mutableListOf<StepsRecord>()
        var pageToken: String? = null
        var pages = 0

        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = StepsRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    pageSize = 1000,
                    pageToken = pageToken
                )
            )
            collected.addAll(response.records)
            pageToken = response.pageToken
            pages++
        } while (pageToken != null && pages < MAX_RECORD_PAGES)

        return collected
    }

    fun markSynced(
        context: Context,
        payload: HealthSyncPayload,
        syncedNewWorkoutIds: List<String>,
        newlyClaimedMilestones: List<Int>,
        estimatedStepCalories: Int,
        autoCaloriesOutApplied: Int,
        usingEstimatedCalories: Boolean,
        syncSource: String = "Manual",
        clearBackgroundStatus: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isSameDay = prefs.getString(KEY_LAST_DATE, null) == payload.dateKey
        val previousWorkoutCount = if (isSameDay) prefs.getInt(KEY_LAST_WORKOUT_COUNT, 0) else 0

        val allIds = loadSyncedExerciseIds(context).toMutableList()
        for (id in syncedNewWorkoutIds) {
            if (!allIds.contains(id)) allIds.add(id)
        }
        val trimmedIds = if (allIds.size > MAX_STORED_IDS) {
            allIds.takeLast(MAX_STORED_IDS)
        } else {
            allIds
        }
        val idsArray = JSONArray()
        trimmedIds.forEach { idsArray.put(it) }

        val existingClaimed = if (isSameDay) loadClaimedStepMilestones(prefs) else emptySet()
        val updatedClaimed = (existingClaimed + newlyClaimedMilestones).sorted()
        val milestonesArray = JSONArray()
        updatedClaimed.forEach { milestonesArray.put(it) }

        val editor = prefs.edit()
            .putString(KEY_LAST_DATE, payload.dateKey)
            .putLong(KEY_LAST_STEPS, payload.todaySteps)
            .putInt(KEY_LAST_ACTIVE_KCAL, payload.todayActiveCalories)
            .putInt(KEY_LAST_EST_STEP_KCAL, estimatedStepCalories)
            .putInt(KEY_LAST_AUTO_KCAL_OUT, autoCaloriesOutApplied)
            .putBoolean(KEY_USING_EST_KCAL, usingEstimatedCalories)
            .putString(KEY_CLAIMED_MILESTONES_JSON, milestonesArray.toString())
            .putInt(KEY_LAST_WORKOUT_COUNT, previousWorkoutCount + syncedNewWorkoutIds.size)
            .putLong(KEY_LAST_SYNC_TIME, nowMs)
            .putString(KEY_LAST_SYNC_SOURCE, syncSource)
            .putString(KEY_SYNCED_EXERCISE_IDS, idsArray.toString())

        if (clearBackgroundStatus) {
            editor.remove(KEY_LAST_BG_STATUS)
        }

        if (payload.sleepDataFound && payload.todaySleepMinutes != null) {
            editor.putBoolean(KEY_HAS_SLEEP, true)
            editor.putLong(KEY_LAST_SLEEP_MINUTES, payload.todaySleepMinutes)
        } else if (!isSameDay) {
            editor.putBoolean(KEY_HAS_SLEEP, false)
            editor.remove(KEY_LAST_SLEEP_MINUTES)
        }

        editor.apply()
    }

    private fun loadClaimedStepMilestones(prefs: SharedPreferences): Set<Int> {
        val raw = prefs.getString(KEY_CLAIMED_MILESTONES_JSON, null) ?: return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            val set = mutableSetOf<Int>()
            for (i in 0 until array.length()) {
                set.add(array.getInt(i))
            }
            set
        }.getOrDefault(emptySet())
    }

    private fun loadSyncedExerciseIds(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SYNCED_EXERCISE_IDS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index -> array.getString(index) }
        }.getOrDefault(emptyList())
    }

    private fun mergeAndSumMinutes(intervals: List<Pair<Instant, Instant>>): Long {
        if (intervals.isEmpty()) return 0L
        val sorted = intervals.sortedBy { it.first }
        var currentStart = sorted[0].first
        var currentEnd = sorted[0].second
        var totalMinutes = 0L

        for (i in 1 until sorted.size) {
            val (nextStart, nextEnd) = sorted[i]
            if (!nextStart.isAfter(currentEnd)) {
                if (nextEnd.isAfter(currentEnd)) currentEnd = nextEnd
            } else {
                totalMinutes += Duration.between(currentStart, currentEnd).toMinutes().coerceAtLeast(0L)
                currentStart = nextStart
                currentEnd = nextEnd
            }
        }
        totalMinutes += Duration.between(currentStart, currentEnd).toMinutes().coerceAtLeast(0L)
        return totalMinutes
    }

    private fun mapExerciseType(exerciseType: Int, title: String?): Pair<StatType, String> {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle != null && cleanTitle.contains("padel", ignoreCase = true)) {
            return StatType.CARDIO to cleanTitle
        }

        return when (exerciseType) {
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> StatType.STRENGTH to (cleanTitle ?: "Strength Training")
            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> StatType.STRENGTH to (cleanTitle ?: "Weightlifting")
            ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> StatType.STRENGTH to (cleanTitle ?: "Calisthenics")
            ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP -> StatType.STRENGTH to (cleanTitle ?: "Boot Camp")

            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> StatType.FOCUS to (cleanTitle ?: "Yoga")
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> StatType.FOCUS to (cleanTitle ?: "Pilates")
            ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING -> StatType.FOCUS to (cleanTitle ?: "Breathing")
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> StatType.FOCUS to (cleanTitle ?: "Stretching")
            ExerciseSessionRecord.EXERCISE_TYPE_GOLF -> StatType.FOCUS to (cleanTitle ?: "Golf")

            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> StatType.CARDIO to (cleanTitle ?: "Running")
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> StatType.CARDIO to (cleanTitle ?: "Treadmill Run")
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> StatType.CARDIO to (cleanTitle ?: "Walking")
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> StatType.CARDIO to (cleanTitle ?: "Hiking")
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> StatType.CARDIO to (cleanTitle ?: "Cycling")
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> StatType.CARDIO to (cleanTitle ?: "Stationary Bike")
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> StatType.CARDIO to (cleanTitle ?: "Pool Swim")
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> StatType.CARDIO to (cleanTitle ?: "Open Water Swim")
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> StatType.CARDIO to (cleanTitle ?: "HIIT")
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> StatType.CARDIO to (cleanTitle ?: "Rowing")
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> StatType.CARDIO to (cleanTitle ?: "Elliptical")
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING -> StatType.CARDIO to (cleanTitle ?: "Stair Climbing")
            ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> StatType.CARDIO to (cleanTitle ?: "Tennis")
            ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON -> StatType.CARDIO to (cleanTitle ?: "Badminton")
            ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS -> StatType.CARDIO to (cleanTitle ?: "Table Tennis")
            ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> StatType.CARDIO to (cleanTitle ?: "Basketball")
            ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> StatType.CARDIO to (cleanTitle ?: "Football")

            else -> StatType.CARDIO to (cleanTitle ?: "Workout")
        }
    }
}
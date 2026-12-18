package com.example.fitnessapp.health

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.fitnessapp.data.AppDatabase
import com.example.fitnessapp.data.FitnessRepository
import java.util.concurrent.TimeUnit
import com.example.fitnessapp.data.TrendsStore
import com.example.fitnessapp.health.HealthConnectExtras

class HealthConnectSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!HealthConnectManager.isAutoSyncEnabled(applicationContext)) {
            return Result.success()
        }

        val dao = AppDatabase.getInstance(applicationContext).fitnessDao()
        val repository = FitnessRepository(dao, applicationContext)

        val outcome = HealthConnectManager.performSync(
            context = applicationContext,
            repository = repository,
            isBackground = true
        )
        val snapshot = HealthConnectExtras.readTodayCaloriesAndLatestBody(applicationContext)
        if (snapshot.hasAnyData) {
            repository.applyHealthConnectSnapshot(
                caloriesIn = snapshot.caloriesIn,
                caloriesOut = snapshot.caloriesOut,
                weightKg = snapshot.weightKg,
                bodyFatPct = snapshot.bodyFatPct,
                leanBodyMassKg = snapshot.leanBodyMassKg
            )
        }
        if (outcome.succeeded) {
            val cached = HealthConnectManager.loadCachedUiState(
                context = applicationContext,
                status = HealthConnectManager.getSdkStatus(applicationContext),
                grantedCount = 0
            )
            if (cached.todaySteps > 0L) {
                TrendsStore.updateTodaySteps(applicationContext, cached.todaySteps)
            }
        }
        return if (!outcome.succeeded && outcome.retryLater && runAttemptCount < 2) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}

object HealthConnectSyncScheduler {

    private const val PERIODIC_WORK_NAME = "health_connect_periodic_sync"
    private const val TEST_WORK_NAME = "health_connect_bg_test_sync"

    fun applySchedule(
        context: Context,
        enabled: Boolean,
        intervalMinutes: Long
    ) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val safeInterval = intervalMinutes.coerceAtLeast(15L)
        val request = PeriodicWorkRequestBuilder<HealthConnectSyncWorker>(
            safeInterval,
            TimeUnit.MINUTES
        ).build()

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun ensureScheduledIfEnabled(context: Context) {
        if (!HealthConnectManager.isAutoSyncEnabled(context)) return
        val interval = HealthConnectManager.getAutoSyncIntervalMinutes(context)
        val request = PeriodicWorkRequestBuilder<HealthConnectSyncWorker>(
            interval.coerceAtLeast(15L),
            TimeUnit.MINUTES
        ).build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleQuickBackgroundTest(context: Context) {
        val request = OneTimeWorkRequestBuilder<HealthConnectSyncWorker>()
            .setInitialDelay(15L, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            TEST_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
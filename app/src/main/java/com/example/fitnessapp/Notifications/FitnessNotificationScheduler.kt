package com.example.fitnessapp.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.fitnessapp.domain.FitnessConfig
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.StatState
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import java.util.concurrent.TimeUnit

object FitnessNotificationScheduler {

    private const val TEST_WORK_NAME = "fitness_test_notification"
    private const val TEST_NOTIFICATION_ID = 9999

    fun scheduleAll(
        context: Context,
        profile: FitnessProfile,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val workManager = WorkManager.getInstance(context)
        val prefs = NotificationPrefsStore.load(context)

        profile.stats[StatType.STRENGTH]?.let { stat ->
            scheduleForStat(
                workManager = workManager,
                stat = stat,
                displayName = "Strength",
                baseId = 1000,
                statEnabled = prefs.strengthAlertsEnabled,
                prefs = prefs,
                nowMs = nowMs
            )
        }

        profile.stats[StatType.CARDIO]?.let { stat ->
            scheduleForStat(
                workManager = workManager,
                stat = stat,
                displayName = "Cardio",
                baseId = 2000,
                statEnabled = prefs.cardioAlertsEnabled,
                prefs = prefs,
                nowMs = nowMs
            )
        }
    }

    fun scheduleTestNotification(context: Context) {
        val request = OneTimeWorkRequestBuilder<FitnessNotificationWorker>()
            .setInitialDelay(5L, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    FitnessNotificationWorker.KEY_TITLE to "Unrust Alerts Active",
                    FitnessNotificationWorker.KEY_MESSAGE to "Your selected window and recovery alerts are ready.",
                    FitnessNotificationWorker.KEY_NOTIFICATION_ID to TEST_NOTIFICATION_ID
                )
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            TEST_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun scheduleForStat(
        workManager: WorkManager,
        stat: StatState,
        displayName: String,
        baseId: Int,
        statEnabled: Boolean,
        prefs: NotificationPreferences,
        nowMs: Long
    ) {
        val key = displayName.lowercase()
        val warningWork = "${key}_window_warning"
        val expiredWork = "${key}_window_expired"
        val recoveryWork = "${key}_recovery_done"

        if (!statEnabled) {
            workManager.cancelUniqueWork(warningWork)
            workManager.cancelUniqueWork(expiredWork)
            workManager.cancelUniqueWork(recoveryWork)
            return
        }

        when (stat.windowStatus) {
            WindowStatus.OPEN -> {
                workManager.cancelUniqueWork(recoveryWork)
                val expiryMs = stat.windowExpiresAtMs

                if (prefs.windowWarningEnabled) {
                    val leadTimeMs = prefs.warningLeadHours * 60L * 60L * 1_000L
                    enqueueOrCancel(
                        workManager = workManager,
                        uniqueName = warningWork,
                        notificationId = baseId + 1,
                        title = "$displayName window closing soon",
                        message = "About ${prefs.warningLeadHours} hours left to train before $displayName decays.",
                        triggerAtMs = expiryMs?.minus(leadTimeMs),
                        nowMs = nowMs
                    )
                } else {
                    workManager.cancelUniqueWork(warningWork)
                }

                if (prefs.windowExpiredEnabled) {
                    enqueueOrCancel(
                        workManager = workManager,
                        uniqueName = expiredWork,
                        notificationId = baseId + 2,
                        title = "$displayName window expired",
                        message = "Missed the window (-${FitnessConfig.MISSED_WINDOW_DECAY.toInt()}% progress). A fresh window is open now.",
                        triggerAtMs = expiryMs,
                        nowMs = nowMs
                    )
                } else {
                    workManager.cancelUniqueWork(expiredWork)
                }
            }

            WindowStatus.COOLDOWN -> {
                workManager.cancelUniqueWork(warningWork)
                workManager.cancelUniqueWork(expiredWork)

                if (prefs.recoveryCompleteEnabled) {
                    enqueueOrCancel(
                        workManager = workManager,
                        uniqueName = recoveryWork,
                        notificationId = baseId + 3,
                        title = "$displayName recovery complete",
                        message = "You're rested and ready—your next $displayName window is open!",
                        triggerAtMs = stat.cooldownEndsAtMs,
                        nowMs = nowMs
                    )
                } else {
                    workManager.cancelUniqueWork(recoveryWork)
                }
            }

            WindowStatus.PAUSED,
            WindowStatus.NO_WINDOW -> {
                workManager.cancelUniqueWork(warningWork)
                workManager.cancelUniqueWork(expiredWork)
                workManager.cancelUniqueWork(recoveryWork)
            }
        }
    }

    private fun enqueueOrCancel(
        workManager: WorkManager,
        uniqueName: String,
        notificationId: Int,
        title: String,
        message: String,
        triggerAtMs: Long?,
        nowMs: Long
    ) {
        if (triggerAtMs == null || triggerAtMs <= nowMs) {
            workManager.cancelUniqueWork(uniqueName)
            return
        }

        val delayMs = triggerAtMs - nowMs
        val request = OneTimeWorkRequestBuilder<FitnessNotificationWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    FitnessNotificationWorker.KEY_TITLE to title,
                    FitnessNotificationWorker.KEY_MESSAGE to message,
                    FitnessNotificationWorker.KEY_NOTIFICATION_ID to notificationId
                )
            )
            .build()

        workManager.enqueueUniqueWork(
            uniqueName,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
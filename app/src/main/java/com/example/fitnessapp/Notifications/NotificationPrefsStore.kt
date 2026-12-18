package com.example.fitnessapp.notifications

import android.content.Context

data class NotificationPreferences(
    val windowWarningEnabled: Boolean = true,
    val warningLeadHours: Int = 12,
    val windowExpiredEnabled: Boolean = true,
    val recoveryCompleteEnabled: Boolean = true,
    val strengthAlertsEnabled: Boolean = true,
    val cardioAlertsEnabled: Boolean = true
) {
    val activeTypesCount: Int
        get() = listOf(
            windowWarningEnabled,
            windowExpiredEnabled,
            recoveryCompleteEnabled
        ).count { it }

    val activeStatsCount: Int
        get() = listOf(
            strengthAlertsEnabled,
            cardioAlertsEnabled
        ).count { it }

    val anyActive: Boolean
        get() = activeTypesCount > 0 && activeStatsCount > 0
}

object NotificationPrefsStore {

    private const val PREFS_NAME = "fitness_notification_prefs"
    private const val KEY_WINDOW_WARNING = "window_warning_enabled"
    private const val KEY_WARNING_LEAD_HOURS = "warning_lead_hours"
    private const val KEY_WINDOW_EXPIRED = "window_expired_enabled"
    private const val KEY_RECOVERY_COMPLETE = "recovery_complete_enabled"
    private const val KEY_STRENGTH_ALERTS = "strength_alerts_enabled"
    private const val KEY_CARDIO_ALERTS = "cardio_alerts_enabled"

    val LEAD_TIME_OPTIONS_HOURS: List<Int> = listOf(6, 12, 24)

    fun load(context: Context): NotificationPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawLead = prefs.getInt(KEY_WARNING_LEAD_HOURS, 12)
        val safeLead = if (rawLead in LEAD_TIME_OPTIONS_HOURS) rawLead else 12

        return NotificationPreferences(
            windowWarningEnabled = prefs.getBoolean(KEY_WINDOW_WARNING, true),
            warningLeadHours = safeLead,
            windowExpiredEnabled = prefs.getBoolean(KEY_WINDOW_EXPIRED, true),
            recoveryCompleteEnabled = prefs.getBoolean(KEY_RECOVERY_COMPLETE, true),
            strengthAlertsEnabled = prefs.getBoolean(KEY_STRENGTH_ALERTS, true),
            cardioAlertsEnabled = prefs.getBoolean(KEY_CARDIO_ALERTS, true)
        )
    }

    fun save(context: Context, value: NotificationPreferences) {
        val safeLead = if (value.warningLeadHours in LEAD_TIME_OPTIONS_HOURS) {
            value.warningLeadHours
        } else {
            12
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WINDOW_WARNING, value.windowWarningEnabled)
            .putInt(KEY_WARNING_LEAD_HOURS, safeLead)
            .putBoolean(KEY_WINDOW_EXPIRED, value.windowExpiredEnabled)
            .putBoolean(KEY_RECOVERY_COMPLETE, value.recoveryCompleteEnabled)
            .putBoolean(KEY_STRENGTH_ALERTS, value.strengthAlertsEnabled)
            .putBoolean(KEY_CARDIO_ALERTS, value.cardioAlertsEnabled)
            .apply()
    }
}
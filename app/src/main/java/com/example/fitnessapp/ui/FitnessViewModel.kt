package com.example.fitnessapp.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.fitnessapp.data.ActivityLogEntity
import com.example.fitnessapp.data.AppDatabase
import com.example.fitnessapp.data.FitnessRepository
import com.example.fitnessapp.data.WindowPrefsStore
import com.example.fitnessapp.data.TrendsState
import com.example.fitnessapp.data.TrendsStore
import com.example.fitnessapp.data.WorkoutPreset
import com.example.fitnessapp.data.WorkoutPresetsStore
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.health.HealthConnectManager
import com.example.fitnessapp.health.HealthConnectStatus
import com.example.fitnessapp.health.HealthConnectSyncScheduler
import com.example.fitnessapp.health.HealthConnectUiState
import com.example.fitnessapp.notifications.FitnessNotificationScheduler
import com.example.fitnessapp.notifications.NotificationPreferences
import com.example.fitnessapp.notifications.NotificationPrefsStore
import com.example.fitnessapp.widget.FitnessWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.net.Uri
import com.example.fitnessapp.data.BackupManager
import com.example.fitnessapp.data.ParsedBackup
import com.example.fitnessapp.domain.StatState
import com.example.fitnessapp.domain.WindowStatus
import com.example.fitnessapp.health.HealthConnectExtras


class FitnessViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.getInstance(application).fitnessDao()
    private val repository = FitnessRepository(dao, application)

    val profile: StateFlow<FitnessProfile?> = repository.profileFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )

    val recentLogs: StateFlow<List<ActivityLogEntity>> = repository.recentLogsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val canUndo: StateFlow<Boolean> = repository.canUndo
    val trendsState: StateFlow<TrendsState> = TrendsStore.observe(application)
    val hapticsEnabled: StateFlow<Boolean> = HapticsManager.observeEnabled(application)
    private val _presets = MutableStateFlow(WorkoutPresetsStore.loadPresets(application))
    val presets: StateFlow<List<WorkoutPreset>> = _presets.asStateFlow()

    private val _notificationPrefs = MutableStateFlow(NotificationPrefsStore.load(application))
    val notificationPrefs: StateFlow<NotificationPreferences> = _notificationPrefs.asStateFlow()

    private val _openWindowDurationMs = MutableStateFlow(WindowPrefsStore.loadDurationMs(application))
    val openWindowDurationMs: StateFlow<Long> = _openWindowDurationMs.asStateFlow()

    private val _healthState = MutableStateFlow(HealthConnectUiState())
    val healthState: StateFlow<HealthConnectUiState> = _healthState.asStateFlow()

    private val _lastMessage = MutableStateFlow<String?>(null)
    val lastMessage: StateFlow<String?> = _lastMessage.asStateFlow()
    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _pendingRestore = MutableStateFlow<ParsedBackup?>(null)
    val pendingRestore: StateFlow<ParsedBackup?> = _pendingRestore.asStateFlow()
    init {
        refreshTimers()
        refreshHealthConnectStatus()
        HealthConnectSyncScheduler.ensureScheduledIfEnabled(application)

        viewModelScope.launch {
            HealthConnectManager.syncVersion.collect {
                refreshHealthConnectStatus()
            }
        }
    }

    fun refreshTimers() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val rolledOver = checkAndApplyDailyCalorieRollover(app)
            val result = repository.ensureInitializedAndTick()
            syncSystemSurfaces(result.updatedProfile)

            val messages = mutableListOf<String>()
            if (rolledOver) messages.add("New day: daily calories auto-reset.")
            if (result.events.isNotEmpty()) messages.add(result.events.last())
            if (messages.isNotEmpty()) {
                _lastMessage.value = messages.joinToString(" · ")
            }
        }
    }

    fun updateOpenWindowDuration(newDurationMs: Long, applyToOpenNow: Boolean) {
        val app = getApplication<Application>()
        val clampedMs = WindowPrefsStore.saveDurationMs(app, newDurationMs)
        _openWindowDurationMs.value = clampedMs
        triggerHaptic(HapticEvent.LOG_WORKOUT)
        viewModelScope.launch {
            if (applyToOpenNow) {
                val result = repository.applyOpenWindowDuration(clampedMs)
                syncSystemSurfaces(result.updatedProfile)
                _lastMessage.value = result.events.lastOrNull()
            } else {
                val current = repository.ensureInitializedAndTick().updatedProfile
                FitnessWidgetUpdater.updateAll(app, current)
                val label = WindowPrefsStore.formatShort(clampedMs)
                _lastMessage.value = "Future open windows will last $label."
            }
        }
    }

    fun updateNotificationPrefs(transform: (NotificationPreferences) -> NotificationPreferences) {
        val app = getApplication<Application>()
        val updated = transform(_notificationPrefs.value)
        NotificationPrefsStore.save(app, updated)
        _notificationPrefs.value = updated

        viewModelScope.launch {
            val currentProfile = repository.ensureInitializedAndTick().updatedProfile
            FitnessNotificationScheduler.scheduleAll(app, currentProfile)
        }
    }
    fun setHapticsEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        HapticsManager.setEnabled(app, enabled)
        if (enabled) {
            HapticsManager.perform(app, HapticEvent.LOG_WORKOUT, ignoreToggle = true)
        }
    }

    fun triggerHaptic(event: HapticEvent) {
        HapticsManager.perform(getApplication(), event)
    }

    fun previewLevelUpHaptic() {
        HapticsManager.perform(getApplication(), HapticEvent.LEVEL_UP, ignoreToggle = true)
    }

    private fun hapticForActivityResult(before: StatState?, after: StatState?): HapticEvent {
        if (before == null || after == null) return HapticEvent.LOG_WORKOUT
        return when {
            after.level > before.level -> HapticEvent.LEVEL_UP
            before.windowStatus == WindowStatus.OPEN && after.windowStatus == WindowStatus.COOLDOWN ->
                HapticEvent.WINDOW_COMPLETE
            before.windowStatus == WindowStatus.COOLDOWN || before.windowStatus == WindowStatus.PAUSED ->
                HapticEvent.BLOCKED
            after.level == before.level && after.progress == before.progress && before.level < 4 ->
                HapticEvent.BLOCKED
            else -> HapticEvent.LOG_WORKOUT
        }
    }
    fun logWorkout(statType: StatType, baseGain: Float = 34f, label: String) {
        viewModelScope.launch {
            val beforeStat = profile.value?.stats?.get(statType)
            val result = repository.logActivity(statType, baseGain, label)
            triggerHaptic(hapticForActivityResult(beforeStat, result.updatedProfile.stats[statType]))
            syncSystemSurfaces(result.updatedProfile)
            _lastMessage.value = result.events.lastOrNull()
        }
    }

    fun logPreset(preset: WorkoutPreset) {
        viewModelScope.launch {
            val beforeStat = profile.value?.stats?.get(preset.statType)
            val result = repository.logActivity(
                statType = preset.statType,
                baseGain = preset.xpGain,
                actionLabel = preset.name,
                caloriesOutDelta = preset.estimatedCaloriesOut
            )
            triggerHaptic(hapticForActivityResult(beforeStat, result.updatedProfile.stats[preset.statType]))
            syncSystemSurfaces(result.updatedProfile)
            _lastMessage.value = result.events.lastOrNull()
        }
    }

    fun logProtein() {
        viewModelScope.launch {
            val beforeStats = profile.value?.stats
            val result = repository.logProtein()
            val afterStats = result.updatedProfile.stats
            val applied = StatType.entries.any { type ->
                val b = beforeStats?.get(type)
                val a = afterStats[type]
                b != null && a != null && !b.proteinUsedThisCooldown && a.proteinUsedThisCooldown
            }
            triggerHaptic(if (applied) HapticEvent.LOG_WORKOUT else HapticEvent.BLOCKED)
            syncSystemSurfaces(result.updatedProfile)
            _lastMessage.value = result.events.lastOrNull()
        }
    }

    fun addCustomPreset(
        name: String,
        statType: StatType,
        xpGain: Float,
        estimatedCaloriesOut: Int
    ) {
        val updated = WorkoutPresetsStore.addPreset(
            context = getApplication(),
            name = name,
            statType = statType,
            xpGain = xpGain,
            estimatedCaloriesOut = estimatedCaloriesOut
        )
        _presets.value = updated
        _lastMessage.value = "Saved preset: ${name.trim()}"
        triggerHaptic(HapticEvent.LOG_WORKOUT)
    }

    fun deletePreset(id: String) {
        _presets.value = WorkoutPresetsStore.deletePreset(getApplication(), id)
        _lastMessage.value = "Preset deleted."
        triggerHaptic(HapticEvent.UNDO_RESET)
    }

    fun restoreDefaultPresets() {
        _presets.value = WorkoutPresetsStore.restoreDefaults(getApplication())
        _lastMessage.value = "Restored default presets."
        triggerHaptic(HapticEvent.UNDO_RESET)
    }
    fun togglePause(paused: Boolean) {
        viewModelScope.launch {
            val result = repository.setPauseMode(paused)
            syncSystemSurfaces(result.updatedProfile)
            _lastMessage.value = result.events.lastOrNull()
        }
        triggerHaptic(HapticEvent.TAP)
    }

    fun addCaloriesIn(amount: Int, label: String = "+$amount kcal food") {
        viewModelScope.launch {
            val result = repository.logCalories(caloriesInDelta = amount, caloriesOutDelta = 0, label = label)
            _lastMessage.value = result.events.lastOrNull()
            triggerHaptic(HapticEvent.LOG_WORKOUT)
        }
    }

    fun addCaloriesOut(amount: Int, label: String = "+$amount kcal burned") {
        viewModelScope.launch {
            val result = repository.logCalories(caloriesInDelta = 0, caloriesOutDelta = amount, label = label)
            _lastMessage.value = result.events.lastOrNull()
            triggerHaptic(HapticEvent.LOG_WORKOUT)
        }
    }

    fun resetDailyCalories() {
        viewModelScope.launch {
            val result = repository.resetDailyCalories()
            HealthConnectManager.markCaloriesRolledOver(getApplication())
            _lastMessage.value = result.events.lastOrNull()
            triggerHaptic(HapticEvent.UNDO_RESET)
        }
    }

    fun setHabitModifiers(isHungry: Boolean, isSleepDeprived: Boolean) {
        viewModelScope.launch {
            val result = repository.setHabitModifiers(isHungry, isSleepDeprived)
            _lastMessage.value = result.events.lastOrNull()
        }
        triggerHaptic(HapticEvent.TAP)
    }

    fun updateBodyComposition(weightKg: Float, muscleScore: Float, bodyFatScore: Float) {
        viewModelScope.launch {
            val result = repository.updateBodyComposition(weightKg, muscleScore, bodyFatScore)
            _lastMessage.value = result.events.lastOrNull()
            triggerHaptic(HapticEvent.LOG_WORKOUT)
        }
    }

    fun applyTempBoost(statType: StatType, boostAmount: Float, durationHours: Long, label: String) {
        viewModelScope.launch {
            val result = repository.applyTempBoost(
                statType = statType,
                boostAmount = boostAmount,
                durationMs = durationHours * 60L * 60L * 1_000L,
                label = label
            )
            FitnessWidgetUpdater.updateAll(getApplication(), result.updatedProfile)
            _lastMessage.value = result.events.lastOrNull()
            triggerHaptic(HapticEvent.LOG_WORKOUT)
        }
    }

    fun undoLastAction() {
        viewModelScope.launch {
            val result = repository.undoLastAction()
            if (result != null) {
                syncSystemSurfaces(result.updatedProfile)
                _lastMessage.value = result.events.lastOrNull()
            } else {
                _lastMessage.value = "Nothing to undo."
            }
            triggerHaptic(if (result != null) HapticEvent.UNDO_RESET else HapticEvent.BLOCKED)
        }
    }

    fun resetWindowsOnly() {
        viewModelScope.launch {
            val result = repository.resetWindowsOnly()
            syncSystemSurfaces(result.updatedProfile)
            _lastMessage.value = result.events.lastOrNull()
            triggerHaptic(HapticEvent.UNDO_RESET)
        }
    }

    fun fullReset() {
        viewModelScope.launch {
            val result = repository.fullReset()
            syncSystemSurfaces(result.updatedProfile)
            _lastMessage.value = result.events.lastOrNull()
            triggerHaptic(HapticEvent.UNDO_RESET)
        }
    }

    fun sendTestNotification() {
        FitnessNotificationScheduler.scheduleTestNotification(getApplication())
        _lastMessage.value = "Test alert scheduled — swipe home and watch in ~5s!"
    }

    fun refreshHealthConnectStatus() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val status = HealthConnectManager.getSdkStatus(app)
            var grantedCount = 0
            var bgSupported = false
            var bgGranted = false

            if (status == HealthConnectStatus.AVAILABLE) {
                val allGranted = runCatching {
                    HealthConnectManager.getGrantedPermissions(app)
                }.getOrDefault(emptySet())
                grantedCount = allGranted.intersect(HealthConnectManager.REQUIRED_PERMISSIONS).size
                bgSupported = HealthConnectManager.isBackgroundReadSupported(app)
                bgGranted = bgSupported && allGranted.contains(HealthConnectManager.PERMISSION_READ_BACKGROUND)
            }

            _healthState.value = HealthConnectManager.loadCachedUiState(
                context = app,
                status = status,
                grantedCount = grantedCount,
                backgroundSupported = bgSupported,
                backgroundPermissionGranted = bgGranted
            )
            if (_healthState.value.todaySteps > 0L) {
                TrendsStore.updateTodaySteps(app, _healthState.value.todaySteps)
            }
        }
    }

    fun onHealthPermissionsResult(granted: Set<String>) {
        val relevantGranted = granted.intersect(HealthConnectManager.REQUIRED_PERMISSIONS)
        refreshHealthConnectStatus()
        if (relevantGranted.isNotEmpty()) {
            syncHealthConnect()
        } else {
            _lastMessage.value = "No Health Connect permissions granted."
        }
    }

    fun onBackgroundPermissionResult(granted: Boolean) {
        val app = getApplication<Application>()
        if (granted) {
            HealthConnectManager.saveBackgroundStatus(app, null)
            val interval = HealthConnectManager.getAutoSyncIntervalMinutes(app)
            HealthConnectSyncScheduler.applySchedule(
                context = app,
                enabled = HealthConnectManager.isAutoSyncEnabled(app),
                intervalMinutes = interval
            )
            _lastMessage.value = "Background Health Connect access enabled!"
        } else {
            _lastMessage.value = "Allow background access in Permissions → Additional access."
        }
        refreshHealthConnectStatus()
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        val interval = HealthConnectManager.getAutoSyncIntervalMinutes(app)
        HealthConnectManager.setAutoSyncEnabled(app, enabled)
        HealthConnectSyncScheduler.applySchedule(app, enabled, interval)
        refreshHealthConnectStatus()
        _lastMessage.value = if (enabled) {
            val label = HealthConnectManager.formatIntervalShort(interval)
            "Auto-sync turned on (about every $label)."
        } else {
            "Auto-sync turned off (manual sync only)."
        }
        triggerHaptic(HapticEvent.TAP)
    }

    fun setAutoSyncInterval(intervalMinutes: Long) {
        val app = getApplication<Application>()
        HealthConnectManager.setAutoSyncIntervalMinutes(app, intervalMinutes)
        if (HealthConnectManager.isAutoSyncEnabled(app)) {
            HealthConnectSyncScheduler.applySchedule(app, true, intervalMinutes)
        }
        refreshHealthConnectStatus()
        _lastMessage.value = "Auto-sync interval set to every ${HealthConnectManager.formatIntervalShort(intervalMinutes)}."
        triggerHaptic(HapticEvent.TAP)
    }

    fun scheduleBackgroundSyncTest() {
        val app = getApplication<Application>()
        if (!HealthConnectManager.isAutoSyncEnabled(app)) {
            _lastMessage.value = "Turn on Auto-Sync first to test background sync."
            return
        }
        HealthConnectSyncScheduler.scheduleQuickBackgroundTest(app)
        _lastMessage.value = "Background sync test queued — swipe home & check back in ~15s!"
    }

    fun syncHealthConnect() {
        if (_healthState.value.isSyncing) return

        viewModelScope.launch {
            val app = getApplication<Application>()
            val beforeCardioLevel = profile.value?.stats?.get(StatType.CARDIO)?.level
            _healthState.value = _healthState.value.copy(isSyncing = true)
            val outcome = HealthConnectManager.performSync(
                context = app,
                repository = repository,
                isBackground = false
            )
            _healthState.value = _healthState.value.copy(isSyncing = false)

            if (outcome.succeeded) {
                val afterCardioLevel = repository.getCurrentProfileOnce().stats[StatType.CARDIO]?.level
                val event = if (
                    beforeCardioLevel != null &&
                    afterCardioLevel != null &&
                    afterCardioLevel > beforeCardioLevel
                ) {
                    HapticEvent.LEVEL_UP
                } else {
                    HapticEvent.LOG_WORKOUT
                }
                triggerHaptic(event)
            } else {
                triggerHaptic(HapticEvent.BLOCKED)
            }

            refreshHealthConnectStatus()
            syncCaloriesAndBodyFromHealthConnect()
            _lastMessage.value = outcome.message
        }
    }

    fun exportJsonBackup(uri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val app = getApplication<Application>()
            val result = runCatching {
                val profile = repository.getCurrentProfileOnce()
                val logs = repository.getAllLogsOnce()
                TrendsStore.ensureLoaded(app)
                val trends = TrendsStore.observe(app).value
                val presets = WorkoutPresetsStore.loadPresets(app)
                val windowMs = WindowPrefsStore.loadDurationMs(app)
                val notifPrefs = NotificationPrefsStore.load(app)
                BackupManager.exportFullJsonToUri(
                    context = app,
                    uri = uri,
                    profile = profile,
                    logs = logs,
                    trends = trends,
                    presets = presets,
                    openWindowDurationMs = windowMs,
                    notificationPrefs = notifPrefs
                )
            }
            _isBackupBusy.value = false
            _lastMessage.value = result.getOrElse { "Export failed: ${it.message ?: "unknown error"}" }
        }
    }
    fun syncCaloriesAndBodyFromHealthConnect() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val snapshot = HealthConnectExtras.readTodayCaloriesAndLatestBody(app)
            if (snapshot.hasAnyData) {
                val updated = repository.applyHealthConnectSnapshot(
                    caloriesIn = snapshot.caloriesIn,
                    caloriesOut = snapshot.caloriesOut,
                    weightKg = snapshot.weightKg,
                    bodyFatPct = snapshot.bodyFatPct,
                    leanBodyMassKg = snapshot.leanBodyMassKg
                )
                updated?.let { syncSystemSurfaces(it.updatedProfile) }
            }
        }
    }
    fun exportHistoryCsv(uri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val app = getApplication<Application>()
            val result = runCatching {
                val logs = repository.getAllLogsOnce()
                BackupManager.exportHistoryCsvToUri(app, uri, logs)
            }
            _isBackupBusy.value = false
            _lastMessage.value = result.getOrElse { "CSV export failed: ${it.message ?: "unknown error"}" }
        }
    }

    fun exportTrendsCsv(uri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val app = getApplication<Application>()
            val result = runCatching {
                TrendsStore.ensureLoaded(app)
                val snapshots = TrendsStore.observe(app).value.snapshots
                BackupManager.exportTrendsCsvToUri(app, uri, snapshots)
            }
            _isBackupBusy.value = false
            _lastMessage.value = result.getOrElse { "CSV export failed: ${it.message ?: "unknown error"}" }
        }
    }

    fun exportPresetsCsv(uri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val app = getApplication<Application>()
            val result = runCatching {
                val presets = WorkoutPresetsStore.loadPresets(app)
                BackupManager.exportPresetsCsvToUri(app, uri, presets)
            }
            _isBackupBusy.value = false
            _lastMessage.value = result.getOrElse { "CSV export failed: ${it.message ?: "unknown error"}" }
        }
    }

    fun prepareRestoreFromJson(uri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val app = getApplication<Application>()
            val result = runCatching {
                BackupManager.readAndParseJsonBackup(app, uri)
            }
            _isBackupBusy.value = false
            result.onSuccess { parsed ->
                _pendingRestore.value = parsed
            }.onFailure { err ->
                _lastMessage.value = "Couldn't read backup: ${err.message ?: "invalid file"}"
            }
        }
    }

    fun confirmPendingRestore() {
        val parsed = _pendingRestore.value ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            _isBackupBusy.value = true
            val app = getApplication<Application>()
            val result = runCatching {
                parsed.openWindowDurationMs?.let { duration ->
                    val saved = WindowPrefsStore.saveDurationMs(app, duration)
                    _openWindowDurationMs.value = saved
                }
                parsed.notificationPrefs?.let { prefs ->
                    NotificationPrefsStore.save(app, prefs)
                    _notificationPrefs.value = prefs
                }
                parsed.presets?.let { list ->
                    _presets.value = WorkoutPresetsStore.replaceAll(app, list)
                }
                repository.restoreBackupState(
                    profile = parsed.profile,
                    logs = parsed.logs,
                    snapshots = parsed.snapshots,
                    streaks = parsed.streaks
                )
                syncSystemSurfaces(parsed.profile)
                "Restored backup (${parsed.logs.size} logs, ${parsed.snapshots?.size ?: 0} trend days)."
            }
            _isBackupBusy.value = false
            _lastMessage.value = result.getOrElse { "Restore failed: ${it.message ?: "unknown error"}" }
        }
    }

    fun cancelPendingRestore() {
        _pendingRestore.value = null
    }
    fun clearMessage() {
        _lastMessage.value = null
    }

    private suspend fun checkAndApplyDailyCalorieRollover(app: Application): Boolean {
        if (!HealthConnectManager.shouldAutoRolloverCalories(app)) return false
        val current = repository.ensureInitializedAndTick().updatedProfile
        val hadCalories = current.dailyCaloriesIn > 0 || current.dailyCaloriesOut > 0
        if (hadCalories) {
            repository.resetDailyCalories()
        }
        HealthConnectManager.markCaloriesRolledOver(app)
        return hadCalories
    }

    private fun syncSystemSurfaces(profile: FitnessProfile) {
        FitnessNotificationScheduler.scheduleAll(getApplication(), profile)
        FitnessWidgetUpdater.updateAll(getApplication(), profile)
    }
}
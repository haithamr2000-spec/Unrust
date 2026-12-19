package com.example.fitnessapp.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.fitnessapp.notifications.NotificationPreferences
import com.example.fitnessapp.notifications.NotificationPrefsStore
import kotlinx.coroutines.launch

private val BgDark = Color(0xFF0E0B16)
private val CardDark = Color(0xFF1A1528)
private val NavDark = Color(0xFF141020)
private val StrengthPink = Color(0xFFFF3B8D)
private val CardioGreen = Color(0xFF2EE58B)
private val AccentBlue = Color(0xFF38BDF8)
private val WarnAmber = Color(0xFFFFB74D)
private val TextMuted = Color(0xFFA59DB8)

@Composable
fun FitnessAppRoot(viewModel: FitnessViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    val notificationPrefs by viewModel.notificationPrefs.collectAsState()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()
    var hasComposedPager by remember { mutableStateOf(false) }

    var notificationsEnabled by remember { mutableStateOf(hasNotificationPermission(context)) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    var showAlertsDialog by remember { mutableStateOf(false) }

    val uiPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("unrust_ui_prefs", Context.MODE_PRIVATE)
    }
    val tourRegistry = remember { TourTargetsRegistry() }
    var showTour by remember { mutableStateOf(!uiPrefs.getBoolean("onboarding_tour_completed", false)) }
    var tourStepIndex by remember { mutableStateOf(0) }

    fun finishTour() {
        showTour = false
        uiPrefs.edit().putBoolean("onboarding_tour_completed", true).apply()
        viewModel.triggerHaptic(HapticEvent.LOG_WORKOUT)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsEnabled = granted
        if (granted) {
            viewModel.refreshTimers()
        }
    }

    LaunchedEffect(showTour, tourStepIndex) {
        if (showTour) {
            val targetPage = UNRUST_TOUR_STEPS[tourStepIndex].pageIndex
            if (pagerState.currentPage != targetPage) {
                pagerState.animateScrollToPage(targetPage)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.syncCaloriesAndBodyFromHealthConnect()
        if (!askedOnce && !notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Light tap feedback on tab swipes & bar selections (skips initial composition)
    LaunchedEffect(pagerState.currentPage) {
        if (hasComposedPager) {
            viewModel.triggerHaptic(HapticEvent.TAP)
        } else {
            hasComposedPager = true
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled = hasNotificationPermission(context)
                viewModel.syncCaloriesAndBodyFromHealthConnect()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
        }
    }

    fun goToTab(index: Int) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(index)
        }
    }

    if (showAlertsDialog) {
        AlertsSettingsDialog(
            notificationsEnabled = notificationsEnabled,
            prefs = notificationPrefs,
            hapticsEnabled = hapticsEnabled,
            onSetHapticsEnabled = { viewModel.setHapticsEnabled(it) },
            onPreviewHaptic = { viewModel.previewLevelUpHaptic() },
            onReplayTour = {
                showAlertsDialog = false
                tourStepIndex = 0
                showTour = true
            },
            onDismiss = { showAlertsDialog = false },
            onUpdatePrefs = { transform ->
                viewModel.updateNotificationPrefs(transform)
            },
            onSendTestAlert = {
                showAlertsDialog = false
                viewModel.sendTestNotification()
            },
            onEnableSystemPermission = {
                val currentlyGranted = hasNotificationPermission(context)
                if (currentlyGranted) {
                    notificationsEnabled = true
                    viewModel.refreshTimers()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenSystemSettings = {
                runCatching {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    context.startActivity(intent)
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
                .navigationBarsPadding()
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> FitnessDashboardScreen(
                        viewModel = viewModel,
                        notificationsEnabled = notificationsEnabled,
                        hasActiveCustomAlerts = notificationPrefs.anyActive,
                        onOpenAlertsDialog = { showAlertsDialog = true },
                        onNavigateToBodyTab = { goToTab(1) },
                        tourRegistry = tourRegistry
                    )
                    1 -> BodyAndHistoryScreen(viewModel = viewModel, tourRegistry = tourRegistry)
                    else -> TrendsScreen(viewModel = viewModel, tourRegistry = tourRegistry)
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            NavigationBar(containerColor = NavDark) {
                NavigationBarItem(
                    modifier = Modifier.tourTarget(tourRegistry, TourTarget.BOTTOM_NAV),
                    selected = pagerState.currentPage == 0,
                    onClick = { goToTab(0) },
                    icon = { Icon(Icons.Default.FitnessCenter, contentDescription = "Stats") },
                    label = { Text("Stats") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = StrengthPink,
                        selectedTextColor = Color.White,
                        indicatorColor = StrengthPink.copy(alpha = 0.2f),
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
                NavigationBarItem(
                    selected = pagerState.currentPage == 1,
                    onClick = { goToTab(1) },
                    icon = { Icon(Icons.Default.MonitorWeight, contentDescription = "Body & Log") },
                    label = { Text("Body & Log") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = StrengthPink,
                        selectedTextColor = Color.White,
                        indicatorColor = StrengthPink.copy(alpha = 0.2f),
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
                NavigationBarItem(
                    selected = pagerState.currentPage == 2,
                    onClick = { goToTab(2) },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = "Trends") },
                    label = { Text("Trends") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = StrengthPink,
                        selectedTextColor = Color.White,
                        indicatorColor = StrengthPink.copy(alpha = 0.2f),
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
            }
        }

        AppTourOverlay(
            visible = showTour,
            stepIndex = tourStepIndex,
            registry = tourRegistry,
            onNext = {
                viewModel.triggerHaptic(HapticEvent.TAP)
                if (tourStepIndex < UNRUST_TOUR_STEPS.lastIndex) {
                    tourStepIndex++
                } else {
                    finishTour()
                }
            },
            onBack = {
                viewModel.triggerHaptic(HapticEvent.TAP)
                if (tourStepIndex > 0) tourStepIndex--
            },
            onSkip = { finishTour() }
        )
    }
}

@Composable
private fun AlertsSettingsDialog(
    notificationsEnabled: Boolean,
    prefs: NotificationPreferences,
    hapticsEnabled: Boolean,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onPreviewHaptic: () -> Unit,
    onReplayTour: () -> Unit,
    onDismiss: () -> Unit,
    onUpdatePrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onSendTestAlert: () -> Unit,
    onEnableSystemPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    val fullyActive = notificationsEnabled && prefs.anyActive
    val titleText = when {
        !notificationsEnabled -> "System Alerts Off"
        !prefs.anyActive -> "Alerts Paused"
        else -> "Notification Alerts"
    }
    val subtitleText = when {
        !notificationsEnabled -> "Turn on Android permission so selected alerts can show."
        !prefs.anyActive -> "All custom alert toggles below are currently switched off."
        else -> "${prefs.activeStatsCount} stat(s) · ${prefs.activeTypesCount} alert type(s) active"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (fullyActive) {
                        Icons.Default.NotificationsActive
                    } else {
                        Icons.Default.NotificationsOff
                    },
                    contentDescription = null,
                    tint = when {
                        !notificationsEnabled -> WarnAmber
                        !prefs.anyActive -> TextMuted
                        else -> CardioGreen
                    },
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = titleText,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitleText,
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!notificationsEnabled) {
                    Button(
                        onClick = onEnableSystemPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = WarnAmber),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Enable Notifications",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "ALERT TYPES",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                NotificationToggleRow(
                    title = "Closing Soon Warning",
                    subtitle = "Remind ${prefs.warningLeadHours}h before a window expires",
                    checked = prefs.windowWarningEnabled,
                    accentColor = WarnAmber,
                    onCheckedChange = { enabled ->
                        onUpdatePrefs { it.copy(windowWarningEnabled = enabled) }
                    }
                )

                if (prefs.windowWarningEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NotificationPrefsStore.LEAD_TIME_OPTIONS_HOURS.forEach { hours ->
                            val selected = prefs.warningLeadHours == hours
                            Surface(
                                color = if (selected) WarnAmber.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) WarnAmber.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.1f)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        onUpdatePrefs { it.copy(warningLeadHours = hours) }
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "${hours}h",
                                        color = if (selected) Color.White else TextMuted,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                NotificationToggleRow(
                    title = "Window Expired",
                    subtitle = "Alert when a missed window causes decay",
                    checked = prefs.windowExpiredEnabled,
                    accentColor = StrengthPink,
                    onCheckedChange = { enabled ->
                        onUpdatePrefs { it.copy(windowExpiredEnabled = enabled) }
                    }
                )

                NotificationToggleRow(
                    title = "Recovery Complete",
                    subtitle = "Alert when cooldown finishes and reopens",
                    checked = prefs.recoveryCompleteEnabled,
                    accentColor = AccentBlue,
                    onCheckedChange = { enabled ->
                        onUpdatePrefs { it.copy(recoveryCompleteEnabled = enabled) }
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                Text(
                    text = "STATS",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                NotificationToggleRow(
                    title = "Strength Alerts",
                    subtitle = "Closing, expired & recovery for Strength",
                    checked = prefs.strengthAlertsEnabled,
                    accentColor = StrengthPink,
                    onCheckedChange = { enabled ->
                        onUpdatePrefs { it.copy(strengthAlertsEnabled = enabled) }
                    }
                )

                NotificationToggleRow(
                    title = "Cardio Alerts",
                    subtitle = "Closing, expired & recovery for Cardio",
                    checked = prefs.cardioAlertsEnabled,
                    accentColor = CardioGreen,
                    onCheckedChange = { enabled ->
                        onUpdatePrefs { it.copy(cardioAlertsEnabled = enabled) }
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                Text(
                    text = "FEEDBACK",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetHapticsEnabled(!hapticsEnabled) }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Haptic Feedback",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Ticks, confirms & level-up bursts",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    TextButton(
                        onClick = onPreviewHaptic,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "Test",
                            color = AccentBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Switch(
                        checked = hapticsEnabled,
                        onCheckedChange = onSetHapticsEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = AccentBlue,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
                        )
                    )
                }

                OutlinedButton(
                    onClick = onReplayTour,
                    border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Replay App Tour",
                        color = AccentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                if (notificationsEnabled) {
                    Button(
                        onClick = onSendTestAlert,
                        colors = ButtonDefaults.buttonColors(containerColor = CardioGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Send Test Alert (5s)",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenSystemSettings,
                    border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Open System Notification Settings",
                        color = AccentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = TextMuted)
            }
        }
    )
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
            )
        )
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
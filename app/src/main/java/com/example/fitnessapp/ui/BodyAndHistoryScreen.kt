package com.example.fitnessapp.ui

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.fitnessapp.data.ActivityLogEntity
import com.example.fitnessapp.data.BackupManager
import com.example.fitnessapp.data.ParsedBackup
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.health.HealthConnectManager
import com.example.fitnessapp.health.HealthConnectStatus
import com.example.fitnessapp.health.HealthConnectUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgDark = Color(0xFF0E0B16)
private val CardDark = Color(0xFF1A1528)
private val StrengthPink = Color(0xFFFF3B8D)
private val CardioGreen = Color(0xFF2EE58B)
private val FocusPurple = Color(0xFFA855F7)
private val AccentBlue = Color(0xFF38BDF8)
private val WarnAmber = Color(0xFFFFB74D)
private val TextMuted = Color(0xFFA59DB8)

private const val UI_PREFS_NAME = "unrust_ui_prefs"
private const val KEY_RECENT_LOG_MINIMIZED = "recent_log_card_minimized"

@Composable
fun BodyAndHistoryScreen(viewModel: FitnessViewModel, tourRegistry: TourTargetsRegistry? = null) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    val uiPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
    }
    val profile by viewModel.profile.collectAsState()
    val logs by viewModel.recentLogs.collectAsState()
    val healthState by viewModel.healthState.collectAsState()
    val isBackupBusy by viewModel.isBackupBusy.collectAsState()
    val pendingRestore by viewModel.pendingRestore.collectAsState()

    var isRecentLogMinimized by remember {
        mutableStateOf(uiPrefs.getBoolean(KEY_RECENT_LOG_MINIMIZED, false))
    }

    fun toggleRecentLogMinimized() {
        val next = !isRecentLogMinimized
        isRecentLogMinimized = next
        uiPrefs.edit().putBoolean(KEY_RECENT_LOG_MINIMIZED, next).apply()
        viewModel.triggerHaptic(HapticEvent.TAP)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportJsonBackup(it) }
    }
    val exportHistoryCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportHistoryCsv(it) }
    }
    val exportTrendsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportTrendsCsv(it) }
    }
    val exportPresetsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportPresetsCsv(it) }
    }
    val restoreJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.prepareRestoreFromJson(it) }
    }
    val message by viewModel.lastMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        viewModel.onHealthPermissionsResult(granted)
    }

    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        viewModel.onBackgroundPermissionResult(
            granted.contains(HealthConnectManager.PERMISSION_READ_BACKGROUND)
        )
    }

    LaunchedEffect(Unit) {
        viewModel.refreshHealthConnectStatus()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshHealthConnectStatus()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    pendingRestore?.let { parsed ->
        RestoreBackupDialog(
            backup = parsed,
            onDismiss = { viewModel.cancelPendingRestore() },
            onConfirm = { viewModel.confirmPendingRestore() }
        )
    }
    Scaffold(
        containerColor = BgDark,
        snackbarHost = { UnrustPillSnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val currentProfile = profile
        if (currentProfile == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = StrengthPink)
            }
            return@Scaffold
        }

        var customCalories by remember { mutableStateOf("") }
        var weightText by remember(currentProfile.bodyWeightKg) {
            mutableStateOf(String.format(Locale.US, "%.1f", currentProfile.bodyWeightKg))
        }
        var muscleVal by remember(currentProfile.muscleScore) {
            mutableFloatStateOf(currentProfile.muscleScore)
        }
        var fatVal by remember(currentProfile.bodyFatScore) {
            mutableFloatStateOf(currentProfile.bodyFatScore)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Column {
                Text(
                    text = "BODY & LOG",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "Health Sync, Calories, Body Comp & History",
                    color = TextMuted,
                    fontSize = 13.sp
                )
            }

            // 0. Health Connect Sync Card
            Box(modifier = Modifier.tourTarget(tourRegistry, TourTarget.HEALTH_CONNECT)) {
                HealthConnectCard(
                    state = healthState,
                    onConnectClick = {
                        healthPermissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS)
                    },
                    onManagePermissionsClick = {
                        try {
                            context.startActivity(
                                HealthConnectManager.createManagePermissionsIntent(context)
                            )
                        } catch (_: Exception) {
                            try {
                                context.startActivity(HealthConnectManager.createSettingsIntent())
                            } catch (_: Exception) {
                                // Health Connect settings screen not available
                            }
                        }
                    },
                    onSyncClick = {
                        viewModel.syncHealthConnect()
                    },
                    onAutoSyncToggled = { enabled ->
                        viewModel.setAutoSyncEnabled(enabled)
                    },
                    onAutoSyncIntervalSelected = { minutes ->
                        viewModel.setAutoSyncInterval(minutes)
                    },
                    onAllowBackgroundClick = {
                        runCatching {
                            backgroundPermissionLauncher.launch(
                                setOf(HealthConnectManager.PERMISSION_READ_BACKGROUND)
                            )
                        }.onFailure {
                            try {
                                context.startActivity(
                                    HealthConnectManager.createManagePermissionsIntent(context)
                                )
                            } catch (_: Exception) {
                                // Settings intent unavailable
                            }
                        }
                    },
                    onTestBackgroundSyncClick = {
                        viewModel.scheduleBackgroundSyncTest()
                    },
                    onUpdateClick = {
                        try {
                            context.startActivity(HealthConnectManager.createInstallOrUpdateIntent())
                        } catch (_: ActivityNotFoundException) {
                            // Play Store not available on device
                        }
                    }
                )
            }

            // 1. Calorie Balance Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(tourRegistry, TourTarget.CALORIE_BALANCE)
            ) {
                val net = currentProfile.netCalories
                val netColor = when {
                    net > 100 -> WarnAmber
                    net < -100 -> CardioGreen
                    else -> AccentBlue
                }
                val netLabel = when {
                    net > 100 -> "SURPLUS (+$net kcal)"
                    net < -100 -> "DEFICIT ($net kcal)"
                    else -> "MAINTENANCE ($net kcal)"
                }
                val total = (currentProfile.dailyCaloriesIn + currentProfile.dailyCaloriesOut).coerceAtLeast(1)
                val inFraction = (currentProfile.dailyCaloriesIn.toFloat() / total.toFloat()).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocalFireDepartment,
                                contentDescription = null,
                                tint = WarnAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "CALORIE BALANCE",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                        TextButton(onClick = { viewModel.resetDailyCalories() }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = TextMuted
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Day", color = TextMuted, fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "In: ${currentProfile.dailyCaloriesIn} kcal",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Out: ${currentProfile.dailyCaloriesOut} kcal",
                            color = CardioGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    GradientWaveProgressBar(
                        progress = inFraction,
                        startColor = WarnAmber,
                        endColor = Color(0xFFFF6B6B),
                        trackColor = CardioGreen.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    )

                    Text(
                        text = netLabel,
                        color = netColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.addCaloriesIn(300, "Meal (+300 kcal)") },
                            colors = ButtonDefaults.buttonColors(containerColor = WarnAmber),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+300 In", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { viewModel.addCaloriesIn(600, "Big Meal (+600 kcal)") },
                            colors = ButtonDefaults.buttonColors(containerColor = WarnAmber),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+600 In", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { viewModel.addCaloriesOut(250, "Burned (-250 kcal)") },
                            colors = ButtonDefaults.buttonColors(containerColor = CardioGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+250 Out", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customCalories,
                            onValueChange = { input ->
                                customCalories = input.filter { it.isDigit() }
                            },
                            label = { Text("Custom kcal", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = AccentBlue,
                                unfocusedBorderColor = TextMuted.copy(alpha = 0.5f),
                                focusedLabelColor = AccentBlue,
                                unfocusedLabelColor = TextMuted
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val kcal = customCalories.toIntOrNull() ?: 0
                                if (kcal > 0) {
                                    viewModel.addCaloriesIn(kcal, "Food (+$kcal kcal)")
                                    customCalories = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = WarnAmber),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("In", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val kcal = customCalories.toIntOrNull() ?: 0
                                if (kcal > 0) {
                                    viewModel.addCaloriesOut(kcal, "Burned (+$kcal kcal)")
                                    customCalories = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CardioGreen),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Out", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. Habit Modifiers & Temp Boosts Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val efficiencyPct = (currentProfile.modifiers.multiplier * 100).toInt()
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MODIFIERS & BOOSTS",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "Gains: $efficiencyPct%",
                            color = if (efficiencyPct == 100) CardioGreen else WarnAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = currentProfile.modifiers.isHungry,
                            onClick = {
                                viewModel.setHabitModifiers(
                                    isHungry = !currentProfile.modifiers.isHungry,
                                    isSleepDeprived = currentProfile.modifiers.isSleepDeprived
                                )
                            },
                            label = { Text("Hungry (×0.75)", fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Restaurant,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StrengthPink.copy(alpha = 0.25f),
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = StrengthPink,
                                labelColor = TextMuted,
                                iconColor = TextMuted
                            )
                        )

                        FilterChip(
                            selected = currentProfile.modifiers.isSleepDeprived,
                            onClick = {
                                viewModel.setHabitModifiers(
                                    isHungry = currentProfile.modifiers.isHungry,
                                    isSleepDeprived = !currentProfile.modifiers.isSleepDeprived
                                )
                            },
                            label = { Text("Low Sleep (×0.75)", fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Bedtime,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FocusPurple.copy(alpha = 0.25f),
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = FocusPurple,
                                labelColor = TextMuted,
                                iconColor = TextMuted
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.applyTempBoost(
                                    statType = StatType.FOCUS,
                                    boostAmount = 15f,
                                    durationHours = 2L,
                                    label = "Coffee Boost (+15 Focus · 2h)"
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FocusPurple),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalCafe,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color.Black
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Coffee +Focus", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                viewModel.applyTempBoost(
                                    statType = StatType.STRENGTH,
                                    boostAmount = 12f,
                                    durationHours = 2L,
                                    label = "Pre-Workout Meal (+12 Strength · 2h)"
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StrengthPink),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Meal +Strength", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // 3. Body Composition Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(tourRegistry, TourTarget.BODY_COMP)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.MonitorWeight,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "BODY COMPOSITION",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { input ->
                            weightText = input.filter { it.isDigit() || it == '.' }
                        },
                        label = { Text("Body Weight (kg)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AccentBlue,
                            unfocusedBorderColor = TextMuted.copy(alpha = 0.5f),
                            focusedLabelColor = AccentBlue,
                            unfocusedLabelColor = TextMuted
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Muscle Score", color = Color.White, fontSize = 13.sp)
                            Text("${muscleVal.toInt()} / 100", color = StrengthPink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = muscleVal,
                            onValueChange = { muscleVal = it },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = StrengthPink,
                                activeTrackColor = StrengthPink
                            )
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Body Fat %", color = Color.White, fontSize = 13.sp)
                            Text("${fatVal.toInt()}%", color = WarnAmber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = fatVal,
                            onValueChange = { fatVal = it },
                            valueRange = 5f..60f,
                            colors = SliderDefaults.colors(
                                thumbColor = WarnAmber,
                                activeTrackColor = WarnAmber
                            )
                        )
                    }

                    Button(
                        onClick = {
                            val parsedWeight = weightText.toFloatOrNull() ?: currentProfile.bodyWeightKg
                            viewModel.updateBodyComposition(
                                weightKg = parsedWeight,
                                muscleScore = muscleVal,
                                bodyFatScore = fatVal
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Body Check-in", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 3.5 Backup & Export Card
            BackupAndExportCard(
                isBusy = isBackupBusy,
                onExportJson = {
                    exportJsonLauncher.launch(BackupManager.suggestedFileName("Unrust_backup", "json"))
                },
                onExportHistoryCsv = {
                    exportHistoryCsvLauncher.launch(BackupManager.suggestedFileName("Unrust_history", "csv"))
                },
                onExportTrendsCsv = {
                    exportTrendsCsvLauncher.launch(BackupManager.suggestedFileName("Unrust_trends", "csv"))
                },
                onExportPresetsCsv = {
                    exportPresetsCsvLauncher.launch(BackupManager.suggestedFileName("Unrust_presets", "csv"))
                },
                onRestoreJson = {
                    restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )

            // 4. Recent Activity History (Collapsible)
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(tourRegistry, TourTarget.RECENT_LOG)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { toggleRecentLogMinimized() },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "RECENT LOG",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isRecentLogMinimized) {
                                val countLabel = when (logs.size) {
                                    0 -> "No entries"
                                    1 -> "1 entry"
                                    else -> "${logs.size} entries"
                                }
                                Text(
                                    text = "$countLabel · Tap to expand",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Icon(
                            imageVector = if (isRecentLogMinimized) {
                                Icons.Default.KeyboardArrowDown
                            } else {
                                Icons.Default.KeyboardArrowUp
                            },
                            contentDescription = if (isRecentLogMinimized) {
                                "Expand recent log"
                            } else {
                                "Minimize recent log"
                            },
                            tint = TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = !isRecentLogMinimized,
                        enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                        exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (logs.isEmpty()) {
                                Text(
                                    text = "No entries yet. Log a workout or meal to see it here.",
                                    color = TextMuted,
                                    fontSize = 13.sp
                                )
                            } else {
                                logs.forEachIndexed { index, entry ->
                                    LogRow(entry = entry)
                                    if (index < logs.lastIndex) {
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthConnectCard(
    state: HealthConnectUiState,
    onConnectClick: () -> Unit,
    onManagePermissionsClick: () -> Unit,
    onSyncClick: () -> Unit,
    onAutoSyncToggled: (Boolean) -> Unit,
    onAutoSyncIntervalSelected: (Long) -> Unit,
    onAllowBackgroundClick: () -> Unit,
    onTestBackgroundSyncClick: () -> Unit,
    onUpdateClick: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    val statusColor = when {
        state.status != HealthConnectStatus.AVAILABLE -> WarnAmber
        state.grantedCount > 0 -> CardioGreen
        else -> AccentBlue
    }
    val statusText = when {
        state.status == HealthConnectStatus.UNAVAILABLE -> "Not available on this device"
        state.status == HealthConnectStatus.UPDATE_REQUIRED -> "Health Connect update needed"
        state.grantedCount == 0 -> "Not connected"
        else -> "Connected (${state.grantedCount}/${state.totalPermissions})"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "HEALTH CONNECT",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (state.status == HealthConnectStatus.AVAILABLE && state.grantedCount > 0) {
                val sleepText = state.todaySleepMinutes?.let { mins ->
                    "${mins / 60L}h ${mins % 60L}m"
                } ?: "—"
                val activeKcalText = if (state.usingEstimatedStepCalories) {
                    "~${state.todayAutoCaloriesOutApplied}*"
                } else {
                    "${state.todayActiveCalories}"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SyncMetric(label = "Steps", value = String.format(Locale.US, "%,d", state.todaySteps))
                    SyncMetric(label = "Active kcal", value = activeKcalText)
                    SyncMetric(label = "Sleep", value = sleepText)
                    SyncMetric(label = "Workouts", value = "${state.lastSyncedWorkoutsCount}")
                }

                StepMilestonesSection(
                    todaySteps = state.todaySteps,
                    claimed = state.claimedStepMilestones,
                    pending = state.pendingStepMilestones
                )

                if (state.usingEstimatedStepCalories) {
                    Text(
                        text = "*Estimated from steps & body weight (auto-switches if watch kcal is higher)",
                        color = TextMuted,
                        fontSize = 10.sp
                    )
                }

                val lastSyncLabel = state.lastSyncedAtMs?.let {
                    val srcTag = state.lastSyncSource?.let { src -> " ($src)" } ?: ""
                    "Last synced: ${formatter.format(Date(it))}$srcTag"
                } ?: "Syncs today's workouts, steps, active kcal & sleep"
                Text(text = lastSyncLabel, color = TextMuted, fontSize = 11.sp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSyncClick,
                        enabled = !state.isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = CardioGreen),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                color = Color.Black,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (state.isSyncing) "Syncing..." else "Sync Now",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onManagePermissionsClick,
                        border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Permissions", color = AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Background Auto-Sync Section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAutoSyncToggled(!state.autoSyncEnabled) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Sync in Background",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val intervalLabel = HealthConnectManager.formatIntervalShort(state.autoSyncIntervalMinutes)
                            val subText = when {
                                !state.autoSyncEnabled -> "Manual sync only"
                                !state.backgroundSupported -> "Background reads restricted on this device"
                                !state.backgroundPermissionGranted -> "Every $intervalLabel · Needs background permission"
                                else -> "About every $intervalLabel · Background ready"
                            }
                            val subColor = when {
                                state.autoSyncEnabled && (!state.backgroundSupported || !state.backgroundPermissionGranted) -> WarnAmber
                                state.autoSyncEnabled -> CardioGreen
                                else -> TextMuted
                            }
                            Text(text = subText, color = subColor, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = state.autoSyncEnabled,
                            onCheckedChange = onAutoSyncToggled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = CardioGreen,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
                            )
                        )
                    }

                    if (state.autoSyncEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HealthConnectManager.AUTO_SYNC_INTERVAL_OPTIONS_MINUTES.forEach { minutes ->
                                val selected = state.autoSyncIntervalMinutes == minutes
                                Surface(
                                    color = if (selected) CardioGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) CardioGreen.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.1f)
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onAutoSyncIntervalSelected(minutes) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = HealthConnectManager.formatIntervalShort(minutes),
                                            color = if (selected) Color.White else TextMuted,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        if (state.backgroundSupported && !state.backgroundPermissionGranted) {
                            Surface(
                                color = WarnAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, WarnAmber.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Grant background read access so syncs run while closed.",
                                        color = WarnAmber,
                                        fontSize = 11.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = onAllowBackgroundClick,
                                        colors = ButtonDefaults.buttonColors(containerColor = WarnAmber),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Allow",
                                            color = Color.Black,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else if (state.backgroundPermissionGranted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Timing may vary with phone battery saver.",
                                    color = TextMuted,
                                    fontSize = 10.sp
                                )
                                TextButton(
                                    onClick = onTestBackgroundSyncClick,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Test Auto (15s)",
                                        color = AccentBlue,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        state.lastBackgroundStatus?.let { note ->
                            Text(
                                text = note,
                                color = WarnAmber,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else if (state.status == HealthConnectStatus.AVAILABLE) {
                Text(
                    text = "Connect Health Connect to import today's workouts, steps, active calories burned, and last night's sleep from apps like Samsung Health or Fitbit.",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Button(
                    onClick = onConnectClick,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Connect Health Connect", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            } else if (state.status == HealthConnectStatus.UPDATE_REQUIRED) {
                Text(
                    text = "Health Connect needs to be installed or updated from the Play Store to sync data.",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Button(
                    onClick = onUpdateClick,
                    colors = ButtonDefaults.buttonColors(containerColor = WarnAmber),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Install / Update", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            } else {
                Text(
                    text = "Health Connect isn't available on this device.",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun StepMilestonesSection(
    todaySteps: Long,
    claimed: Set<Int>,
    pending: Set<Int>
) {
    val milestones = HealthConnectManager.STEP_MILESTONES
    val maxSteps = milestones.last().steps
    val totalXp = milestones.sumOf { it.xpGain.toDouble() }.toInt()
    val earnedXp = milestones
        .filter { claimed.contains(it.steps) }
        .sumOf { it.xpGain.toDouble() }
        .toInt()
    val progress = (todaySteps.toFloat() / maxSteps.toFloat()).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Step → Cardio XP",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$earnedXp / $totalXp XP",
                color = if (earnedXp > 0) CardioGreen else TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        GradientWaveProgressBar(
            progress = progress,
            startColor = CardioGreen,
            endColor = AccentBlue,
            trackColor = Color.White.copy(alpha = 0.1f),
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            milestones.forEach { milestone ->
                val isClaimed = claimed.contains(milestone.steps)
                val isPending = pending.contains(milestone.steps)

                val bgColor = when {
                    isClaimed -> CardioGreen.copy(alpha = 0.18f)
                    isPending -> WarnAmber.copy(alpha = 0.18f)
                    else -> Color.White.copy(alpha = 0.06f)
                }
                val border = when {
                    isClaimed -> BorderStroke(1.dp, CardioGreen.copy(alpha = 0.7f))
                    isPending -> BorderStroke(1.dp, WarnAmber.copy(alpha = 0.7f))
                    else -> null
                }
                val contentColor = when {
                    isClaimed -> CardioGreen
                    isPending -> WarnAmber
                    else -> TextMuted
                }
                val labelText = when {
                    isPending -> "${milestone.shortLabel} · Wait"
                    else -> "${milestone.shortLabel} · +${milestone.xpGain.toInt()}"
                }

                Surface(
                    color = bgColor,
                    shape = RoundedCornerShape(8.dp),
                    border = border,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isClaimed) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                        } else if (isPending) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            text = labelText,
                            color = contentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            color = TextMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun LogRow(entry: ActivityLogEntity) {
    val dotColor = when (entry.statType) {
        StatType.STRENGTH -> StrengthPink
        StatType.CARDIO -> CardioGreen
        StatType.FOCUS -> FocusPurple
        null -> AccentBlue
    }
    val formatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    val timeText = remember(entry.timestampMs) { formatter.format(Date(entry.timestampMs)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.actionLabel,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = timeText,
                color = TextMuted,
                fontSize = 11.sp
            )
        }
        if (entry.progressDelta != 0f) {
            val sign = if (entry.progressDelta > 0f) "+" else ""
            Text(
                text = "$sign${String.format(Locale.US, "%.1f", entry.progressDelta)}%",
                color = if (entry.progressDelta > 0f) dotColor else Color(0xFFFF6B6B),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun BackupAndExportCard(
    isBusy: Boolean,
    onExportJson: () -> Unit,
    onExportHistoryCsv: () -> Unit,
    onExportTrendsCsv: () -> Unit,
    onExportPresetsCsv: () -> Unit,
    onRestoreJson: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "BACKUP & EXPORT",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                if (isBusy) {
                    CircularProgressIndicator(
                        color = AccentBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = "Save full backups (stats, history, trends, streaks, presets & settings) or export CSV spreadsheets for Excel or Google Sheets.",
                color = TextMuted,
                fontSize = 12.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExportJson,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Full JSON",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                OutlinedButton(
                    onClick = onRestoreJson,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, WarnAmber.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        tint = WarnAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Restore JSON",
                        color = WarnAmber,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            }

            Text(
                text = "CSV SPREADSHEET EXPORTS",
                color = TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onExportHistoryCsv,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, CardioGreen.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "History",
                        color = CardioGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onExportTrendsCsv,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, StrengthPink.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Trends",
                        color = StrengthPink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onExportPresetsCsv,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, FocusPurple.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Presets",
                        color = FocusPurple,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun RestoreBackupDialog(
    backup: ParsedBackup,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()) }
    val exportedLabel = if (backup.exportedAtMs > 0L) {
        dateFmt.format(Date(backup.exportedAtMs))
    } else {
        "Unknown date"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Text("Restore Backup?", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This replaces your current stats, activity log, trends, presets, and saved settings with the file below:",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Surface(
                    color = Color.White.copy(alpha = 0.05f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Exported: $exportedLabel", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Activity logs: ${backup.logs.size}", color = CardioGreen, fontSize = 12.sp)
                        Text("Trend days: ${backup.snapshots?.size ?: 0}", color = StrengthPink, fontSize = 12.sp)
                        Text("Presets: ${backup.presets?.size ?: 0}", color = FocusPurple, fontSize = 12.sp)
                    }
                }
                Text(
                    text = "Undo history will be cleared after restoring.",
                    color = WarnAmber,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = WarnAmber),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Restore", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}
package com.example.fitnessapp.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.fitnessapp.data.WindowPrefsStore
import com.example.fitnessapp.data.WorkoutPreset
import com.example.fitnessapp.domain.FitnessConfig
import com.example.fitnessapp.domain.StatState
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private val BgDark = Color(0xFF0E0B16)
private val BgGlowTop = Color(0xFF1D1233)
private val CardDark = Color(0xFF1A1528)
private val StrengthPink = Color(0xFFFF3B8D)
private val CardioGreen = Color(0xFF2EE58B)
private val FocusPurple = Color(0xFFA855F7)
private val AccentBlue = Color(0xFF38BDF8)
private val WarnAmber = Color(0xFFFFB74D)
private val DangerRed = Color(0xFFFF5C5C)
private val TextMuted = Color(0xFFA59DB8)

private const val UI_PREFS_NAME = "unrust_ui_prefs"
private const val KEY_PRESETS_MINIMIZED = "presets_card_minimized"

@Composable
fun FitnessDashboardScreen(
    viewModel: FitnessViewModel,
    notificationsEnabled: Boolean = true,
    hasActiveCustomAlerts: Boolean = true,
    onOpenAlertsDialog: () -> Unit = {},
    onNavigateToBodyTab: () -> Unit = {},
    tourRegistry: TourTargetsRegistry? = null
) {
    val context = LocalContext.current
    val uiPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
    }

    val profile by viewModel.profile.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val openWindowDurationMs by viewModel.openWindowDurationMs.collectAsState()
    val notificationPrefs by viewModel.notificationPrefs.collectAsState()
    val message by viewModel.lastMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showResetDialog by remember { mutableStateOf(false) }
    var showAddPresetDialog by remember { mutableStateOf(false) }
    var showWindowDurationDialog by remember { mutableStateOf(false) }
    var isEditMode by remember { mutableStateOf(false) }
    var isPresetsMinimized by remember {
        mutableStateOf(uiPrefs.getBoolean(KEY_PRESETS_MINIMIZED, false))
    }
    var selectedFilter by remember { mutableStateOf<StatType?>(null) }

    fun togglePresetsMinimized() {
        val next = !isPresetsMinimized
        isPresetsMinimized = next
        if (next) isEditMode = false
        uiPrefs.edit().putBoolean(KEY_PRESETS_MINIMIZED, next).apply()
        viewModel.triggerHaptic(HapticEvent.TAP)
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    if (showResetDialog) {
        ResetOptionsDialog(
            onDismiss = { showResetDialog = false },
            onResetWindows = {
                showResetDialog = false
                viewModel.resetWindowsOnly()
            },
            onFullReset = {
                showResetDialog = false
                viewModel.fullReset()
            }
        )
    }

    if (showAddPresetDialog) {
        AddPresetDialog(
            initialType = selectedFilter ?: StatType.STRENGTH,
            onDismiss = { showAddPresetDialog = false },
            onSave = { name, type, xp, kcal ->
                viewModel.addCustomPreset(name, type, xp, kcal)
                showAddPresetDialog = false
            }
        )
    }

    if (showWindowDurationDialog) {
        OpenWindowDurationDialog(
            currentDurationMs = openWindowDurationMs,
            warningEnabled = notificationPrefs.windowWarningEnabled,
            warningLeadHours = notificationPrefs.warningLeadHours,
            onDismiss = { showWindowDurationDialog = false },
            onSave = { newDurationMs, applyToOpenNow ->
                showWindowDurationDialog = false
                viewModel.updateOpenWindowDuration(newDurationMs, applyToOpenNow)
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BgGlowTop, BgDark, BgDark)
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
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

            val strength = currentProfile.stats[StatType.STRENGTH]!!
            val cardio = currentProfile.stats[StatType.CARDIO]!!
            val focus = currentProfile.stats[StatType.FOCUS]!!
            val isPaused = strength.windowStatus == WindowStatus.PAUSED
            val efficiencyPct = (currentProfile.modifiers.multiplier * 100).toInt()
            val filteredPresets = if (selectedFilter == null) {
                presets
            } else {
                presets.filter { it.statType == selectedFilter }
            }
            val alertsFullyActive = notificationsEnabled && hasActiveCustomAlerts
            val windowLengthLabel = WindowPrefsStore.formatShort(openWindowDurationMs)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: Title + Alerts Bell + Pause Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "UNRUST",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        )
                        Text(
                            text = "Daily Stats & Workout Windows",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                viewModel.triggerHaptic(HapticEvent.TAP)
                                onOpenAlertsDialog()
                            }
                        ) {
                            Icon(
                                imageVector = if (alertsFullyActive) {
                                    Icons.Default.NotificationsActive
                                } else {
                                    Icons.Default.NotificationsOff
                                },
                                contentDescription = "Notification settings",
                                tint = when {
                                    !notificationsEnabled -> WarnAmber
                                    !hasActiveCustomAlerts -> TextMuted
                                    else -> CardioGreen
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Icon(
                            imageVector = if (isPaused) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (isPaused) WarnAmber else CardioGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (isPaused) "Paused" else "Active",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(6.dp))
                        Switch(
                            checked = isPaused,
                            onCheckedChange = { viewModel.togglePause(it) }
                        )
                    }
                }

                // Tappable warning strip when Hungry or Low Sleep reduces gains
                if (efficiencyPct < 100) {
                    val reasons = buildList {
                        if (currentProfile.modifiers.isHungry) add("Hungry")
                        if (currentProfile.modifiers.isSleepDeprived) add("Low Sleep")
                    }.joinToString(" + ")

                    Surface(
                        color = WarnAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, WarnAmber.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.triggerHaptic(HapticEvent.TAP)
                                onNavigateToBodyTab()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = WarnAmber,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                AutoSizeText(
                                    text = "$reasons · Gains at $efficiencyPct%",
                                    color = WarnAmber,
                                    maxFontSize = 12.sp,
                                    minFontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Adjust →",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Three Stat Rings Row
                // Three Stat Rings Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tourTarget(tourRegistry, TourTarget.STATS_RINGS),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatRingCard(
                        stat = strength,
                        label = "Strength",
                        color = StrengthPink,
                        icon = Icons.Default.Favorite,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    StatRingCard(
                        stat = cardio,
                        label = "Cardio",
                        color = CardioGreen,
                        icon = Icons.Default.Bolt,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    StatRingCard(
                        stat = focus,
                        label = "Focus",
                        color = FocusPurple,
                        icon = Icons.Default.Visibility,
                        modifier = Modifier.weight(1f)
                    )
                }
                Column(
                    modifier = Modifier.tourTarget(tourRegistry, TourTarget.WINDOWS),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                // Workout Window Countdown Bars (tap duration pill to edit)
                WindowStatusCard(
                    title = "Strength Window",
                    stat = strength,
                    accentColor = StrengthPink,
                    nowMs = nowMs,
                    windowDurationMs = openWindowDurationMs,
                    windowDurationLabel = windowLengthLabel,
                    onEditWindowTime = {
                        viewModel.triggerHaptic(HapticEvent.TAP)
                        showWindowDurationDialog = true
                    }
                )
                WindowStatusCard(
                    title = "Cardio Window",
                    stat = cardio,
                    accentColor = CardioGreen,
                    nowMs = nowMs,
                    windowDurationMs = openWindowDurationMs,
                    windowDurationLabel = windowLengthLabel,
                    onEditWindowTime = {
                        viewModel.triggerHaptic(HapticEvent.TAP)
                        showWindowDurationDialog = true
                    }
                )}

                // Workout Presets Card (Collapsible)
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .tourTarget(tourRegistry, TourTarget.PRESETS)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { togglePresetsMinimized() }
                            ) {
                                Text(
                                    text = "WORKOUT PRESETS",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isPresetsMinimized) {
                                    val countText = if (presets.size == 1) "1 preset" else "${presets.size} presets"
                                    Text(
                                        text = "$countText · Tap to expand",
                                        color = TextMuted,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { viewModel.undoLastAction() },
                                    enabled = canUndo,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = "Undo",
                                        modifier = Modifier.size(14.dp),
                                        tint = if (canUndo) AccentBlue else TextMuted.copy(alpha = 0.35f)
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = "Undo",
                                        color = if (canUndo) AccentBlue else TextMuted.copy(alpha = 0.35f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        viewModel.triggerHaptic(HapticEvent.TAP)
                                        showResetDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RestartAlt,
                                        contentDescription = "Reset",
                                        modifier = Modifier.size(14.dp),
                                        tint = WarnAmber
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = "Reset",
                                        color = WarnAmber,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (!isPresetsMinimized) {
                                    IconButton(
                                        onClick = {
                                            viewModel.triggerHaptic(HapticEvent.TAP)
                                            isEditMode = !isEditMode
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isEditMode) Icons.Default.Done else Icons.Default.Edit,
                                            contentDescription = if (isEditMode) "Done editing" else "Edit presets",
                                            tint = if (isEditMode) CardioGreen else TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { togglePresetsMinimized() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPresetsMinimized) {
                                            Icons.Default.KeyboardArrowDown
                                        } else {
                                            Icons.Default.KeyboardArrowUp
                                        },
                                        contentDescription = if (isPresetsMinimized) "Expand presets" else "Minimize presets",
                                        tint = TextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = !isPresetsMinimized,
                            enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                            exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(140))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PresetFilterPill(
                                        label = "All",
                                        color = Color.White,
                                        selected = selectedFilter == null,
                                        onClick = {
                                            if (selectedFilter != null) viewModel.triggerHaptic(HapticEvent.TAP)
                                            selectedFilter = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    PresetFilterPill(
                                        label = "Strength",
                                        color = StrengthPink,
                                        selected = selectedFilter == StatType.STRENGTH,
                                        onClick = {
                                            if (selectedFilter != StatType.STRENGTH) viewModel.triggerHaptic(HapticEvent.TAP)
                                            selectedFilter = StatType.STRENGTH
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    PresetFilterPill(
                                        label = "Cardio",
                                        color = CardioGreen,
                                        selected = selectedFilter == StatType.CARDIO,
                                        onClick = {
                                            if (selectedFilter != StatType.CARDIO) viewModel.triggerHaptic(HapticEvent.TAP)
                                            selectedFilter = StatType.CARDIO
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    PresetFilterPill(
                                        label = "Focus",
                                        color = FocusPurple,
                                        selected = selectedFilter == StatType.FOCUS,
                                        onClick = {
                                            if (selectedFilter != StatType.FOCUS) viewModel.triggerHaptic(HapticEvent.TAP)
                                            selectedFilter = StatType.FOCUS
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (filteredPresets.isEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (presets.isEmpty()) {
                                                "No presets left."
                                            } else {
                                                "No presets in this category yet."
                                            },
                                            color = TextMuted,
                                            fontSize = 12.sp
                                        )
                                        if (presets.isEmpty()) {
                                            TextButton(onClick = { viewModel.restoreDefaultPresets() }) {
                                                Text("Restore Defaults", color = AccentBlue, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        filteredPresets.chunked(2).forEach { pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                pair.forEach { preset ->
                                                    key(preset.id) {
                                                        PresetTile(
                                                            preset = preset,
                                                            isEditMode = isEditMode,
                                                            onClick = {
                                                                if (isEditMode) {
                                                                    viewModel.deletePreset(preset.id)
                                                                } else {
                                                                    viewModel.logPreset(preset)
                                                                }
                                                            },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                                if (pair.size == 1) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                if (isEditMode) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Tap a preset to remove it.",
                                            color = TextMuted,
                                            fontSize = 11.sp
                                        )
                                        TextButton(
                                            onClick = {
                                                viewModel.restoreDefaultPresets()
                                                isEditMode = false
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Restore Defaults",
                                                color = AccentBlue,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.triggerHaptic(HapticEvent.TAP)
                                            showAddPresetDialog = true
                                        },
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        AutoSizeText(
                                            text = "Custom Preset",
                                            color = Color.White,
                                            maxFontSize = 12.sp,
                                            minFontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }

                                    Button(
                                        onClick = { viewModel.logProtein() },
                                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocalDrink,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = Color.Black
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        AutoSizeText(
                                            text = "Protein -50%",
                                            color = Color.Black,
                                            maxFontSize = 12.sp,
                                            minFontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom In-App Status Notifications
                InAppAlertsCard(
                    modifier = Modifier.tourTarget(tourRegistry, TourTarget.STATUS_ALERTS),
                    profile = currentProfile,
                    nowMs = nowMs,
                    openWindowDurationMs = openWindowDurationMs,
                    warningLeadHours = notificationPrefs.warningLeadHours,
                    onNavigateToBodyTab = {
                        viewModel.triggerHaptic(HapticEvent.TAP)
                        onNavigateToBodyTab()
                    },
                    onOpenPresets = {
                        viewModel.triggerHaptic(HapticEvent.TAP)
                        if (isPresetsMinimized) {
                            isPresetsMinimized = false
                            uiPrefs.edit().putBoolean(KEY_PRESETS_MINIMIZED, false).apply()
                        }
                    }
                )

            }
        }
    }
}

@Composable
private fun OpenWindowDurationDialog(
    currentDurationMs: Long,
    warningEnabled: Boolean,
    warningLeadHours: Int,
    onDismiss: () -> Unit,
    onSave: (newDurationMs: Long, applyToOpenNow: Boolean) -> Unit
) {
    val initialHoursTotal = (currentDurationMs / 3_600_000L).coerceAtLeast(1L)
    var daysText by remember { mutableStateOf((initialHoursTotal / 24L).toString()) }
    var hoursText by remember { mutableStateOf((initialHoursTotal % 24L).toString()) }
    var applyToOpenNow by remember { mutableStateOf(true) }

    val parsedDays = daysText.toLongOrNull() ?: 0L
    val parsedHours = hoursText.toLongOrNull() ?: 0L
    val totalHours = parsedDays * 24L + parsedHours
    val isValid = totalHours in 1L..720L
    val newDurationMs = totalHours * 3_600_000L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Text(
                text = "Open Window Time",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Set how long Strength & Cardio windows stay open before decay.",
                    color = TextMuted,
                    fontSize = 12.sp
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WindowPrefsStore.PRESET_HOURS.chunked(4).forEach { rowHours ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowHours.forEach { presetH ->
                                val selected = totalHours == presetH.toLong()
                                val label = WindowPrefsStore.formatShort(presetH * 3_600_000L)
                                Surface(
                                    color = if (selected) AccentBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) AccentBlue.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.1f)
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            daysText = (presetH / 24).toString()
                                            hoursText = (presetH % 24).toString()
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) Color.White else TextMuted,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = daysText,
                        onValueChange = { input ->
                            daysText = input.filter { it.isDigit() }.take(2)
                        },
                        label = { Text("Days") },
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
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { input ->
                            hoursText = input.filter { it.isDigit() }.take(2)
                        },
                        label = { Text("Hours") },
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
                }

                if (!isValid) {
                    Text(
                        text = "Enter a length between 1 hour and 30 days.",
                        color = DangerRed,
                        fontSize = 11.sp
                    )
                } else if (warningEnabled && totalHours <= warningLeadHours.toLong()) {
                    Text(
                        text = "Tip: your closing-soon alert is set to ${warningLeadHours}h before expiry—lower it in the bell menu if you want it to fire for shorter windows.",
                        color = WarnAmber,
                        fontSize = 11.sp
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScopeOptionRow(
                        title = "Update open windows now",
                        subtitle = "Sets active OPEN timers from now (keeps XP & cooldowns)",
                        selected = applyToOpenNow,
                        onClick = { applyToOpenNow = true }
                    )
                    ScopeOptionRow(
                        title = "Future windows only",
                        subtitle = "Keeps current countdowns; applies next time a window opens",
                        selected = !applyToOpenNow,
                        onClick = { applyToOpenNow = false }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(newDurationMs, applyToOpenNow) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@Composable
private fun ScopeOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) AccentBlue.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
        border = BorderStroke(
            1.dp,
            if (selected) AccentBlue.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f)
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) AccentBlue else TextMuted,
                        shape = CircleShape
                    )
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AccentBlue)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun AutoSizeText(
    text: String,
    color: Color,
    maxFontSize: TextUnit,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 7.5.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    textAlign: TextAlign = TextAlign.Start
) {
    val alignment = when (textAlign) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = alignment
    ) {
        val availableWidth = maxWidth
        var scaledFontSize by remember(text, maxFontSize, minFontSize, maxLines, availableWidth) {
            mutableStateOf(maxFontSize)
        }
        var readyToDraw by remember(text, maxFontSize, minFontSize, maxLines, availableWidth) {
            mutableStateOf(false)
        }

        Text(
            text = text,
            color = color,
            fontSize = scaledFontSize,
            lineHeight = (scaledFontSize.value * 1.18f).sp,
            fontWeight = fontWeight,
            maxLines = maxLines,
            softWrap = maxLines > 1,
            textAlign = textAlign,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = availableWidth)
                .drawWithContent {
                    if (readyToDraw) {
                        drawContent()
                    }
                },
            onTextLayout = { result ->
                val isOverflowing = result.didOverflowWidth ||
                        result.didOverflowHeight ||
                        (result.lineCount > 0 && result.isLineEllipsized(result.lineCount - 1))

                if (isOverflowing && scaledFontSize.value > minFontSize.value) {
                    scaledFontSize = (scaledFontSize.value - 0.5f)
                        .coerceAtLeast(minFontSize.value)
                        .sp
                } else {
                    readyToDraw = true
                }
            }
        )
    }
}

@Composable
private fun PresetFilterPill(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) color.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) color.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.08f)
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.clickable { onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            AutoSizeText(
                text = label,
                color = if (selected) Color.White else TextMuted,
                maxFontSize = 11.sp,
                minFontSize = 8.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PresetTile(
    preset: WorkoutPreset,
    isEditMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = when (preset.statType) {
        StatType.STRENGTH -> StrengthPink
        StatType.CARDIO -> CardioGreen
        StatType.FOCUS -> FocusPurple
    }
    val icon = when (preset.statType) {
        StatType.STRENGTH -> Icons.Default.Favorite
        StatType.CARDIO -> Icons.Default.Bolt
        StatType.FOCUS -> Icons.Default.Visibility
    }
    val subtitle = if (preset.estimatedCaloriesOut > 0) {
        "+${preset.xpGain.toInt()} XP · ~${preset.estimatedCaloriesOut} kcal"
    } else {
        "+${preset.xpGain.toInt()} XP"
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scope = rememberCoroutineScope()
    val bounceScale = remember { Animatable(1f) }
    val jumpProgress = remember { Animatable(0f) }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "preset_press_scale"
    )

    val glowBoost = (if (isPressed) 0.25f else 0f) + (jumpProgress.value.coerceAtLeast(0f) * 0.45f)
    val baseBorder = if (isEditMode) DangerRed else accent
    val borderColor = baseBorder.copy(
        alpha = ((if (isEditMode) 0.65f else 0.40f) + glowBoost).coerceIn(0f, 1f)
    )
    val bgColor = accent.copy(
        alpha = ((if (isEditMode) 0.10f else 0.14f) + glowBoost * 0.22f).coerceIn(0f, 0.35f)
    )
    val isElevating = isPressed || jumpProgress.value > 0.02f

    Surface(
        onClick = {
            if (!isEditMode) {
                scope.launch {
                    bounceScale.snapTo(1f)
                    jumpProgress.snapTo(0f)
                    launch {
                        bounceScale.animateTo(
                            targetValue = 1.06f,
                            animationSpec = tween(durationMillis = 85)
                        )
                        bounceScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                    launch {
                        jumpProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 90)
                        )
                        jumpProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                }
            }
            onClick()
        },
        interactionSource = interactionSource,
        color = bgColor,
        border = BorderStroke(
            width = if (isElevating) 1.5.dp else 1.dp,
            color = borderColor
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .zIndex(if (isElevating) 1f else 0f)
            .graphicsLayer {
                val scale = pressScale * bounceScale.value
                scaleX = scale
                scaleY = scale
                translationY = -jumpProgress.value * 4.dp.toPx()
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.2f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                AutoSizeText(
                    text = preset.name,
                    color = Color.White,
                    maxFontSize = 12.sp,
                    minFontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth()
                )
                AutoSizeText(
                    text = subtitle,
                    color = accent.copy(alpha = 0.9f),
                    maxFontSize = 10.sp,
                    minFontSize = 7.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (isEditMode) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove preset",
                    tint = DangerRed,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun AddPresetDialog(
    initialType: StatType,
    onDismiss: () -> Unit,
    onSave: (name: String, statType: StatType, xpGain: Float, estimatedCaloriesOut: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(initialType) }
    var xpVal by remember { mutableFloatStateOf(20f) }
    var caloriesText by remember { mutableStateOf("") }

    val maxXp = if (selectedType == StatType.FOCUS) 50f else FitnessConfig.DAILY_GAIN_CAP
    val accent = when (selectedType) {
        StatType.STRENGTH -> StrengthPink
        StatType.CARDIO -> CardioGreen
        StatType.FOCUS -> FocusPurple
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Text("New Workout Preset", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 28) name = it },
                    label = { Text("Preset name (e.g. Swim 30m)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = TextMuted.copy(alpha = 0.5f),
                        focusedLabelColor = accent,
                        unfocusedLabelColor = TextMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Stat Category", color = TextMuted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            StatType.STRENGTH to "Strength",
                            StatType.CARDIO to "Cardio",
                            StatType.FOCUS to "Focus"
                        ).forEach { (type, label) ->
                            val chipColor = when (type) {
                                StatType.STRENGTH -> StrengthPink
                                StatType.CARDIO -> CardioGreen
                                StatType.FOCUS -> FocusPurple
                            }
                            FilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    selectedType = type
                                    if (type != StatType.FOCUS && xpVal > FitnessConfig.DAILY_GAIN_CAP) {
                                        xpVal = FitnessConfig.DAILY_GAIN_CAP
                                    }
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = chipColor.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White,
                                    labelColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Base XP Gain", color = Color.White, fontSize = 13.sp)
                        Text(
                            text = "+${xpVal.toInt()} XP",
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = xpVal.coerceIn(5f, maxXp),
                        onValueChange = { xpVal = it },
                        valueRange = 5f..maxXp,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent
                        )
                    )
                }

                OutlinedTextField(
                    value = caloriesText,
                    onValueChange = { input -> caloriesText = input.filter { it.isDigit() }.take(4) },
                    label = { Text("Est. kcal burned (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = TextMuted.copy(alpha = 0.5f),
                        focusedLabelColor = accent,
                        unfocusedLabelColor = TextMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val kcal = caloriesText.toIntOrNull() ?: 0
                    onSave(name, selectedType, xpVal, kcal)
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Save Preset", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@Composable
private fun ResetOptionsDialog(
    onDismiss: () -> Unit,
    onResetWindows: () -> Unit,
    onFullReset: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Text("Reset Options", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick what you want to reset for testing or starting fresh:",
                    color = TextMuted,
                    fontSize = 13.sp
                )
                OutlinedButton(
                    onClick = onResetWindows,
                    border = BorderStroke(1.dp, AccentBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = "Reset Windows Only",
                            color = AccentBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Reopens Strength & Cardio, clears cooldowns",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                Button(
                    onClick = onFullReset,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = "Full Reset (Fresh Start)",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Sets stats to LVL 1 · 0% & clears log",
                            color = Color.Black.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@Composable
private fun StatRingCard(
    stat: StatState,
    label: String,
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (stat.displayProgress / FitnessConfig.PROGRESS_PER_LEVEL).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500),
        label = "${label}_progress"
    )

    val capFraction = (
            (stat.progress + (FitnessConfig.DAILY_GAIN_CAP - stat.windowGainedSoFar).coerceAtLeast(0f)) /
                    FitnessConfig.PROGRESS_PER_LEVEL
            ).coerceIn(0f, 1f)

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, color.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(82.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 9.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                    val arcSize = Size(diameter, diameter)

                    drawArc(
                        color = Color.White.copy(alpha = 0.1f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )

                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = animatedProgress * 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    if (stat.type.hasWorkoutWindow && stat.windowStatus == WindowStatus.OPEN) {
                        val angleRad = Math.toRadians((-90f + capFraction * 360f).toDouble())
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val rInner = (diameter / 2f) - (strokeWidth / 2f) - 2.dp.toPx()
                        val rOuter = (diameter / 2f) + (strokeWidth / 2f) + 2.dp.toPx()
                        drawLine(
                            color = Color.White,
                            start = Offset(
                                center.x + (rInner * cos(angleRad)).toFloat(),
                                center.y + (rInner * sin(angleRad)).toFloat()
                            ),
                            end = Offset(
                                center.x + (rOuter * cos(angleRad)).toFloat(),
                                center.y + (rOuter * sin(angleRad)).toFloat()
                            ),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = color,
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            AutoSizeText(
                text = label,
                color = Color.White,
                maxFontSize = 13.sp,
                minFontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            AutoSizeText(
                text = "LVL ${stat.level} · ${stat.progress.toInt()}%",
                color = TextMuted,
                maxFontSize = 11.sp,
                minFontSize = 8.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            if (stat.tempBoost > 0f) {
                AutoSizeText(
                    text = "+${stat.tempBoost.toInt()} boost",
                    color = color,
                    maxFontSize = 10.sp,
                    minFontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WindowStatusCard(
    title: String,
    stat: StatState,
    accentColor: Color,
    nowMs: Long,
    windowDurationMs: Long,
    windowDurationLabel: String,
    onEditWindowTime: () -> Unit
) {
    val (statusText, remainingFraction) = when (stat.windowStatus) {
        WindowStatus.OPEN -> {
            val remaining = max(0L, (stat.windowExpiresAtMs ?: nowMs) - nowMs)
            val frac = (remaining.toFloat() / windowDurationMs.toFloat()).coerceIn(0f, 1f)
            "OPEN · ${formatDuration(remaining)} left" to frac
        }
        WindowStatus.COOLDOWN -> {
            val remaining = max(0L, (stat.cooldownEndsAtMs ?: nowMs) - nowMs)
            val frac = (remaining.toFloat() / FitnessConfig.RECOVERY_COOLDOWN_MS.toFloat()).coerceIn(0f, 1f)
            val proteinTag = if (stat.proteinUsedThisCooldown) " (Protein)" else ""
            "RECOVERING · ${formatDuration(remaining)}$proteinTag" to frac
        }
        WindowStatus.PAUSED -> "PAUSED · No decay" to 1f
        WindowStatus.NO_WINDOW -> "ALWAYS OPEN" to 1f
    }
    val barEndColor = when (stat.windowStatus) {
        WindowStatus.OPEN -> if (accentColor == StrengthPink) FocusPurple else AccentBlue
        WindowStatus.COOLDOWN -> Color(0xFF6366F1)
        WindowStatus.PAUSED -> Color(0xFFFF7E3D)
        WindowStatus.NO_WINDOW -> AccentBlue
    }
    val barColor = when (stat.windowStatus) {
        WindowStatus.OPEN -> accentColor
        WindowStatus.COOLDOWN -> AccentBlue
        WindowStatus.PAUSED -> WarnAmber
        WindowStatus.NO_WINDOW -> accentColor
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onEditWindowTime() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = windowDurationLabel,
                                color = TextMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Change open window time",
                                tint = TextMuted,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                AutoSizeText(
                    text = statusText,
                    color = barColor,
                    maxFontSize = 12.sp,
                    minFontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            GradientWaveProgressBar(
                progress = remainingFraction,
                startColor = barColor,
                endColor = barEndColor,
                trackColor = Color.White.copy(alpha = 0.10f),
                animateWave = stat.windowStatus != WindowStatus.PAUSED,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
            )
            if (stat.windowStatus == WindowStatus.OPEN) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Window XP: ${formatXp(stat.windowGainedSoFar)} / ${formatXp(FitnessConfig.DAILY_GAIN_CAP)}",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

private fun formatXp(value: Float): String {
    return if (abs(value - value.roundToInt()) < 0.05f) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1_000L
    val days = totalSeconds / 86_400L
    val hours = (totalSeconds % 86_400L) / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    return when {
        days > 0 -> "${days}d ${hours}h"
        hours > 0 -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}
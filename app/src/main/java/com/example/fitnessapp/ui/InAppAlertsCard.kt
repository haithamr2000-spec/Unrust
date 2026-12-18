package com.example.fitnessapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fitnessapp.domain.FitnessConfig
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.StatState
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val AlertCardDark = Color(0xFF1A1528)
private val AlertRowBase = Color(0xFF141020)
private val AlertStrengthPink = Color(0xFFFF3B8D)
private val AlertCardioGreen = Color(0xFF2EE58B)
private val AlertFocusPurple = Color(0xFFA855F7)
private val AlertAccentBlue = Color(0xFF38BDF8)
private val AlertWarnAmber = Color(0xFFFFB74D)
private val AlertDangerRed = Color(0xFFFF5C5C)
private val AlertTextMuted = Color(0xFFA59DB8)

private enum class AlertTarget {
    BODY_TAB,
    WORKOUT_PRESETS
}

private data class InAppAlertItem(
    val id: String,
    val title: String,
    val message: String,
    val badge: String,
    val color: Color,
    val icon: ImageVector,
    val priority: Int,
    val target: AlertTarget
)

@Composable
fun InAppAlertsCard(
    profile: FitnessProfile,
    nowMs: Long,
    openWindowDurationMs: Long,
    warningLeadHours: Int,
    onNavigateToBodyTab: () -> Unit,
    onOpenPresets: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Re-evaluate countdown labels once per minute unless profile/settings change
    val minuteBucket = nowMs / 60_000L
    val alerts = remember(profile, openWindowDurationMs, warningLeadHours, minuteBucket) {
        buildInAppAlerts(
            profile = profile,
            nowMs = nowMs,
            openWindowDurationMs = openWindowDurationMs,
            warningLeadHours = warningLeadHours
        )
    }

    val urgentCount = alerts.count { it.priority == 0 }
    val headerAccent = if (urgentCount > 0) AlertDangerRed else AlertAccentBlue
    val badgeText = if (urgentCount > 0) "$urgentCount urgent" else "${alerts.size} active"

    Card(
        colors = CardDefaults.cardColors(containerColor = AlertCardDark),
        border = BorderStroke(
            width = 1.dp,
            color = if (urgentCount > 0) AlertDangerRed.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.06f)
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (urgentCount > 0) Icons.Default.Warning else Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = headerAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "STATUS ALERTS",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }

                Surface(
                    color = headerAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = headerAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Live Alert Rows
            alerts.forEach { item ->
                InAppAlertRow(
                    item = item,
                    onClick = {
                        when (item.target) {
                            AlertTarget.BODY_TAB -> onNavigateToBodyTab()
                            AlertTarget.WORKOUT_PRESETS -> onOpenPresets()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun InAppAlertRow(
    item: InAppAlertItem,
    onClick: () -> Unit
) {
    val bgColor = lerp(AlertRowBase, item.color, 0.10f)
    val actionHint = when (item.target) {
        AlertTarget.BODY_TAB -> "Adjust →"
        AlertTarget.WORKOUT_PRESETS -> "Train →"
    }

    Surface(
        color = bgColor,
        border = BorderStroke(1.dp, item.color.copy(alpha = 0.34f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Left color accent bar
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(item.color)
            )
            Spacer(Modifier.width(9.dp))

            // Circular icon badge
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(item.color.copy(alpha = 0.18f))
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = item.color,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(9.dp))

            // Title + Tag + Description
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = item.color.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = item.badge,
                            color = item.color,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = item.message,
                    color = AlertTextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )

                Text(
                    text = actionHint,
                    color = item.color.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun buildInAppAlerts(
    profile: FitnessProfile,
    nowMs: Long,
    openWindowDurationMs: Long,
    warningLeadHours: Int
): List<InAppAlertItem> {
    val items = mutableListOf<InAppAlertItem>()
    val strength = profile.stats[StatType.STRENGTH]
    val cardio = profile.stats[StatType.CARDIO]
    val isPaused = strength?.windowStatus == WindowStatus.PAUSED

    // 1. Paused state (single notice instead of duplicating Strength & Cardio)
    if (isPaused) {
        items.add(
            InAppAlertItem(
                id = "paused",
                title = "Tracking Paused",
                message = "Workout window countdowns and stat decay are paused until you switch back to Active.",
                badge = "PAUSED",
                color = AlertWarnAmber,
                icon = Icons.Default.Pause,
                priority = 1,
                target = AlertTarget.WORKOUT_PRESETS
            )
        )
    } else {
        // 2. Strength & Cardio window states (Decay Warning, Window Open, Daily Cap, or Rest Required)
        listOfNotNull(strength, cardio).forEach { stat ->
            items.add(buildWindowAlert(stat, nowMs, openWindowDurationMs, warningLeadHours))
        }
    }

    // 3. Hunger warning
    if (profile.modifiers.isHungry) {
        items.add(
            InAppAlertItem(
                id = "hunger",
                title = "Hunger Warning",
                message = "Training while hungry cuts workout XP gains. Log fuel or clear the Hungry toggle before your session.",
                badge = "HUNGER",
                color = AlertWarnAmber,
                icon = Icons.Default.Warning,
                priority = 1,
                target = AlertTarget.BODY_TAB
            )
        )
    }

    // 4. Fatigue / Sleep-deprived warning
    if (profile.modifiers.isSleepDeprived) {
        items.add(
            InAppAlertItem(
                id = "fatigue",
                title = "Fatigue · Rest Required",
                message = "Low sleep penalizes training efficiency until you rest and turn off the Low Sleep modifier.",
                badge = "FATIGUE",
                color = AlertFocusPurple,
                icon = Icons.Default.Warning,
                priority = 1,
                target = AlertTarget.BODY_TAB
            )
        )
    }

    // 5. Calorie Balance (Surplus / Deficit / Balanced) when logged today
    if (profile.dailyCaloriesIn > 0 || profile.dailyCaloriesOut > 0) {
        val net = profile.dailyCaloriesIn - profile.dailyCaloriesOut
        val netLabel = if (net > 0) "+$net kcal" else "$net kcal"
        when {
            net >= 250 -> items.add(
                InAppAlertItem(
                    id = "cal_surplus",
                    title = "Calorie Surplus ($netLabel)",
                    message = "You've taken in more than you burned today. Repeated surpluses raise body fat over time.",
                    badge = "SURPLUS",
                    color = AlertWarnAmber,
                    icon = Icons.Default.LocalFireDepartment,
                    priority = 1,
                    target = AlertTarget.BODY_TAB
                )
            )
            net <= -250 -> items.add(
                InAppAlertItem(
                    id = "cal_deficit",
                    title = "Calorie Deficit ($netLabel)",
                    message = "Burning more than your intake today — supports steady weight loss while keeping windows active.",
                    badge = "DEFICIT",
                    color = AlertCardioGreen,
                    icon = Icons.Default.MonitorWeight,
                    priority = 3,
                    target = AlertTarget.BODY_TAB
                )
            )
            else -> items.add(
                InAppAlertItem(
                    id = "cal_balanced",
                    title = "Calorie Balance ($netLabel)",
                    message = "Intake roughly matches energy burned today, supporting body weight maintenance.",
                    badge = "BALANCED",
                    color = AlertAccentBlue,
                    icon = Icons.Default.MonitorWeight,
                    priority = 3,
                    target = AlertTarget.BODY_TAB
                )
            )
        }
    }

    return items.sortedBy { it.priority }
}

private fun buildWindowAlert(
    stat: StatState,
    nowMs: Long,
    openWindowDurationMs: Long,
    warningLeadHours: Int
): InAppAlertItem {
    val isStrength = stat.type == StatType.STRENGTH
    val label = if (isStrength) "Strength" else "Cardio"
    val accent = if (isStrength) AlertStrengthPink else AlertCardioGreen
    val statIcon = if (isStrength) Icons.Default.Favorite else Icons.Default.Bolt

    return when (stat.windowStatus) {
        WindowStatus.OPEN -> {
            val remainingMs = max(0L, (stat.windowExpiresAtMs ?: nowMs) - nowMs)
            val leadThresholdMs = max(1L, warningLeadHours.toLong()) * 3_600_000L
            val urgentThresholdMs = max(leadThresholdMs, (openWindowDurationMs * 0.15f).toLong())
            val remainingXp = max(0f, FitnessConfig.DAILY_GAIN_CAP - stat.windowGainedSoFar)

            when {
                remainingMs <= urgentThresholdMs -> InAppAlertItem(
                    id = "decay_${stat.type.name}",
                    title = "Stat Decay Warning · $label",
                    message = "${formatAlertDuration(remainingMs)} left before $label begins dropping. Log a workout to protect your streak.",
                    badge = "DECAY",
                    color = AlertDangerRed,
                    icon = Icons.Default.Warning,
                    priority = 0,
                    target = AlertTarget.WORKOUT_PRESETS
                )
                remainingXp <= 0.05f -> InAppAlertItem(
                    id = "cap_${stat.type.name}",
                    title = "Session Cap Hit · $label",
                    message = "You've maxed out gains for $label in this cycle. Come back later once recovery resets.",
                    badge = "CAPPED",
                    color = accent,
                    icon = Icons.Default.Check,
                    priority = 3,
                    target = AlertTarget.WORKOUT_PRESETS
                )
                else -> InAppAlertItem(
                    id = "open_${stat.type.name}",
                    title = "Workout Window Open · $label",
                    message = "Ready to train for ${formatAlertDuration(remainingMs)} · +${formatAlertXp(remainingXp)} XP left in this window.",
                    badge = "OPEN",
                    color = accent,
                    icon = statIcon,
                    priority = 2,
                    target = AlertTarget.WORKOUT_PRESETS
                )
            }
        }
        WindowStatus.COOLDOWN -> {
            val remainingMs = max(0L, (stat.cooldownEndsAtMs ?: nowMs) - nowMs)
            val proteinNote = if (stat.proteinUsedThisCooldown) {
                "Protein applied (-50% recovery)."
            } else {
                "Log Protein -50% to cut recovery time in half."
            }
            InAppAlertItem(
                id = "rest_${stat.type.name}",
                title = "Rest Required · $label",
                message = "Workout complete. Next window opens in ${formatAlertDuration(remainingMs)}. $proteinNote",
                badge = "REST",
                color = AlertAccentBlue,
                icon = Icons.Default.LocalDrink,
                priority = 3,
                target = AlertTarget.WORKOUT_PRESETS
            )
        }
        WindowStatus.PAUSED -> InAppAlertItem(
            id = "paused_${stat.type.name}",
            title = "Paused · $label",
            message = "Window timer and decay are frozen.",
            badge = "PAUSED",
            color = AlertWarnAmber,
            icon = Icons.Default.Pause,
            priority = 1,
            target = AlertTarget.WORKOUT_PRESETS
        )
        WindowStatus.NO_WINDOW -> InAppAlertItem(
            id = "always_${stat.type.name}",
            title = "Ready to Train · $label",
            message = "No active window limit for $label.",
            badge = "OPEN",
            color = accent,
            icon = statIcon,
            priority = 2,
            target = AlertTarget.WORKOUT_PRESETS
        )
    }
}

private fun formatAlertXp(value: Float): String {
    return if (abs(value - value.roundToInt()) < 0.05f) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

private fun formatAlertDuration(ms: Long): String {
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
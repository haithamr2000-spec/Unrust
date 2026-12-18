package com.example.fitnessapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

private val PillSurfaceBase = Color(0xFF141020)
private val PillStrengthPink = Color(0xFFFF3B8D)
private val PillCardioGreen = Color(0xFF2EE58B)
private val PillFocusPurple = Color(0xFFA855F7)
private val PillAccentBlue = Color(0xFF38BDF8)
private val PillWarnAmber = Color(0xFFFFB74D)
private val PillDangerRed = Color(0xFFFF5C5C)

private data class PillStyle(
    val color: Color,
    val icon: ImageVector
)

@Composable
fun UnrustPillSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) { data ->
        StatusPill(
            message = data.visuals.message,
            onDismiss = { data.dismiss() }
        )
    }
}

@Composable
private fun StatusPill(
    message: String,
    onDismiss: () -> Unit
) {
    val style = resolvePillStyle(message)
    val bgColor = lerp(PillSurfaceBase, style.color, 0.14f).copy(alpha = 0.96f)
    val borderColor = style.color.copy(alpha = 0.65f)
    val textColor = lerp(style.color, Color.White, 0.14f)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onDismiss,
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 10.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.wrapContentWidth()
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(style.color.copy(alpha = 0.20f))
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = null,
                        tint = style.color,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = message,
                    color = textColor,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun resolvePillStyle(rawMessage: String): PillStyle {
    val msg = rawMessage.lowercase()

    return when {
        // Errors, blocks, decay, or failed actions
        msg.contains("failed") ||
                msg.contains("couldn't") ||
                msg.contains("invalid") ||
                msg.contains("error") ||
                msg.contains("nothing to undo") ||
                msg.contains("no health connect") ||
                msg.contains("expired") ||
                msg.contains("decay") -> PillStyle(PillDangerRed, Icons.Default.Close)

        // Undo
        msg.contains("undid") || msg.contains("undo") ->
            PillStyle(PillWarnAmber, Icons.AutoMirrored.Filled.Undo)

        // Paused / disabled states (checked before stat names)
        msg.contains("paused") || msg.contains("turned off") ->
            PillStyle(PillWarnAmber, Icons.Default.Pause)

        // Resets & deletions
        msg.contains("reset") ||
                msg.contains("allow background") ||
                msg.contains("turn on auto-sync") -> PillStyle(PillWarnAmber, Icons.Default.RestartAlt)
        msg.contains("deleted") ->
            PillStyle(PillWarnAmber, Icons.Default.Close)

        // Food calories & training efficiency
        msg.contains("kcal food") ->
            PillStyle(PillWarnAmber, Icons.Default.LocalFireDepartment)
        msg.contains("efficiency:") && !msg.contains("100%") ->
            PillStyle(PillWarnAmber, Icons.Default.Warning)
        msg.contains("efficiency: 100%") ->
            PillStyle(PillCardioGreen, Icons.Default.Check)

        // Open window duration updates
        msg.contains("open window") || msg.contains("future open") ->
            PillStyle(PillAccentBlue, Icons.Default.Info)

        // Protein / recovery cooldown
        msg.contains("protein") || msg.contains("cooldown") || msg.contains("recover") ->
            PillStyle(PillAccentBlue, Icons.Default.LocalDrink)

        // Cardio (green)
        msg.contains("cardio") ||
                msg.contains("kcal burned") ||
                msg.contains("step") ||
                msg.contains("walk") ||
                msg.contains("run") ||
                msg.contains("jog") ||
                msg.contains("padel") ||
                msg.contains("jump rope") ||
                msg.contains("swim") ||
                msg.contains("bike") ||
                msg.contains("cycle") ||
                msg.contains("hiit") -> PillStyle(PillCardioGreen, Icons.Default.Bolt)

        // Strength (pink)
        msg.contains("strength") ||
                msg.contains("upper body") ||
                msg.contains("lower body") ||
                msg.contains("quick set") ||
                msg.contains("lift") ||
                msg.contains("tubes") ||
                msg.contains("bench") ||
                msg.contains("squat") ||
                msg.contains("deadlift") ||
                msg.contains("push") ||
                msg.contains("pull") ||
                msg.contains("gym") -> PillStyle(PillStrengthPink, Icons.Default.Favorite)

        // Focus (purple)
        msg.contains("focus") ||
                msg.contains("meditat") ||
                msg.contains("read") ||
                msg.contains("study") ||
                msg.contains("mind") -> PillStyle(PillFocusPurple, Icons.Default.Visibility)

        // Backups & exports
        msg.contains("backup") || msg.contains("csv") || msg.contains("json") ->
            PillStyle(PillAccentBlue, Icons.Default.Save)

        // Body check-in
        msg.contains("body check-in") ->
            PillStyle(PillAccentBlue, Icons.Default.MonitorWeight)

        // Health Connect / Sync / Resumed
        msg.contains("synced") || msg.contains("auto-sync turned on") || msg.contains("access enabled") ->
            PillStyle(PillCardioGreen, Icons.Default.Check)
        msg.contains("resumed") ->
            PillStyle(PillCardioGreen, Icons.Default.PlayArrow)

        // Alerts / notifications
        msg.contains("alert") || msg.contains("notification") ->
            PillStyle(PillAccentBlue, Icons.Default.NotificationsActive)

        // Presets & general confirmations
        msg.contains("preset") || msg.contains("auto-sync") || msg.contains("background sync") ->
            PillStyle(PillAccentBlue, Icons.Default.Check)

        else -> PillStyle(PillAccentBlue, Icons.Default.Info)
    }
}
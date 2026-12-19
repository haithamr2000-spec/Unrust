package com.example.fitnessapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fitnessapp.data.DailySnapshot
import com.example.fitnessapp.data.StreakStats
import com.example.fitnessapp.data.TrendsStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val BgDark = Color(0xFF0E0B16)
private val BgGlowTop = Color(0xFF1D1233)
private val CardDark = Color(0xFF1A1528)
private val StrengthPink = Color(0xFFFF3B8D)
private val CardioGreen = Color(0xFF2EE58B)
private val FocusPurple = Color(0xFFA855F7)
private val AccentBlue = Color(0xFF38BDF8)
private val WarnAmber = Color(0xFFFFB74D)
private val TextMuted = Color(0xFFA59DB8)

@Composable
fun TrendsScreen(viewModel: FitnessViewModel, tourRegistry: TourTargetsRegistry? = null) {
    val realState by viewModel.trendsState.collectAsState()
    val profile by viewModel.profile.collectAsState()
    var selectedDays by remember { mutableIntStateOf(7) }
    var isPreviewMode by remember { mutableStateOf(false) }

    val displayState = remember(realState, isPreviewMode, profile?.bodyWeightKg) {
        if (isPreviewMode) {
            TrendsStore.buildPreviewState(profile?.bodyWeightKg ?: 85f)
        } else {
            realState
        }
    }

    val snapshotByDate = remember(displayState.snapshots) {
        displayState.snapshots.associateBy { it.dateKey }
    }
    val dateRangeSeries = remember(snapshotByDate, selectedDays) {
        val today = LocalDate.now()
        (0 until selectedDays).map { idx ->
            val date = today.minusDays((selectedDays - 1 - idx).toLong())
            val key = date.toString()
            date to (snapshotByDate[key] ?: DailySnapshot(dateKey = key))
        }
    }
    val weightSeries = remember(dateRangeSeries) {
        dateRangeSeries.filter { it.second.bodyWeightKg > 0f }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(BgGlowTop, BgDark, BgDark)))
    ) {
        Scaffold(containerColor = Color.Transparent) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "TRENDS",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        )
                        Text(
                            text = "Streaks, Weight, Calories & Steps",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }

                    if (realState.snapshots.size <= 1 || isPreviewMode) {
                        TextButton(
                            onClick = {
                                viewModel.triggerHaptic(HapticEvent.TAP)
                                isPreviewMode = !isPreviewMode
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isPreviewMode) "Exit Preview" else "Preview Sample",
                                color = if (isPreviewMode) WarnAmber else AccentBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (isPreviewMode) {
                    Surface(
                        color = WarnAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, WarnAmber.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Showing sample 14-day preview — your real history isn't modified.",
                            color = WarnAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                // Streaks Row
                StreaksSection(
                    streaks = displayState.streaks,
                    modifier = Modifier.tourTarget(tourRegistry, TourTarget.TRENDS_STREAKS)
                )

                // Range Switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(7, 14, 30).forEach { days ->
                        val selected = selectedDays == days
                        Surface(
                            color = if (selected) AccentBlue.copy(alpha = 0.22f) else CardDark,
                            border = BorderStroke(
                                1.dp,
                                if (selected) AccentBlue.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.08f)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (selectedDays != days) {
                                        viewModel.triggerHaptic(HapticEvent.TAP)
                                    }
                                    selectedDays = days
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = "${days}D",
                                    color = if (selected) Color.White else TextMuted,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Weight Trend Card
                WeightTrendCard(weightSeries = weightSeries, selectedDays = selectedDays)

                // Calorie Balance Chart Card
                CalorieBalanceChartCard(series = dateRangeSeries, selectedDays = selectedDays)

                // Steps Chart Card
                StepsChartCard(series = dateRangeSeries, selectedDays = selectedDays)

                // Consistency / Active Days Summary Card
                ConsistencyCard(series = dateRangeSeries, selectedDays = selectedDays)
            }
        }
    }
}

@Composable
private fun StreaksSection(streaks: StreakStats, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StreakCard(
                label = "Strength",
                current = streaks.strengthCurrent,
                best = streaks.strengthBest,
                detail = "${streaks.strengthTotalHits} hit · ${streaks.strengthMisses} miss",
                color = StrengthPink,
                icon = Icons.Default.Favorite,
                modifier = Modifier.weight(1f)
            )
            StreakCard(
                label = "Cardio",
                current = streaks.cardioCurrent,
                best = streaks.cardioBest,
                detail = "${streaks.cardioTotalHits} hit · ${streaks.cardioMisses} miss",
                color = CardioGreen,
                icon = Icons.Default.Bolt,
                modifier = Modifier.weight(1f)
            )
            StreakCard(
                label = "Active Days",
                current = streaks.activeDayCurrent,
                best = streaks.activeDayBest,
                detail = "Workout or 5k+",
                color = WarnAmber,
                icon = Icons.Default.LocalFireDepartment,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "Window streaks count completed Strength/Cardio windows before expiry.",
            color = TextMuted,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun StreakCard(
    label: String,
    current: Int,
    best: Int,
    detail: String,
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "$current",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = label,
                color = color,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = "Best $best",
                color = TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = detail,
                color = TextMuted.copy(alpha = 0.8f),
                fontSize = 9.sp,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WeightTrendCard(
    weightSeries: List<Pair<LocalDate, DailySnapshot>>,
    selectedDays: Int
) {
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }
    val latestWeight = weightSeries.lastOrNull()?.second?.bodyWeightKg
    val firstWeight = weightSeries.firstOrNull()?.second?.bodyWeightKg
    val delta = if (latestWeight != null && firstWeight != null && weightSeries.size >= 2) {
        latestWeight - firstWeight
    } else null

    val latestMuscle = weightSeries.lastOrNull()?.second?.muscleScore ?: 0f
    val firstMuscle = weightSeries.firstOrNull()?.second?.muscleScore ?: 0f
    val latestFat = weightSeries.lastOrNull()?.second?.bodyFatScore ?: 0f
    val firstFat = weightSeries.firstOrNull()?.second?.bodyFatScore ?: 0f

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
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
                        imageVector = Icons.Default.MonitorWeight,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "BODY WEIGHT (${selectedDays}D)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                if (latestWeight != null) {
                    val deltaTag = delta?.let { d ->
                        val sign = if (d > 0.04f) "+" else ""
                        " ($sign${String.format(Locale.US, "%.1f", d)})"
                    } ?: ""
                    val valueColor = when {
                        delta == null -> AccentBlue
                        delta < -0.04f -> CardioGreen
                        delta > 0.04f -> WarnAmber
                        else -> AccentBlue
                    }
                    Text(
                        text = "${String.format(Locale.US, "%.1f", latestWeight)} kg$deltaTag",
                        color = valueColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (weightSeries.isEmpty()) {
                Text(
                    text = "Save a body check-in on Body & Log to start tracking weight trends.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                val values = weightSeries.map { it.second.bodyWeightKg }
                val rawMin = values.minOrNull() ?: 0f
                val rawMax = values.maxOrNull() ?: 0f
                val span = (rawMax - rawMin).coerceAtLeast(1f)
                val pad = span * 0.18f
                val yMin = (rawMin - pad).coerceAtLeast(0f)
                val yMax = rawMax + pad

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .width(42.dp)
                            .height(132.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f", yMax),
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f", (yMin + yMax) / 2f),
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f", yMin),
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(132.dp)
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        val gridColor = Color.White.copy(alpha = 0.08f)
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val y = size.height * frac
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val yRange = (yMax - yMin).coerceAtLeast(0.1f)
                        val pts = values.mapIndexed { i, v ->
                            val x = if (values.size == 1) {
                                size.width / 2f
                            } else {
                                (i.toFloat() / (values.size - 1).toFloat()) * size.width
                            }
                            val y = (1f - ((v - yMin) / yRange)).coerceIn(0f, 1f) * size.height
                            Offset(x, y)
                        }

                        if (pts.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                for (i in 1 until pts.size) {
                                    lineTo(pts[i].x, pts[i].y)
                                }
                            }
                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(pts.last().x, size.height)
                                lineTo(pts.first().x, size.height)
                                close()
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        AccentBlue.copy(alpha = 0.30f),
                                        AccentBlue.copy(alpha = 0.02f)
                                    )
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = AccentBlue,
                                style = Stroke(
                                    width = 2.6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        pts.forEachIndexed { idx, p ->
                            val isEdge = idx == 0 || idx == pts.lastIndex
                            if (pts.size <= 14 || isEdge) {
                                if (idx == pts.lastIndex) {
                                    drawCircle(
                                        color = AccentBlue.copy(alpha = 0.28f),
                                        radius = 7.dp.toPx(),
                                        center = p
                                    )
                                }
                                drawCircle(
                                    color = if (idx == pts.lastIndex) Color.White else AccentBlue,
                                    radius = if (idx == pts.lastIndex) 3.8.dp.toPx() else 2.8.dp.toPx(),
                                    center = p
                                )
                            }
                        }
                    }
                }

                // X-axis date labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 42.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = weightSeries.first().first.format(dateFmt),
                        color = TextMuted,
                        fontSize = 10.sp
                    )
                    if (weightSeries.size >= 3) {
                        val mid = weightSeries[weightSeries.size / 2].first
                        Text(text = mid.format(dateFmt), color = TextMuted, fontSize = 10.sp)
                    }
                    Text(
                        text = weightSeries.last().first.format(dateFmt),
                        color = TextMuted,
                        fontSize = 10.sp
                    )
                }

                if (weightSeries.size == 1) {
                    Text(
                        text = "Keep logging check-ins on future days to build your trend line.",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                } else {
                    val mDiff = latestMuscle - firstMuscle
                    val fDiff = latestFat - firstFat
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Muscle: ${latestMuscle.toInt()} (${signedInt(mDiff)})",
                            color = StrengthPink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Body Fat: ${latestFat.toInt()}% (${signedInt(fDiff)}%)",
                            color = WarnAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalorieBalanceChartCard(
    series: List<Pair<LocalDate, DailySnapshot>>,
    selectedDays: Int
) {
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }
    val activeEntries = series.filter { it.second.caloriesIn > 0 || it.second.caloriesOut > 0 }
    val avgIn = if (activeEntries.isNotEmpty()) {
        activeEntries.map { it.second.caloriesIn }.average().roundToInt()
    } else 0
    val avgOut = if (activeEntries.isNotEmpty()) {
        activeEntries.map { it.second.caloriesOut }.average().roundToInt()
    } else 0
    val avgNet = avgIn - avgOut
    val maxKcal = max(500, series.maxOfOrNull { maxOf(it.second.caloriesIn, it.second.caloriesOut) } ?: 500)

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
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
                Text(
                    text = "CALORIE BALANCE (${selectedDays}D)",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendDot(label = "In", color = WarnAmber)
                    LegendDot(label = "Out", color = CardioGreen)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniStat(label = "Avg In", value = "${avgIn}", color = WarnAmber)
                MiniStat(label = "Avg Out", value = "${avgOut}", color = CardioGreen)
                val netColor = when {
                    avgNet > 100 -> WarnAmber
                    avgNet < -100 -> CardioGreen
                    else -> AccentBlue
                }
                MiniStat(
                    label = "Avg Net",
                    value = if (avgNet > 0) "+$avgNet" else "$avgNet",
                    color = netColor
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .padding(vertical = 4.dp)
            ) {
                val gridColor = Color.White.copy(alpha = 0.08f)
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = size.height * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val slotW = size.width / series.size.toFloat()
                val gapInside = (slotW * 0.08f).coerceIn(1.dp.toPx(), 3.dp.toPx())
                val pairW = (slotW * 0.72f).coerceAtLeast(3.dp.toPx())
                val barW = ((pairW - gapInside) / 2f).coerceAtLeast(1.5.dp.toPx())
                val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

                series.forEachIndexed { i, (_, snap) ->
                    val startX = i * slotW + (slotW - pairW) / 2f

                    val inFrac = (snap.caloriesIn.toFloat() / maxKcal.toFloat()).coerceIn(0f, 1f)
                    if (inFrac > 0f) {
                        val h = (size.height * inFrac).coerceAtLeast(2.dp.toPx())
                        drawRoundRect(
                            color = WarnAmber,
                            topLeft = Offset(startX, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = corner
                        )
                    }

                    val outFrac = (snap.caloriesOut.toFloat() / maxKcal.toFloat()).coerceIn(0f, 1f)
                    if (outFrac > 0f) {
                        val h = (size.height * outFrac).coerceAtLeast(2.dp.toPx())
                        drawRoundRect(
                            color = CardioGreen,
                            topLeft = Offset(startX + barW + gapInside, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = corner
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = series.first().first.format(dateFmt), color = TextMuted, fontSize = 10.sp)
                Text(text = "Max: ${maxKcal} kcal", color = TextMuted, fontSize = 10.sp)
                Text(text = series.last().first.format(dateFmt), color = TextMuted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun StepsChartCard(
    series: List<Pair<LocalDate, DailySnapshot>>,
    selectedDays: Int
) {
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }
    val totalSteps = series.sumOf { it.second.steps }
    val daysWithSteps = series.count { it.second.steps > 0L }
    val avgSteps = if (daysWithSteps > 0) totalSteps / daysWithSteps else 0L
    val goalHits = series.count { it.second.steps >= TrendsStore.ACTIVE_DAY_STEP_GOAL }
    val maxSteps = max(10_000L, series.maxOfOrNull { it.second.steps } ?: 10_000L)

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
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
                Text(
                    text = "DAILY STEPS (${selectedDays}D)",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "$goalHits / $selectedDays days 5k+",
                    color = if (goalHits > 0) CardioGreen else TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniStat(
                    label = "Avg / Active Day",
                    value = String.format(Locale.US, "%,d", avgSteps),
                    color = Color.White
                )
                MiniStat(
                    label = "Range Total",
                    value = String.format(Locale.US, "%,d", totalSteps),
                    color = CardioGreen
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .padding(vertical = 4.dp)
            ) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                val y5k = size.height * (1f - (5_000f / maxSteps.toFloat())).coerceIn(0f, 1f)
                drawLine(
                    color = AccentBlue.copy(alpha = 0.55f),
                    start = Offset(0f, y5k),
                    end = Offset(size.width, y5k),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dash
                )

                val y10k = size.height * (1f - (10_000f / maxSteps.toFloat())).coerceIn(0f, 1f)
                drawLine(
                    color = CardioGreen.copy(alpha = 0.6f),
                    start = Offset(0f, y10k),
                    end = Offset(size.width, y10k),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dash
                )

                val slotW = size.width / series.size.toFloat()
                val barW = (slotW * 0.62f).coerceAtLeast(2.dp.toPx())
                val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

                series.forEachIndexed { i, (_, snap) ->
                    if (snap.steps <= 0L) return@forEachIndexed
                    val frac = (snap.steps.toFloat() / maxSteps.toFloat()).coerceIn(0f, 1f)
                    val h = (size.height * frac).coerceAtLeast(2.dp.toPx())
                    val barColor = when {
                        snap.steps >= 10_000L -> CardioGreen
                        snap.steps >= 5_000L -> AccentBlue
                        else -> TextMuted.copy(alpha = 0.55f)
                    }
                    val x = i * slotW + (slotW - barW) / 2f
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = corner
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = series.first().first.format(dateFmt), color = TextMuted, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LegendDot(label = "5k", color = AccentBlue)
                    LegendDot(label = "10k+", color = CardioGreen)
                }
                Text(text = series.last().first.format(dateFmt), color = TextMuted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun ConsistencyCard(
    series: List<Pair<LocalDate, DailySnapshot>>,
    selectedDays: Int
) {
    val totalWorkouts = series.sumOf { it.second.workoutsLogged }
    val totalXp = series.sumOf { it.second.xpGained.toDouble() }.toInt()
    val activeDays = series.count { it.second.isActiveDay }
    val dayLetterFmt = remember { DateTimeFormatter.ofPattern("EEEEE") }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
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
                Text(
                    text = "ACTIVITY (${selectedDays}D)",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "$totalWorkouts workouts · +$totalXp XP",
                    color = FocusPurple,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (selectedDays <= 7) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    series.forEach { (date, snap) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            snap.workoutsLogged > 0 -> StrengthPink.copy(alpha = 0.25f)
                                            snap.steps >= TrendsStore.ACTIVE_DAY_STEP_GOAL -> CardioGreen.copy(alpha = 0.22f)
                                            else -> Color.White.copy(alpha = 0.06f)
                                        }
                                    )
                            ) {
                                if (snap.isActiveDay) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = if (snap.workoutsLogged > 0) StrengthPink else CardioGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = date.format(dayLetterFmt),
                                color = TextMuted,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            } else {
                val columns = 7
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    series.chunked(columns).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { (date, snap) ->
                                val bg = when {
                                    snap.workoutsLogged >= 2 -> StrengthPink
                                    snap.workoutsLogged == 1 -> StrengthPink.copy(alpha = 0.65f)
                                    snap.steps >= TrendsStore.ACTIVE_DAY_STEP_GOAL -> CardioGreen.copy(alpha = 0.6f)
                                    else -> Color.White.copy(alpha = 0.07f)
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(bg)
                                ) {
                                    Text(
                                        text = "${date.dayOfMonth}",
                                        color = if (snap.isActiveDay) Color.Black else TextMuted,
                                        fontSize = 10.sp,
                                        fontWeight = if (snap.isActiveDay) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                            repeat(columns - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$activeDays / $selectedDays active days",
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LegendDot(label = "Workout", color = StrengthPink)
                    LegendDot(label = "5k+ steps", color = CardioGreen)
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    Column {
        Text(text = value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(text = label, color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(text = label, color = TextMuted, fontSize = 10.sp)
    }
}

private fun signedInt(value: Float): String {
    val rounded = value.roundToInt()
    return when {
        abs(rounded) == 0 -> "0"
        rounded > 0 -> "+$rounded"
        else -> "$rounded"
    }
}
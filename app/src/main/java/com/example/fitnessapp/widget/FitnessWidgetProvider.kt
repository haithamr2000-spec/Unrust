package com.example.fitnessapp.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.example.fitnessapp.MainActivity
import com.example.fitnessapp.R
import com.example.fitnessapp.data.AppDatabase
import com.example.fitnessapp.data.FitnessRepository
import com.example.fitnessapp.data.WindowPrefsStore
import com.example.fitnessapp.domain.FitnessConfig
import com.example.fitnessapp.domain.FitnessProfile
import com.example.fitnessapp.domain.StatState
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class FitnessWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        refreshFromDatabase(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refreshFromDatabase(context)
        }
    }

    private fun refreshFromDatabase(context: Context) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WindowPrefsStore.applyToConfig(context)
                val dao = AppDatabase.getInstance(context).fitnessDao()
                val repository = FitnessRepository(dao, context)
                val result = repository.ensureInitializedAndTick()
                FitnessWidgetUpdater.updateAll(context, result.updatedProfile)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.haitham.unrust.ACTION_WIDGET_REFRESH"
    }
}

object FitnessWidgetUpdater {

    private val COLOR_PINK = Color.parseColor("#FF3B8D")
    private val COLOR_GREEN = Color.parseColor("#2EE58B")
    private val COLOR_PURPLE = Color.parseColor("#A855F7")
    private val COLOR_BLUE = Color.parseColor("#38BDF8")
    private val COLOR_INDIGO = Color.parseColor("#6366F1")
    private val COLOR_AMBER = Color.parseColor("#FFB74D")
    private val COLOR_ORANGE = Color.parseColor("#FF7E3D")

    private val COLOR_TRACK = Color.argb(34, 255, 255, 255)
    private val COLOR_BAR_TRACK = Color.argb(26, 255, 255, 255)   // 10% white, matching in-app bar
    private val COLOR_WAVE_HIGHLIGHT = Color.argb(56, 255, 255, 255) // 22% white
    private val COLOR_WAVE_SHADOW = Color.argb(31, 0, 0, 0)       // 12% black

    fun updateAll(
        context: Context,
        profile: FitnessProfile,
        nowMs: Long = System.currentTimeMillis()
    ) {
        WindowPrefsStore.applyToConfig(context)
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, FitnessWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return

        val views = buildRemoteViews(context, profile, nowMs)
        ids.forEach { widgetId ->
            manager.updateAppWidget(widgetId, views)
        }
    }

    private fun buildRemoteViews(
        context: Context,
        profile: FitnessProfile,
        nowMs: Long
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.fitness_widget)

        val strength = profile.stats[StatType.STRENGTH] ?: StatState(StatType.STRENGTH)
        val cardio = profile.stats[StatType.CARDIO] ?: StatState(StatType.CARDIO)
        val focus = profile.stats[StatType.FOCUS] ?: StatState(StatType.FOCUS)

        // Header status badge
        val isPaused = strength.windowStatus == WindowStatus.PAUSED
        views.setTextViewText(R.id.widget_status_badge, if (isPaused) "❚❚ PAUSED" else "● ACTIVE")
        views.setTextColor(R.id.widget_status_badge, if (isPaused) COLOR_AMBER else COLOR_GREEN)

        // Stat rings + level labels
        views.setImageViewBitmap(R.id.widget_strength_ring, drawStatRingBitmap(strength, COLOR_PINK))
        views.setTextViewText(R.id.widget_strength_lvl, "LVL ${strength.level} · ${strength.progress.toInt()}%")

        views.setImageViewBitmap(R.id.widget_cardio_ring, drawStatRingBitmap(cardio, COLOR_GREEN))
        views.setTextViewText(R.id.widget_cardio_lvl, "LVL ${cardio.level} · ${cardio.progress.toInt()}%")

        views.setImageViewBitmap(R.id.widget_focus_ring, drawStatRingBitmap(focus, COLOR_PURPLE))
        views.setTextViewText(R.id.widget_focus_lvl, "LVL ${focus.level} · ${focus.progress.toInt()}%")

        // Strength window wave bar (pink -> purple when OPEN)
        val strInfo = buildWindowInfo("STR", strength, COLOR_PINK, COLOR_PURPLE, nowMs)
        views.setTextViewText(R.id.widget_strength_window_text, strInfo.label)
        views.setTextColor(R.id.widget_strength_window_text, strInfo.startColor)
        views.setImageViewBitmap(
            R.id.widget_strength_window_bar,
            drawWaveBarBitmap(
                fraction = strInfo.fraction,
                startColor = strInfo.startColor,
                endColor = strInfo.endColor,
                animateWave = strength.windowStatus != WindowStatus.PAUSED
            )
        )

        // Cardio window wave bar (green -> cyan when OPEN)
        val crdInfo = buildWindowInfo("CRD", cardio, COLOR_GREEN, COLOR_BLUE, nowMs)
        views.setTextViewText(R.id.widget_cardio_window_text, crdInfo.label)
        views.setTextColor(R.id.widget_cardio_window_text, crdInfo.startColor)
        views.setImageViewBitmap(
            R.id.widget_cardio_window_bar,
            drawWaveBarBitmap(
                fraction = crdInfo.fraction,
                startColor = crdInfo.startColor,
                endColor = crdInfo.endColor,
                animateWave = cardio.windowStatus != WindowStatus.PAUSED
            )
        )

        // Tap anywhere on widget to resume/launch app without recreating MainActivity
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val launchPendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, launchPendingIntent)

        // Tap Refresh pill to re-read Room & update timers immediately
        val refreshIntent = Intent(context, FitnessWidgetProvider::class.java).apply {
            action = FitnessWidgetProvider.ACTION_REFRESH
        }
        val refreshPendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_btn_refresh, refreshPendingIntent)

        return views
    }

    private data class WindowDisplayInfo(
        val label: String,
        val fraction: Float,
        val startColor: Int,
        val endColor: Int
    )

    private fun buildWindowInfo(
        shortName: String,
        stat: StatState,
        openStartColor: Int,
        openEndColor: Int,
        nowMs: Long
    ): WindowDisplayInfo {
        return when (stat.windowStatus) {
            WindowStatus.OPEN -> {
                val remaining = max(0L, (stat.windowExpiresAtMs ?: nowMs) - nowMs)
                val frac = (remaining.toFloat() / FitnessConfig.WORKOUT_WINDOW_MS.toFloat()).coerceIn(0f, 1f)
                WindowDisplayInfo("$shortName · OPEN ${formatDuration(remaining)}", frac, openStartColor, openEndColor)
            }
            WindowStatus.COOLDOWN -> {
                val remaining = max(0L, (stat.cooldownEndsAtMs ?: nowMs) - nowMs)
                val frac = (remaining.toFloat() / FitnessConfig.RECOVERY_COOLDOWN_MS.toFloat()).coerceIn(0f, 1f)
                WindowDisplayInfo("$shortName · REST ${formatDuration(remaining)}", frac, COLOR_BLUE, COLOR_INDIGO)
            }
            WindowStatus.PAUSED -> WindowDisplayInfo("$shortName · PAUSED", 1f, COLOR_AMBER, COLOR_ORANGE)
            WindowStatus.NO_WINDOW -> WindowDisplayInfo("$shortName · OPEN", 1f, openStartColor, openEndColor)
        }
    }

    private fun drawStatRingBitmap(stat: StatState, colorInt: Int): Bitmap {
        val size = 168
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val strokeWidth = 17f
        val inset = strokeWidth / 2f + 5f
        val oval = RectF(inset, inset, size - inset, size - inset)
        val cx = size / 2f
        val cy = size / 2f
        val radius = (size - inset * 2f) / 2f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TRACK
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
        }
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)

        val fraction = (stat.displayProgress / FitnessConfig.PROGRESS_PER_LEVEL).coerceIn(0f, 1f)
        if (fraction > 0f) {
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorInt
                style = Paint.Style.STROKE
                this.strokeWidth = strokeWidth
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(oval, -90f, fraction * 360f, false, arcPaint)
        }

        if (stat.type.hasWorkoutWindow && stat.windowStatus == WindowStatus.OPEN) {
            val capFraction = (
                    (stat.progress + (FitnessConfig.DAILY_GAIN_CAP - stat.windowGainedSoFar).coerceAtLeast(0f)) /
                            FitnessConfig.PROGRESS_PER_LEVEL
                    ).coerceIn(0f, 1f)
            val angleRad = Math.toRadians((-90f + capFraction * 360f).toDouble())
            val rInner = radius - strokeWidth / 2f - 3f
            val rOuter = radius + strokeWidth / 2f + 3f
            val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                this.strokeWidth = 5.5f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(
                cx + (rInner * cos(angleRad)).toFloat(),
                cy + (rInner * sin(angleRad)).toFloat(),
                cx + (rOuter * cos(angleRad)).toFloat(),
                cy + (rOuter * sin(angleRad)).toFloat(),
                capPaint
            )
        }

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            style = Paint.Style.FILL
        }
        when (stat.type) {
            StatType.STRENGTH -> {
                val r = size * 0.17f
                val path = Path().apply {
                    moveTo(cx, cy + r * 0.85f)
                    cubicTo(cx - r * 1.4f, cy + r * 0.05f, cx - r * 1.0f, cy - r * 1.05f, cx, cy - r * 0.35f)
                    cubicTo(cx + r * 1.0f, cy - r * 1.05f, cx + r * 1.4f, cy + r * 0.05f, cx, cy + r * 0.85f)
                    close()
                }
                canvas.drawPath(path, iconPaint)
            }
            StatType.CARDIO -> {
                val r = size * 0.20f
                val path = Path().apply {
                    moveTo(cx + r * 0.18f, cy - r * 0.95f)
                    lineTo(cx - r * 0.58f, cy + r * 0.10f)
                    lineTo(cx - r * 0.04f, cy + r * 0.10f)
                    lineTo(cx - r * 0.22f, cy + r * 0.95f)
                    lineTo(cx + r * 0.58f, cy - r * 0.14f)
                    lineTo(cx + r * 0.06f, cy - r * 0.14f)
                    close()
                }
                canvas.drawPath(path, iconPaint)
            }
            StatType.FOCUS -> {
                val r = size * 0.20f
                val eyeOutline = Path().apply {
                    moveTo(cx - r, cy)
                    quadTo(cx, cy - r * 0.92f, cx + r, cy)
                    quadTo(cx, cy + r * 0.92f, cx - r, cy)
                    close()
                }
                val eyeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorInt
                    style = Paint.Style.STROKE
                    this.strokeWidth = size * 0.05f
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(eyeOutline, eyeStroke)
                canvas.drawCircle(cx, cy, r * 0.34f, iconPaint)
            }
        }

        return bitmap
    }

    private fun drawWaveBarBitmap(
        fraction: Float,
        startColor: Int,
        endColor: Int,
        animateWave: Boolean
    ): Bitmap {
        // 360x24 (~15:1) matches each half-width ~145–150dp x 10dp bar in fitness_widget.xml
        val width = 360
        val height = 24
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2f

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val trackRect = RectF(0f, 0f, w, h)

        val trackPath = Path().apply {
            addRoundRect(trackRect, radius, radius, Path.Direction.CW)
        }

        // Clip everything inside one continuous pill — no chopped gap, no end dot
        canvas.save()
        canvas.clipPath(trackPath)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BAR_TRACK
            style = Paint.Style.FILL
        }
        canvas.drawRect(trackRect, trackPaint)

        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped > 0f) {
            val fillWidth = w * clamped
            val fillRadiusX = if (fillWidth >= h) radius else fillWidth / 2f
            val fillPath = Path().apply {
                addRoundRect(RectF(0f, 0f, fillWidth, h), fillRadiusX, radius, Path.Direction.CW)
            }

            canvas.save()
            canvas.clipPath(fillPath)

            val phase = if (animateWave) {
                (System.currentTimeMillis() % 2400L) / 2400f
            } else {
                0f
            }

            val periodPx = (w * 0.55f).coerceAtLeast(100f)
            val shiftPx = -phase * (2f * periodPx)
            val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    shiftPx,
                    0f,
                    shiftPx + periodPx,
                    0f,
                    startColor,
                    endColor,
                    Shader.TileMode.MIRROR
                )
            }
            canvas.drawRect(0f, 0f, fillWidth, h, gradientPaint)

            val wavelength = (w * 0.65f).coerceAtLeast(120f)
            val stepPx = 6f
            val twoPi = (2.0 * PI).toFloat()
            val phaseRad = phase * twoPi

            val topWave = Path().apply {
                moveTo(0f, 0f)
                var x = 0f
                while (x < fillWidth) {
                    val angle = (x / wavelength) * twoPi + phaseRad
                    val y = h * 0.48f + h * 0.20f * sin(angle)
                    lineTo(x, y)
                    x += stepPx
                }
                val endAngle = (fillWidth / wavelength) * twoPi + phaseRad
                lineTo(fillWidth, h * 0.48f + h * 0.20f * sin(endAngle))
                lineTo(fillWidth, 0f)
                close()
            }
            canvas.drawPath(topWave, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WAVE_HIGHLIGHT })

            val bottomWave = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x < fillWidth) {
                    val angle = (x / wavelength) * twoPi + phaseRad + PI.toFloat()
                    val y = h * 0.78f + h * 0.14f * sin(angle)
                    lineTo(x, y)
                    x += stepPx
                }
                val endAngle = (fillWidth / wavelength) * twoPi + phaseRad + PI.toFloat()
                lineTo(fillWidth, h * 0.78f + h * 0.14f * sin(endAngle))
                lineTo(fillWidth, h)
                close()
            }
            canvas.drawPath(bottomWave, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WAVE_SHADOW })

            canvas.restore()
        }

        canvas.restore()
        return bitmap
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
}
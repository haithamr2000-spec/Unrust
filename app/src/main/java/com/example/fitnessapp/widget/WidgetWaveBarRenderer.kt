package com.example.fitnessapp.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.example.fitnessapp.domain.StatType
import com.example.fitnessapp.domain.WindowStatus
import kotlin.math.PI
import kotlin.math.sin

object WidgetWaveBarRenderer {

    // Exact colors matching FitnessDashboardScreen.kt
    private const val STRENGTH_PINK = 0xFFFF3B8D.toInt()
    private const val CARDIO_GREEN = 0xFF2EE58B.toInt()
    private const val FOCUS_PURPLE = 0xFFA855F7.toInt()
    private const val ACCENT_BLUE = 0xFF38BDF8.toInt()
    private const val COOLDOWN_INDIGO = 0xFF6366F1.toInt()
    private const val WARN_AMBER = 0xFFFFB74D.toInt()
    private const val PAUSED_ORANGE = 0xFFFF7E3D.toInt()

    private val DEFAULT_TRACK_COLOR = Color.argb(26, 255, 255, 255)   // 10% white
    private val TOP_WAVE_HIGHLIGHT = Color.argb(56, 255, 255, 255)    // 22% white
    private val BOTTOM_WAVE_SHADOW = Color.argb(31, 0, 0, 0)          // 12% black

    fun colorsForStat(statType: StatType, windowStatus: WindowStatus): Pair<Int, Int> {
        return when (windowStatus) {
            WindowStatus.OPEN -> when (statType) {
                StatType.STRENGTH -> STRENGTH_PINK to FOCUS_PURPLE
                StatType.CARDIO -> CARDIO_GREEN to ACCENT_BLUE
                StatType.FOCUS -> FOCUS_PURPLE to ACCENT_BLUE
            }
            WindowStatus.COOLDOWN -> ACCENT_BLUE to COOLDOWN_INDIGO
            WindowStatus.PAUSED -> WARN_AMBER to PAUSED_ORANGE
            WindowStatus.NO_WINDOW -> when (statType) {
                StatType.STRENGTH -> STRENGTH_PINK to FOCUS_PURPLE
                StatType.CARDIO -> CARDIO_GREEN to ACCENT_BLUE
                StatType.FOCUS -> FOCUS_PURPLE to ACCENT_BLUE
            }
        }
    }

    fun renderWindowBar(
        context: Context,
        progress: Float,
        statType: StatType,
        windowStatus: WindowStatus,
        widthDp: Float = 280f,
        heightDp: Float = 10f
    ): Bitmap {
        val (startColor, endColor) = colorsForStat(statType, windowStatus)
        val phase = if (windowStatus != WindowStatus.PAUSED) {
            (System.currentTimeMillis() % 2400L) / 2400f
        } else {
            0f
        }
        return render(
            context = context,
            progress = progress,
            startColor = startColor,
            endColor = endColor,
            trackColor = DEFAULT_TRACK_COLOR,
            phase = phase,
            widthDp = widthDp,
            heightDp = heightDp
        )
    }

    fun render(
        context: Context,
        progress: Float,
        startColor: Int,
        endColor: Int,
        trackColor: Int = DEFAULT_TRACK_COLOR,
        phase: Float = 0f,
        widthDp: Float = 280f,
        heightDp: Float = 10f
    ): Bitmap {
        // Capped density keeps bitmaps crisp while staying safely inside RemoteViews size limits
        val density = context.resources.displayMetrics.density.coerceIn(1.5f, 2.5f)
        val widthPx = (widthDp * density).toInt().coerceIn(240, 720)
        val heightPx = (heightDp * density).toInt().coerceIn(14, 32)

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = widthPx.toFloat()
        val h = heightPx.toFloat()
        val radius = h / 2f
        val rect = RectF(0f, 0f, w, h)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
        canvas.drawRoundRect(rect, radius, radius, trackPaint)

        val clamped = progress.coerceIn(0f, 1f)
        if (clamped <= 0f) return bitmap

        val trackPath = Path().apply {
            addRoundRect(rect, radius, radius, Path.Direction.CW)
        }

        // Clip to one continuous pill — no gap, no trailing dot
        canvas.save()
        canvas.clipPath(trackPath)

        val fillWidth = w * clamped
        val fillRadiusX = if (fillWidth >= h) radius else fillWidth / 2f
        val fillPath = Path().apply {
            addRoundRect(RectF(0f, 0f, fillWidth, h), fillRadiusX, radius, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(fillPath)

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
        canvas.drawPath(topWave, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TOP_WAVE_HIGHLIGHT })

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
        canvas.drawPath(bottomWave, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BOTTOM_WAVE_SHADOW })

        canvas.restore()
        canvas.restore()
        return bitmap
    }
}
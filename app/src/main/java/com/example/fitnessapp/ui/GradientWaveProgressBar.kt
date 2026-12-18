package com.example.fitnessapp.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun GradientWaveProgressBar(
    progress: Float,
    startColor: Color,
    endColor: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.10f),
    animateWave: Boolean = true,
    waveDurationMs: Int = 2400
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "wave_bar_progress"
    )

    val phase = if (animateWave) {
        val infiniteTransition = rememberInfiniteTransition(label = "wave_bar_transition")
        val animatedPhase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = waveDurationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_bar_phase"
        )
        animatedPhase
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val radius = size.height / 2f
        val corner = CornerRadius(radius, radius)

        val trackPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = corner
                )
            )
        }

        // Clip everything to one continuous pill — no gap, no stop dot
        clipPath(trackPath) {
            drawRect(color = trackColor, size = size)

            val clamped = animatedProgress.coerceIn(0f, 1f)
            if (clamped <= 0f) return@clipPath

            val fillWidth = size.width * clamped
            val fillCorner = if (fillWidth >= size.height) {
                corner
            } else {
                CornerRadius(fillWidth / 2f, radius)
            }

            val fillPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = fillWidth,
                        bottom = size.height,
                        cornerRadius = fillCorner
                    )
                )
            }

            // TileMode.Mirror completes one full A->B->A cycle every 2 * periodPx for a seamless loop
            val periodPx = (size.width * 0.55f).coerceAtLeast(100f)
            val shiftPx = -phase * (2f * periodPx)
            val waveBrush = Brush.linearGradient(
                colors = listOf(startColor, endColor),
                start = Offset(shiftPx, 0f),
                end = Offset(shiftPx + periodPx, 0f),
                tileMode = TileMode.Mirror
            )

            clipPath(fillPath) {
                drawRect(
                    brush = waveBrush,
                    topLeft = Offset.Zero,
                    size = Size(fillWidth, size.height)
                )

                // Travelling top highlight wave
                val wavelength = (size.width * 0.65f).coerceAtLeast(120f)
                val stepPx = 6f
                val twoPi = (2.0 * PI).toFloat()
                val phaseRad = phase * twoPi

                val topWave = Path().apply {
                    moveTo(0f, 0f)
                    var x = 0f
                    while (x < fillWidth) {
                        val angle = (x / wavelength) * twoPi + phaseRad
                        val y = size.height * 0.48f + size.height * 0.20f * sin(angle)
                        lineTo(x, y)
                        x += stepPx
                    }
                    val endAngle = (fillWidth / wavelength) * twoPi + phaseRad
                    lineTo(fillWidth, size.height * 0.48f + size.height * 0.20f * sin(endAngle))
                    lineTo(fillWidth, 0f)
                    close()
                }
                drawPath(path = topWave, color = Color.White.copy(alpha = 0.22f))

                // Subtle counter-phase bottom trough for liquid depth
                val bottomWave = Path().apply {
                    moveTo(0f, size.height)
                    var x = 0f
                    while (x < fillWidth) {
                        val angle = (x / wavelength) * twoPi + phaseRad + PI.toFloat()
                        val y = size.height * 0.78f + size.height * 0.14f * sin(angle)
                        lineTo(x, y)
                        x += stepPx
                    }
                    val endAngle = (fillWidth / wavelength) * twoPi + phaseRad + PI.toFloat()
                    lineTo(fillWidth, size.height * 0.78f + size.height * 0.14f * sin(endAngle))
                    lineTo(fillWidth, size.height)
                    close()
                }
                drawPath(path = bottomWave, color = Color.Black.copy(alpha = 0.12f))
            }
        }
    }
}
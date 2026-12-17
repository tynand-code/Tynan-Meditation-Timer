package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.service.TimerPhase
import com.example.ui.theme.PlusJakartaSansFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BreathingProgressRing(
    remainingMillis: Long,
    progress: Float,
    phase: TimerPhase,
    modifier: Modifier = Modifier
) {
    val isRunning = phase == TimerPhase.RUNNING

    val infiniteTransition = rememberInfiniteTransition(label = "breathHalo")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320),
        label = "ringProgress"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceGlowCenter = MaterialTheme.colorScheme.primaryContainer
    val onBackground = MaterialTheme.colorScheme.onBackground
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val totalSeconds = ceil(remainingMillis / 1000.0).toLong().coerceAtLeast(0L)
    val displayMinutes = totalSeconds / 60L
    val displaySeconds = totalSeconds % 60L
    val formattedClock = String.format(Locale.US, "%02d:%02d", displayMinutes, displaySeconds)

    val minutesLeftCeil = ceil(remainingMillis / 60_000.0).toInt().coerceAtLeast(0)
    val subtitleText = when (phase) {
        TimerPhase.IDLE -> stringResource(R.string.timer_ready_label)
        TimerPhase.PAUSED -> "${stringResource(R.string.timer_paused_label)} · ${
            if (minutesLeftCeil <= 1) stringResource(R.string.timer_less_than_min)
            else stringResource(R.string.timer_minutes_left, minutesLeftCeil)
        }"
        TimerPhase.RUNNING -> if (minutesLeftCeil <= 1) {
            stringResource(R.string.timer_less_than_min)
        } else {
            stringResource(R.string.timer_minutes_left, minutesLeftCeil)
        }
        TimerPhase.COMPLETED -> stringResource(R.string.timer_completed_title)
    }

    Box(
        modifier = modifier
            .widthIn(max = 310.dp)
            .fillMaxWidth(0.84f)
            .aspectRatio(1f)
            .semantics {
                contentDescription = "Meditation countdown $formattedClock, $subtitleText"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasMin = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokeWidth = canvasMin * 0.036f
            val ringRadius = (canvasMin / 2f) - strokeWidth * 2.2f

            // Ambient warm candlelit radial glow behind the ring
            val haloAlpha = if (isRunning) 0.24f else 0.12f
            val haloRadius = (canvasMin * 0.50f) * (if (isRunning) breathScale else 0.94f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = haloAlpha),
                        surfaceGlowCenter.copy(alpha = haloAlpha * 0.55f),
                        primaryColor.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = haloRadius.coerceAtLeast(1f)
                ),
                radius = haloRadius,
                center = center
            )

            // Subtle inner guide ring
            drawCircle(
                color = trackColor.copy(alpha = 0.35f),
                radius = ringRadius - strokeWidth * 1.4f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Base circular track
            drawCircle(
                color = trackColor.copy(alpha = 0.72f),
                radius = ringRadius,
                center = center,
                style = Stroke(width = strokeWidth)
            )

            // Progress sweep arc
            val sweepAngle = (animatedProgress * 360f).coerceIn(0f, 360f)
            if (sweepAngle > 0.2f) {
                val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

                // Soft bloom stroke underneath
                drawArc(
                    color = primaryColor.copy(alpha = 0.25f),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth * 2.3f, cap = StrokeCap.Round)
                )

                // Crisp amber-to-bronze luminous arc
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to secondaryColor,
                        0.5f to primaryColor,
                        1f to primaryColor,
                        center = center
                    ),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Luminous ember orb at leading edge of progress
                val angleRad = ((-90f + sweepAngle) * PI / 180.0)
                val tipOffset = Offset(
                    x = center.x + (ringRadius * cos(angleRad)).toFloat(),
                    y = center.y + (ringRadius * sin(angleRad)).toFloat()
                )
                drawCircle(
                    color = primaryColor.copy(alpha = 0.35f),
                    radius = strokeWidth * 1.35f,
                    center = tipOffset
                )
                drawCircle(
                    color = primaryColor,
                    radius = strokeWidth * 0.58f,
                    center = tipOffset
                )
            }
        }

        // Center countdown typography
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = formattedClock,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = PlusJakartaSansFamily,
                    fontWeight = FontWeight.Light,
                    fontSize = 54.sp,
                    letterSpacing = 1.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isRunning) primaryColor else mutedColor
            )
        }
    }
}

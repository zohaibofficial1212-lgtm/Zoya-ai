package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ZoyaHudCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }
    Card(
        modifier = cardModifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        ),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun ZoyaStatusBadge(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val subtle = MaterialTheme.colorScheme.onSurfaceVariant
    val dotColor = if (active) tertiary else subtle
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = (if (active) primary else subtle).copy(alpha = 0.14f),
        border = BorderStroke(1.dp, (if (active) primary else subtle).copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun ZoyaAnimatedCore(
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    audioLevel: Float,
    size: Dp = 200.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "zoya_core")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 2400 else 7500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "core_rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val ringColor = when {
        isListening -> tertiary
        isSpeaking -> primary
        isThinking -> secondary
        else -> primary.copy(alpha = 0.8f)
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension * 0.36f
            val reactiveBoost = (audioLevel * 18.dp.toPx()) + ((pulse - 1f) * 10.dp.toPx())

            // Outer radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = 0.32f), Color.Transparent),
                    center = center,
                    radius = this.size.minDimension * 0.5f
                ),
                radius = this.size.minDimension * 0.5f,
                center = center
            )

            // Rotating holographic segmented arc 1
            drawArc(
                color = ringColor,
                startAngle = rotation,
                sweepAngle = 220f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset(center.x - baseRadius - reactiveBoost, center.y - baseRadius - reactiveBoost),
                size = androidx.compose.ui.geometry.Size(
                    (baseRadius + reactiveBoost) * 2f,
                    (baseRadius + reactiveBoost) * 2f
                )
            )

            // Counter-rotating inner arc
            val innerR = baseRadius * 0.82f
            drawArc(
                color = secondary.copy(alpha = 0.85f),
                startAngle = -rotation * 1.4f,
                sweepAngle = 150f,
                useCenter = false,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset(center.x - innerR, center.y - innerR),
                size = androidx.compose.ui.geometry.Size(innerR * 2f, innerR * 2f)
            )

            // Circular voice waveform bars around circumference
            val barCount = 36
            val waveOuterBase = baseRadius + reactiveBoost + 8.dp.toPx()
            for (i in 0 until barCount) {
                val angleRad = (i * (360f / barCount) + rotation * 0.25f) * (PI / 180.0)
                val harmonic = sin(angleRad * 3.0 + rotation * 0.08).toFloat()
                val amp = if (isListening || isSpeaking) {
                    (0.25f + audioLevel * 0.85f + kotlin.math.abs(harmonic) * 0.45f) * 14.dp.toPx()
                } else {
                    (0.2f + kotlin.math.abs(harmonic) * 0.25f) * 6.dp.toPx()
                }
                val start = Offset(
                    x = center.x + (waveOuterBase * cos(angleRad)).toFloat(),
                    y = center.y + (waveOuterBase * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    x = center.x + ((waveOuterBase + amp) * cos(angleRad)).toFloat(),
                    y = center.y + ((waveOuterBase + amp) * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = ringColor.copy(alpha = 0.78f),
                    start = start,
                    end = end,
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Image(
            painter = painterResource(id = R.drawable.img_zoya_core_1796380917648),
            contentDescription = "Zoya AI Holographic Core",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size * 0.56f)
                .clip(CircleShape)
        )
    }
}

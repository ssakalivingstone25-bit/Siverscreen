package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChampagneSecondary
import com.example.ui.theme.EmeraldMatch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class SnowflakeSpec(
    val x: Float,
    val startY: Float,
    val speed: Float,
    val radiusDp: Float,
    val driftPhase: Float,
    val driftAmplitudeDp: Float,
    val alpha: Float
)

private data class SparkleSpec(
    val x: Float,
    val y: Float,
    val sizeDp: Float,
    val phaseOffset: Float,
    val warmGold: Boolean
)

/**
 * Lightweight GPU-friendly falling snow and subtle twinkling golden sparkles.
 */
@Composable
fun FestiveSnowAndSparklesCanvas(
    modifier: Modifier = Modifier,
    flakeCount: Int = 26,
    sparkleCount: Int = 12,
    alphaScale: Float = 1f,
    seed: Int = 202612
) {
    val flakes = remember(flakeCount, seed) {
        val rng = Random(seed)
        List(flakeCount) {
            SnowflakeSpec(
                x = rng.nextFloat(),
                startY = rng.nextFloat(),
                speed = 0.7f + rng.nextFloat() * 0.9f,
                radiusDp = 1.3f + rng.nextFloat() * 2.1f,
                driftPhase = rng.nextFloat() * (2f * PI.toFloat()),
                driftAmplitudeDp = 6f + rng.nextFloat() * 10f,
                alpha = 0.16f + rng.nextFloat() * 0.30f
            )
        }
    }

    val sparkles = remember(sparkleCount, seed) {
        val rng = Random(seed + 99)
        List(sparkleCount) {
            SparkleSpec(
                x = 0.06f + rng.nextFloat() * 0.88f,
                y = 0.08f + rng.nextFloat() * 0.82f,
                sizeDp = 3.5f + rng.nextFloat() * 4.5f,
                phaseOffset = rng.nextFloat() * (2f * PI.toFloat()),
                warmGold = rng.nextFloat() > 0.3f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "festive_snow_sparkles")
    val fallProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_fall"
    )
    val twinklePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparkle_twinkle"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Gentle downward falling snow with soft horizontal drift
        flakes.forEach { flake ->
            val yFrac = (flake.startY + fallProgress * flake.speed) % 1f
            val driftPx = sin(twinklePhase * 0.5f + flake.driftPhase) * flake.driftAmplitudeDp.dp.toPx()
            val cx = (flake.x * w + driftPx).coerceIn(0f, w)
            val cy = yFrac * h
            val r = flake.radiusDp.dp.toPx()

            drawCircle(
                color = Color.White.copy(alpha = (flake.alpha * alphaScale).coerceIn(0f, 1f)),
                radius = r,
                center = Offset(cx, cy)
            )
        }

        // Subtle 4-point twinkling star sparkles
        sparkles.forEach { sp ->
            val pulse = ((sin(twinklePhase + sp.phaseOffset) + 1f) * 0.5f)
            val alpha = (0.08f + pulse * 0.55f) * alphaScale
            val cx = sp.x * w
            val cy = sp.y * h
            val arm = sp.sizeDp.dp.toPx() * (0.65f + pulse * 0.45f)
            val baseColor = if (sp.warmGold) AmberHighlight else ChampagneSecondary

            drawCircle(
                color = baseColor.copy(alpha = (alpha * 0.22f).coerceIn(0f, 1f)),
                radius = arm * 1.15f,
                center = Offset(cx, cy)
            )
            drawLine(
                color = baseColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                start = Offset(cx - arm, cy),
                end = Offset(cx + arm, cy),
                strokeWidth = 1.1.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = baseColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                start = Offset(cx, cy - arm),
                end = Offset(cx, cy + arm),
                strokeWidth = 1.1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Minimal hairline strand of twinkling festive bokeh lights along the top edge.
 */
@Composable
fun FestiveTwinklingLightsStrand(
    modifier: Modifier = Modifier,
    bulbCount: Int = 11,
    alphaScale: Float = 1f
) {
    val transition = rememberInfiniteTransition(label = "festive_twinkling_lights")
    val glowPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "lights_glow"
    )

    val palette = remember {
        listOf(
            AmberHighlight,
            ChampagneSecondary,
            AmberPrimary,
            EmeraldMatch.copy(alpha = 0.85f)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || bulbCount < 2) return@Canvas

        val topY = 4.dp.toPx()
        val sag = (h * 0.48f).coerceAtMost(14.dp.toPx())
        val step = w / (bulbCount + 1)

        // Hairline wire strand
        val wirePath = Path().apply {
            moveTo(0f, topY)
            for (i in 0..bulbCount) {
                val x1 = i * step
                val x2 = (i + 1) * step
                val midX = (x1 + x2) * 0.5f
                quadraticTo(midX, topY + sag, x2, topY + (if (i == bulbCount) 0f else sag * 0.35f))
            }
        }
        drawPath(
            path = wirePath,
            color = AmberPrimary.copy(alpha = 0.18f * alphaScale),
            style = Stroke(width = 0.8.dp.toPx())
        )

        // Glowing warm bulbs
        for (i in 1..bulbCount) {
            val bx = i * step
            val by = topY + sag * 0.45f + (if (i % 2 == 0) 2.dp.toPx() else 0f)
            val pulse = ((sin(glowPhase + i * 0.85f) + 1f) * 0.5f)
            val bulbColor = palette[i % palette.size]
            val glowAlpha = (0.12f + pulse * 0.24f) * alphaScale
            val coreAlpha = (0.35f + pulse * 0.55f) * alphaScale

            drawCircle(
                color = bulbColor.copy(alpha = glowAlpha.coerceIn(0f, 1f)),
                radius = 7.5.dp.toPx(),
                center = Offset(bx, by)
            )
            drawCircle(
                color = bulbColor.copy(alpha = coreAlpha.coerceIn(0f, 1f)),
                radius = 2.2.dp.toPx(),
                center = Offset(bx, by)
            )
        }
    }
}

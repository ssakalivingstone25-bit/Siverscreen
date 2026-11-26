package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.util.FestiveSeason
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun FestiveSplashAnimationOverlay(
    season: FestiveSeason,
    onAnimationFinished: () -> Unit
) {
    if (!season.isFestive) {
        LaunchedEffect(Unit) { onAnimationFinished() }
        return
    }

    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(3_000L) // Display custom graphics particle splash for 3s on app entry
        visible = false
        delay(300L)
        onAnimationFinished()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05070D))
        ) {
            val particles = remember {
                List(45) {
                    Particle(
                        x = Random.nextFloat(),
                        y = Random.nextFloat(),
                        speed = Random.nextFloat() * 0.008f + 0.002f,
                        radius = Random.nextFloat() * 6f + 2f,
                        color = if (Random.nextBoolean()) Color(0xFFFFB703) else Color(0xFF06D6A0)
                    )
                }
            }

            var tick by remember { mutableStateOf(0f) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(16L)
                    tick += 0.05f
                }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                particles.forEach { p ->
                    val currentY = (p.y - tick * p.speed) % 1f
                    val actualY = if (currentY < 0f) currentY + 1f else currentY
                    val sway = sin(tick + p.x * 10f) * 15f
                    val actualX = (p.x * w + sway).coerceIn(0f, w)

                    drawCircle(
                        color = p.color.copy(alpha = 0.85f),
                        radius = p.radius,
                        center = Offset(actualX, actualY * h)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                FestiveEntryCelebrationDialog(
                    season = season,
                    onDismiss = {
                        visible = false
                        onAnimationFinished()
                    }
                )
            }
        }
    }
}

private data class Particle(
    val x: Float,
    val y: Float,
    val speed: Float,
    val radius: Float,
    val color: Color
)

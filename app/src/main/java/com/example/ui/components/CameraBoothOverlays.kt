package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CameraBoothFilter
import com.example.model.CameraEmojiLens
import com.example.model.FloatingEmojiBurst
import com.example.model.TrackedFaceOverlay
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun FaceTrackedEmojiOverlay(
    trackedFaces: List<TrackedFaceOverlay>,
    previewWidthPx: Int,
    previewHeightPx: Int,
    activeEmojiLens: CameraEmojiLens,
    activeFilter: CameraBoothFilter,
    filterIntensity: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "booth_ar_anim")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ar_pulse"
    )

    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Real vignette sheen synchronized with active 2025 filter
        val vignetteAlpha = (activeFilter.vignetteAlpha * filterIntensity).coerceIn(0f, 0.45f)
        if (vignetteAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                PrimaryBackground.copy(alpha = vignetteAlpha)
                            )
                        )
                    )
            )
        }

        if (activeEmojiLens != CameraEmojiLens.NONE) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scaleX = if (previewWidthPx > 0) size.width / previewWidthPx.toFloat() else 1f
                val scaleY = if (previewHeightPx > 0) size.height / previewHeightPx.toFloat() else 1f
                val floatOffset = (pulse - 0.5f) * 14f

                if (trackedFaces.isNotEmpty() && activeEmojiLens.needsFaceTracking) {
                    trackedFaces.forEach { face ->
                        val cx = face.centerX * scaleX
                        val cy = ((face.top + face.bottom) / 2f) * scaleY
                        val faceW = (face.width * scaleX).coerceAtLeast(80f)
                        val topY = face.top * scaleY
                        val bottomY = face.bottom * scaleY

                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            nc.save()
                            nc.rotate(-face.headTiltZ, cx, cy)
                            when (activeEmojiLens) {
                                CameraEmojiLens.SHADES_COOL -> {
                                    val eyeY = if (face.leftEyeY != null && face.rightEyeY != null) {
                                        ((face.leftEyeY + face.rightEyeY) / 2f) * scaleY
                                    } else {
                                        topY + (bottomY - topY) * 0.36f
                                    }
                                    textPaint.textSize = (faceW * 0.68f).coerceIn(48f, 360f)
                                    nc.drawText("🕶️", cx, eyeY + textPaint.textSize * 0.34f, textPaint)
                                }
                                CameraEmojiLens.ROYAL_CROWN -> {
                                    textPaint.textSize = (faceW * 0.58f).coerceIn(44f, 320f)
                                    nc.drawText("👑", cx, topY - faceW * 0.08f + floatOffset, textPaint)
                                }
                                CameraEmojiLens.SPARK_SMILE -> {
                                    textPaint.textSize = (faceW * 0.30f).coerceIn(32f, 200f)
                                    nc.drawText("✨", cx - faceW * 0.52f, topY + faceW * 0.14f + floatOffset, textPaint)
                                    nc.drawText("🌟", cx + faceW * 0.52f, topY + faceW * 0.14f - floatOffset, textPaint)
                                    if (face.smilingProbability > 0.55f) {
                                        nc.drawText("💫", cx, topY - faceW * 0.14f - floatOffset, textPaint)
                                        nc.drawText("🤩", cx, bottomY + faceW * 0.18f, textPaint)
                                    }
                                }
                                CameraEmojiLens.HEART_POP -> {
                                    textPaint.textSize = (faceW * 0.32f).coerceIn(32f, 220f)
                                    nc.drawText("🫶", cx - faceW * 0.48f, topY + faceW * 0.12f - floatOffset, textPaint)
                                    nc.drawText("💖", cx + faceW * 0.48f, topY + faceW * 0.12f + floatOffset, textPaint)
                                    if (face.smilingProbability > 0.5f) {
                                        nc.drawText("😍", cx, topY - faceW * 0.12f, textPaint)
                                    }
                                }
                                CameraEmojiLens.FIRE_AURA -> {
                                    textPaint.textSize = (faceW * 0.36f).coerceIn(34f, 220f)
                                    nc.drawText("🔥", cx - faceW * 0.54f, cy - floatOffset, textPaint)
                                    nc.drawText("🔥", cx + faceW * 0.54f, cy + floatOffset, textPaint)
                                    nc.drawText("⚡", cx, topY - faceW * 0.10f, textPaint)
                                }
                                CameraEmojiLens.STARSTRUCK -> {
                                    val eyeY = if (face.leftEyeY != null && face.rightEyeY != null) {
                                        ((face.leftEyeY + face.rightEyeY) / 2f) * scaleY
                                    } else {
                                        topY + (bottomY - topY) * 0.36f
                                    }
                                    val lx = (face.leftEyeX ?: (cx - faceW * 0.2f)) * scaleX
                                    val rx = (face.rightEyeX ?: (cx + faceW * 0.2f)) * scaleX
                                    textPaint.textSize = (faceW * 0.22f).coerceIn(26f, 150f)
                                    nc.drawText("🤩", cx, topY - faceW * 0.08f + floatOffset, textPaint)
                                    nc.drawText("⭐", lx, eyeY + textPaint.textSize * 0.3f, textPaint)
                                    nc.drawText("⭐", rx, eyeY + textPaint.textSize * 0.3f, textPaint)
                                }
                                CameraEmojiLens.STUDIO_HOST -> {
                                    textPaint.textSize = (faceW * 0.38f).coerceIn(34f, 230f)
                                    nc.drawText("🎧", cx, topY - faceW * 0.06f, textPaint)
                                    nc.drawText("🎙️", cx + faceW * 0.44f, bottomY - faceW * 0.05f, textPaint)
                                }
                                else -> Unit
                            }
                            nc.restore()
                        }
                    }
                } else if (activeEmojiLens == CameraEmojiLens.PARTY_2025) {
                    drawIntoCanvas { canvas ->
                        val nc = canvas.nativeCanvas
                        textPaint.textSize = (size.width * 0.10f).coerceIn(48f, 110f)
                        nc.drawText("🥳", size.width * 0.15f, size.height * 0.16f + floatOffset, textPaint)
                        nc.drawText("🎉", size.width * 0.85f, size.height * 0.16f - floatOffset, textPaint)
                        nc.drawText("✨", size.width * 0.15f, size.height * 0.84f - floatOffset, textPaint)
                        nc.drawText("🎊", size.width * 0.85f, size.height * 0.84f + floatOffset, textPaint)
                    }
                }
            }
        }
    }
}

@Composable
fun TikTokEmojiFountainOverlay(
    bursts: List<FloatingEmojiBurst>,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        bursts.forEach { burst ->
            FloatingEmojiItem(
                burst = burst,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx
            )
        }
    }
}

@Composable
private fun FloatingEmojiItem(
    burst: FloatingEmojiBurst,
    containerWidthPx: Float,
    containerHeightPx: Float
) {
    val progress = remember(burst.id) { Animatable(0f) }
    LaunchedEffect(burst.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1950, easing = LinearEasing)
        )
    }

    val p = progress.value
    val baseX = containerWidthPx * burst.laneFraction.coerceIn(0.12f, 0.90f)
    val swayX = sin(p * Math.PI * 2.5).toFloat() * 34f
    val y = containerHeightPx * (0.86f - p * 0.72f)
    val scale = when {
        p < 0.18f -> 0.45f + (p / 0.18f) * 0.85f
        p < 0.45f -> 1.30f - ((p - 0.18f) / 0.27f) * 0.25f
        else -> 1.05f
    }
    val alpha = when {
        p < 0.12f -> p / 0.12f
        p > 0.72f -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
        else -> 1f
    }

    Text(
        text = burst.emoji,
        fontSize = 30.sp,
        modifier = Modifier
            .offset { IntOffset((baseX + swayX).roundToInt(), y.roundToInt()) }
            .scale(scale)
            .alpha(alpha)
    )
}

@Composable
fun CameraBoothFxStrip(
    selectedFilter: CameraBoothFilter,
    filterIntensity: Float,
    selectedEmojiLens: CameraEmojiLens,
    onSelectFilter: (CameraBoothFilter) -> Unit,
    onFilterIntensityChange: (Float) -> Unit,
    onSelectEmojiLens: (CameraEmojiLens) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = 2025 Filters, 1 = AR Emoji Lenses

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoothFxTabPill(
                label = "🎨 2025 Filters",
                selected = activeTab == 0,
                accent = PrimaryGold,
                onClick = { activeTab = 0 },
                testTag = "booth_tab_filters"
            )
            BoothFxTabPill(
                label = "😎 Emoji AR",
                selected = activeTab == 1,
                accent = LiveGreen,
                onClick = { activeTab = 1 },
                testTag = "booth_tab_emoji_ar"
            )
            Spacer(modifier = Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = LiveGreenContainer
            ) {
                Text(
                    text = "FREE 2025",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = LiveGreen,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        AnimatedVisibility(visible = activeTab == 0 && selectedFilter != CameraBoothFilter.NATURAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Depth",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryText,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = filterIntensity,
                    onValueChange = onFilterIntensityChange,
                    valueRange = 0.15f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(selectedFilter.swatchHex),
                        activeTrackColor = Color(selectedFilter.swatchHex)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .testTag("booth_filter_intensity_slider")
                )
                Text(
                    text = "${(filterIntensity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = PrimaryText,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (activeTab == 0) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("booth_filters_carousel")
            ) {
                items(CameraBoothFilter.entries, key = { it.id }) { filter ->
                    val isSelected = filter == selectedFilter
                    val swatchColor = Color(filter.swatchHex)
                    Surface(
                        onClick = { onSelectFilter(filter) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) swatchColor.copy(alpha = 0.24f) else CardSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.75.dp,
                            color = if (isSelected) swatchColor else CharcoalBorder
                        ),
                        modifier = Modifier
                            .width(78.dp)
                            .testTag("booth_filter_${filter.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                swatchColor.copy(alpha = 0.85f),
                                                swatchColor.copy(alpha = 0.35f)
                                            )
                                        )
                                    )
                                    .border(1.dp, PrimaryText.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = filter.emoji, fontSize = 16.sp)
                            }
                            Text(
                                text = filter.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("booth_emoji_lens_carousel")
            ) {
                items(CameraEmojiLens.entries, key = { it.id }) { lens ->
                    val isSelected = lens == selectedEmojiLens
                    Surface(
                        onClick = { onSelectEmojiLens(lens) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) LiveGreenContainer else CardSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.75.dp,
                            color = if (isSelected) LiveGreen else CharcoalBorder
                        ),
                        modifier = Modifier
                            .width(78.dp)
                            .testTag("booth_emoji_lens_${lens.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = lens.iconEmoji, fontSize = 24.sp)
                            Text(
                                text = lens.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoothFxTabPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) accent.copy(alpha = 0.22f) else CardSurface,
        border = BorderStroke(
            width = if (selected) 1.25.dp else 0.75.dp,
            color = if (selected) accent else CharcoalBorder
        ),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = PrimaryText,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

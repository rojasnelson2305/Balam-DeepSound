package com.example.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private val LogoMagenta = Color(0xFFE026FF)
private val LogoViolet = Color(0xFF9B2CFF)
private val LogoPurple = Color(0xFF6B4EFF)
private val TrackDark = Color(0xFF1E1428)

/**
 * Full-screen official splash screen using the exact Balam DeepSound BDS logo PNG.
 * Coordinates a ~2-second smooth entrance and visualizer-style loading bar with real app initialization,
 * waiting longer only if initialization genuinely requires extra time.
 */
@Composable
fun BalamSplashScreen(
    isAppReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.94f) }
    val loadProgress = remember { Animatable(0f) }

    val latestReady by androidx.compose.runtime.rememberUpdatedState(isAppReady)
    val latestOnFinished by androidx.compose.runtime.rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        // Run fade/scale entrance in parallel with the ~2s smooth progress fill
        launch {
            logoAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            )
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            )
        }
        // Smooth progress up to 92% while allowing real initialization to run alongside
        loadProgress.animateTo(
            targetValue = 0.92f,
            animationSpec = tween(durationMillis = 1850, easing = FastOutSlowInEasing),
        )
        // Wait only if real app initialization genuinely needs extra time
        while (!latestReady) {
            delay(60L)
        }
        // Finish the final segment cleanly to 100%
        loadProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        )
        latestOnFinished()
    }

    val infinite = rememberInfiniteTransition(label = "splashVisualizer")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("balam_splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            // Exact official BDS PNG logo — unmodified proportions, colors, and design
            Image(
                painter = painterResource(id = R.drawable.balam_official_logo),
                contentDescription = "Balam DeepSound",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .aspectRatio(1f)
                    .alpha(logoAlpha.value)
                    .scale(logoScale.value)
                    .testTag("splash_logo_image"),
            )

            // Offset subtly closer because the square PNG includes balanced black top/bottom margins
            Spacer(modifier = Modifier.height(4.dp))

            VisualizerLoadingBar(
                progress = loadProgress.value,
                phase = wavePhase,
                modifier = Modifier
                    .offset(y = (-44).dp)
                    .width(220.dp)
                    .height(34.dp)
                    .alpha(logoAlpha.value)
                    .testTag("splash_visualizer_bar"),
            )
        }
    }
}

@Composable
private fun VisualizerLoadingBar(
    progress: Float,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barCount = 26
        val gap = 3.dp.toPx()
        val barW = ((w - gap * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())
        val barTrackHeight = 3.dp.toPx()
        val baselineY = h - barTrackHeight - 2.dp.toPx()

        // Minimalist visualizer spectrum bars above the thin progress track
        val activeBrush = Brush.horizontalGradient(
            colors = listOf(LogoMagenta, LogoViolet, LogoPurple),
            startX = 0f,
            endX = w,
        )

        for (i in 0 until barCount) {
            val normX = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val isActive = normX <= clampedProgress
            val x = i * (barW + gap)

            // Envelope keeps the center slightly taller and edges elegant
            val envelope = 0.45f + 0.55f * sin(normX * PI).toFloat()
            val motion = 0.5f + 0.5f * sin(phase + i * 0.55f)
            val targetH = if (isActive) {
                (5.dp.toPx() + (h - 11.dp.toPx()) * envelope * (0.35f + 0.65f * motion))
            } else {
                3.dp.toPx()
            }

            drawRoundRect(
                brush = if (isActive) activeBrush else Brush.horizontalGradient(listOf(TrackDark, TrackDark)),
                topLeft = Offset(x, baselineY - targetH),
                size = Size(barW, targetH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                alpha = if (isActive) 0.95f else 0.7f,
            )
        }

        // Sleek bottom progress rail
        val railTop = h - barTrackHeight
        drawRoundRect(
            color = TrackDark,
            topLeft = Offset(0f, railTop),
            size = Size(w, barTrackHeight),
            cornerRadius = CornerRadius(barTrackHeight / 2f, barTrackHeight / 2f),
        )
        if (clampedProgress > 0f) {
            drawRoundRect(
                brush = activeBrush,
                topLeft = Offset(0f, railTop),
                size = Size(w * clampedProgress, barTrackHeight),
                cornerRadius = CornerRadius(barTrackHeight / 2f, barTrackHeight / 2f),
            )
        }
    }
}

package com.vylo.downloader.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vylo.downloader.R
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.theme.LocalVyloVisualPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VyloSplashScreen(onFinished: () -> Unit) {
    val colors = LocalVyloColors.current
    val visuals = LocalVyloVisualPrefs.current

    val mergeProgress = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.45f) }
    val logoAlpha = remember { Animatable(0f) }
    val reflectionX = remember { Animatable(-0.6f) }
    val textAlpha = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        if (visuals.reducedMotion) {
            mergeProgress.snapTo(1f)
            logoScale.snapTo(1f)
            logoAlpha.snapTo(1f)
            textAlpha.snapTo(1f)
            delay(250L)
            onFinished()
            return@LaunchedEffect
        }

        // 1. Floating gradient bubbles emerge & converge into center
        mergeProgress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        // 2. Bubbles morph into the VYLO logo with spring bounce + subtle reflection sweep
        launch { logoAlpha.animateTo(1f, tween(220)) }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
            )
        }
        launch {
            delay(140L)
            reflectionX.animateTo(1.6f, tween(480, easing = FastOutSlowInEasing))
        }
        launch {
            delay(180L)
            textAlpha.animateTo(1f, tween(340))
        }
        delay(820L)
        exitAlpha.animateTo(0f, tween(260))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(exitAlpha.value)
            .background(
                Brush.verticalGradient(
                    listOf(colors.background, Color(0xFF0A0817))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Converging floating gradient bubbles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = mergeProgress.value
            val cx = size.width / 2f
            val cy = size.height / 2f - 36.dp.toPx()
            val inv = 1f - p
            val bubbleAlpha = (1f - p * 0.72f).coerceIn(0f, 1f)

            val defs = listOf(
                Triple(Offset(cx - 170.dp.toPx() * inv, cy - 150.dp.toPx() * inv), 56.dp.toPx(), colors.primary),
                Triple(Offset(cx + 165.dp.toPx() * inv, cy - 120.dp.toPx() * inv), 48.dp.toPx(), colors.secondary),
                Triple(Offset(cx - 140.dp.toPx() * inv, cy + 160.dp.toPx() * inv), 42.dp.toPx(), colors.tertiary),
                Triple(Offset(cx + 150.dp.toPx() * inv, cy + 145.dp.toPx() * inv), 52.dp.toPx(), colors.indigo)
            )
            defs.forEach { (center, baseRadius, col) ->
                val r = baseRadius * (1f + p * 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(col.copy(alpha = 0.65f * bubbleAlpha), Color.Transparent),
                        center = center,
                        radius = r * 1.9f
                    ),
                    radius = r * 1.9f,
                    center = center
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
                    .clip(RoundedCornerShape(30.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_vylo_logo),
                    contentDescription = "VYLO Logo",
                    modifier = Modifier.fillMaxSize()
                )
                // Subtle glass reflection sweep
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val x = size.width * reflectionX.value
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.35f),
                                Color.Transparent
                            ),
                            start = Offset(x - 60f, 0f),
                            end = Offset(x + 60f, size.height)
                        )
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = "VYLO",
                modifier = Modifier.alpha(textAlpha.value),
                style = MaterialTheme.typography.displayLarge.copy(
                    brush = colors.accentBrush,
                    letterSpacing = 6.sp,
                    fontWeight = FontWeight.Black
                )
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Paste. Download. Enjoy.",
                modifier = Modifier.alpha(textAlpha.value),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = colors.onSurfaceMuted,
                    letterSpacing = 0.8.sp
                )
            )
        }
    }
}

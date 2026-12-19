package com.vylo.downloader.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vylo.core.Platform
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.theme.LocalVyloVisualPrefs
import kotlin.math.cos
import kotlin.math.sin

enum class VyloTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    DOWNLOADS("Downloads", Icons.Rounded.Download),
    LIBRARY("Library", Icons.Rounded.VideoLibrary),
    TOOLS("Tools", Icons.Rounded.AutoAwesome),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun AnimatedMeshBackground(modifier: Modifier = Modifier) {
    val colors = LocalVyloColors.current
    val visuals = LocalVyloVisualPrefs.current

    val phase = if (visuals.bubblesEnabled && visuals.motionEnabled) {
        val transition = rememberInfiniteTransition(label = "mesh")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = (18000f / visuals.animationIntensity.factor).toInt().coerceAtLeast(8000),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        ).value
    } else 0.7f

    Box(modifier = modifier.fillMaxSize().background(colors.background)) {
        if (visuals.bubblesEnabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val orbs = listOf(
                    Triple(0.18f + 0.08f * cos(phase), 0.14f + 0.06f * sin(phase), w * 0.56f),
                    Triple(0.84f + 0.07f * sin(phase * 1.1f), 0.22f + 0.08f * cos(phase), w * 0.48f),
                    Triple(0.75f + 0.09f * cos(phase * 0.8f + 1.2f), 0.78f + 0.07f * sin(phase * 0.9f), w * 0.58f),
                    Triple(0.20f + 0.07f * sin(phase * 0.7f + 2.4f), 0.74f + 0.06f * cos(phase * 1.2f), w * 0.44f)
                )
                orbs.forEachIndexed { idx, (fx, fy, radius) ->
                    val c = colors.bubbleColors[idx % colors.bubbleColors.size]
                    val center = Offset(w * fx, h * fy)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(c, Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
            }
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    highlightBorder: Boolean = false,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalVyloColors.current
    val visuals = LocalVyloVisualPrefs.current
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(cornerRadius)

    val fillColor = if (visuals.glassEffectsEnabled) colors.glassFill else colors.surface
    val borderBrush = if (highlightBorder) {
        colors.accentBrush
    } else {
        Brush.linearGradient(
            listOf(
                colors.glassBorder.copy(alpha = if (colors.isDark) 0.34f else 0.45f),
                colors.glassBorder.copy(alpha = if (colors.isDark) 0.12f else 0.22f)
            )
        )
    }

    val clickableMod = if (onClick != null) {
        Modifier.clickable {
            if (visuals.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    } else Modifier

    Box(
        modifier = modifier
            .shadow(
                elevation = if (colors.isDark) 12.dp else 8.dp,
                shape = shape,
                ambientColor = colors.primary.copy(alpha = 0.22f),
                spotColor = colors.secondary.copy(alpha = 0.18f)
            )
            .clip(shape)
            .background(fillColor)
            .border(
                border = BorderStroke(if (highlightBorder) 1.5.dp else 1.dp, borderBrush),
                shape = shape
            )
            .then(clickableMod)
            .padding(padding),
        content = content
    )
}

@Composable
fun LiquidGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 56.dp
) {
    val colors = LocalVyloColors.current
    val visuals = LocalVyloVisualPrefs.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && visuals.motionEnabled) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "btnScale"
    )

    val shimmerOffset = if (visuals.motionEnabled && enabled && !loading) {
        rememberInfiniteTransition(label = "shimmer").animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerX"
        ).value
    } else -1f

    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .scale(scale)
            .height(height)
            .shadow(
                elevation = if (enabled) 16.dp else 0.dp,
                shape = shape,
                ambientColor = colors.primary.copy(alpha = 0.45f),
                spotColor = colors.secondary.copy(alpha = 0.40f)
            )
            .clip(shape)
            .background(
                if (enabled) colors.accentBrush
                else Brush.linearGradient(listOf(colors.surfaceVariant, colors.surfaceVariant))
            )
            .border(1.dp, Color.White.copy(alpha = if (enabled) 0.35f else 0.08f), shape)
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interactionSource,
                indication = null
            ) {
                if (visuals.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (shimmerOffset >= 0f && enabled && !loading) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val x = size.width * shimmerOffset
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                        start = Offset(x - 120f, 0f),
                        end = Offset(x + 120f, size.height)
                    )
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 20.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (enabled) Color.White else colors.onSurfaceMuted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = if (enabled) Color.White else colors.onSurfaceMuted,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PlatformPill(
    platform: Platform,
    modifier: Modifier = Modifier,
    active: Boolean = true
) {
    val (tint, icon, label) = when (platform) {
        Platform.INSTAGRAM -> Triple(Color(0xFFEC4899), Icons.Rounded.AutoAwesome, "Instagram")
        Platform.YOUTUBE -> Triple(Color(0xFFEF4444), Icons.Rounded.PlayCircle, "YouTube")
        Platform.DIRECT_MEDIA -> Triple(Color(0xFF22D3EE), Icons.Rounded.Link, "Direct Media")
        Platform.UNKNOWN -> Triple(Color(0xFF94A3B8), Icons.Rounded.Link, "Unknown")
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = if (active) 0.18f else 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = if (active) 0.6f else 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = if (active) tint else tint.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

@Composable
fun AnimatedCircularProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    strokeWidth: Dp = 4.dp,
    centerLabel: String? = null
) {
    val colors = LocalVyloColors.current
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(320),
        label = "dlProgress"
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            drawArc(
                color = colors.onSurfaceMuted.copy(alpha = 0.18f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(colors.primary, colors.secondary, colors.tertiary, colors.primary)),
                startAngle = -90f,
                sweepAngle = animProgress * 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = centerLabel ?: "${(animProgress * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall.copy(
                color = colors.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        )
    }
}

@Composable
fun FloatingBottomNavBar(
    selectedTab: VyloTab,
    activeDownloadCount: Int,
    onSelect: (VyloTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVyloColors.current
    val visuals = LocalVyloVisualPrefs.current
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        val barShape = RoundedCornerShape(28.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 20.dp,
                    shape = barShape,
                    ambientColor = colors.primary.copy(alpha = 0.30f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(barShape)
                .background(colors.glassFill.copy(alpha = if (colors.isDark) 0.86f else 0.94f))
                .border(1.dp, colors.cardBorderBrush, barShape)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VyloTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val scale by animateFloatAsState(
                    targetValue = if (isSelected && visuals.motionEnabled) 1.06f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "tabScale"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) Color.White else colors.onSurfaceMuted,
                    label = "tabTint"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .scale(scale)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (isSelected) colors.accentBrush
                            else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (visuals.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier.size(21.dp)
                            )
                            if (tab == VyloTab.DOWNLOADS && activeDownloadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else colors.secondary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (activeDownloadCount > 9) "9+" else activeDownloadCount.toString(),
                                        color = if (isSelected) colors.primary else Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            color = iconTint,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}

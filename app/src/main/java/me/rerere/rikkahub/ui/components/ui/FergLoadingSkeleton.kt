package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.ui.theme.LocalUiStyle
import kotlin.math.ceil

/**
 * Port of Ferngeist's `ChatLoadingSkeleton` (MIT-licensed): a shimmer transcript
 * placeholder mirroring user-right / assistant-left rhythm, dissolving toward the
 * bottom edge. Freezes shimmer when `LocalUiStyle.current.motionScale == 0f`.
 */
@Composable
fun FergLoadingSkeleton(
    listTopPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = LocalUiStyle.current.motionScale > 0f
    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val sweepWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val lineBrush = rememberFergSkeletonBrush(sweepWidthPx, motionEnabled)
        val contentTopPadding = listTopPadding + 24.dp
        val passes = ceil((maxHeight - contentTopPadding) / SkeletonPatternHeight)
            .toInt()
            .coerceIn(1, SKELETON_MAX_PASSES)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, top = contentTopPadding, end = 16.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Transparent, Color.Black),
                        ),
                        blendMode = BlendMode.DstOut,
                    )
                },
            verticalArrangement = Arrangement.spacedBy(SkeletonGroupGap),
        ) {
            repeat(passes) {
                SkeletonPattern.forEach { spec ->
                    Column(
                        modifier = Modifier.fillMaxWidth(spec.widthFraction)
                            .align(spec.alignment),
                        verticalArrangement = Arrangement.spacedBy(SkeletonLineGap),
                    ) {
                        spec.lineFractions.forEach { fraction ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(SkeletonLineHeight)
                                    .background(lineBrush, CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberFergSkeletonBrush(sweepWidthPx: Float, motionEnabled: Boolean): Brush {
    val base = MaterialTheme.colorScheme.surfaceContainerHighest
    if (!motionEnabled) return Brush.linearGradient(listOf(base, base))
    val highlight = MaterialTheme.colorScheme.surfaceContainerLow
    val transition = rememberInfiniteTransition(label = "FergSkeletonShimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(SKELETON_SHIMMER_MILLIS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "FergSkeletonSweep",
    )
    val startX = (progress * (sweepWidthPx + SKELETON_SHIMMER_BAND_PX)) - SKELETON_SHIMMER_BAND_PX
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(startX, 0f),
        end = Offset(startX + SKELETON_SHIMMER_BAND_PX, 0f),
    )
}

private data class SkeletonMessageSpec(
    val alignment: Alignment.Horizontal,
    val widthFraction: Float,
    val lineFractions: List<Float>,
)

private const val SKELETON_SHIMMER_BAND_PX = 200f
private const val SKELETON_SHIMMER_MILLIS = 800
private const val SKELETON_MAX_PASSES = 16
private val SkeletonLineHeight = 12.dp
private val SkeletonLineGap = 8.dp
private val SkeletonGroupGap = 20.dp
private val SkeletonUserLine = listOf(1f)
private val SkeletonAssistantPrimary = listOf(1f, 0.92f, 0.78f, 0.6f)
private val SkeletonAssistantExtended = listOf(1f, 0.95f, 0.88f, 0.97f, 0.9f, 0.86f, 0.5f)
private val SkeletonPattern = listOf(
    SkeletonMessageSpec(Alignment.End, 0.5f, SkeletonUserLine),
    SkeletonMessageSpec(Alignment.Start, 1f, SkeletonAssistantPrimary),
    SkeletonMessageSpec(Alignment.End, 0.38f, SkeletonUserLine),
    SkeletonMessageSpec(Alignment.Start, 1f, SkeletonAssistantExtended),
    SkeletonMessageSpec(Alignment.End, 0.44f, SkeletonUserLine),
    SkeletonMessageSpec(Alignment.Start, 1f, SkeletonAssistantPrimary),
)
private val SkeletonPatternHeight: Dp = SkeletonPattern.fold(SkeletonGroupGap * SkeletonPattern.size) { total, msg ->
    total + SkeletonLineHeight * msg.lineFractions.size + SkeletonLineGap * (msg.lineFractions.size - 1)
}

package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.sp
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.theme.LocalUiStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Port of Ferngeist's `StreamingIndicator` + `WorkingEllipsis` (MIT-licensed):
 * an M3 Expressive morphing [LoadingIndicator] beside a calm status verb (or the
 * live [processingStatus] when present) and three baseline-hopping dots.
 *
 * Honors [LocalUiStyle.current.motionScale]: motionScale == 0 freezes the ellipsis
 * at its resting frame where all three dots sit level.
 */
@Composable
fun FergStreamingIndicator(
    processingStatus: String?,
    modifier: Modifier = Modifier,
    baseColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
) {
    val context = LocalContext.current
    val verb = remember(processingStatus, context) {
        if (!processingStatus.isNullOrBlank()) {
            processingStatus
        } else {
            val verbs = context.resources.getStringArray(R.array.ferg_spinner_verbs)
            verbs.random()
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingIndicator(
            modifier = Modifier.size(28.dp),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(8.dp))
        Row {
            Text(
                text = verb,
                style = MaterialTheme.typography.bodySmall,
                color = baseColor,
                modifier = Modifier.alignByBaseline(),
            )
            FergWorkingEllipsis(
                color = baseColor,
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/**
 * Three dots that hop in left-to-right, rest level, fade out together, and repeat.
 * Adapted directly from Ferngeist's `WorkingEllipsis.kt` (MIT).
 */
@Composable
fun FergWorkingEllipsis(
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    fontSize: TextUnit = LocalTextStyle.current.fontSize,
) {
    val motionEnabled = LocalUiStyle.current.motionScale > 0f
    val emPx = with(LocalDensity.current) {
        (if (fontSize.isUnspecified) FallbackFontSize else fontSize).toPx()
    }
    val startMs = if (LocalInspectionMode.current) ELLIPSIS_REST_MS else 0f
    val clock: State<Float>? = if (!motionEnabled) {
        null
    } else {
        rememberInfiniteTransition(label = "FergWorkingEllipsis").animateFloat(
            initialValue = startMs,
            targetValue = startMs + ELLIPSIS_PERIOD_MS,
            animationSpec = infiniteRepeatable(
                tween(ELLIPSIS_PERIOD_MS.toInt(), easing = LinearEasing),
            ),
            label = "FergWorkingEllipsisClock",
        )
    }
    val diameter = emPx * DOT_DIAMETER_EM
    val pitch = emPx * DOT_PITCH_EM
    val lead = pitch - diameter
    val liftPx = diameter * HOP_HEIGHT_DIAMETERS
    Spacer(
        modifier
            .layout { measurable, _ ->
                val width = (lead + 2 * pitch + diameter).roundToInt()
                val height = (diameter + liftPx).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height, mapOf(FirstBaseline to height)) { placeable.place(0, 0) }
            }
            .drawBehind {
                val time = clock?.value ?: ELLIPSIS_REST_MS
                repeat(DOT_COUNT) { index ->
                    val frame = ellipsisDotFrame(index, time)
                    if (frame.alpha <= 0f) return@repeat
                    val x = lead + diameter / 2 + index * pitch
                    drawCircle(
                        color = color.copy(alpha = color.alpha * frame.alpha),
                        radius = diameter / 2,
                        center = Offset(
                            x = if (layoutDirection == LayoutDirection.Rtl) size.width - x else x,
                            y = size.height - diameter / 2 - frame.lift * liftPx,
                        ),
                    )
                }
            },
    )
}

private data class DotFrame(val alpha: Float, val lift: Float)

private fun ellipsisDotFrame(index: Int, timeMs: Float): DotFrame {
    val time = timeMs.mod(ELLIPSIS_PERIOD_MS)
    val local = time - index * DOT_STAGGER_MS
    if (local < 0f) return DotFrame(alpha = 0f, lift = 0f)
    val fadeIn = (local / FADE_IN_MS).coerceAtMost(1f)
    val fadeOut = 1f - ((time - FADE_OUT_START_MS) / FADE_OUT_MS).coerceIn(0f, 1f)
    return DotFrame(alpha = minOf(fadeIn, fadeOut), lift = hopLift(local / HOP_MS))
}

private fun hopLift(progress: Float): Float = when {
    progress >= 1f -> 0f
    progress < HOP_PEAK_FRACTION -> {
        val rise = 1f - progress / HOP_PEAK_FRACTION
        1f - rise * rise
    }
    else -> {
        val fall = (progress - HOP_PEAK_FRACTION) / (1f - HOP_PEAK_FRACTION)
        (1f + cos(PI.toFloat() * fall)) / 2f
    }
}

private const val ELLIPSIS_PERIOD_MS = 1500f
private const val ELLIPSIS_REST_MS = 1060f
private const val DOT_COUNT = 3
private const val DOT_STAGGER_MS = 280f
private const val FADE_IN_MS = 160f
private const val HOP_MS = 400f
private const val HOP_PEAK_FRACTION = 0.4f
private const val FADE_OUT_START_MS = 1160f
private const val FADE_OUT_MS = 180f
private const val DOT_DIAMETER_EM = 0.17f
private const val DOT_PITCH_EM = 0.27f
private const val HOP_HEIGHT_DIAMETERS = 0.5f
private val FallbackFontSize = 14.sp

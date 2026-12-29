package me.rerere.rikkahub.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Pure rules behind the Look & Feel sliders (corner / spacing / motion / blur scales).
 * Stored values are clamped on read so corrupt or out-of-range persisted values stay safe,
 * mirroring [FontScale].
 */
object UiStyleMath {
    val CORNER_RANGE: ClosedFloatingPointRange<Float> = 0.5f..2.0f
    val SPACING_RANGE: ClosedFloatingPointRange<Float> = 0.75f..1.5f
    val MOTION_RANGE: ClosedFloatingPointRange<Float> = 0f..2.0f
    val BLUR_RANGE: IntRange = 0..100
    const val DEFAULT_CORNER = 1.0f
    const val DEFAULT_SPACING = 1.0f
    const val DEFAULT_MOTION = 1.0f
    const val DEFAULT_BLUR = 50

    /** Round to a whole percent and clamp; NaN/∞ fall back to [fallback] (clamped). */
    fun snap(value: Float, range: ClosedFloatingPointRange<Float>, fallback: Float): Float {
        if (value.isNaN() || value.isInfinite()) return fallback.coerceIn(range)
        return ((value * 100f).roundToInt() / 100f).coerceIn(range)
    }

    fun snapInt(value: Int, range: IntRange, fallback: Int): Int =
        value.coerceIn(range).takeIf { !value.toFloat().isNaN() } ?: fallback

    /**
     * Material3 default shape scale: extraSmall 4 / small 8 / medium 12 / large 16 / extraLarge 28.
     * [cornerScale] multiplies each radius with a per-slot cap so extreme scales stay usable
     * (caps allow a rounder-but-not-comical look up to 2x). [pillButtons] pins the small slot
     * (buttons, chips) to a full pill, the signature Expressive control look.
     */
    fun scaledShapes(cornerScale: Float, pillButtons: Boolean): Shapes {
        val s = snap(cornerScale, CORNER_RANGE, DEFAULT_CORNER)
        fun slot(default: Int, max: Int): RoundedCornerShape =
            RoundedCornerShape((default * s).coerceAtMost(max.toFloat()).dp)
        return Shapes(
            extraSmall = slot(4, 12),
            small = if (pillButtons) RoundedCornerShape(50) else slot(8, 16),
            medium = slot(12, 24),
            large = slot(16, 28),
            extraLarge = slot(28, 40),
        )
    }

    /**
     * Duration for authored motion at [motionScale] speed: 0 = motion off (instant), 1 = authored
     * duration, >1 = proportionally faster. Clamp guards negative/corrupt values.
     */
    fun motionMillis(millis: Int, motionScale: Float): Int {
        if (millis <= 0) return millis
        val s = motionScale.coerceIn(0f, 2.0f).takeUnless { it.isNaN() } ?: 1f
        if (s == 0f) return 0
        return (millis / s).roundToInt().coerceAtLeast(16)
    }

    /** Blur intensity 0..100 to the 0..1 fraction blur surfaces use; 0 disables blur. */
    fun blurFraction(blurStrength: Int): Float = snapInt(blurStrength, BLUR_RANGE, DEFAULT_BLUR) / 100f
}

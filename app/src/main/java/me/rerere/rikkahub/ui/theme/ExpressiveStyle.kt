package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.Shapes
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.datastore.UiStylePreset
import me.rerere.rikkahub.data.datastore.UiStyleSettings

/**
 * The look-and-feel values resolved from [UiStyleSettings], provided app-wide by
 * [RikkahubTheme] through [LocalUiStyle]. Screens read this instead of hardcoding
 * shapes / spacing / durations, so the Look & Feel sliders retheme every screen live.
 */
data class UiStyle(
    val preset: UiStylePreset,
    /** MaterialTheme.shapes already scaled (and pill-pinned) per the settings. */
    val shapes: Shapes,
    /** Raw corner scale, for sites that compute their own radii via [corner]. */
    val cornerScale: Float,
    /** Multiplied shared content padding / card gap; use with `PaddingValues(...)` math. */
    val spacingScale: Float,
    /** Multiplier for authored animation durations; 0 = motion off. */
    val motionScale: Float,
    /** Google Sans Flex emphasized typography is active. */
    val emphasizedTypography: Boolean,
    /** Small interactive controls (buttons/chips) are full pills. */
    val pillButtons: Boolean,
    /** 0..1 fraction for surfaces that opt into blur; 0 disables blur. */
    val blurFraction: Float,
) {
    /** Shared screen content padding, scaled. */
    val contentPadding: Dp get() = (16 * spacingScale).dp

    /** Card / group gap, scaled. */
    val cardGap: Dp get() = (12 * spacingScale).dp

    /** Authored duration, scaled (0 when motion is off). */
    fun millis(millis: Int): Int = UiStyleMath.motionMillis(millis, motionScale)

    /** Authored dp corner radius, scaled by [cornerScale] (capped so extremes stay usable). */
    fun corner(dp: Int): Dp =
        (dp * cornerScale).coerceAtMost(40f).dp

    /** Convenience flag: active preset is Ferg (Ferngeist component recreation). */
    val isFerg: Boolean get() = preset == UiStylePreset.FERG

    companion object {
        val Default = UiStyle(
            preset = UiStylePreset.CLASSIC,
            shapes = UiStyleMath.scaledShapes(UiStyleMath.DEFAULT_CORNER, pillButtons = false),
            cornerScale = UiStyleMath.DEFAULT_CORNER,
            spacingScale = UiStyleMath.DEFAULT_SPACING,
            motionScale = UiStyleMath.DEFAULT_MOTION,
            emphasizedTypography = false,
            pillButtons = false,
            blurFraction = 0f,
        )
    }
}

val LocalUiStyle = staticCompositionLocalOf { UiStyle.Default }

/** Resolve stored settings into the active style; clamps via [UiStyleMath]. */
fun resolveUiStyle(settings: UiStyleSettings): UiStyle = UiStyle(
    preset = settings.preset,
    shapes = UiStyleMath.scaledShapes(settings.cornerScale, settings.pillButtons),
    cornerScale = UiStyleMath.snap(
        settings.cornerScale, UiStyleMath.CORNER_RANGE, UiStyleMath.DEFAULT_CORNER
    ),
    spacingScale = UiStyleMath.snap(
        settings.spacingScale, UiStyleMath.SPACING_RANGE, UiStyleMath.DEFAULT_SPACING
    ),
    motionScale = settings.motionScale.coerceIn(UiStyleMath.MOTION_RANGE).takeUnless { it.isNaN() }
        ?: UiStyleMath.DEFAULT_MOTION,
    emphasizedTypography = settings.preset != UiStylePreset.CLASSIC && settings.emphasizedTypography,
    pillButtons = settings.pillButtons,
    blurFraction = UiStyleMath.blurFraction(settings.blurStrength),
)

/** Convenience: does [displaySetting] want the emphasized typography? */
fun DisplaySetting.wantsEmphasizedTypography(): Boolean =
    uiStyle.preset != UiStylePreset.CLASSIC && uiStyle.emphasizedTypography

/** Mini shape preview for a preset card in the Look & Feel page. */
data class UiStylePresetPreview(val cardShape: androidx.compose.ui.graphics.Shape, val buttonShape: androidx.compose.ui.graphics.Shape)

fun UiStylePresetPreview(preset: UiStylePreset): UiStylePresetPreview = when (preset) {
    UiStylePreset.EXPRESSIVE -> UiStylePresetPreview(
        cardShape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        buttonShape = androidx.compose.foundation.shape.RoundedCornerShape(50),
    )
    UiStylePreset.FERG -> UiStylePresetPreview(
        cardShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        buttonShape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    )
    UiStylePreset.CLASSIC -> UiStylePresetPreview(
        cardShape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
        buttonShape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    )
}

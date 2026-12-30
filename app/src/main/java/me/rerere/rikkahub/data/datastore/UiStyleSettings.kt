package me.rerere.rikkahub.data.datastore

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The overall look of the app.
 *
 * [CLASSIC] is the stock Material3 look (default shapes, default typography).
 * [EXPRESSIVE] is the Bold-Expressive identity: bigger corner radii, Google Sans Flex
 * emphasized headings, pill buttons/chips.
 *
 * Default is [EXPRESSIVE]; settings written before this field existed also read back as
 * expressive so the new look lands without an extra toggle flip (same precedent as
 * [PopupMenuStyle]).
 */
@Serializable
enum class UiStylePreset {
    @SerialName("classic")
    CLASSIC,

    @SerialName("expressive")
    EXPRESSIVE,

    /**
     * Ferg: the Ferngeist look (MIT, github.com/arafatamim/Ferngeist). Anybody variable
     * headings + Epilogue body, fern-green pairing, moderate corners. Fonts bundled in
     * res/font (ferg_*.ttf); colors via the "ferg" preset theme.
     */
    @SerialName("ferg")
    FERG,
}

/**
 * Global look-and-feel controls behind the Look & Feel settings page. A preset sets the
 * starting values; every field stays individually overridable afterwards.
 *
 * Scales are multipliers on the Material defaults and are clamped on read by
 * [me.rerere.rikkahub.ui.theme.UiStyleMath], so corrupt or out-of-range stored values are safe.
 */
@Serializable
data class UiStyleSettings(
    val preset: UiStylePreset = UiStylePreset.EXPRESSIVE,
    /** Multiplier on the shape corner radii (MaterialTheme.shapes). */
    val cornerScale: Float = 1.0f,
    /** Multiplier on the shared screen content padding / card gaps. */
    val spacingScale: Float = 1.0f,
    /** Multiplier on authored animation durations; 0 = motion off (reduced-motion mode). */
    val motionScale: Float = 1.0f,
    /** Google Sans Flex emphasized (bolder, rounder) heading + label styles. */
    val emphasizedTypography: Boolean = true,
    /** Full-pill buttons, chips and small interactive controls. */
    val pillButtons: Boolean = true,
    /** Blur/glass intensity for the surfaces that already opt into blur (0..100). */
    val blurStrength: Int = 50,
)

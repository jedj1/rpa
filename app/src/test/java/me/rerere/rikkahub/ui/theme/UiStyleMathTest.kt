package me.rerere.rikkahub.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.datastore.UiStylePreset
import me.rerere.rikkahub.data.datastore.UiStyleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiStyleMathTest {

    private val eps = 1e-6f

    // CornerSize.toPx at density 1 with a 100x100 box: dp radii read back as-is,
    // percent sizes read back as percent-of-100.
    private fun radius(shape: RoundedCornerShape): Float =
        shape.topStart.toPx(Size(100f, 100f), Density(1f))

    @Test
    fun `new settings default to expressive`() {
        val d = DisplaySetting()
        assertEquals(UiStylePreset.EXPRESSIVE, d.uiStyle.preset)
        assertEquals(1.0f, d.uiStyle.cornerScale, eps)
        assertEquals(1.0f, d.uiStyle.spacingScale, eps)
        assertEquals(1.0f, d.uiStyle.motionScale, eps)
        assertEquals(50, d.uiStyle.blurStrength)
        assertTrue(d.uiStyle.emphasizedTypography)
        assertTrue(d.uiStyle.pillButtons)
    }

    @Test
    fun `snap clamps scales and repairs corrupt values`() {
        assertEquals(0.5f, UiStyleMath.snap(0.1f, UiStyleMath.CORNER_RANGE, UiStyleMath.DEFAULT_CORNER), eps)
        assertEquals(2.0f, UiStyleMath.snap(9f, UiStyleMath.CORNER_RANGE, UiStyleMath.DEFAULT_CORNER), eps)
        assertEquals(1.0f, UiStyleMath.snap(Float.NaN, UiStyleMath.SPACING_RANGE, UiStyleMath.DEFAULT_SPACING), eps)
        assertEquals(0.87f, UiStyleMath.snap(0.8712f, UiStyleMath.SPACING_RANGE, UiStyleMath.DEFAULT_SPACING), eps)
    }

    @Test
    fun `scaled shapes multiply defaults and cap extremes`() {
        val shapes = UiStyleMath.scaledShapes(1.0f, pillButtons = false)
        // Material3 defaults: extraSmall 4, small 8, medium 12, large 16, extraLarge 28
        assertEquals(4f, radius(shapes.extraSmall as RoundedCornerShape), eps)
        assertEquals(28f, radius(shapes.extraLarge as RoundedCornerShape), eps)

        val big = UiStyleMath.scaledShapes(2.0f, pillButtons = false)
        assertEquals(8f, radius(big.extraSmall as RoundedCornerShape), eps)
        // extraLarge caps at 40 even at 2x (28 * 2 = 56 > cap)
        assertEquals(40f, radius(big.extraLarge as RoundedCornerShape), eps)

        // pillButtons pins the small slot to a full pill (50% corner size)
        val pill = UiStyleMath.scaledShapes(1.0f, pillButtons = true)
        assertEquals(50f, radius(pill.small as RoundedCornerShape), eps)
    }

    @Test
    fun `motion scale scales durations and zero disables`() {
        assertEquals(200, UiStyleMath.motionMillis(200, 1.0f))
        assertEquals(100, UiStyleMath.motionMillis(200, 2.0f))
        assertEquals(400, UiStyleMath.motionMillis(200, 0.5f))
        assertEquals(0, UiStyleMath.motionMillis(200, 0f))
        // corrupt scales coerce into range: negative lands on the floor 0 (= motion off),
        // NaN falls back to normal speed
        assertEquals(0, UiStyleMath.motionMillis(200, -3f))
        assertEquals(200, UiStyleMath.motionMillis(200, Float.NaN))
        // never returns a degenerate sub-frame duration
        assertEquals(16, UiStyleMath.motionMillis(10, 1.0f))
    }

    @Test
    fun `blur fraction maps into unit range`() {
        assertEquals(0.5f, UiStyleMath.blurFraction(50), eps)
        assertEquals(0f, UiStyleMath.blurFraction(0), eps)
        assertEquals(1f, UiStyleMath.blurFraction(100), eps)
        // out-of-range = corrupt value: falls back to the default 50% (same philosophy as
        // FontScale.snap), never the clamp endpoints
        assertEquals(0.5f, UiStyleMath.blurFraction(-20), eps)
        assertEquals(0.5f, UiStyleMath.blurFraction(500), eps)
        assertEquals(30, UiStyleMath.snapInt(30, UiStyleMath.BLUR_RANGE, UiStyleMath.DEFAULT_BLUR))
        assertEquals(50, UiStyleMath.snapInt(-20, UiStyleMath.BLUR_RANGE, UiStyleMath.DEFAULT_BLUR))
    }

    @Test
    fun `resolveUiStyle honors preset and fields`() {
        val expressive = resolveUiStyle(UiStyleSettings())
        assertTrue(expressive.emphasizedTypography)
        assertTrue(expressive.pillButtons)

        val classic = resolveUiStyle(UiStyleSettings(preset = UiStylePreset.CLASSIC))
        assertFalse(classic.emphasizedTypography)

        val custom = resolveUiStyle(
            UiStyleSettings(preset = UiStylePreset.CLASSIC, emphasizedTypography = true)
        )
        // emphasized type is a preset-gated toggle: CLASSIC never gets it
        assertFalse(custom.emphasizedTypography)
    }

    @Test
    fun `wantsEmphasizedTypography follows settings`() {
        assertTrue(DisplaySetting().wantsEmphasizedTypography())
        assertFalse(
            DisplaySetting(uiStyle = UiStyleSettings(preset = UiStylePreset.CLASSIC))
                .wantsEmphasizedTypography()
        )
    }

    @Test
    fun `ferg preset resolves like expressive (emphasized on, pill follow settings)`() {
        val ferg = resolveUiStyle(UiStyleSettings(preset = UiStylePreset.FERG))
        assertTrue(ferg.emphasizedTypography)
        assertTrue(ferg.pillButtons)

        // ...and the CLASSIC gate still holds with the wider non-classic set
        val classic = resolveUiStyle(UiStyleSettings(preset = UiStylePreset.CLASSIC))
        assertFalse(classic.emphasizedTypography)
    }
}

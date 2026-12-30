package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import me.rerere.rikkahub.R

/**
 * Ferg (Ferngeist) typography: Anybody variable font (width axis pinned to 90) for
 * display/headline/title styles, Epilogue for body/label with +0.4sp tracking — matching
 * Ferngeist's Type.kt. In dark mode Anybody headings drop 20 weight units, like the
 * reference app's dark-mode trim.
 *
 * Fonts are bundled from the MIT-licensed Ferngeist repo (res/font/ferg_*.ttf).
 */
private fun fergAnybodyFamily(dark: Boolean): FontFamily {
    fun face(weight: FontWeight) = Font(
        resId = R.font.ferg_anybody,
        weight = weight,
        variationSettings = FontVariation.Settings(
            FontVariation.width(90f),
            // Ferngeist's dark-mode weight trim: headings drop 20 weight units.
            FontVariation.weight((weight.weight - if (dark) 20 else 0).toFloat()),
        ),
    )
    return FontFamily(
        face(FontWeight.Normal),
        face(FontWeight.Medium),
        face(FontWeight.SemiBold),
        face(FontWeight.Bold),
    )
}

private fun fergEpilogueFamily(): FontFamily = FontFamily(
    Font(R.font.ferg_epilogue, weight = FontWeight.Normal),
    Font(R.font.ferg_epilogue, weight = FontWeight.Medium),
    Font(R.font.ferg_epilogue, weight = FontWeight.SemiBold),
    Font(R.font.ferg_epilogue, weight = FontWeight.Bold),
)

/**
 * Ferg typography over the Material baseline sizes: headings get Anybody (width 90,
 * dark-trimmed weight), reading text gets Epilogue with +0.4sp tracking.
 */
@Composable
fun rememberFergTypography(dark: Boolean): Typography {
    val headings = remember(dark) { fergAnybodyFamily(dark) }
    val reading = remember { fergEpilogueFamily() }
    val base = Typography()
    val tracking = 0.4.sp

    fun withHeadings(t: Typography): Typography = t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = headings),
        displayMedium = t.displayMedium.copy(fontFamily = headings),
        displaySmall = t.displaySmall.copy(fontFamily = headings),
        headlineLarge = t.headlineLarge.copy(fontFamily = headings),
        headlineMedium = t.headlineMedium.copy(fontFamily = headings),
        headlineSmall = t.headlineSmall.copy(fontFamily = headings),
        titleLarge = t.titleLarge.copy(fontFamily = headings),
    )

    fun withReading(t: Typography): Typography = t.copy(
        bodyLarge = t.bodyLarge.copy(fontFamily = reading, letterSpacing = t.bodyLarge.letterSpacing + tracking),
        bodyMedium = t.bodyMedium.copy(fontFamily = reading, letterSpacing = t.bodyMedium.letterSpacing + tracking),
        bodySmall = t.bodySmall.copy(fontFamily = reading, letterSpacing = t.bodySmall.letterSpacing + tracking),
        labelLarge = t.labelLarge.copy(fontFamily = reading),
        labelMedium = t.labelMedium.copy(fontFamily = reading),
        labelSmall = t.labelSmall.copy(fontFamily = reading),
    )

    return remember(dark) { withReading(withHeadings(base)) }
}

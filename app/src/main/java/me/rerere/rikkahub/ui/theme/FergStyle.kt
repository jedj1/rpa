package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import me.rerere.rikkahub.R

/**
 * Ferg (Ferngeist) typography: Anybody variable font (width axis pinned to 90) for
 * display/headline/titleLarge styles, Epilogue for titleMedium/titleSmall/body/label with
 * 0.4x letter spacing — matching Ferngeist's Type.kt. In dark mode Anybody headings drop
 * 20 weight units, like the reference app's dark-mode trim.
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
            FontVariation.weight(weight.weight - if (dark) 20 else 0),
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
 * dark-trimmed weight), reading text gets Epilogue with 0.4x letter spacing (Epilogue
 * sets wider than Roboto, matching Ferngeist's Type.kt PLAIN_TRACKING).
 */
@Composable
fun rememberFergTypography(dark: Boolean): Typography {
    val headings = remember(dark) { fergAnybodyFamily(dark) }
    val reading = remember { fergEpilogueFamily() }
    val base = Typography()
    val plainTracking = 0.4f

    fun androidx.compose.ui.text.TextStyle.brand() = copy(fontFamily = headings)
    fun androidx.compose.ui.text.TextStyle.plain() = copy(
        fontFamily = reading,
        letterSpacing = letterSpacing * plainTracking,
    )

    return remember(dark) {
        base.copy(
            displayLarge = base.displayLarge.brand(),
            displayMedium = base.displayMedium.brand(),
            displaySmall = base.displaySmall.brand(),
            headlineLarge = base.headlineLarge.brand(),
            headlineMedium = base.headlineMedium.brand(),
            headlineSmall = base.headlineSmall.brand(),
            titleLarge = base.titleLarge.brand(),
            titleMedium = base.titleMedium.plain(),
            titleSmall = base.titleSmall.plain(),
            bodyLarge = base.bodyLarge.plain(),
            bodyMedium = base.bodyMedium.plain(),
            bodySmall = base.bodySmall.plain(),
            labelLarge = base.labelLarge.plain(),
            labelMedium = base.labelMedium.plain(),
            labelSmall = base.labelSmall.plain(),
        )
    }
}

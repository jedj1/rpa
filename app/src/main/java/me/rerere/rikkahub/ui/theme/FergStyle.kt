package me.rerere.rikkahub.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.rikkahub.R

/**
 * Ferg (Ferngeist) component tokens copied from Ferngeist's MessageBubble.kt & ChatComposer.kt.
 */
val FergUserBubbleShape = RoundedCornerShape(
    topStart = 20.dp,
    topEnd = 20.dp,
    bottomStart = 20.dp,
    bottomEnd = 8.dp,
)

val FergComposerCorner = 20.dp

/**
 * Ferg (Ferngeist) typography: Anybody variable font (width axis pinned to 90) for
 * display/headline/titleLarge styles, Epilogue for titleMedium/titleSmall/body/label with
 * 0.4x letter spacing — matching Ferngeist's Type.kt. In dark mode Anybody headings drop
 * 20 weight units, like the reference app's dark-mode trim.
 *
 * Fonts are bundled from the MIT-licensed Ferngeist repo (res/font/ferg_*.ttf).
 */
private fun fergAnybodyFamily(dark: Boolean, width: Float = 90f): FontFamily {
    fun face(weight: FontWeight) = Font(
        resId = R.font.ferg_anybody,
        weight = weight,
        variationSettings = FontVariation.Settings(
            FontVariation.width(width),
            // Ferngeist's dark-mode weight trim: headings drop 20 weight units.
            FontVariation.weight(weight.weight - if (dark) 20 else 0),
        ),
    )
    return FontFamily(
        face(FontWeight.Normal),
        face(FontWeight.Medium),
        face(FontWeight.SemiBold),
        face(FontWeight.Bold),
        face(FontWeight.ExtraBold),
    )
}

private fun fergEpilogueFamily(): FontFamily = FontFamily(
    Font(R.font.ferg_epilogue, weight = FontWeight.Normal),
    Font(R.font.ferg_epilogue, weight = FontWeight.Medium),
    Font(R.font.ferg_epilogue, weight = FontWeight.SemiBold),
    Font(R.font.ferg_epilogue, weight = FontWeight.Bold),
)

/**
 * Mirrors Ferngeist's `newChatEditorialStyle` (EditorialTypography.kt): Anybody 46sp/56sp
 * ExtraBold at width 94 with dark-mode weight trim.
 */
@Composable
fun rememberFergEditorialHeadingStyle(dark: Boolean): TextStyle = remember(dark) {
    TextStyle(
        fontFamily = fergAnybodyFamily(dark = dark, width = 94f),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 46.sp,
        lineHeight = 56.sp,
        lineBreak = LineBreak.Heading,
    )
}

/**
 * Ferg typography over all 30 Material 3 Expressive roles (15 base + 15 emphasized):
 * headings get Anybody (width 90, dark-trimmed weight), reading text gets Epilogue with
 * 0.4x letter spacing (Epilogue sets wider than Roboto, matching Ferngeist's PLAIN_TRACKING).
 */
@Composable
fun rememberFergTypography(dark: Boolean): Typography {
    val headings = remember(dark) { fergAnybodyFamily(dark) }
    val reading = remember { fergEpilogueFamily() }
    val base = Typography()
    val plainTracking = 0.4f

    fun TextStyle.brand() = copy(fontFamily = headings)
    fun TextStyle.plain() = copy(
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
            displayLargeEmphasized = base.displayLargeEmphasized.brand(),
            displayMediumEmphasized = base.displayMediumEmphasized.brand(),
            displaySmallEmphasized = base.displaySmallEmphasized.brand(),
            headlineLargeEmphasized = base.headlineLargeEmphasized.brand(),
            headlineMediumEmphasized = base.headlineMediumEmphasized.brand(),
            headlineSmallEmphasized = base.headlineSmallEmphasized.brand(),
            titleLargeEmphasized = base.titleLargeEmphasized.brand(),
            titleMediumEmphasized = base.titleMediumEmphasized.plain(),
            titleSmallEmphasized = base.titleSmallEmphasized.plain(),
            bodyLargeEmphasized = base.bodyLargeEmphasized.plain(),
            bodyMediumEmphasized = base.bodyMediumEmphasized.plain(),
            bodySmallEmphasized = base.bodySmallEmphasized.plain(),
            labelLargeEmphasized = base.labelLargeEmphasized.plain(),
            labelMediumEmphasized = base.labelMediumEmphasized.plain(),
            labelSmallEmphasized = base.labelSmallEmphasized.plain(),
        )
    }
}

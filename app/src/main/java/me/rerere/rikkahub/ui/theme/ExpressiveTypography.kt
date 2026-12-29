package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.Typography

/**
 * The Bold-Expressive typography: every *emphasized* style gets its Google Sans Flex
 * Emphasized family (Medium weight + full ROND roundness — the roles are already shipped in
 * [GoogleSansFlex]). The Large/Medium title styles are swapped too, so app bar and dialog
 * headers pick up the expressive voice without touching every screen. Body, label, display
 * baseline styles stay stock and readable.
 *
 * Applied after [me.rerere.rikkahub.ui.theme.GlobalFontKt], so a custom UI font still rules
 * body text while titles carry the GSF expressive identity.
 */
fun Typography.expressive(): Typography = copy(
    titleLarge = titleLarge.copy(fontFamily = GoogleSansFlex.Title.Emphasized.Large),
    titleMedium = titleMedium.copy(fontFamily = GoogleSansFlex.Title.Emphasized.Medium),
    displayLargeEmphasized = displayLargeEmphasized.copy(fontFamily = GoogleSansFlex.Display.Emphasized.Large),
    displayMediumEmphasized = displayMediumEmphasized.copy(fontFamily = GoogleSansFlex.Display.Emphasized.Medium),
    displaySmallEmphasized = displaySmallEmphasized.copy(fontFamily = GoogleSansFlex.Display.Emphasized.Small),
    headlineLargeEmphasized = headlineLargeEmphasized.copy(fontFamily = GoogleSansFlex.Headline.Emphasized.Large),
    headlineMediumEmphasized = headlineMediumEmphasized.copy(fontFamily = GoogleSansFlex.Headline.Emphasized.Medium),
    headlineSmallEmphasized = headlineSmallEmphasized.copy(fontFamily = GoogleSansFlex.Headline.Emphasized.Small),
    titleLargeEmphasized = titleLargeEmphasized.copy(fontFamily = GoogleSansFlex.Title.Emphasized.Large),
    titleMediumEmphasized = titleMediumEmphasized.copy(fontFamily = GoogleSansFlex.Title.Emphasized.Medium),
    titleSmallEmphasized = titleSmallEmphasized.copy(fontFamily = GoogleSansFlex.Title.Emphasized.Small),
    bodyLargeEmphasized = bodyLargeEmphasized.copy(fontFamily = GoogleSansFlex.Body.Emphasized.Large),
    bodyMediumEmphasized = bodyMediumEmphasized.copy(fontFamily = GoogleSansFlex.Body.Emphasized.Medium),
    bodySmallEmphasized = bodySmallEmphasized.copy(fontFamily = GoogleSansFlex.Body.Emphasized.Small),
    labelLargeEmphasized = labelLargeEmphasized.copy(fontFamily = GoogleSansFlex.Label.Emphasized.Large),
    labelMediumEmphasized = labelMediumEmphasized.copy(fontFamily = GoogleSansFlex.Label.Emphasized.Medium),
    labelSmallEmphasized = labelSmallEmphasized.copy(fontFamily = GoogleSansFlex.Label.Emphasized.Small),
)

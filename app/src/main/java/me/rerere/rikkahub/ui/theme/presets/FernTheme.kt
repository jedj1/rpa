package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.theme.PresetTheme

/**
 * Fern (Ferg) 风格：Ferngeist 的蕨绿种子色 #4F7942 生成的完整明暗方案。
 * 绿调中性底色，青苔色三级色，暗色模式提亮主色保证对比度。
 */
val FernThemePreset by lazy {
    PresetTheme(
        id = "ferg",
        name = { Text(stringResource(id = R.string.theme_name_ferg)) },
        standardLight = lightScheme,
        standardDark = darkScheme,
    )
}

private val primaryLight = Color(0xFF466A3A)
private val onPrimaryLight = Color(0xFFFFFFFF)
private val primaryContainerLight = Color(0xFFCED9CA)
private val onPrimaryContainerLight = Color(0xFF24361E)
private val secondaryLight = Color(0xFF424E3F)
private val onSecondaryLight = Color(0xFFFFFFFF)
private val secondaryContainerLight = Color(0xFFDEE1DC)
private val onSecondaryContainerLight = Color(0xFF273024)
private val tertiaryLight = Color(0xFF74784F)
private val onTertiaryLight = Color(0xFFFFFFFF)
private val tertiaryContainerLight = Color(0xFFD8D9CE)
private val onTertiaryContainerLight = Color(0xFF3A3C28)
private val errorLight = Color(0xFFB03D2E)
private val onErrorLight = Color(0xFFFFFFFF)
private val errorContainerLight = Color(0xFFF8E1DC)
private val onErrorContainerLight = Color(0xFF7E2418)
private val backgroundLight = Color(0xFFF5F6F2)
private val onBackgroundLight = Color(0xFF262823)
private val surfaceLight = Color(0xFFF5F6F2)
private val onSurfaceLight = Color(0xFF262823)
private val surfaceVariantLight = Color(0xFFE1E4E0)
private val onSurfaceVariantLight = Color(0xFF303A2D)
private val outlineLight = Color(0xFF3E483B)
private val outlineVariantLight = Color(0xFFD5D9D4)
private val scrimLight = Color(0xFF000000)
private val inverseSurfaceLight = Color(0xFF252524)
private val inverseOnSurfaceLight = Color(0xFFF5F6F2)
private val inversePrimaryLight = Color(0xFF7B9A71)
private val surfaceDimLight = Color(0xFFE1E2DF)
private val surfaceBrightLight = Color(0xFFF6F7F3)
private val surfaceContainerLowestLight = Color(0xFFE6E7E3)
private val surfaceContainerLowLight = Color(0xFFDCDDDA)
private val surfaceContainerLight = Color(0xFFCECFCB)
private val surfaceContainerHighLight = Color(0xFFBFC0BD)
private val surfaceContainerHighestLight = Color(0xFFB0B1AE)

private val primaryDark = Color(0xFF84A17B)
private val onPrimaryDark = Color(0xFF182414)
private val primaryContainerDark = Color(0xFF2B4324)
private val onPrimaryContainerDark = Color(0xFFD3DED0)
private val secondaryDark = Color(0xFF707F6C)
private val onSecondaryDark = Color(0xFF1E231C)
private val secondaryContainerDark = Color(0xFF2F3B2C)
private val onSecondaryContainerDark = Color(0xFFCDD2CB)
private val tertiaryDark = Color(0xFF9EA084)
private val onTertiaryDark = Color(0xFF1C1E19)
private val tertiaryContainerDark = Color(0xFF343624)
private val onTertiaryContainerDark = Color(0xFFDCDDD3)
private val errorDark = Color(0xFFFFB4AB)
private val onErrorDark = Color(0xFF3C1410)
private val errorContainerDark = Color(0xFF93000A)
private val onErrorContainerDark = Color(0xFFFFDAD6)
private val backgroundDark = Color(0xFF121410)
private val onBackgroundDark = Color(0xFFE6E8E2)
private val surfaceDark = Color(0xFF121410)
private val onSurfaceDark = Color(0xFFE6E8E2)
private val surfaceVariantDark = Color(0xFF30392E)
private val onSurfaceVariantDark = Color(0xFFA3ACA0)
private val outlineDark = Color(0xFF727D6E)
private val outlineVariantDark = Color(0xFF282E26)
private val scrimDark = Color(0xFF000000)
private val inverseSurfaceDark = Color(0xFFDBDCDB)
private val inverseOnSurfaceDark = Color(0xFF0E100D)
private val inversePrimaryDark = Color(0xFF436738)
private val surfaceDimDark = Color(0xFF121410)
private val surfaceBrightDark = Color(0xFF2E302D)
private val surfaceContainerLowestDark = Color(0xFF171915)
private val surfaceContainerLowDark = Color(0xFF232421)
private val surfaceContainerDark = Color(0xFF2C2E2A)
private val surfaceContainerHighDark = Color(0xFF383A36)
private val surfaceContainerHighestDark = Color(0xFF444542)

private val lightScheme = lightColorScheme(
    primary = primaryLight,
    onPrimary = onPrimaryLight,
    primaryContainer = primaryContainerLight,
    onPrimaryContainer = onPrimaryContainerLight,
    secondary = secondaryLight,
    onSecondary = onSecondaryLight,
    secondaryContainer = secondaryContainerLight,
    onSecondaryContainer = onSecondaryContainerLight,
    tertiary = tertiaryLight,
    onTertiary = onTertiaryLight,
    tertiaryContainer = tertiaryContainerLight,
    onTertiaryContainer = onTertiaryContainerLight,
    error = errorLight,
    onError = onErrorLight,
    errorContainer = errorContainerLight,
    onErrorContainer = onErrorContainerLight,
    background = backgroundLight,
    onBackground = onBackgroundLight,
    surface = surfaceLight,
    onSurface = onSurfaceLight,
    surfaceVariant = surfaceVariantLight,
    onSurfaceVariant = onSurfaceVariantLight,
    outline = outlineLight,
    outlineVariant = outlineVariantLight,
    scrim = scrimLight,
    inverseSurface = inverseSurfaceLight,
    inverseOnSurface = inverseOnSurfaceLight,
    inversePrimary = inversePrimaryLight,
    surfaceDim = surfaceDimLight,
    surfaceBright = surfaceBrightLight,
    surfaceContainerLowest = surfaceContainerLowestLight,
    surfaceContainerLow = surfaceContainerLowLight,
    surfaceContainer = surfaceContainerLight,
    surfaceContainerHigh = surfaceContainerHighLight,
    surfaceContainerHighest = surfaceContainerHighestLight,
)

private val darkScheme = darkColorScheme(
    primary = primaryDark,
    onPrimary = onPrimaryDark,
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = onPrimaryContainerDark,
    secondary = secondaryDark,
    onSecondary = onSecondaryDark,
    secondaryContainer = secondaryContainerDark,
    onSecondaryContainer = onSecondaryContainerDark,
    tertiary = tertiaryDark,
    onTertiary = onTertiaryDark,
    tertiaryContainer = tertiaryContainerDark,
    onTertiaryContainer = onTertiaryContainerDark,
    error = errorDark,
    onError = onErrorDark,
    errorContainer = errorContainerDark,
    onErrorContainer = onErrorContainerDark,
    background = backgroundDark,
    onBackground = onBackgroundDark,
    surface = surfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = outlineDark,
    outlineVariant = outlineVariantDark,
    scrim = scrimDark,
    inverseSurface = inverseSurfaceDark,
    inverseOnSurface = inverseOnSurfaceDark,
    inversePrimary = inversePrimaryDark,
    surfaceDim = surfaceDimDark,
    surfaceBright = surfaceBrightDark,
    surfaceContainerLowest = surfaceContainerLowestDark,
    surfaceContainerLow = surfaceContainerLowDark,
    surfaceContainer = surfaceContainerDark,
    surfaceContainerHigh = surfaceContainerHighDark,
    surfaceContainerHighest = surfaceContainerHighestDark,
)

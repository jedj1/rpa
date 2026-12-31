package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import me.rerere.rikkahub.data.datastore.UiColorOverrides

/**
 * Applies any non-null power-user semantic color overrides on top of a resolved [ColorScheme].
 */
fun ColorScheme.applyColorOverrides(overrides: UiColorOverrides): ColorScheme {
    if (!overrides.hasAny) return this
    return copy(
        primary = overrides.primary?.let { Color(it.toInt()) } ?: primary,
        onPrimary = overrides.onPrimary?.let { Color(it.toInt()) } ?: onPrimary,
        primaryContainer = overrides.primaryContainer?.let { Color(it.toInt()) } ?: primaryContainer,
        onPrimaryContainer = overrides.onPrimaryContainer?.let { Color(it.toInt()) } ?: onPrimaryContainer,
        secondary = overrides.secondary?.let { Color(it.toInt()) } ?: secondary,
        secondaryContainer = overrides.secondaryContainer?.let { Color(it.toInt()) } ?: secondaryContainer,
        tertiary = overrides.tertiary?.let { Color(it.toInt()) } ?: tertiary,
        background = overrides.background?.let { Color(it.toInt()) } ?: background,
        surface = overrides.surface?.let { Color(it.toInt()) } ?: surface,
        surfaceContainerHigh = overrides.surfaceContainerHigh?.let { Color(it.toInt()) } ?: surfaceContainerHigh,
        onSurface = overrides.onSurface?.let { Color(it.toInt()) } ?: onSurface,
        outlineVariant = overrides.outlineVariant?.let { Color(it.toInt()) } ?: outlineVariant,
    )
}

/**
 * Parses `#RRGGBB` or `#AARRGGBB` (with or without leading `#`) into a packed ARGB [Long].
 * Returns null for invalid input.
 */
fun parseHexColor(raw: String): Long? {
    val clean = raw.trim().removePrefix("#")
    val hex = when (clean.length) {
        6 -> "FF$clean"
        8 -> clean
        else -> return null
    }
    return hex.toLongOrNull(16)?.and(0xFFFFFFFFL)
}

/** Formats a Compose [Color] as uppercase `#RRGGBB` (or `#AARRGGBB` if translucent). */
fun formatHexColor(color: Color): String {
    val argb = color.toArgb().toLong() and 0xFFFFFFFFL
    val alpha = (argb ushr 24) and 0xFFL
    return if (alpha == 0xFFL) {
        "#%06X".format(argb and 0xFFFFFFL)
    } else {
        "#%08X".format(argb)
    }
}

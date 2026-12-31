package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.UiColorOverrides
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.theme.formatHexColor
import me.rerere.rikkahub.ui.theme.parseHexColor

private data class ColorRoleEntry(
    val labelRes: Int,
    val resolved: Color,
    val current: Long?,
    val apply: (UiColorOverrides, Long?) -> UiColorOverrides,
)

/**
 * Power-user Appearance Studio section: lets users override individual semantic Material 3
 * color roles via hex input (`#RRGGBB` / `#AARRGGBB`) with live swatch preview and reset.
 */
@Composable
internal fun ColorOverridesSection(
    overrides: UiColorOverrides,
    onChange: (UiColorOverrides) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val roles = listOf(
        ColorRoleEntry(R.string.lnf_color_primary, scheme.primary, overrides.primary) { o, v -> o.copy(primary = v) },
        ColorRoleEntry(R.string.lnf_color_on_primary, scheme.onPrimary, overrides.onPrimary) { o, v -> o.copy(onPrimary = v) },
        ColorRoleEntry(R.string.lnf_color_primary_container, scheme.primaryContainer, overrides.primaryContainer) { o, v -> o.copy(primaryContainer = v) },
        ColorRoleEntry(R.string.lnf_color_on_primary_container, scheme.onPrimaryContainer, overrides.onPrimaryContainer) { o, v -> o.copy(onPrimaryContainer = v) },
        ColorRoleEntry(R.string.lnf_color_secondary, scheme.secondary, overrides.secondary) { o, v -> o.copy(secondary = v) },
        ColorRoleEntry(R.string.lnf_color_secondary_container, scheme.secondaryContainer, overrides.secondaryContainer) { o, v -> o.copy(secondaryContainer = v) },
        ColorRoleEntry(R.string.lnf_color_tertiary, scheme.tertiary, overrides.tertiary) { o, v -> o.copy(tertiary = v) },
        ColorRoleEntry(R.string.lnf_color_background, scheme.background, overrides.background) { o, v -> o.copy(background = v) },
        ColorRoleEntry(R.string.lnf_color_surface, scheme.surface, overrides.surface) { o, v -> o.copy(surface = v) },
        ColorRoleEntry(R.string.lnf_color_surface_high, scheme.surfaceContainerHigh, overrides.surfaceContainerHigh) { o, v -> o.copy(surfaceContainerHigh = v) },
        ColorRoleEntry(R.string.lnf_color_on_surface, scheme.onSurface, overrides.onSurface) { o, v -> o.copy(onSurface = v) },
        ColorRoleEntry(R.string.lnf_color_outline, scheme.outlineVariant, overrides.outlineVariant) { o, v -> o.copy(outlineVariant = v) },
    )
    var editing by remember { mutableStateOf<ColorRoleEntry?>(null) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.lnf_color_overrides_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        if (overrides.hasAny) {
            TextButton(onClick = { onChange(UiColorOverrides()) }) {
                Text(stringResource(R.string.lnf_color_reset_all))
            }
        }
        }
        // Live preview card so power users see overrides across user/assistant bubbles & surface.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp, 16.dp, 6.dp, 16.dp))
                        .background(scheme.primaryContainer)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = stringResource(R.string.lnf_preview_user),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onPrimaryContainer,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.lnf_preview_assistant),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(scheme.primary))
                Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(scheme.secondary))
                Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(scheme.tertiary))
                Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(scheme.secondaryContainer))
            }
        }
        CardGroup {
            roles.forEach { role ->
                item(
                    onClick = { editing = role },
                    headlineContent = { Text(stringResource(role.labelRes)) },
                    supportingContent = {
                        Text(
                            text = if (role.current != null) {
                                formatHexColor(Color(role.current.toInt())) + " • " + stringResource(R.string.lnf_color_custom)
                            } else {
                                formatHexColor(role.resolved)
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    trailingContent = {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(role.resolved)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    },
                )
            }
        }
    }

    editing?.let { role ->
        var text by remember(role) {
            mutableStateOf(
                if (role.current != null) formatHexColor(Color(role.current.toInt()))
                else formatHexColor(role.resolved),
            )
        }
        val parsed = parseHexColor(text)
        val previewColor = parsed?.let { Color(it.toInt()) } ?: role.resolved
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(role.labelRes)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(previewColor)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                        )
                        Text(
                            text = if (parsed != null) formatHexColor(previewColor) else stringResource(R.string.lnf_color_invalid_hex),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (parsed != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        )
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        isError = parsed == null,
                        label = { Text("#RRGGBB") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = parsed != null,
                    onClick = {
                        if (parsed != null) onChange(role.apply(overrides, parsed))
                        editing = null
                    },
                ) {
                    Text(stringResource(R.string.lnf_color_apply))
                }
            },
            dismissButton = {
                Row {
                    if (role.current != null) {
                        TextButton(onClick = {
                            onChange(role.apply(overrides, null))
                            editing = null
                        }) {
                            Text(stringResource(R.string.lnf_color_reset))
                        }
                    }
                    TextButton(onClick = { editing = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            },
        )
    }
}

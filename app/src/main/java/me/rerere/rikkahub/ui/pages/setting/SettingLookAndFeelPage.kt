package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.UiStylePreset
import me.rerere.rikkahub.data.datastore.UiStyleSettings
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.UiStyleMath
import me.rerere.rikkahub.ui.theme.UiStylePresetPreview
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel

/**
 * Look & Feel hub: one page owning the global style preset (Expressive / Classic) and the
 * power-user sliders (corner radius, spacing, motion speed, blur intensity) plus the
 * emphasized-typography and pill-button toggles. Everything live-previews because the theme
 * resolves [UiStyleSettings] on every settings change.
 */
@Composable
fun SettingLookAndFeelPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val uiStyleSettings = settings.displaySetting.uiStyle
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val navController = LocalNavController.current

    fun updateUiStyle(transform: (UiStyleSettings) -> UiStyleSettings) {
        vm.updateSettings { current ->
            current.copy(
                displaySetting = current.displaySetting.copy(uiStyle = transform(current.displaySetting.uiStyle))
            )
        }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_page_look_and_feel)) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding + PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SectionTitle(stringResource(R.string.setting_lnf_style))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PresetCard(
                        preset = UiStylePreset.EXPRESSIVE,
                        selected = uiStyleSettings.preset == UiStylePreset.EXPRESSIVE,
                        onClick = {
                            updateUiStyle { it.copy(preset = UiStylePreset.EXPRESSIVE) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PresetCard(
                        preset = UiStylePreset.CLASSIC,
                        selected = uiStyleSettings.preset == UiStylePreset.CLASSIC,
                        onClick = {
                            updateUiStyle { it.copy(preset = UiStylePreset.CLASSIC) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PresetCard(
                        preset = UiStylePreset.FERG,
                        selected = uiStyleSettings.preset == UiStylePreset.FERG,
                        onClick = {
                            // Ferg is the Ferngeist look: switch the app theme to the Fern
                            // palette too, so fonts and color arrive together (one tap).
                            // Dynamic color must go OFF at the same time: it defaults on and,
                            // on Android 12+, the wallpaper palette branch in RikkahubTheme
                            // wins before themeId is consulted — the Fern scheme would never
                            // render. Re-enable it any time from Settings → Theme.
                            vm.updateSettings { current ->
                                current.copy(themeId = "ferg", dynamicColor = false)
                            }
                            updateUiStyle { it.copy(preset = UiStylePreset.FERG) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    item(
                        headlineContent = { Text(stringResource(R.string.setting_lnf_corner_scale)) },
                        supportingContent = { Text(stringResource(R.string.setting_lnf_corner_scale_desc)) },
                        trailingContent = {
                            StyleSlider(
                                value = uiStyleSettings.cornerScale,
                                range = UiStyleMath.CORNER_RANGE,
                                onChange = { updateUiStyle { s -> s.copy(cornerScale = it) } },
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.setting_lnf_spacing_scale)) },
                        supportingContent = { Text(stringResource(R.string.setting_lnf_spacing_scale_desc)) },
                        trailingContent = {
                            StyleSlider(
                                value = uiStyleSettings.spacingScale,
                                range = UiStyleMath.SPACING_RANGE,
                                onChange = { updateUiStyle { s -> s.copy(spacingScale = it) } },
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.setting_lnf_pill_buttons)) },
                        supportingContent = { Text(stringResource(R.string.setting_lnf_pill_buttons_desc)) },
                        trailingContent = {
                            Switch(
                                checked = uiStyleSettings.pillButtons,
                                onCheckedChange = { updateUiStyle { s -> s.copy(pillButtons = it) } },
                            )
                        },
                    )
                }
            }
            item {
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    item(
                        headlineContent = { Text(stringResource(R.string.setting_lnf_motion_scale)) },
                        supportingContent = { Text(stringResource(R.string.setting_lnf_motion_scale_desc)) },
                        trailingContent = {
                            StyleSlider(
                                value = uiStyleSettings.motionScale,
                                range = UiStyleMath.MOTION_RANGE,
                                onChange = { updateUiStyle { s -> s.copy(motionScale = it) } },
                                labelOff = stringResource(R.string.setting_lnf_motion_off),
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.setting_lnf_blur_strength)) },
                        supportingContent = { Text(stringResource(R.string.setting_lnf_blur_strength_desc)) },
                        trailingContent = {
                            StyleSlider(
                                value = uiStyleSettings.blurStrength / 100f,
                                range = 0f..1f,
                                onChange = { updateUiStyle { s -> s.copy(blurStrength = (it * 100).toInt()) } },
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.setting_lnf_emphasized_type)) },
                        supportingContent = { Text(stringResource(R.string.setting_lnf_emphasized_type_desc)) },
                        trailingContent = {
                            Switch(
                                checked = uiStyleSettings.emphasizedTypography,
                                onCheckedChange = { updateUiStyle { s -> s.copy(emphasizedTypography = it) } },
                            )
                        },
                    )
                }
            }
            item {
                ColorOverridesSection(
                    overrides = uiStyleSettings.colorOverrides,
                    onChange = { next -> updateUiStyle { s -> s.copy(colorOverrides = next) } },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            item {
                SectionTitle(stringResource(R.string.setting_lnf_preview))
                StylePreview(
                    uiStyleSettings = uiStyleSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMediumEmphasized,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun StyleSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    labelOff: String? = null,
) {
    Column(modifier = modifier.width(160.dp)) {
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            valueRange = range.start..range.endInclusive,
            onValueChange = onChange,
        )
        Text(
            text = if (labelOff != null && value <= range.start) labelOff
            else "${(value * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

/** Mini surface preview for a preset: a card shape with a pill/small button shape inside. */
@Composable
private fun PresetCard(
    preset: UiStylePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = UiStylePresetPreview(preset)
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerLow
    val borderColor = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outlineVariant
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .border(2.dp, borderColor, MaterialTheme.shapes.large),
        colors = CardDefaults.elevatedCardColors(containerColor = container),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // fake card surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(preview.cardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            // fake button
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(18.dp)
                    .clip(preview.buttonShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Text(
                text = stringResource(
                    when (preset) {
                        UiStylePreset.EXPRESSIVE -> R.string.setting_lnf_style_expressive
                        UiStylePreset.FERG -> R.string.setting_lnf_style_ferg
                        UiStylePreset.CLASSIC -> R.string.setting_lnf_style_classic
                    }
                ),
                style = MaterialTheme.typography.titleSmallEmphasized,
            )
            Text(
                text = stringResource(
                    when (preset) {
                        UiStylePreset.EXPRESSIVE -> R.string.setting_lnf_style_expressive_desc
                        UiStylePreset.FERG -> R.string.setting_lnf_style_ferg_desc
                        UiStylePreset.CLASSIC -> R.string.setting_lnf_style_classic_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            if (selected) {
                Icon(HugeIcons.Tick01, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun StylePreview(
    uiStyleSettings: UiStyleSettings,
    modifier: Modifier = Modifier,
) {
    val shapes = UiStyleMath.scaledShapes(uiStyleSettings.cornerScale, uiStyleSettings.pillButtons)
    val motionLabel = if (uiStyleSettings.motionScale <= 0f) {
        stringResource(R.string.setting_lnf_motion_off)
    } else {
        "${(uiStyleSettings.motionScale * 100).toInt()}%"
    }
    ElevatedCard(modifier = modifier, shape = shapes.large) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // a "toolbar" row: pill button + surface
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(28.dp)
                        .clip(shapes.small)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
            }
            // a "message bubble"
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(40.dp)
                    .clip(shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            )
            Text(
                text = stringResource(R.string.setting_lnf_preview_summary, motionLabel),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

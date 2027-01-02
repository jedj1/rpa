package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.AgentPlacement
import me.rerere.rikkahub.data.datastore.CursorShape
import me.rerere.rikkahub.data.datastore.PhoneUseSettings
import me.rerere.rikkahub.data.datastore.TapSound
import me.rerere.rikkahub.system.PhoneUseSounds
import me.rerere.rikkahub.ui.components.cursor.CursorGlyph
import me.rerere.rikkahub.ui.components.cursor.CursorMotion
import me.rerere.rikkahub.ui.components.cursor.drawCursor
import me.rerere.rikkahub.ui.components.cursor.drawRipple
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.Select
import me.rerere.rikkahub.ui.components.ui.SettingSlider
import me.rerere.rikkahub.ui.components.ui.Switch
import me.rerere.rikkahub.ui.components.ui.parseIntInRange
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import kotlin.math.roundToInt

/**
 * Phone use settings — the CURSOR slice of MD3-Agent's phone-use feature.
 *
 * Controls the cursor the agent shows while it drives the screen (size, shape, the
 * agent badge next to it, the caption and motion trail) and the tap sound. There is
 * deliberately no accessibility-window driving shell here (no touch guard, keep-awake,
 * dimming, chat panel or python control): those belong to the accessibility-based
 * automation, which is out of scope for this fork.
 */
@Composable
fun SettingPhoneUsePage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val displaySetting = settings.displaySetting
    val phoneUse = displaySetting.phoneUse
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    val sounds = remember(context) { PhoneUseSounds(context.applicationContext) }

    fun updatePhoneUse(change: (PhoneUseSettings) -> PhoneUseSettings) {
        val next = change(phoneUse)
        vm.updateSettings(
            settings.copy(displaySetting = displaySetting.copy(phoneUse = next))
        )
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_page_phone_use)) },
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
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_overlay)) },
                        supportingContent = { Text(stringResource(R.string.phone_use_overlay_summary)) },
                        trailingContent = {
                            Switch(
                                checked = phoneUse.overlay,
                                onCheckedChange = { checked -> updatePhoneUse { it.copy(overlay = checked) } },
                            )
                        },
                    )
                }
            }

            item {
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_cursor_size)) },
                        supportingContent = {
                            SettingSlider(
                                value = phoneUse.cursorSize,
                                onValueChange = { value -> updatePhoneUse { it.copy(cursorSize = value) } },
                                valueRange = PhoneUseSettings.MIN_CURSOR_SIZE..PhoneUseSettings.MAX_CURSOR_SIZE,
                                title = stringResource(R.string.phone_use_cursor_size),
                                valueLabel = { "${(it * 100).roundToInt()}%" },
                                parseInput = { parseIntInRange(it, PhoneUseSettings.MIN_CURSOR_SIZE..PhoneUseSettings.MAX_CURSOR_SIZE) },
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_cursor_shape)) },
                        supportingContent = {
                            CursorShapePicker(
                                selected = phoneUse.cursorShape,
                                sizeScale = phoneUse.cursorSize,
                                onSelect = { shape -> updatePhoneUse { it.copy(cursorShape = shape) } },
                                onPlaySound = { sounds.play(phoneUse.tapSound, phoneUse.soundVolume) },
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_agent_placement)) },
                        supportingContent = {
                            Select(
                                options = AgentPlacement.entries,
                                selectedOption = phoneUse.agentPlacement,
                                onOptionSelected = { selected -> updatePhoneUse { it.copy(agentPlacement = selected) } },
                                optionToString = {
                                    when (it) {
                                        AgentPlacement.BESIDE_CURSOR -> stringResource(R.string.phone_use_placement_beside)
                                        AgentPlacement.ON_CURSOR -> stringResource(R.string.phone_use_placement_on)
                                        AgentPlacement.HIDDEN -> stringResource(R.string.phone_use_placement_hidden)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_caption)) },
                        supportingContent = { Text(stringResource(R.string.phone_use_caption_summary)) },
                        trailingContent = {
                            Switch(
                                checked = phoneUse.cursorCaption,
                                onCheckedChange = { checked -> updatePhoneUse { it.copy(cursorCaption = checked) } },
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_trail)) },
                        supportingContent = { Text(stringResource(R.string.phone_use_trail_summary)) },
                        trailingContent = {
                            Switch(
                                checked = phoneUse.cursorTrail,
                                onCheckedChange = { checked -> updatePhoneUse { it.copy(cursorTrail = checked) } },
                            )
                        },
                    )
                }
            }

            item {
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_sound)) },
                        supportingContent = {
                            Select(
                                options = TapSound.entries,
                                selectedOption = phoneUse.tapSound,
                                onOptionSelected = { selected ->
                                    updatePhoneUse { it.copy(tapSound = selected) }
                                    sounds.play(selected, phoneUse.soundVolume)
                                },
                                optionToString = {
                                    when (it) {
                                        TapSound.OFF -> stringResource(R.string.phone_use_sound_off)
                                        TapSound.SOFT_A -> stringResource(R.string.phone_use_sound_soft_a)
                                        TapSound.SOFT_B -> stringResource(R.string.phone_use_sound_soft_b)
                                        TapSound.MOUSE -> stringResource(R.string.phone_use_sound_mouse)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.phone_use_sound_volume)) },
                        supportingContent = {
                            SettingSlider(
                                value = phoneUse.soundVolume,
                                onValueChange = { value -> updatePhoneUse { it.copy(soundVolume = value) } },
                                valueRange = VOLUME_RANGE,
                                title = stringResource(R.string.phone_use_sound_volume),
                                valueLabel = { "${(it * 100).roundToInt()}%" },
                                parseInput = { parseIntInRange(it, VOLUME_RANGE) },
                            )
                        },
                    )
                }
            }
        }
    }
}

private val VOLUME_RANGE = 0.1f..1f

@Composable
private fun CursorShapePicker(
    selected: CursorShape,
    sizeScale: Float,
    onSelect: (CursorShape) -> Unit,
    onPlaySound: () -> Unit,
) {
    val press = remember { Animatable(1f) }
    val ripple = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            CursorShape.entries.forEach { shape ->
                CursorShapeCard(
                    shape = shape,
                    isSelected = shape == selected,
                    sizeScale = sizeScale,
                    pressScale = if (shape == selected) press.value else 1f,
                    ripple = if (shape == selected) ripple.value else 1f,
                    onClick = {
                        onSelect(shape)
                        scope.launch {
                            ripple.snapTo(1f)
                            press.animateTo(CursorMotion.PRESSED_SCALE, tween(CursorMotion.PRESS_MS, easing = FastOutSlowInEasing))
                            onPlaySound()
                            launch {
                                ripple.snapTo(0f)
                                ripple.animateTo(1f, tween(CursorMotion.RIPPLE_MS))
                            }
                            press.animateTo(1f, spring(dampingRatio = CursorMotion.RELEASE_DAMPING, stiffness = CursorMotion.RELEASE_STIFFNESS))
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CursorShapeCard(
    shape: CursorShape,
    isSelected: Boolean,
    sizeScale: Float,
    pressScale: Float,
    ripple: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = scheme.primary
    val density = LocalDensity.current
    val sizePx = with(density) { PREVIEW_BASE_SIZE.toPx() } * sizeScale
    val glyph = remember(shape, sizePx) { CursorGlyph.of(shape, sizePx) }
    val bounds = remember(glyph) { glyph.path.getBounds() }
    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (isSelected) scheme.secondaryContainer else scheme.surfaceContainerHighest,
        border = if (isSelected) BorderStroke(SELECTED_BORDER, scheme.primary) else null,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)) {
            Canvas(Modifier.fillMaxWidth().height(PREVIEW_HEIGHT)) {
                val tip = Offset(center.x, center.y) - (bounds.center - glyph.tip)
                drawRipple(tip, ripple, tint, sizePx)
                drawCursor(tip, glyph, pressScale, tint)
            }
            Text(
                stringResource(shape.titleRes),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val CursorShape.titleRes: Int
    get() = when (this) {
        CursorShape.BIBATA_MODERN -> R.string.phone_use_shape_modern
        CursorShape.BIBATA_ORIGINAL -> R.string.phone_use_shape_original
        CursorShape.ROUNDED -> R.string.phone_use_shape_rounded
    }

private val PREVIEW_BASE_SIZE = 28.dp
private val PREVIEW_HEIGHT = 96.dp
private val SELECTED_BORDER = 2.dp

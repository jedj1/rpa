package me.rerere.rikkahub.ui.pages.setting

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.AssistantInvokeGlow
import me.rerere.rikkahub.data.datastore.AssistantInvokeLayout
import me.rerere.rikkahub.data.datastore.AssistantInvokeSettings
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
 * Digital Assistant settings: RikkaHub as the system's default assistant (the Gemini slot).
 *
 * The wake gesture opens the quick-chat panel over whatever app the user is in. The first
 * toggle decides whether the app answers the wake at all; the invocation-look section
 * (ported from MD3-Agent's assistant invocation settings) controls how the wake surface
 * presents itself — panel vs compact input pill, the agent orb, and the edge glow that
 * plays on open; the last row jumps to the system screen where the default assistant is
 * chosen. A live phone preview replays the look and glow.
 */
@Composable
fun SettingDigitalAssistantPage(vm: SettingVM = koinViewModel()) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val displaySetting = settings.displaySetting
    val invoke = displaySetting.assistantInvoke
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun updateInvoke(change: (AssistantInvokeSettings) -> AssistantInvokeSettings) {
        vm.updateSettings { s ->
            s.copy(displaySetting = s.displaySetting.copy(assistantInvoke = change(s.displaySetting.assistantInvoke)))
        }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_digital_assistant_page_title)) },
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
                        headlineContent = {
                            Text(stringResource(R.string.setting_assistant_enable_title))
                        },
                        supportingContent = {
                            Text(stringResource(R.string.setting_assistant_enable_desc))
                        },
                        trailingContent = {
                            Switch(
                                checked = displaySetting.assistantEnabled,
                                onCheckedChange = {
                                    vm.updateSettings { s ->
                                        s.copy(displaySetting = s.displaySetting.copy(assistantEnabled = it))
                                    }
                                },
                            )
                        },
                    )
                    item(
                        onClick = {
                            context.startActivity(Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS))
                        },
                        headlineContent = {
                            Text(stringResource(R.string.setting_assistant_open_system_title))
                        },
                        supportingContent = {
                            Text(stringResource(R.string.setting_assistant_open_system_desc))
                        },
                    )
                }
            }

            item {
                InvokePreview(
                    settings = invoke,
                    avatar = displaySetting.assistantAvatar,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }

            item {
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    item(
                        headlineContent = { Text(stringResource(R.string.assistant_invoke_layout)) },
                        supportingContent = {
                            Select(
                                options = AssistantInvokeLayout.entries,
                                selectedOption = invoke.layout,
                                onOptionSelected = { selected -> updateInvoke { it.copy(layout = selected) } },
                                optionToString = {
                                    when (it) {
                                        AssistantInvokeLayout.PANEL -> stringResource(R.string.assistant_invoke_layout_panel)
                                        AssistantInvokeLayout.COMPACT -> stringResource(R.string.assistant_invoke_layout_compact)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    )
                    item(
                        headlineContent = { Text(stringResource(R.string.assistant_invoke_orb)) },
                        supportingContent = { Text(stringResource(R.string.assistant_invoke_orb_hint)) },
                        trailingContent = {
                            Switch(
                                checked = invoke.showOrb,
                                onCheckedChange = { checked -> updateInvoke { it.copy(showOrb = checked) } },
                            )
                        },
                    )
                }
            }

            item {
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    item(
                        headlineContent = { Text(stringResource(R.string.assistant_invoke_glow)) },
                        supportingContent = {
                            Select(
                                options = AssistantInvokeGlow.entries,
                                selectedOption = invoke.glow,
                                onOptionSelected = { selected -> updateInvoke { it.copy(glow = selected) } },
                                optionToString = {
                                    when (it) {
                                        AssistantInvokeGlow.OFF -> stringResource(R.string.assistant_invoke_glow_off)
                                        AssistantInvokeGlow.ACCENT -> stringResource(R.string.assistant_invoke_glow_accent)
                                        AssistantInvokeGlow.RAINBOW -> stringResource(R.string.assistant_invoke_glow_rainbow)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    )
                    if (invoke.glow != AssistantInvokeGlow.OFF) {
                        item(
                            headlineContent = { Text(stringResource(R.string.assistant_invoke_grid)) },
                            supportingContent = { Text(stringResource(R.string.assistant_invoke_grid_hint)) },
                            trailingContent = {
                                Switch(
                                    checked = invoke.glowGrid,
                                    onCheckedChange = { checked -> updateInvoke { it.copy(glowGrid = checked) } },
                                )
                            },
                        )
                        item(
                            headlineContent = { Text(stringResource(R.string.assistant_invoke_thickness)) },
                            supportingContent = {
                                SettingSlider(
                                    value = invoke.glowThickness,
                                    onValueChange = { value -> updateInvoke { it.copy(glowThickness = value) } },
                                    valueRange = AssistantInvokeSettings.MIN_GLOW_THICKNESS..AssistantInvokeSettings.MAX_GLOW_THICKNESS,
                                    title = stringResource(R.string.assistant_invoke_thickness),
                                    valueLabel = { "${(it * 100).roundToInt()}%" },
                                    parseInput = { parseIntInRange(it, AssistantInvokeSettings.MIN_GLOW_THICKNESS..AssistantInvokeSettings.MAX_GLOW_THICKNESS) },
                                )
                            },
                        )
                        item(
                            headlineContent = { Text(stringResource(R.string.assistant_invoke_duration)) },
                            supportingContent = {
                                val secondsFormat = stringResource(R.string.assistant_invoke_seconds)
                                SettingSlider(
                                    value = invoke.glowSeconds,
                                    onValueChange = { value -> updateInvoke { it.copy(glowSeconds = value) } },
                                    valueRange = AssistantInvokeSettings.MIN_GLOW_SECONDS..AssistantInvokeSettings.MAX_GLOW_SECONDS,
                                    title = stringResource(R.string.assistant_invoke_duration),
                                    valueLabel = { secondsFormat.format(it) },
                                    parseInput = { parseIntInRange(it, AssistantInvokeSettings.MIN_GLOW_SECONDS..AssistantInvokeSettings.MAX_GLOW_SECONDS) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

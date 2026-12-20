package me.rerere.rikkahub.ui.pages.setting

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel

/**
 * Digital Assistant settings: RikkaHub as the system's default assistant (the Gemini slot).
 *
 * The wake gesture opens the quick-chat panel over whatever app the user is in. The toggle
 * decides whether the app answers the wake at all; the last row jumps to the system screen where
 * the default assistant is chosen.
 */
@Composable
fun SettingDigitalAssistantPage(vm: SettingVM = koinViewModel()) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val displaySetting = settings.displaySetting
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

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
        }
    }
}

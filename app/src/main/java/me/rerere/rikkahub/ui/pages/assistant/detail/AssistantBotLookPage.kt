package me.rerere.rikkahub.ui.pages.assistant.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.BotLook
import me.rerere.rikkahub.data.model.BotShape
import me.rerere.rikkahub.data.model.BotTint
import me.rerere.rikkahub.ui.components.avatar.bot.BotAvatar
import me.rerere.rikkahub.ui.components.avatar.bot.BotPolygons
import me.rerere.rikkahub.ui.components.avatar.bot.botTintPreview
import me.rerere.rikkahub.ui.components.avatar.bot.polygon
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Character editor for the living bot avatar (ported from MD3 Agent's Look page).
 * Every change applies instantly through [AssistantDetailVM.updateAssistant]; the live
 * preview alternates between the working cycle and the rest state so the morph is
 * visible while editing. Entering this page with no character yet creates one.
 */
@Composable
fun AssistantBotLookPage(
    id: String,
    vm: AssistantDetailVM = koinViewModel(parameters = { parametersOf(id) }),
) {
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val look = (assistant.avatar as? Avatar.Character)?.look ?: BotLook()

    // Opening the editor adopts a character immediately (replacing image/emoji/dummy),
    // matching how every other assistant page applies changes as you make them.
    LaunchedEffect(assistant.id) {
        if (assistant.avatar !is Avatar.Character) {
            vm.updateAssistant { it.copy(avatar = Avatar.Character(BotLook())) }
        }
    }

    fun update(next: BotLook) = vm.updateAssistant { it.copy(avatar = Avatar.Character(next)) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.bot_look_title)) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    BotLookPreview(look)
                }
            }
            item {
                BotLookSection(stringResource(R.string.bot_look_shape)) {
                    BotShapeGrid(selected = { it == look.shape }, tint = look.tint, onPick = { update(look.copy(shape = it)) })
                }
            }
            item {
                BotLookSection(stringResource(R.string.bot_look_color)) {
                    BotTintGrid(selected = look.tint, onSelect = { update(look.copy(tint = it)) })
                }
            }
            item {
                BotLookSection(stringResource(R.string.bot_look_working_shapes)) {
                    Text(
                        text = stringResource(R.string.bot_look_working_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BotShapeGrid(
                        selected = { it in look.workingShapes },
                        tint = look.tint,
                        onPick = { update(look.toggleWorking(it)) },
                    )
                }
            }
        }
    }
}

/** Live preview that alternates between the working cycle and the rest state. */
@Composable
private fun BotLookPreview(look: BotLook) {
    var working by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(PREVIEW_PHASE_MS)
            working = !working
        }
    }
    BotAvatar(look = look, isWorking = working, size = PREVIEW_SIZE)
}

@Composable
private fun BotLookSection(title: String, content: @Composable () -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
    )
    content()
}

@Composable
private fun BotShapeGrid(selected: (BotShape) -> Boolean, tint: BotTint, onPick: (BotShape) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BotPolygons.faces.forEach { shape ->
            BotLookOption(
                selected = selected(shape),
                description = shape.name,
                onClick = { onPick(shape) },
            ) {
                Surface(shape = shape.polygon.toShape(), color = botTintPreview(tint), modifier = Modifier.size(SHAPE_SIZE), content = {})
            }
        }
    }
}

@Composable
private fun BotTintGrid(selected: BotTint, onSelect: (BotTint) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BotTint.entries.forEach { tint ->
            BotLookOption(selected = tint == selected, description = tint.name, onClick = { onSelect(tint) }, container = botTintPreview(tint)) {}
        }
    }
}

/** Circular option cell; selected shows a primary border ring. */
@Composable
private fun BotLookOption(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        border = if (selected) BorderStroke(SELECTED_BORDER, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .size(OPTION_SIZE)
            .semantics {
                this.selected = selected
                contentDescription = description
            },
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

private val PREVIEW_SIZE = 88.dp
private val PREVIEW_PHASE_MS = 3_500L
private val OPTION_SIZE = 48.dp
private val SHAPE_SIZE = 28.dp
private val SELECTED_BORDER = 3.dp

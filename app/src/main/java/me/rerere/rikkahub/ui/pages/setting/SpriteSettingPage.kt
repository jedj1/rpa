package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.petsprite.PetSprite
import me.rerere.rikkahub.data.petsprite.kBuiltinPetSprites
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.petsprite.PetSpriteView
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Check
import org.koin.androidx.compose.koinViewModel

/**
 * Sprite settings — the pixel desktop pet (ported from the Heracles app):
 * enable/disable, pick a pet (4 built-ins + pets the assistant created via
 * `create_pet_sprite`), delete custom ones.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpriteSettingPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val active = (kBuiltinPetSprites + settings.customPetSprites)
        .firstOrNull { it.id == settings.petStyleId } ?: kBuiltinPetSprites.first()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_sprite_page_title)) },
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
            contentPadding = contentPadding + PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "pet_enable") {
                CardGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.setting_sprite_enable))
                            Text(
                                stringResource(R.string.setting_sprite_enable_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.petEnabled,
                            onCheckedChange = { enabled ->
                                vm.updateSettings { it.copy(petEnabled = enabled) }
                            },
                        )
                    }
                }
            }

            item(key = "pet_preset_title") {
                Text(
                    stringResource(R.string.setting_sprite_pets),
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            item(key = "pet_preset_grid") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (sprite in kBuiltinPetSprites) {
                        PetGridItem(
                            sprite = sprite,
                            selected = sprite.id == active.id,
                            onClick = { vm.updateSettings { it.copy(petStyleId = sprite.id, petEnabled = true) } },
                        )
                    }
                }
            }

            if (settings.customPetSprites.isNotEmpty()) {
                item(key = "pet_custom_title") {
                    Text(
                        stringResource(R.string.setting_sprite_custom_pets),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                item(key = "pet_custom_grid") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (sprite in settings.customPetSprites) {
                            PetGridItem(
                                sprite = sprite,
                                selected = sprite.id == active.id,
                                onClick = { vm.updateSettings { it.copy(petStyleId = sprite.id, petEnabled = true) } },
                                onDelete = {
                                    vm.updateSettings { s ->
                                        val remaining = s.customPetSprites.filterNot { it.id == sprite.id }
                                        val nextStyle = if (s.petStyleId == sprite.id) {
                                            kBuiltinPetSprites.first().id
                                        } else s.petStyleId
                                        s.copy(customPetSprites = remaining, petStyleId = nextStyle)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PetGridItem(
    sprite: PetSprite,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Column(
                modifier = Modifier
                    .clickable(onClick = onClick)
                    .border(
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        shape = shape,
                    )
                    .padding(10.dp)
                    .width(96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PetSpriteView(sprite = sprite, size = 72.dp)
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    sprite.name,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(18.dp),
                )
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(28.dp),
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.setting_sprite_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

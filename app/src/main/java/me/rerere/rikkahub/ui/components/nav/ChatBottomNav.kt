package me.rerere.rikkahub.ui.components.nav

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.CheckmarkCircle01
import me.rerere.hugeicons.stroke.Home01
import me.rerere.hugeicons.stroke.Message01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.Navigator
import kotlin.uuid.Uuid

/**
 * The four chat-shell destinations: Home (reachable), Chat (default open), Tasks, Library.
 *
 * Insets: [NavigationBar]'s built-in window insets handle the system nav bar when the bar
 * is hosted standalone (Home / Tasks / Library scaffolds' bottomBar). Inside the chat
 * scaffold the bar sits ABOVE [me.rerere.rikkahub.ui.components.ai.ChatInput], whose root
 * already applies `.navigationBarsPadding()` — there pass [insetFree] = true so the built-in
 * insets are zeroed and the two never double-pad.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatBottomNav(
    current: Screen,
    insetFree: Boolean = false,
) {
    val navController = LocalNavController.current
    val destinations = listOf(
        NavDestination(
            matches = { it is Screen.Home },
            onSelect = { it.popToOrNavigate({ key -> key is Screen.Home }, Screen.Home) },
            icon = HugeIcons.Home01,
            stringRes = R.string.nav_home,
        ),
        NavDestination(
            matches = { it is Screen.Chat },
            onSelect = {
                it.popToOrNavigate({ key -> key is Screen.Chat }, Screen.Chat(id = Uuid.random().toString()))
            },
            icon = HugeIcons.Message01,
            stringRes = R.string.nav_chat,
        ),
        NavDestination(
            matches = { it is Screen.Tasks },
            onSelect = { it.popToOrNavigate({ key -> key is Screen.Tasks }, Screen.Tasks) },
            icon = HugeIcons.CheckmarkCircle01,
            stringRes = R.string.nav_tasks,
        ),
        NavDestination(
            matches = { it is Screen.Library },
            onSelect = { it.popToOrNavigate({ key -> key is Screen.Library }, Screen.Library) },
            icon = HugeIcons.Book02,
            stringRes = R.string.nav_library,
        ),
    )

    val isFerg = me.rerere.rikkahub.ui.theme.LocalUiStyle.current.isFerg
    NavigationBar(
        containerColor = if (isFerg) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        tonalElevation = if (isFerg) 0.dp else androidx.compose.material3.NavigationBarDefaults.Elevation,
        windowInsets = if (insetFree) WindowInsets(0) else androidx.compose.material3.NavigationBarDefaults.windowInsets,
    ) {
        destinations.forEach { destination ->
            val selected = destination.matches(current)
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) destination.onSelect(navController)
                },
                colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                    selectedIconColor = if (isFerg) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
                    selectedTextColor = if (isFerg) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = stringResource(destination.stringRes),
                    )
                },
                label = {
                    Text(
                        text = stringResource(destination.stringRes),
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
            )
        }
    }
}

private data class NavDestination(
    val matches: (Screen) -> Boolean,
    val onSelect: (Navigator) -> Unit,
    val icon: ImageVector,
    val stringRes: Int,
)

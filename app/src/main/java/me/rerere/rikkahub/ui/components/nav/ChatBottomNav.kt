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

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        windowInsets = if (insetFree) WindowInsets(0) else androidx.compose.material3.NavigationBarDefaults.windowInsets,
    ) {
        destinations.forEach { destination ->
            val selected = destination.matches(current)
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) destination.onSelect(navController)
                },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = stringResource(destination.stringRes),
                        tint = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                label = {
                    Text(
                        text = stringResource(destination.stringRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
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

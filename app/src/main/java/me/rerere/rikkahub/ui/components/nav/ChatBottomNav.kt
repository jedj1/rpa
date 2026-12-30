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
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.CheckmarkCircle01
import me.rerere.hugeicons.stroke.Home01
import me.rerere.hugeicons.stroke.Message01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.context.LocalNavController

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
        NavDestination(Screen.Home, Home01, R.string.nav_home),
        NavDestination(Screen.Chat, Message01, R.string.nav_chat),
        NavDestination(Screen.Tasks, CheckmarkCircle01, R.string.nav_tasks),
        NavDestination(Screen.Library, Book02, R.string.nav_library),
    )

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        windowInsets = if (insetFree) WindowInsets(0) else androidx.compose.material3.NavigationBarDefaults.windowInsets,
    ) {
        destinations.forEach { destination ->
            val selected = current == destination.screen
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) navController.navigate(destination.screen)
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
    val screen: Screen,
    val icon: ImageVector,
    val stringRes: Int,
)

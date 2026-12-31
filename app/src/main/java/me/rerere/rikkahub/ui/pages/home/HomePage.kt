package me.rerere.rikkahub.ui.pages.home

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Alert02
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Calendar03
import me.rerere.hugeicons.stroke.CheckmarkCircle01
import me.rerere.hugeicons.stroke.Delete02
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.Link01
import me.rerere.hugeicons.stroke.McpServer
import me.rerere.hugeicons.stroke.Message01
import me.rerere.hugeicons.stroke.Notification01
import me.rerere.hugeicons.stroke.Refresh01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Time02
import me.rerere.hugeicons.stroke.WebDesign01
import me.rerere.hugeicons.stroke.Zap
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.db.entity.ScheduledJobEntity
import me.rerere.rikkahub.data.home.PanelEntity
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.nav.ChatBottomNav
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.LocalUiStyle
import org.koin.androidx.compose.koinViewModel
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

/**
 * Hark-inspired personal-agent Home: subtle time-of-day atmospheric sky wash, KPI summary pills,
 * direct-execution action cards (validated http(s) links, prompt launch, reply, source deep-link),
 * hybrid Panels with optional inline sandboxed preview + conversational editing, watchers/routines,
 * and MCP connectors. Reads LocalUiStyle so Classic/Expressive/Ferg and color overrides apply live.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePage(vm: HomeViewModel = koinViewModel()) {
    val navController = LocalNavController.current
    val context = LocalContext.current
    val style = LocalUiStyle.current
    val layoutDirection = LocalLayoutDirection.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val openFailedMsg = stringResource(R.string.home_action_open_failed)

    var pendingDeletePanel by remember { mutableStateOf<PanelEntity?>(null) }

    val surfaceColor = MaterialTheme.colorScheme.surface
    val isDark = surfaceColor.luminance() < 0.5f
    val skyWash = remember(surfaceColor, isDark) { harkSkyGradient(surfaceColor, isDark) }
    val hour = remember { LocalTime.now().hour }
    val greeting = when {
        hour < 12 -> stringResource(R.string.home_greeting_morning)
        hour < 18 -> stringResource(R.string.home_greeting_afternoon)
        else -> stringResource(R.string.home_greeting_evening)
    }

    val openSafeUrl: (String) -> Unit = { url ->
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.isSuccess
        if (!launched) {
            scope.launch { snackbarHostState.showSnackbar(openFailedMsg) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
            .background(skyWash),
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.home_title),
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    navigationIcon = { BackButton() },
                    actions = {
                        IconButton(
                            onClick = {
                                navController.navigate(Screen.Chat(id = Uuid.random().toString()))
                            },
                        ) {
                            Icon(
                                imageVector = HugeIcons.Message01,
                                contentDescription = stringResource(R.string.home_start_chat),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = surfaceColor.copy(alpha = 0.88f),
                    ),
                )
            },
            bottomBar = { ChatBottomNav(current = Screen.Home) },
        ) { contentPadding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = contentPadding.calculateStartPadding(layoutDirection) + style.contentPadding,
                    top = contentPadding.calculateTopPadding() + 4.dp,
                    end = contentPadding.calculateEndPadding(layoutDirection) + style.contentPadding,
                    bottom = contentPadding.calculateBottomPadding() + style.contentPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(style.cardGap),
            ) {
                item(key = "hero_greeting") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatPill(
                                icon = HugeIcons.Notification01,
                                value = state.cards.size.toString(),
                                label = stringResource(R.string.home_stat_pending),
                                highlighted = state.cards.isNotEmpty(),
                            )
                            StatPill(
                                icon = HugeIcons.WebDesign01,
                                value = state.panels.size.toString(),
                                label = stringResource(R.string.home_stat_panels),
                            )
                            StatPill(
                                icon = HugeIcons.Zap,
                                value = state.activeJobCount.toString(),
                                label = stringResource(R.string.home_stat_active),
                            )
                            StatPill(
                                icon = HugeIcons.McpServer,
                                value = state.activeConnectorCount.toString(),
                                label = stringResource(R.string.home_stat_connectors),
                            )
                        }
                    }
                }

                if (state.isEmpty) {
                    item(key = "empty_state") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            shape = if (style.isFerg) RoundedCornerShape(20.dp) else style.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = HugeIcons.Sparkles,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.home_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(R.string.home_empty_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = {
                                        navController.navigate(Screen.Chat(id = Uuid.random().toString()))
                                    },
                                ) {
                                    Icon(
                                        imageVector = HugeIcons.Message01,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.home_start_chat))
                                }
                            }
                        }
                    }
                }

                if (state.cards.isNotEmpty()) {
                    item(key = "sec_cards") {
                        SectionHeader(
                            title = stringResource(R.string.home_section_cards),
                            count = state.cards.size,
                        )
                    }
                    items(state.cards, key = { "card_" + it.entity.id }) { cardUi ->
                        val card = cardUi.entity
                        val payload = cardUi.payload
                        val replyPrefix = stringResource(R.string.home_card_reply_prompt, card.title, "")
                        ActionCardView(
                            cardUi = cardUi,
                            onOpenUrl = payload.url?.let { url ->
                                { openSafeUrl(url) }
                            },
                            onRunPrompt = payload.prompt?.let { prompt ->
                                {
                                    vm.approveCard(card.id)
                                    val targetChatId = card.sourceConversationId ?: Uuid.random().toString()
                                    navController.navigate(Screen.Chat(id = targetChatId, text = prompt))
                                }
                            },
                            onReply = {
                                val targetChatId = card.sourceConversationId ?: Uuid.random().toString()
                                navController.navigate(
                                    Screen.Chat(id = targetChatId, text = replyPrefix.trimEnd()),
                                )
                            },
                            onApprove = {
                                vm.approveCard(card.id)
                                val sourceId = card.sourceConversationId
                                if (sourceId != null && payload.url == null && payload.prompt == null) {
                                    navController.navigate(Screen.Chat(id = sourceId))
                                }
                            },
                            onDismiss = { vm.dismissCard(card.id) },
                        )
                    }
                }

                if (state.panels.isNotEmpty() || !state.isEmpty) {
                    item(key = "sec_panels") {
                        val createPrompt = stringResource(R.string.home_panel_create_prompt)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.home_section_panels),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    navController.navigate(
                                        Screen.Chat(id = Uuid.random().toString(), text = createPrompt),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Add01,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.home_panel_create))
                            }
                        }
                    }
                    items(state.panels, key = { "panel_" + it.id }) { panel ->
                        val askPrompt = stringResource(R.string.home_panel_ask_prompt, panel.title)
                        PanelCardView(
                            panel = panel,
                            onOpen = { navController.navigate(Screen.PanelViewer(id = panel.id)) },
                            onAsk = {
                                navController.navigate(
                                    Screen.Chat(id = Uuid.random().toString(), text = askPrompt),
                                )
                            },
                            onDeleteRequest = { pendingDeletePanel = panel },
                        )
                    }
                }

                if (state.watchers.isNotEmpty()) {
                    item(key = "sec_watchers") {
                        SectionHeader(
                            title = stringResource(R.string.home_section_watchers),
                            count = state.watchers.size,
                        )
                    }
                    items(state.watchers, key = { "watch_" + it.id }) { job ->
                        JobCardView(job = job, isWatcher = true)
                    }
                }

                if (state.routines.isNotEmpty()) {
                    item(key = "sec_routines") {
                        SectionHeader(
                            title = stringResource(R.string.home_section_routines),
                            count = state.routines.size,
                        )
                    }
                    items(state.routines, key = { "routine_" + it.id }) { job ->
                        JobCardView(job = job, isWatcher = false)
                    }
                }

                item(key = "sec_connectors") {
                    SectionHeader(
                        title = stringResource(R.string.home_section_connectors),
                        count = state.connectors.size,
                    )
                }
                items(state.connectors, key = { "conn_" + it.name }) { connector ->
                    ConnectorCardView(connector = connector)
                }
                item(key = "conn_add") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(if (style.isFerg) RoundedCornerShape(16.dp) else style.shapes.medium)
                            .clickable { navController.navigate(Screen.SettingMcp) },
                        shape = if (style.isFerg) RoundedCornerShape(16.dp) else style.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.8f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = HugeIcons.Add01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.home_connectors_add),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeletePanel?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePanel = null },
            title = { Text(stringResource(R.string.home_panel_delete)) },
            text = { Text(stringResource(R.string.home_panel_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deletePanel(target.id)
                        pendingDeletePanel = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.home_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePanel = null }) {
                    Text(stringResource(R.string.home_cancel))
                }
            },
        )
    }
}

/**
 * Hark Pro-style ambient sky wash: soft blue midday, warm amber sunset, calm indigo nightfall,
 * dissolving into the active surface color so AMOLED/light/dark contrast stays crisp.
 */
private fun harkSkyGradient(surface: Color, isDark: Boolean): Brush {
    val hour = LocalTime.now().hour
    val skyTint = when (hour) {
        in 5..9 -> if (isDark) Color(0xFF3E2D4C) else Color(0xFFFDE6D2)   // dawn
        in 10..16 -> if (isDark) Color(0xFF1D334A) else Color(0xFFD9ECFF) // midday
        in 17..20 -> if (isDark) Color(0xFF4A2C2A) else Color(0xFFFFDFC2) // sunset
        else -> if (isDark) Color(0xFF1B2340) else Color(0xFFDCE2FA)      // nightfall
    }
    return Brush.verticalGradient(
        0.0f to skyTint.copy(alpha = if (isDark) 0.55f else 0.72f),
        0.38f to skyTint.copy(alpha = if (isDark) 0.14f else 0.18f),
        0.72f to surface.copy(alpha = 0f),
        1.0f to surface.copy(alpha = 0f),
    )
}

@Composable
private fun StatPill(
    icon: ImageVector,
    value: String,
    label: String,
    highlighted: Boolean = false,
) {
    val bg = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
    }
    val fg = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (highlighted) 0.25f else 0.45f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg.copy(alpha = 0.78f),
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun ActionCardView(
    cardUi: ActionCardUi,
    onOpenUrl: (() -> Unit)?,
    onRunPrompt: (() -> Unit)?,
    onReply: () -> Unit,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val card = cardUi.entity
    val payload = cardUi.payload
    val style = LocalUiStyle.current
    var expanded by remember(card.id) { mutableStateOf(false) }

    val shape = if (style.isFerg) RoundedCornerShape(20.dp) else style.shapes.large
    val isAlert = card.kind == "alert"
    val containerColor = if (isAlert) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { if (card.body.isNotBlank()) expanded = !expanded },
        shape = shape,
        color = containerColor,
        border = BorderStroke(
            1.dp,
            if (isAlert) MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KindChip(kind = card.kind)
                if (payload.metric != null) {
                    Text(
                        text = payload.metric,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatTime(card.createdAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = if (expanded) 6 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (card.body.isNotBlank()) {
                    Icon(
                        imageVector = if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 2.dp).size(18.dp),
                    )
                }
            }

            if (card.body.isNotBlank()) {
                Text(
                    text = card.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 20 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onRunPrompt != null) {
                    Button(
                        onClick = onRunPrompt,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Sparkles,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(payload.actionLabel ?: stringResource(R.string.home_action_run_prompt))
                    }
                } else if (onOpenUrl != null) {
                    Button(
                        onClick = onOpenUrl,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Link01,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(payload.actionLabel ?: stringResource(R.string.home_action_open_url))
                    }
                } else {
                    FilledTonalButton(
                        onClick = onApprove,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.CheckmarkCircle01,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(payload.actionLabel ?: stringResource(R.string.home_card_approve))
                    }
                }

                if (onRunPrompt != null && onOpenUrl != null) {
                    FilledTonalButton(
                        onClick = onOpenUrl,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Link01,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.home_action_open_url))
                    }
                }

                if (onRunPrompt != null || onOpenUrl != null) {
                    FilledTonalButton(
                        onClick = onApprove,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.home_card_approve))
                    }
                }

                TextButton(
                    onClick = onReply,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.home_card_reply))
                }

                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_card_dismiss),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun KindChip(kind: String) {
    val (label, icon) = when (kind) {
        "decision" -> stringResource(R.string.home_kind_decision) to HugeIcons.CheckmarkCircle01
        "alert" -> stringResource(R.string.home_kind_alert) to HugeIcons.Alert02
        "suggestion" -> stringResource(R.string.home_kind_suggestion) to HugeIcons.Sparkles
        else -> stringResource(R.string.home_kind_watch_result) to HugeIcons.Eye
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PanelCardView(
    panel: PanelEntity,
    onOpen: () -> Unit,
    onAsk: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val style = LocalUiStyle.current
    val shape = if (style.isFerg) RoundedCornerShape(20.dp) else style.shapes.large
    var showPreview by remember(panel.id) { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onOpen),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.WebDesign01,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = panel.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_panel_mini_app),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "· ${formatTime(panel.createdAtMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDeleteRequest, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = HugeIcons.Delete02,
                        contentDescription = stringResource(R.string.home_panel_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(visible = showPreview) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .height(180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.allowFileAccess = true
                                settings.allowUniversalAccessFromFileURLs = false
                                settings.allowContentAccess = false
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest,
                                    ): Boolean {
                                        val url = request.url
                                        if (url.scheme == "file") return false
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, url))
                                        }
                                        return true
                                    }
                                }
                                loadUrl("file://" + panel.filePath)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = { showPreview = !showPreview },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Eye,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            if (showPreview) R.string.home_panel_hide_preview
                            else R.string.home_panel_preview,
                        ),
                    )
                }
                TextButton(
                    onClick = onAsk,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Message01,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.home_panel_ask))
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onOpen,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.home_panel_tap_to_open))
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = HugeIcons.ArrowRight01,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun JobCardView(job: ScheduledJobEntity, isWatcher: Boolean) {
    val navController = LocalNavController.current
    val style = LocalUiStyle.current
    val shape = if (style.isFerg) RoundedCornerShape(20.dp) else style.shapes.large
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { navController.navigate(Screen.ScheduledJobDetail(id = job.id)) },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (isWatcher) HugeIcons.Time02 else HugeIcons.Refresh01,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = job.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = job.cronExpression ?: stringResource(R.string.home_job_once),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = HugeIcons.ArrowRight01,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ConnectorCardView(connector: ConnectorUi) {
    val navController = LocalNavController.current
    val style = LocalUiStyle.current
    val shape = if (style.isFerg) RoundedCornerShape(16.dp) else style.shapes.medium
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { navController.navigate(Screen.SettingMcp) },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = HugeIcons.McpServer,
                contentDescription = null,
                tint = if (connector.enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = connector.name,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (connector.enabled) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (connector.enabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                        ),
                )
                Text(
                    text = stringResource(
                        if (connector.enabled) R.string.home_connector_on
                        else R.string.home_connector_off,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (connector.enabled) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatTime(epochMs: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

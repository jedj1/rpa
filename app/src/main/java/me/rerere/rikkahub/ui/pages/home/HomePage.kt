package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.db.entity.ScheduledJobEntity
import me.rerere.rikkahub.data.home.ActionCardEntity
import me.rerere.rikkahub.data.home.PanelEntity
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.components.nav.ChatBottomNav
import me.rerere.rikkahub.ui.theme.LocalUiStyle
import org.koin.androidx.compose.koinViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Personal-agent Home (Hark/Dots/Muse blend): the agent's proactive surface — approval cards
 * on top, generated panels, watchers + routines, connectors. Everything reads LocalUiStyle so
 * the Look & Feel hub rethemes it live. Read-only over config; taps deep-link to real screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePage(vm: HomeViewModel = koinViewModel()) {
    val navController = LocalNavController.current
    val style = LocalUiStyle.current
    val state by vm.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_title)) },
                navigationIcon = { BackButton() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = { ChatBottomNav(current = Screen.Home) },
    ) { contentPadding ->
        if (state.isEmpty) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(style.contentPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.home_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.home_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = contentPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) + style.contentPadding,
                top = contentPadding.calculateTopPadding() + style.contentPadding,
                end = contentPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) + style.contentPadding,
                bottom = contentPadding.calculateBottomPadding() + style.contentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(style.cardGap),
        ) {
            if (state.cards.isNotEmpty()) {
                item(key = "sec_cards") { SectionHeader(stringResource(R.string.home_section_cards)) }
                items(state.cards, key = { "card_" + it.id }) { card ->
                    ActionCardView(
                        card = card,
                        onApprove = { vm.approveCard(card.id) },
                        onDismiss = { vm.dismissCard(card.id) },
                    )
                }
            }
            if (state.panels.isNotEmpty()) {
                item(key = "sec_panels") { SectionHeader(stringResource(R.string.home_section_panels)) }
                items(state.panels, key = { "panel_" + it.id }) { panel ->
                    PanelCardView(panel = panel)
                }
            }
            if (state.watchers.isNotEmpty()) {
                item(key = "sec_watchers") { SectionHeader(stringResource(R.string.home_section_watchers)) }
                items(state.watchers, key = { "watch_" + it.id }) { job ->
                    JobCardView(job = job)
                }
            }
            if (state.routines.isNotEmpty()) {
                item(key = "sec_routines") { SectionHeader(stringResource(R.string.home_section_routines)) }
                items(state.routines, key = { "routine_" + it.id }) { job ->
                    JobCardView(job = job)
                }
            }
            if (state.connectors.isNotEmpty() || true) {
                item(key = "sec_connectors") { SectionHeader(stringResource(R.string.home_section_connectors)) }
                items(state.connectors, key = { "conn_" + it.name }) { connector ->
                    ConnectorCardView(connector = connector)
                }
                item(key = "conn_add") {
                    Text(
                        text = stringResource(R.string.home_connectors_add),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { navController.navigate(Screen.SettingMcp) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun ActionCardView(
    card: ActionCardEntity,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val style = LocalUiStyle.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = style.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KindChip(kind = card.kind)
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatTime(card.createdAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                text = card.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.body.isNotBlank()) {
                Text(
                    text = card.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.home_card_dismiss))
                }
                TextButton(onClick = onApprove) {
                    Text(stringResource(R.string.home_card_approve))
                }
            }
        }
    }
}

@Composable
private fun KindChip(kind: String) {
    val label = when (kind) {
        "decision" -> stringResource(R.string.home_kind_decision)
        "alert" -> stringResource(R.string.home_kind_alert)
        "suggestion" -> stringResource(R.string.home_kind_suggestion)
        else -> stringResource(R.string.home_kind_watch_result)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun PanelCardView(panel: PanelEntity) {
    val navController = LocalNavController.current
    val style = LocalUiStyle.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { navController.navigate(Screen.PanelViewer(id = panel.id)) },
        shape = style.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(panel.title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(R.string.home_panel_tap_to_open),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun JobCardView(job: ScheduledJobEntity) {
    val navController = LocalNavController.current
    val style = LocalUiStyle.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { navController.navigate(Screen.ScheduledJobDetail(id = job.id)) },
        shape = style.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(job.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = job.cronExpression ?: stringResource(R.string.home_job_once),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConnectorCardView(connector: ConnectorUi) {
    val navController = LocalNavController.current
    val style = LocalUiStyle.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { navController.navigate(Screen.SettingMcp) },
        shape = style.shapes.large,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (connector.enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                    ),
            )
            Spacer(Modifier.width(12.dp))
            Text(connector.name, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun formatTime(epochMs: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

package me.rerere.rikkahub.ui.pages.tasks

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Alert02
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.CheckmarkCircle01
import me.rerere.hugeicons.stroke.Clock02
import me.rerere.hugeicons.stroke.Delete02
import me.rerere.hugeicons.stroke.Refresh01
import me.rerere.hugeicons.stroke.Time02
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.db.entity.ScheduledJobEntity
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.nav.ChatBottomNav
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.LocalUiStyle
import org.koin.androidx.compose.koinViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

/**
 * Tasks dashboard: scheduled jobs (watchers + routines) with live KPI summary, filter chips,
 * real last-run status badges, enable toggles, new-task chat launcher, and delete confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksPage(vm: TasksVM = koinViewModel()) {
    val navController = LocalNavController.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val style = LocalUiStyle.current
    var filter by remember { mutableStateOf(TaskFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<ScheduledJobEntity?>(null) }
    val createPrompt = stringResource(R.string.tasks_create_prompt)

    val filtered = remember(tasks, filter) {
        when (filter) {
            TaskFilter.ALL -> tasks
            TaskFilter.ACTIVE -> tasks.filter { it.job.enabled }
            TaskFilter.PAUSED -> tasks.filter { !it.job.enabled }
            TaskFilter.WATCHERS -> tasks.filter { it.isWatcher }
            TaskFilter.ROUTINES -> tasks.filter { !it.isWatcher }
        }
    }
    val activeCount = tasks.count { it.job.enabled }
    val pausedCount = tasks.size - activeCount
    val failedCount = tasks.count { it.lastFailed }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.tasks_title)) },
                navigationIcon = { BackButton() },
                actions = {
                    IconButton(
                        onClick = {
                            navController.navigate(
                                Screen.Chat(id = Uuid.random().toString(), text = createPrompt),
                            )
                        },
                    ) {
                        Icon(
                            imageVector = HugeIcons.Add01,
                            contentDescription = stringResource(R.string.tasks_new),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        bottomBar = { ChatBottomNav(current = Screen.Tasks) },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { contentPadding ->
        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Clock02,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = stringResource(R.string.tasks_empty),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.tasks_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = contentPadding.calculateStartPadding(LayoutDirection.Ltr) + style.contentPadding,
                top = contentPadding.calculateTopPadding() + style.contentPadding,
                end = contentPadding.calculateEndPadding(LayoutDirection.Ltr) + style.contentPadding,
                bottom = contentPadding.calculateBottomPadding() + style.contentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(style.cardGap),
        ) {
            item(key = "tasks_summary") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TaskStatPill(
                            label = stringResource(R.string.tasks_filter_active),
                            value = activeCount,
                            accent = MaterialTheme.colorScheme.primaryContainer,
                            onAccent = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        TaskStatPill(
                            label = stringResource(R.string.tasks_filter_paused),
                            value = pausedCount,
                            accent = MaterialTheme.colorScheme.surfaceContainerHigh,
                            onAccent = MaterialTheme.colorScheme.onSurface,
                        )
                        if (failedCount > 0) {
                            TaskStatPill(
                                label = stringResource(R.string.tasks_stat_failed),
                                value = failedCount,
                                accent = MaterialTheme.colorScheme.errorContainer,
                                onAccent = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TaskFilter.entries.forEach { option ->
                            val label = when (option) {
                                TaskFilter.ALL -> stringResource(R.string.tasks_filter_all)
                                TaskFilter.ACTIVE -> stringResource(R.string.tasks_filter_active)
                                TaskFilter.PAUSED -> stringResource(R.string.tasks_filter_paused)
                                TaskFilter.WATCHERS -> stringResource(R.string.tasks_filter_watchers)
                                TaskFilter.ROUTINES -> stringResource(R.string.tasks_filter_routines)
                            }
                            FilterChip(
                                selected = filter == option,
                                onClick = { filter = option },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
            items(filtered, key = { it.job.id }) { task ->
                TaskCard(
                    task = task,
                    onToggle = { vm.setEnabled(task.job.id, it) },
                    onClick = { navController.navigate(Screen.ScheduledJobDetail(task.job.id)) },
                    onDelete = { pendingDelete = task.job },
                )
            }
        }
    }

    pendingDelete?.let { job ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(job.name) },
            text = { Text(stringResource(R.string.task_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.delete(job.id)
                        pendingDelete = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.task_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun TaskStatPill(
    label: String,
    value: Int,
    accent: androidx.compose.ui.graphics.Color,
    onAccent: androidx.compose.ui.graphics.Color,
) {
    Surface(shape = RoundedCornerShape(50), color = accent) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = onAccent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = onAccent.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun TaskCard(
    task: TaskUi,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val job = task.job
    val style = LocalUiStyle.current
    val shape = if (style.isFerg) RoundedCornerShape(20.dp) else style.shapes.large
    val run = task.latestRun

    val (runLabel, runIcon, runTint) = when {
        run == null -> Triple(
            stringResource(R.string.tasks_run_never),
            HugeIcons.Clock02,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        run.finishedAtMs == null -> Triple(
            stringResource(R.string.tasks_run_running),
            HugeIcons.Refresh01,
            MaterialTheme.colorScheme.primary,
        )
        run.outcome == "success" -> Triple(
            stringResource(R.string.tasks_run_success),
            HugeIcons.CheckmarkCircle01,
            MaterialTheme.colorScheme.primary,
        )
        else -> Triple(
            stringResource(R.string.tasks_run_failed),
            HugeIcons.Alert02,
            MaterialTheme.colorScheme.error,
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        border = BorderStroke(
            1.dp,
            if (task.lastFailed) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (task.isWatcher) HugeIcons.Time02 else HugeIcons.Refresh01,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = job.cronExpression ?: stringResource(R.string.task_schedule_once),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = job.enabled, onCheckedChange = onToggle)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = runIcon,
                    contentDescription = null,
                    tint = runTint,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = runLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = runTint,
                )
                if (run != null) {
                    Text(
                        text = "· ${formatRunTime(run.startedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = HugeIcons.Delete02,
                        contentDescription = stringResource(R.string.task_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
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
}

private fun formatRunTime(epochMs: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

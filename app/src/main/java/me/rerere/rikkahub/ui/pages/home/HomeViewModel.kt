package me.rerere.rikkahub.ui.pages.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.db.entity.ScheduledJobEntity
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.home.ActionCardEntity
import me.rerere.rikkahub.data.home.ActionCardRepository
import me.rerere.rikkahub.data.home.PanelEntity
import me.rerere.rikkahub.data.home.PanelRepository
import me.rerere.rikkahub.data.home.WatcherClassifier
import me.rerere.rikkahub.data.repository.ScheduledJobRepository

/** One row in the Connectors section — read-only over MCP config; taps deep-link to settings. */
data class ConnectorUi(
    val name: String,
    val enabled: Boolean,
)

data class HomeUiState(
    val cards: List<ActionCardEntity> = emptyList(),
    val panels: List<PanelEntity> = emptyList(),
    val watchers: List<ScheduledJobEntity> = emptyList(),
    val routines: List<ScheduledJobEntity> = emptyList(),
    val connectors: List<ConnectorUi> = emptyList(),
) {
    val isEmpty: Boolean
        get() = cards.isEmpty() && panels.isEmpty() && watchers.isEmpty() && routines.isEmpty()
}

/**
 * Home screen state. Read-only aggregation: pending action cards, generated panels, existing
 * scheduled jobs re-skinned as Watchers/Routines, and MCP servers as connectors. Home never
 * mutates configuration — the Connectors section deep-links into the real settings screens.
 */
class HomeViewModel(
    private val actionCardRepository: ActionCardRepository,
    private val panelRepository: PanelRepository,
    scheduledJobRepository: ScheduledJobRepository,
    settingsStore: SettingsStore,
) : ViewModel() {

    val uiState = combine(
        actionCardRepository.observePending(),
        panelRepository.observeAll(),
        scheduledJobRepository.observeAll(),
        settingsStore.settingsFlow,
    ) { cards, panels, jobs, settings ->
        HomeUiState(
            cards = cards,
            panels = panels,
            watchers = jobs.filter {
                it.enabled && WatcherClassifier.classify(it.prompt) == WatcherClassifier.Kind.WATCHER
            },
            routines = jobs.filter {
                it.enabled && WatcherClassifier.classify(it.prompt) == WatcherClassifier.Kind.ROUTINE
            },
            connectors = settings.mcpServers
                .sortedBy { it.commonOptions.name.lowercase() }
                .map { ConnectorUi(name = it.commonOptions.name, enabled = it.commonOptions.enable) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun approveCard(id: String) {
        viewModelScope.launch { actionCardRepository.approve(id) }
    }

    fun dismissCard(id: String) {
        viewModelScope.launch { actionCardRepository.dismiss(id) }
    }

    fun deletePanel(id: String) {
        viewModelScope.launch { panelRepository.delete(id) }
    }
}

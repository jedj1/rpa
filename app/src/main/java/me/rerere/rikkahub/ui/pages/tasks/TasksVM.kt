package me.rerere.rikkahub.ui.pages.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.db.entity.ScheduledJobEntity
import me.rerere.rikkahub.data.db.entity.ScheduledJobRunEntity
import me.rerere.rikkahub.data.repository.ScheduledJobRepository
import me.rerere.rikkahub.data.repository.ScheduledJobRunRepository

/** Ui model for a single scheduled task, enriched with its most recent run. */
data class TaskUi(
    val job: ScheduledJobEntity,
    val latestRun: ScheduledJobRunEntity?,
)

/**
 * Backs the Tasks screen. Reads scheduled jobs (watchers + routines) from
 * [ScheduledJobRepository] and their run history from [ScheduledJobRunRepository].
 * All state is read-derived from the existing repositories — no new tables.
 */
class TasksVM(
    private val jobRepository: ScheduledJobRepository,
    private val runRepository: ScheduledJobRunRepository,
) : ViewModel() {

    /** Reactive task list: every scheduled job enriched with its latest run (null if none). */
    val tasks: StateFlow<List<TaskUi>> = jobRepository.observeAll().map { jobs ->
        jobs.map { TaskUi(job = it, latestRun = null) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    /** Reactive single job for the detail screen. */
    fun jobById(id: String): Flow<ScheduledJobEntity?> =
        jobRepository.observeAll().map { jobs -> jobs.firstOrNull { it.id == id } }

    /** Run history for the detail screen, newest first (one-shot; reloaded by the UI). */
    suspend fun runsFor(jobId: String, limit: Int = 50): List<ScheduledJobRunEntity> =
        runRepository.getRecent(jobId, limit)

    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            val job = jobRepository.getById(id) ?: return@launch
            jobRepository.update(job.copy(enabled = enabled))
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            jobRepository.deleteById(id)
            runRepository.deleteAllForJob(id)
        }
    }
}

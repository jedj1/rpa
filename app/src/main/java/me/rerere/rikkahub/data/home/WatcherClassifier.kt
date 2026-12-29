package me.rerere.rikkahub.data.home

/**
 * Classifies a scheduled llm-job as a WATCHER (proactive monitor that raises cards) or a
 * plain ROUTINE. Deliberately a prompt heuristic, not a schema field: `ScheduledJobEntity`
 * lives in the pinned AppDatabase, and adding a column there is a Room-compiler identity-
 * hash event (issue #105). The heuristic is stable because the system directive (see
 * ProactiveWatchersDirective) TELLS the model to end watcher prompts with create_action_card.
 */
object WatcherClassifier {
    private val WATCHER_MARKERS = listOf(
        "create_action_card",
        "watch_result",
        "check for",
        "monitor",
        "look for",
        "alert me",
        "if it drops",
        "if it goes",
        "notify me when",
    )

    fun classify(prompt: String?): Kind = when {
        prompt.isNullOrBlank() -> Kind.ROUTINE
        WATCHER_MARKERS.any { prompt.lowercase().contains(it) } -> Kind.WATCHER
        else -> Kind.ROUTINE
    }

    enum class Kind { WATCHER, ROUTINE }
}

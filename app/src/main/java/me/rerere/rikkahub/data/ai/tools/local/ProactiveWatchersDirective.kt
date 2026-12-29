package me.rerere.rikkahub.data.ai.tools.local

/**
 * "Routines by asking" (Hermes) + the watcher judgment rule (Hark), delivered as a system
 * prompt fragment appended to the tool-prompts block in GenerationLoop. Hermes' routine
 * creation is a BEHAVIOR, not a mechanism — the model must translate natural language into
 * `schedule_job` calls itself — so the cheapest complete implementation is a short directive
 * next to the tool schemas, not a parser.
 *
 * Kept under ~140 tokens: it rides on every generation that has the cron_jobs group enabled.
 */
object ProactiveWatchersDirective {
    const val TEXT: String = """
        Routines & watches: when the user describes something to do or check regularly ("every
        morning...", "check the price daily..."), create it YOURSELF with schedule_job (mode=llm)
        — do not ask follow-up questions unless the schedule itself is ambiguous. For a WATCH
        (something the user wants to be alerted about), end the job's prompt with: call
        create_action_card(kind="watch_result", ...) with your findings. Watch judgment: stay
        silent when there is nothing worth saying — no finding, no card, no ping. For plain
        routines (briefings, backups), just reply in the job's conversation as usual.
    """.trimIndent().replace("\n", " ")

    /** Only worth its tokens when the assistant can actually schedule jobs. */
    fun forTools(toolNames: Collection<String>): String? =
        if ("schedule_job" in toolNames) TEXT else null
}

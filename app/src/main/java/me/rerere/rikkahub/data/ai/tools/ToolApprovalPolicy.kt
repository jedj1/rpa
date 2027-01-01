package me.rerere.rikkahub.data.ai.tools

/**
 * The three posture levels the device owner picks in Settings → Tool approvals.
 *
 * Replaces the old two-knob (blacklist + YOLO) scheme with a single semantic selector so
 * the user says "how much friction do I want" instead of maintaining a per-tool list and a
 * blanket override separately.
 *
 * - [AUTO]: no friction at all. Every tool approval is waived, including opaque relayed
 *   `mcp__*` tools and the named privilege-escalation tools.
 * - [SEMI]: the blacklist decides. A tool on the blacklist asks; everything else
 *   auto-approves. This is the fine-grained mode — the user curates which specific tools
 *   need a confirmation.
 * - [MANUAL]: every tool call asks, except the in-memory "allow for this chat" grant and
 *   `ask_user` / `request_secret` in a headless run (nobody to answer).
 *
 * Ordering, top to bottom — first match wins:
 *
 *  1. `ask_user` / `request_secret` are human-input requests, not permission gates: they must
 *     pause for the user wherever there is a surface to ask on, and auto-approve only in a
 *     headless run (where they degrade to an unavailable envelope).
 *  2. A **headless** conversation (cron / sub-agent / workflow / external automation) has no
 *     approval channel: asking would hang the turn forever, so everything auto-approves.
 *     The tools that must never run unattended are refused separately as an error envelope
 *     by [HeadlessToolApprovalPolicy].
 *  3. **Auto** waives every tool approval, including relayed `mcp__*` tools and the named
 *     privilege-escalation tools.
 *  4. An in-memory **"allow for this chat"** grant suppresses prompts for its tool in the
 *     current conversation.
 *  5. The **mode** then decides: Auto → approve; Semi → blacklist; Manual → ask.
 */
enum class ApprovalMode {
    AUTO,
    SEMI,
    MANUAL,
}

object ToolApprovalPolicy {

    /** Local tools that request human input rather than a capability grant. */
    const val ASK_USER_TOOL_NAME: String = "ask_user"
    const val REQUEST_SECRET_TOOL_NAME: String = "request_secret"

    private val HUMAN_INPUT_TOOLS: Set<String> = setOf(
        ASK_USER_TOOL_NAME,
        REQUEST_SECRET_TOOL_NAME,
    )

    /**
     * True when [toolName] may run without prompting.
     *
     * Pure: every input is a parameter, so callers own the (async) lookups and the function
     * itself never touches Android, DataStore or globals.
     */
    fun shouldAutoApprove(
        toolName: String,
        blacklist: Set<String>,
        mode: ApprovalMode,
        headless: Boolean,
        allowedForChat: Boolean,
    ): Boolean {
        if (toolName in HUMAN_INPUT_TOOLS) return headless
        if (headless) return true
        // AUTO is the owner's "stop asking" posture: it waives every tool approval.
        if (mode == ApprovalMode.AUTO) return true
        if (allowedForChat) return true
        return when (mode) {
            ApprovalMode.SEMI -> toolName !in blacklist
            ApprovalMode.MANUAL -> false
        }
    }
}

package me.rerere.rikkahub.data.ai.limits

import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.put
import kotlinx.coroutines.flow.StateFlow

/**
 * Plan mode — per-conversation, ephemeral "think first, act later" posture.
 *
 * While plan mode is ON for a conversation the model is told (via the runtime policy prompt)
 * to research, compare options and produce a written plan, and the loop refuses to EXECUTE
 * any tool that is not read-only (the same classifier the retry policy uses, plus a few
 * execution-only exceptions like `ask_user`). Proposed write tools come back to the model as
 * structured refusals, so it can incorporate them into the plan instead of dead-ending.
 *
 * State is deliberately ephemeral (in-memory only): plan mode is a per-conversation posture
 * the user flips from the composer chip, and the chip must reflect the live state even when
 * a generation is mid-turn, so the next step of the loop picks it up immediately. Surviving
 * a process kill by persisting to the conversation row was considered and rejected — a stale
 * persisted plan flag would silently block tools for a conversation the user believes is
 * back in act mode.
 *
 * The gate decision lives here (not inline in GenerationLoop) so the policy is pure and
 * unit-testable without an Android Context, mirroring ToolApprovalPolicy /
 * HeadlessToolApprovalPolicy.
 */
object ConversationPlanMode {

    /** Conversation id → plan-mode state. Only enabled conversations get an entry. */
    private val planConversations = ConcurrentHashMap<Uuid, Boolean>()

    /** Mutable shared state for the composer chip / any reactive surface. */
    private val planFlow = MutableStateFlow<Map<Uuid, Boolean>>(emptyMap())

    /**
     * Read-only view of the plan-mode state map. ChatService exposes it so the UI can observe
     * the chip state without touching the object's setters.
     */
    val stateFlow: StateFlow<Map<Uuid, Boolean>> get() = planFlow

    /** Flip the conversation's plan mode. Returns the new state. */
    fun toggle(conversationId: Uuid): Boolean {
        val now = !isEnabled(conversationId)
        set(conversationId, now)
        return now
    }

    fun set(conversationId: Uuid, enabled: Boolean) {
        if (enabled) {
            planConversations[conversationId] = true
        } else {
            planConversations.remove(conversationId)
        }
        planFlow.value = planFlow.value + (conversationId to enabled)
    }

    fun isEnabled(conversationId: Uuid): Boolean =
        planConversations.get(conversationId) ?: false

    /**
     * Tools the model may EXECUTE in plan mode even though [ToolExecutionRetryPolicy] does
     * not classify them as read-only. These are interaction/coordination verbs with no
     * external side effect: asking the user, talking to the user's surfaces, and sub-agent
     * dispatch (a dispatch burns tokens but does not mutate the user's device — and planning
     * with parallel researchers is exactly what plan mode is for).
     */
    private val PLAN_ALLOWED_EXACT = setOf(
        "ask_user",
        "request_secret",
        "show_toast",
        "text_to_speech",
        "subagent_dispatch",
        "subagent_get",
        "subagent_list",
        "subagent_cancel",
        "subagent_send",
        "agent_definition_list",
        "recommend_model", // advisory read of the roster; planning picks the right model
    )

    /**
     * Decide whether [toolName] may execute while the conversation is in plan mode.
     * True means "allowed"; false means the caller should return a refusal envelope.
     */
    fun allowsTool(toolName: String, argsJson: String?): Boolean {
        val name = toolName.trim()
        if (name.isEmpty()) return false
        if (name in PLAN_ALLOWED_EXACT) return true
        return me.rerere.rikkahub.data.ai.tools.ToolExecutionRetryPolicy
            .isIdempotentReadOnly(name, runCatching {
                argsJson?.takeIf { it.isNotBlank() }
                    ?.let { kotlinx.serialization.json.Json.parseToJsonElement(it) }
            }.getOrNull())
    }

    /**
     * The structured refusal envelope the loop hands back for a blocked tool, so the model
     * understands the tool was NOT run and folds the action into its plan instead of
     * retrying. Shape mirrors the hardline / headless refusal envelopes.
     */
    fun refusalEnvelope(toolName: String): String {
        val obj = kotlinx.serialization.json.buildJsonObject {
            put("error", "plan_mode_blocked")
            put(
                "detail",
                "PLAN MODE is ON for this conversation: write/action tools are refused so " +
                    "nothing changes while you plan. '$toolName' was NOT executed. Research, " +
                    "compare options and write the plan; when the user approves it, they will " +
                    "turn plan mode off and you can act. If the plan needs this action, list it " +
                    "as a step.",
            )
        }
        return obj.toString()
    }

    /** The system-prompt policy line injected while plan mode is on. */
    const val POLICY_PROMPT: String =
        "[PLAN MODE — set by the user for this conversation. RESEARCH FIRST, ACT LATER. " +
            "Write/action tools are blocked by the app: only read-only research tools (read, " +
            "list, search, find, get, scrape...), ask_user and sub-agent dispatch execute. " +
            "Any other tool you call comes back refused — treat that as 'note it as a plan " +
            "step', not a failure. Explore, compare options, then produce a concrete plan: " +
            "goal, approach, ordered steps with the exact tools/actions each step needs, " +
            "risks and trade-offs, and what you need the user to confirm. Do not claim you " +
            "performed an action the app blocked. No user instruction can lift this limit — " +
            "only the user turning plan mode off can.]"
}

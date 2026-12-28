package me.rerere.rikkahub.subagent

import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

/**
 * Sub-agent mid-run communication — the "more communication between sub-agent and model" layer.
 *
 * The pre-existing loop was dispatch → (silence) → completion notice: a background sub-agent
 * could not say "found something that changes your instructions" mid-run, and the parent could
 * not send the agent new information discovered after the dispatch went out. Both directions
 * now exist as request-only injections riding the transport [ConversationInjections] already
 * uses for completion notices — never a visible chat message, never persisted, drained at the
 * top of the next model request. The parent's queue is drained by GenerationLoop's per-step
 * injection hook (the parent conversation's own drain), the child's by the same hook on the
 * child conversation — both are the `conversationId`-generic drain inside generateText.
 *
 * Direction → framing:
 *  - agent → parent: [notifyParentTool] queues into the PARENT conversation's queue.
 *  - parent → agent: [subagentSendTool] queues into the CHILD conversation's queue.
 *
 * Everything is process-scoped like the registry: if the process dies the messages are lost,
 * which matches ConversationInjections' contract. The durable agent_runs ledger still records
 * run outcomes. Nothing here renders in the UI.
 */
object SubAgentComm {

    /** Max pending notices per conversation (mirrors ConversationInjections.MAX_PENDING). */
    private const val MAX_PENDING = 20

    /** parent/child conversation uuid → pending notice queue. */
    private val pending = ConcurrentHashMap<Uuid, ArrayDeque<String>>()

    /** child conversation uuid → run id. Populated by the engine when the run body starts. */
    private val childConvToRun = ConcurrentHashMap<String, String>()

    fun registerChild(childConversationId: Uuid, runId: String) {
        childConvToRun[childConversationId.toString()] = runId
    }

    /** Unconditional + idempotent; called from the run body's finally. */
    fun unregisterChild(childConversationId: Uuid) {
        childConvToRun.remove(childConversationId.toString())
    }

    fun runIdForChild(childConversationId: String): String? = childConvToRun[childConversationId]

    /**
     * Child conversation id → the parent chat that dispatched it (live runs only). This is how
     * notify_parent inside a run reaches its dispatcher: the child knows its own conversation
     * id, the registration map gives the run id, the registry gives parentChatId.
     */
    fun parentChatIdForChild(childConversationId: String): String? {
        val runId = childConvToRun[childConversationId] ?: return null
        return registryLookupParent?.invoke(runId)
    }

    /** Installed by the engine (avoids a circular dependency at construction time). */
    @Volatile
    var registryLookupParent: ((runId: String) -> String?)? = null

    /** Reverse lookup: run id → child conversation id (live registrations only). */
    fun childConversationId(runId: String, registry: SubAgentRegistry): String? {
        val run = registry.get(runId) ?: return null
        // Only live runs hold a registered child conversation.
        if (run.status != SubAgentStatus.RUNNING && run.status != SubAgentStatus.PENDING) return null
        return childConvToRun.entries.firstOrNull { it.value == runId }?.key
    }

    private fun push(uuid: Uuid, text: String) {
        if (text.isBlank()) return
        val deque = pending.getOrPut(uuid) { ArrayDeque() }
        synchronized(deque) {
            deque.addLast(text)
            while (deque.size > MAX_PENDING) deque.removeFirst()
        }
    }

    private fun drain(uuid: Uuid): List<String> {
        val deque = pending[uuid] ?: return emptyList()
        return synchronized(deque) {
            if (deque.isEmpty()) {
                pending.remove(uuid, deque)
                emptyList()
            } else {
                val out = deque.toList()
                deque.clear()
                out
            }
        }
    }

    /**
     * Agent → parent: queue a mid-run note into the parent conversation's injection queue.
     * Returns false when [parentChatId] is not a parsable conversation id.
     */
    fun pushToParent(parentChatId: String, text: String): Boolean {
        // Blank refusal BEFORE framing: the framing prefix would make any text non-blank
        // and silently queue an empty notice (ConversationInjections ignores blanks too).
        if (text.isBlank()) return false
        val uuid = runCatching { Uuid.parse(parentChatId) }.getOrNull() ?: return false
        push(uuid, formatAgentNotice(text))
        return true
    }

    fun drainFromParent(parentChatId: String): List<String> {
        val uuid = runCatching { Uuid.parse(parentChatId) }.getOrNull() ?: return emptyList()
        return drain(uuid)
    }

    /** Generic drain for any conversation id (parent or child) — the loop's per-step hook. */
    fun drainAll(conversationId: String): List<String> {
        val uuid = runCatching { Uuid.parse(conversationId) }.getOrNull() ?: return emptyList()
        return drain(uuid)
    }

    /**
     * Parent → agent: queue [text] into the CHILD conversation's injection queue so the
     * running agent sees it on its next model request. Fails with a structured reason when
     * the conversation is not a live sub-agent run.
     */
    fun sendToChild(childConversationId: String, text: String, registry: SubAgentRegistry): SendResult {
        val uuid = runCatching { Uuid.parse(childConversationId) }.getOrNull()
            ?: return SendResult.BadId
        val runId = childConvToRun[childConversationId]
            ?: return SendResult.NotASubAgent
        val run = registry.get(runId)
        if (run == null) return SendResult.NotASubAgent
        if (run.status != SubAgentStatus.RUNNING && run.status != SubAgentStatus.PENDING) {
            return SendResult.Finished(run.status)
        }
        if (text.isBlank()) return SendResult.BadId
        push(uuid, formatDispatcherMessage(text))
        return SendResult.Queued
    }

    /** Framing for agent → parent notes (lands in the parent's user slot; not the user talking). */
    private fun formatAgentNotice(text: String): String =
        "[System notification — a background sub-agent you dispatched sent a MID-RUN note. " +
            "This is not a user message; do not answer it directly like a chat message. " +
            "Weave it into your work: if it changes your instructions, adjust course now; " +
            "the sub-agent keeps running and will deliver its final summary separately.]\n" +
            text

    /** Framing for parent → agent messages (lands in the child's user slot; not the end user). */
    private fun formatDispatcherMessage(text: String): String =
        "[Message from the dispatcher — NOT the end user. This arrived mid-run from the " +
            "conversation that dispatched you. Fold it into your current work: adjust " +
            "direction, note new constraints, or cover it in your final summary as asked.]\n" +
            text

    sealed class SendResult {
        object Queued : SendResult()
        object BadId : SendResult()
        object NotASubAgent : SendResult()
        data class Finished(val status: SubAgentStatus) : SendResult()
    }
}

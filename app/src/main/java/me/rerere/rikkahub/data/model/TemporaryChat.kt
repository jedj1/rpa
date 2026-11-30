package me.rerere.rikkahub.data.model

import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

/**
 * Process-scoped registry of *temporary* conversations.
 *
 * A temporary chat behaves like a normal chat in every way — streaming, tool calls, compaction,
 * attachments, model selection — except that nothing about it is ever written to the database.
 * It is gone once the user navigates away *and* the process dies, which is the same lifetime
 * contract ChatGPT/Claude-style "temporary chat" gives you: the conversation is not in history,
 * it is not searchable, and it cannot be exported or backed up.
 *
 * Why a registry instead of a `Conversation` field alone:
 *
 *  - Persistence is decided *inside* [me.rerere.rikkahub.data.repository.ConversationRepository],
 *    which receives a `Conversation` and an id. An in-memory set is the only thing that can
 *    answer "should this row be skipped" for paths that only carry an id (rename, folder move,
 *    compaction).
 *  - Membership is deliberately NOT persisted. If the process dies, a temporary chat must not
 *    come back — decoding a stale "temporary" flag from disk would resurrect it as a live row.
 *    On restart the set is empty and the conversation id simply refers to nothing.
 *
 * Membership is registered *before* navigation (see
 * [me.rerere.rikkahub.utils.navigateToChatPage]) so that even the very first save of a turn is
 * already suppressed. [forget] is called when the user leaves the temp chat, so a recycled id
 * can never be treated as temporary by accident.
 */
object TemporaryChatRegistry {

    private val temporaryIds = ConcurrentHashMap.newKeySet<Uuid>()

    /** Whether [id] belongs to a conversation that must never be persisted. */
    fun isTemporary(id: Uuid): Boolean = temporaryIds.contains(id)

    /** Mark [id] as temporary. Idempotent. */
    fun register(id: Uuid) {
        temporaryIds.add(id)
    }

    /**
     * Drop [id] from the registry (the temp chat was closed). The conversation itself is never
     * deleted from the database because it was never written there.
     */
    fun forget(id: Uuid) {
        temporaryIds.remove(id)
    }

    /** Number of live temporary chats. Exposed for tests and diagnostics only. */
    fun size(): Int = temporaryIds.size
}

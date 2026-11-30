package me.rerere.rikkahub.service

import android.util.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import me.rerere.rikkahub.data.model.TemporaryChatRegistry
import kotlin.uuid.Uuid

/**
 * Temporary-chat teardown, split out of [ChatService] so the dispose story stays in one readable
 * place and both it and the chat-session bookkeeping sit on the same small surface.
 *
 * A temporary chat never reaches the database (see
 * [me.rerere.rikkahub.data.repository.ConversationRepository]), so "discard" is pure memory
 * cleanup: stop whatever is generating, drop the in-memory session, delete the attachments the
 * user picked this session, and forget the id so a recycled id is never treated as temporary.
 */
internal class TemporaryChatDisposer(
    private val stopGeneration: (Uuid) -> Unit,
    private val dropSession: (Uuid) -> Unit,
    private val deleteFiles: (Uuid) -> Unit,
) {
    /**
     * Discard [conversationId] if it is temporary. No-op for a normal conversation, so callers
     * can invoke this unconditionally when leaving a chat page.
     */
    fun discardIfTemporary(conversationId: Uuid) {
        if (!TemporaryChatRegistry.isTemporary(conversationId)) return
        Log.i(TAG, "discarding temporary chat $conversationId")
        runCatching { stopGeneration(conversationId) }
            .onFailure { Log.w(TAG, "stop before discard failed for $conversationId", it) }
        runCatching { dropSession(conversationId) }
            .onFailure { Log.w(TAG, "dropSession before discard failed for $conversationId", it) }
        runCatching { deleteFiles(conversationId) }
            .onFailure { Log.w(TAG, "attachment cleanup failed for $conversationId", it) }
        TemporaryChatRegistry.forget(conversationId)
    }

    private companion object {
        const val TAG = "TemporaryChat"
    }
}

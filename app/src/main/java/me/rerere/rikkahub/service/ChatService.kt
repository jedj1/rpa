    fun dropSession(conversationId: Uuid) {
        val session = sessions.remove(conversationId) ?: return
        session.cleanup()
        sessionMutexes.remove(conversationId)
        compactionMutexes.remove(conversationId)
        pendingStreamingPersistence.remove(conversationId)
        lastStreamingPersistAt.remove(conversationId)
        persistenceMutexes.remove(conversationId)
        _sessionsVersion.value++
        Log.i(TAG, "dropSession: $conversationId (remaining: ${sessions.size})")
    }

    // ---- 临时会话（temporary chat） ----

    /**
     * Discard a temporary chat. No-op when [conversationId] is an ordinary conversation, so the
     * chat page can call this unconditionally when it leaves the screen.
     *
     * Nothing was ever written to the database for a temporary chat (see
     * [me.rerere.rikkahub.data.repository.ConversationRepository]), so discarding is memory work
     * only: stop generation, drop the session, delete the attachments the user picked during this
     * session, then forget the id so a recycled id can never be treated as temporary by accident.
     *
     * The attachment cleanup is deliberately kept: those are real files on disk, chosen this
     * session by the user, and leaving them would leak storage for a chat that no longer exists.
     */
    fun discardTemporaryConversation(conversationId: Uuid) {
        if (!me.rerere.rikkahub.data.model.TemporaryChatRegistry.isTemporary(conversationId)) return
        Log.i(TAG, "discardTemporaryConversation: $conversationId")
        // Attachments must be read before the session is dropped.
        val files = sessions[conversationId]?.state?.value?.files.orEmpty()
        runCatching { stopGeneration(conversationId) }
            .onFailure { Log.w(TAG, "discard: stopGeneration failed for $conversationId", it) }
        dropSession(conversationId)
        runCatching { filesManager.deleteChatFiles(files) }
            .onFailure { Log.w(TAG, "discard: attachment cleanup failed for $conversationId", it) }
        me.rerere.rikkahub.data.model.TemporaryChatRegistry.forget(conversationId)
    }

    // ---- 引用管理 ----

    fun addConversationReference(conversationId: Uuid) {
        getOrCreateSession(conversationId).acquire()
    }

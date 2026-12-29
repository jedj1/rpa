package me.rerere.rikkahub.data.home

import java.io.File
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Home-domain repositories. Thin on purpose: the DAO IS the contract; these add the
 * invariants the plan records (soft cap, terminal-status guard, panel file lifecycle).
 */

class ActionCardRepository(private val dao: ActionCardDao, private val scope: CoroutineScope) {

    fun observePending(): Flow<List<ActionCardEntity>> = dao.observePending()

    /**
     * Inserts a pending card. Returns null when the card was rejected: unknown kind, or the
     * pending soft cap is full (the model is told via the tool error, never silently).
     */
    suspend fun create(
        kind: String,
        title: String,
        body: String,
        sourceConversationId: String?,
        payloadJson: String? = null,
    ): ActionCardEntity? {
        if (kind !in ActionCardEntity.KINDS) return null
        if (dao.countPending() >= ActionCardEntity.PENDING_CAP) return null
        val card = ActionCardEntity(
            id = Uuid.random().toString(),
            kind = kind,
            title = title.take(120),
            body = body.take(2000),
            sourceConversationId = sourceConversationId,
            payloadJson = payloadJson?.take(4000),
            createdAtMs = System.currentTimeMillis(),
        )
        // IGNORE: a duplicate idempotency id inserts nothing (row-0 → null → tool retries readable).
        return if (dao.insert(card) != -1L) card else null
    }

    /** Returns true when the transition happened (card was still pending). */
    suspend fun approve(id: String): Boolean = dao.setStatusIfPending(id, ActionCardEntity.STATUS_APPROVED) > 0

    suspend fun dismiss(id: String): Boolean = dao.setStatusIfPending(id, ActionCardEntity.STATUS_DISMISSED) > 0

    suspend fun getById(id: String): ActionCardEntity? = dao.getById(id)

    init {
        // Housekeeping on process start: terminal cards older than 7 days leave the file.
        scope.launch {
            runCatching { dao.pruneTerminalOlderThan(System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000) }
        }
    }
}

class PanelRepository(
    private val dao: PanelDao,
    private val panelsDir: File,
) {
    fun observeAll(): Flow<List<PanelEntity>> = dao.observeAll()

    /**
     * Writes the HTML file first, then the row — a row always points at a readable file.
     * Returns null when the write failed (tool maps that to a readable error; no orphan row).
     */
    suspend fun create(title: String, html: String): PanelEntity? {
        val id = Uuid.random().toString()
        panelsDir.mkdirs()
        val file = File(panelsDir, "$id.html")
        val ok = runCatching {
            file.writeText(html)
        }.isSuccess
        if (!ok) return null
        val panel = PanelEntity(
            id = id,
            title = title.take(80),
            filePath = file.absolutePath,
            createdAtMs = System.currentTimeMillis(),
        )
        return if (dao.insert(panel) != -1L) panel else null
    }

    suspend fun delete(id: String) {
        val panel = dao.getById(id) ?: return
        dao.deleteById(id)
        // Row first, file second: a crash between them leaves an orphan file, never a dead link.
        runCatching { File(panel.filePath).delete() }
    }
}

class GroupChatRepository(
    private val dao: GroupMemberDao,
    private val scope: CoroutineScope,
) {
    fun observeMembers(conversationId: Uuid): Flow<List<GroupMemberEntity>> =
        dao.observeForConversation(conversationId.toString())

    suspend fun listParticipants(conversationId: Uuid): List<GroupMemberEntity> =
        dao.listForConversation(conversationId.toString())

    suspend fun addMember(conversationId: Uuid, expertId: String, sortIndex: Int) {
        dao.insert(
            GroupMemberEntity(
                id = Uuid.random().toString(),
                conversationId = conversationId.toString(),
                expertId = expertId,
                sortIndex = sortIndex,
            )
        )
    }

    suspend fun removeMember(conversationId: Uuid, expertId: String) {
        dao.deleteMember(conversationId.toString(), expertId)
    }
}

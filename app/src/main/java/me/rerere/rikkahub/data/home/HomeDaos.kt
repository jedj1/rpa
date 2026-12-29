package me.rerere.rikkahub.data.home

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ActionCardDao {
    /** Pending cards newest-first — Home's primary list. */
    @Query("SELECT * FROM action_cards WHERE status = 'pending' ORDER BY created_at_ms DESC")
    fun observePending(): Flow<List<ActionCardEntity>>

    @Query("SELECT COUNT(*) FROM action_cards WHERE status = 'pending'")
    suspend fun countPending(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(card: ActionCardEntity): Long

    /**
     * Terminal transition only from pending: the guard in WHERE makes a repeated tool call
     * on an approved/dismissed card a no-op instead of resurrecting it (append-only history).
     */
    @Query("UPDATE action_cards SET status = :status WHERE id = :id AND status = 'pending'")
    suspend fun setStatusIfPending(id: String, status: String): Int

    @Query("SELECT * FROM action_cards WHERE id = :id")
    suspend fun getById(id: String): ActionCardEntity?

    /** Housekeeping for terminal cards older than a week. */
    @Query("DELETE FROM action_cards WHERE status != 'pending' AND created_at_ms < :olderThanMs")
    suspend fun pruneTerminalOlderThan(olderThanMs: Long)
}

@Dao
interface PanelDao {
    @Query("SELECT * FROM panels ORDER BY created_at_ms DESC")
    fun observeAll(): Flow<List<PanelEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(panel: PanelEntity): Long

    @Query("SELECT * FROM panels WHERE id = :id")
    suspend fun getById(id: String): PanelEntity?

    @Query("DELETE FROM panels WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface GroupMemberDao {
    @Query("SELECT * FROM group_members WHERE conversation_id = :conversationId ORDER BY sort_index ASC")
    fun observeForConversation(conversationId: String): Flow<List<GroupMemberEntity>>

    @Query("SELECT * FROM group_members WHERE conversation_id = :conversationId ORDER BY sort_index ASC")
    suspend fun listForConversation(conversationId: String): List<GroupMemberEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(member: GroupMemberEntity): Long

    @Query("DELETE FROM group_members WHERE conversation_id = :conversationId AND expert_id = :expertId")
    suspend fun deleteMember(conversationId: String, expertId: String)
}

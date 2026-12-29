package me.rerere.rikkahub.data.home

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One participant expert in a Cue-style group chat. Stored here rather than on
 * `ConversationEntity` for the same pinned-identity-hash reason as every other home.db
 * table: adding a column to the chat database is a Room-compiler event that cannot be
 * validated locally (issue #105). Members are read at send time and joined in memory with
 * the expert definitions from `agent_definitions.db`.
 */
@Entity(
    tableName = "group_members",
    indices = [
        Index(name = "idx_group_members_conv", value = ["conversation_id", "sort_index"]),
    ],
)
data class GroupMemberEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "conversation_id")
    val conversationId: String,
    /** Expert id — a row in agent_definitions.db. */
    @ColumnInfo(name = "expert_id")
    val expertId: String,
    /** Position in the roster; dispatch order follows it. */
    @ColumnInfo(name = "sort_index")
    val sortIndex: Int,
)

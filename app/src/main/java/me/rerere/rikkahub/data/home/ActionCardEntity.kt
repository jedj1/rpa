package me.rerere.rikkahub.data.home

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One proactive card the agent raised on Home (Dots/Hark-style "needs a decision" surface).
 *
 * Lives in `home.db` — a separate database file — for the same reason the expert library
 * does: adding a table to the pinned `AppDatabase` moves its Room identity hash, which only
 * the Room compiler can produce, and `ImportedDatabaseReconciler` pins that hash (issue #105).
 * Nothing here joins against chat tables; the source conversation is referenced by id only.
 *
 * Append-only history: a watcher fire that finds something new inserts a NEW row; terminal
 * statuses (approved / dismissed) are never resurrected by a tool call.
 */
@Entity(
    tableName = "action_cards",
    indices = [
        Index(name = "idx_action_cards_status", value = ["status", "created_at_ms"]),
    ],
)
data class ActionCardEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    /** "decision" | "alert" | "suggestion" | "watch_result" — drives the card chip. */
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "body")
    val body: String = "",
    /** Conversation that raised the card; Approve deep-links there when non-null. */
    @ColumnInfo(name = "source_conversation_id")
    val sourceConversationId: String? = null,
    /** "pending" | "approved" | "dismissed" — terminal once not pending. */
    @ColumnInfo(name = "status")
    val status: String = STATUS_PENDING,
    /** Optional free-form JSON the UI may use later (e.g. a price, a link). Never queried. */
    @ColumnInfo(name = "payload_json")
    val payloadJson: String? = null,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_APPROVED = "approved"
        const val STATUS_DISMISSED = "dismissed"

        /** Model-facing kinds, validated at the tool boundary. */
        val KINDS = setOf("decision", "alert", "suggestion", "watch_result")

        /** Soft cap on pending cards; beyond this the tool rejects with a readable error. */
        const val PENDING_CAP = 50
    }
}

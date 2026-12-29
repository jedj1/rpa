package me.rerere.rikkahub.data.home

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A Hark-style Panel: a tiny web app the agent generated (via `generate_panel`) as a local
 * HTML file under the app's files dir. Panels are immutable per row — `generate_panel`
 * always creates a new panel; nothing edits an existing panel's HTML in place, which keeps
 * the WebView surface auditable (delete + recreate instead of overwrite).
 */
@Entity(
    tableName = "panels",
    indices = [
        Index(name = "idx_panels_created", value = ["created_at_ms"]),
    ],
)
data class PanelEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "title")
    val title: String,
    /** Absolute path of the generated HTML file inside the app's private storage. */
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
)

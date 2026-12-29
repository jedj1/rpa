package me.rerere.rikkahub.data.home

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import me.rerere.rikkahub.data.db.SQLiteConfiguration

/**
 * Personal-agent Home database. A SEPARATE file from `rikka_hub.db` — same reasoning as
 * `AgentDefinitionDatabase` (data/agentdef/AgentDefinitionDatabase.kt): the chat database's
 * Room identity hash is pinned by ImportedDatabaseReconciler, and adding entities there
 * cannot be validated locally (issue #105 history). Nothing on Home joins against chat tables.
 *
 * Holds user data: a shape change must ship a real Migration, never drop-and-recreate.
 */
@Database(
    entities = [ActionCardEntity::class, PanelEntity::class, GroupMemberEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class HomeDatabase : RoomDatabase() {
    abstract fun actionCardDao(): ActionCardDao
    abstract fun panelDao(): PanelDao
    abstract fun groupMemberDao(): GroupMemberDao
}

object HomeDatabaseFactory {
    /** Sits beside the chat + expert databases in the app's databases directory. */
    const val DATABASE_NAME = "home.db"

    fun create(context: Context, name: String = DATABASE_NAME): HomeDatabase =
        Room.databaseBuilder(context, HomeDatabase::class.java, name)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .openHelperFactory(SQLiteConfiguration.openHelperFactory(context))
            .build()
}

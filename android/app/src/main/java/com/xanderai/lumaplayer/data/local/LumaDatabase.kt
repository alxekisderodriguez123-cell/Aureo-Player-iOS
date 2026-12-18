package com.xanderai.lumaplayer.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    indices = [Index("playlistId"), Index("position")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val trackId: Long,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "play_history")
data class PlayHistoryEntity(
    @PrimaryKey val mediaId: Long,
    val kind: String,
    val playedAt: Long = System.currentTimeMillis(),
    val playCount: Int = 1
)

@Entity(tableName = "saved_queue")
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val mediaId: Long,
    val kind: String,
    val title: String,
    val subtitle: String,
    val durationMs: Long,
    val contentUriString: String,
    val artUriString: String?,
    val position: Int
)

@Entity(tableName = "excluded_paths")
data class ExcludedPathEntity(
    @PrimaryKey val pathPrefix: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "track_metadata_overrides")
data class TrackMetadataOverrideEntity(
    @PrimaryKey val trackId: Long,
    val customTitle: String?,
    val customArtist: String?,
    val customAlbum: String?,
    val customCoverPath: String?,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "custom_card_orders",
    primaryKeys = ["collectionKey", "itemKey"],
    indices = [Index("collectionKey")]
)
data class CustomOrderEntity(
    val collectionKey: String,
    val itemKey: String,
    val position: Int
)

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackCrossRef>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistTracksSync(playlistId: Long): List<PlaylistTrackCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTrack(crossRef: PlaylistTrackCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTracks(crossRefs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Query("DELETE FROM playlist_tracks WHERE trackId = :trackId")
    suspend fun removeTrackFromAllPlaylists(trackId: Long)

    @Transaction
    suspend fun replacePlaylistOrder(playlistId: Long, orderedTrackIds: List<Long>) {
        clearPlaylistTracks(playlistId)
        val items = orderedTrackIds.mapIndexed { index, trackId ->
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = index)
        }
        upsertPlaylistTracks(items)
    }
}

@Dao
interface FavoriteDao {
    @Query("SELECT trackId FROM favorites ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun removeFavorite(trackId: Long)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM play_history ORDER BY playedAt DESC LIMIT 80")
    fun observeHistory(): Flow<List<PlayHistoryEntity>>

    @Query("SELECT * FROM play_history WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getById(mediaId: Long): PlayHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlayHistoryEntity)

    @Query("DELETE FROM play_history WHERE mediaId = :mediaId AND kind = :kind")
    suspend fun deleteEntry(mediaId: Long, kind: String)

    @Query("DELETE FROM play_history")
    suspend fun clearHistory()
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM saved_queue ORDER BY position ASC")
    suspend fun getSavedQueue(): List<QueueItemEntity>

    @Query("DELETE FROM saved_queue WHERE mediaId = :mediaId AND kind = :kind")
    suspend fun deleteMediaFromQueue(mediaId: Long, kind: String)

    @Query("DELETE FROM saved_queue")
    suspend fun clearQueue()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueue(items: List<QueueItemEntity>)

    @Transaction
    suspend fun replaceQueue(items: List<QueueItemEntity>) {
        clearQueue()
        insertQueue(items)
    }
}

@Dao
interface LibraryConfigDao {
    @Query("SELECT * FROM excluded_paths ORDER BY addedAt DESC")
    fun observeExcludedPaths(): Flow<List<ExcludedPathEntity>>

    @Query("SELECT * FROM excluded_paths")
    suspend fun getExcludedPathsSync(): List<ExcludedPathEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addExcludedPath(entity: ExcludedPathEntity)

    @Query("DELETE FROM excluded_paths WHERE pathPrefix = :pathPrefix")
    suspend fun removeExcludedPath(pathPrefix: String)

    @Query("SELECT * FROM track_metadata_overrides")
    fun observeOverrides(): Flow<List<TrackMetadataOverrideEntity>>

    @Query("SELECT * FROM track_metadata_overrides")
    suspend fun getOverridesSync(): List<TrackMetadataOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOverride(entity: TrackMetadataOverrideEntity)

    @Query("DELETE FROM track_metadata_overrides WHERE trackId = :trackId")
    suspend fun deleteOverride(trackId: Long)
}

@Dao
interface CustomOrderDao {
    @Query("SELECT * FROM custom_card_orders ORDER BY collectionKey, position ASC")
    fun observeAllOrders(): Flow<List<CustomOrderEntity>>

    @Query("DELETE FROM custom_card_orders WHERE collectionKey = :collectionKey")
    suspend fun clearCollectionOrder(collectionKey: String)

    @Query("DELETE FROM custom_card_orders WHERE itemKey = :itemKey")
    suspend fun deleteItemKey(itemKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrders(items: List<CustomOrderEntity>)

    @Transaction
    suspend fun replaceOrder(collectionKey: String, orderedItemKeys: List<String>) {
        clearCollectionOrder(collectionKey)
        if (orderedItemKeys.isNotEmpty()) {
            val entities = orderedItemKeys.mapIndexed { index, itemKey ->
                CustomOrderEntity(
                    collectionKey = collectionKey,
                    itemKey = itemKey,
                    position = index
                )
            }
            insertOrders(entities)
        }
    }
}

@Entity(
    tableName = "backup_track_states",
    indices = [Index("stableHash"), Index("syncStatus")]
)
data class BackupTrackStateEntity(
    @PrimaryKey val localTrackId: Long,
    val stableHash: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val relativePath: String,
    val driveFileId: String?,
    val resumableUploadUri: String?,
    val uploadedBytes: Long,
    val syncStatus: String,
    val errorMessage: String?,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "backup_run_state")
data class BackupRunStateEntity(
    @PrimaryKey val id: Int = 1,
    val rootFolderId: String? = null,
    val latestSnapshotFolderId: String? = null,
    val manifestDriveFileId: String? = null,
    val lastCompletedAt: Long = 0L,
    val lastCompletedSongs: Int = 0,
    val lastCompletedBytes: Long = 0L,
    val activeStatus: String = "IDLE",
    val activeMessage: String? = null
)

@Dao
interface BackupDao {
    @Query("SELECT * FROM backup_track_states")
    fun observeTrackStates(): Flow<List<BackupTrackStateEntity>>

    @Query("SELECT * FROM backup_track_states")
    suspend fun getAllTrackStatesSync(): List<BackupTrackStateEntity>

    @Query("SELECT * FROM backup_track_states WHERE localTrackId = :trackId LIMIT 1")
    suspend fun getTrackState(trackId: Long): BackupTrackStateEntity?

    @Query("SELECT * FROM backup_track_states WHERE stableHash = :hash LIMIT 1")
    suspend fun getTrackStateByHash(hash: String): BackupTrackStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackState(entity: BackupTrackStateEntity)

    @Query("DELETE FROM backup_track_states WHERE localTrackId = :trackId")
    suspend fun deleteTrackState(trackId: Long)

    @Query("DELETE FROM backup_track_states")
    suspend fun clearTrackStates()

    @Query("SELECT * FROM backup_run_state WHERE id = 1 LIMIT 1")
    fun observeRunState(): Flow<BackupRunStateEntity?>

    @Query("SELECT * FROM backup_run_state WHERE id = 1 LIMIT 1")
    suspend fun getRunStateSync(): BackupRunStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRunState(entity: BackupRunStateEntity)
}

@Entity(
    tableName = "ai_conversations",
    indices = [Index("updatedAt")]
)
data class AiConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isPinned: Boolean = false
)

@Entity(
    tableName = "ai_messages",
    indices = [Index("conversationId"), Index(value = ["conversationId", "orderIndex"])]
)
data class AiMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val text: String,
    val timestampMs: Long,
    val isError: Boolean,
    val modelId: String?,
    val toolSummaries: String? = null,
    val orderIndex: Int,
    val attachmentPath: String? = null,
    val attachmentMimeType: String? = null,
    val generatedImagePath: String? = null
)

@Entity(tableName = "ai_plugin_states")
data class AiPluginStateEntity(
    @PrimaryKey val pluginId: String,
    val displayName: String,
    val description: String,
    val transportType: String,
    val endpointUrl: String,
    val authMode: String,
    val isBuiltIn: Boolean,
    val isConnected: Boolean,
    val isEnabled: Boolean,
    val accountLabel: String?,
    val lastError: String?,
    val discoveredToolsJson: String?,
    val requestedPermissionsJson: String?,
    val updatedAt: Long
)

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_conversations ORDER BY isPinned DESC, updatedAt DESC")
    fun observeConversations(): Flow<List<AiConversationEntity>>

    @Query("SELECT * FROM ai_conversations ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getConversationsSync(): List<AiConversationEntity>

    @Query("SELECT * FROM ai_conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: String): AiConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(entity: AiConversationEntity)

    @Query("UPDATE ai_conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameConversation(id: String, title: String, updatedAt: Long)

    @Query("UPDATE ai_conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchConversation(id: String, updatedAt: Long)

    @Query("DELETE FROM ai_conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY orderIndex ASC, timestampMs ASC")
    fun observeMessages(conversationId: String): Flow<List<AiMessageEntity>>

    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY orderIndex ASC, timestampMs ASC")
    suspend fun getMessagesSync(conversationId: String): List<AiMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(entity: AiMessageEntity)

    @Query("DELETE FROM ai_messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("DELETE FROM ai_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    @Transaction
    suspend fun deleteConversationWithMessages(conversationId: String) {
        deleteMessagesForConversation(conversationId)
        deleteConversation(conversationId)
    }
}

@Dao
interface AiPluginDao {
    @Query("SELECT * FROM ai_plugin_states ORDER BY isBuiltIn DESC, displayName ASC")
    fun observePluginStates(): Flow<List<AiPluginStateEntity>>

    @Query("SELECT * FROM ai_plugin_states ORDER BY isBuiltIn DESC, displayName ASC")
    suspend fun getPluginStatesSync(): List<AiPluginStateEntity>

    @Query("SELECT * FROM ai_plugin_states WHERE pluginId = :pluginId LIMIT 1")
    suspend fun getPluginState(pluginId: String): AiPluginStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPluginState(entity: AiPluginStateEntity)

    @Query("DELETE FROM ai_plugin_states WHERE pluginId = :pluginId")
    suspend fun deletePluginState(pluginId: String)
}

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        FavoriteEntity::class,
        PlayHistoryEntity::class,
        QueueItemEntity::class,
        ExcludedPathEntity::class,
        TrackMetadataOverrideEntity::class,
        CustomOrderEntity::class,
        BackupTrackStateEntity::class,
        BackupRunStateEntity::class,
        AiConversationEntity::class,
        AiMessageEntity::class,
        AiPluginStateEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class LumaDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun historyDao(): HistoryDao
    abstract fun queueDao(): QueueDao
    abstract fun libraryConfigDao(): LibraryConfigDao
    abstract fun customOrderDao(): CustomOrderDao
    abstract fun backupDao(): BackupDao
    abstract fun aiChatDao(): AiChatDao
    abstract fun aiPluginDao(): AiPluginDao

    companion object {
        @Volatile
        private var INSTANCE: LumaDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_card_orders (
                        collectionKey TEXT NOT NULL,
                        itemKey TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        PRIMARY KEY(collectionKey, itemKey)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_custom_card_orders_collectionKey ON custom_card_orders(collectionKey)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS backup_track_states (
                        localTrackId INTEGER NOT NULL PRIMARY KEY,
                        stableHash TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        dateModifiedSec INTEGER NOT NULL,
                        relativePath TEXT NOT NULL,
                        driveFileId TEXT,
                        resumableUploadUri TEXT,
                        uploadedBytes INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        errorMessage TEXT,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_backup_track_states_stableHash ON backup_track_states(stableHash)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_backup_track_states_syncStatus ON backup_track_states(syncStatus)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS backup_run_state (
                        id INTEGER NOT NULL PRIMARY KEY,
                        rootFolderId TEXT,
                        latestSnapshotFolderId TEXT,
                        manifestDriveFileId TEXT,
                        lastCompletedAt INTEGER NOT NULL,
                        lastCompletedSongs INTEGER NOT NULL,
                        lastCompletedBytes INTEGER NOT NULL,
                        activeStatus TEXT NOT NULL,
                        activeMessage TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_conversations (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        isPinned INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_ai_conversations_updatedAt ON ai_conversations(updatedAt)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_messages (
                        id TEXT NOT NULL PRIMARY KEY,
                        conversationId TEXT NOT NULL,
                        role TEXT NOT NULL,
                        text TEXT NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        isError INTEGER NOT NULL,
                        modelId TEXT,
                        toolSummaries TEXT,
                        orderIndex INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_ai_messages_conversationId ON ai_messages(conversationId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_ai_messages_conversationId_orderIndex ON ai_messages(conversationId, orderIndex)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_plugin_states (
                        pluginId TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        description TEXT NOT NULL,
                        transportType TEXT NOT NULL,
                        endpointUrl TEXT NOT NULL,
                        authMode TEXT NOT NULL,
                        isBuiltIn INTEGER NOT NULL,
                        isConnected INTEGER NOT NULL,
                        isEnabled INTEGER NOT NULL,
                        accountLabel TEXT,
                        lastError TEXT,
                        discoveredToolsJson TEXT,
                        requestedPermissionsJson TEXT,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_messages ADD COLUMN attachmentPath TEXT")
                db.execSQL("ALTER TABLE ai_messages ADD COLUMN attachmentMimeType TEXT")
                db.execSQL("ALTER TABLE ai_messages ADD COLUMN generatedImagePath TEXT")
            }
        }

        fun getInstance(context: Context): LumaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LumaDatabase::class.java,
                    "luma_player.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

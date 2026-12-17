package com.xanderai.lumaplayer.data.backup

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class BackupFrequency(val label: String, val hoursInterval: Long) {
    DAILY("Cada 24 horas", 24L),
    EVERY_3_DAYS("Cada 3 días", 72L),
    WEEKLY("Cada semana", 168L)
}

enum class SyncOperationType {
    IDLE,
    BACKING_UP,
    PAUSED_BACKUP,
    RESTORING
}

@Immutable
data class GoogleAccountProfile(
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null
) {
    val isLinked: Boolean get() = email.isNotBlank()
}

@Immutable
data class RemoteBackupSummary(
    val backupId: String,
    val manifestFileId: String,
    val createdAt: Long,
    val deviceName: String,
    val totalSongs: Int,
    val totalBytes: Long
)

@Immutable
data class BackupUiState(
    val account: GoogleAccountProfile = GoogleAccountProfile(),
    val driveAuthorized: Boolean = false,
    val lastBackupAt: Long = 0L,
    val lastBackupSongs: Int = 0,
    val lastBackupBytes: Long = 0L,
    val autoBackupEnabled: Boolean = false,
    val autoBackupWifiOnly: Boolean = true,
    val autoBackupFrequency: BackupFrequency = BackupFrequency.DAILY,
    val operationType: SyncOperationType = SyncOperationType.IDLE,
    val currentPhaseLabel: String = "",
    val currentItemName: String = "",
    val processedItems: Int = 0,
    val totalItems: Int = 0,
    val transferredBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val syncedTracksCount: Int = 0,
    val pendingOrFailedCount: Int = 0,
    val failedTrackMessages: List<String> = emptyList(),
    val lastError: String? = null,
    val lastStatusMessage: String? = null,
    val availableBackups: List<RemoteBackupSummary> = emptyList(),
    val isLoadingBackups: Boolean = false
) {
    val isBusy: Boolean
        get() = operationType == SyncOperationType.BACKING_UP || operationType == SyncOperationType.RESTORING

    val isPaused: Boolean
        get() = operationType == SyncOperationType.PAUSED_BACKUP

    val progressFraction: Float
        get() = when {
            totalBytes > 0L -> (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalItems > 0 -> (processedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

data class BackupTrackManifestEntry(
    val stableHash: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val relativePath: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateModifiedSec: Long,
    val driveFileId: String,
    val customCoverDriveFileId: String? = null,
    val customCoverFileName: String? = null
)

data class BackupOverrideEntry(
    val stableHash: String,
    val customTitle: String?,
    val customArtist: String?,
    val customAlbum: String?,
    val customCoverDriveFileId: String? = null,
    val customCoverFileName: String? = null
)

data class BackupPlaylistEntry(
    val name: String,
    val createdAt: Long,
    val trackHashes: List<String>,
    val fallbackTitlesAndArtists: List<Pair<String, String>> = emptyList()
)

data class BackupHistoryEntry(
    val stableHash: String,
    val playedAt: Long,
    val playCount: Int
)

data class BackupManifest(
    val version: Int = CURRENT_MANIFEST_VERSION,
    val backupId: String,
    val createdAt: Long,
    val deviceName: String,
    val totalSongs: Int,
    val totalBytes: Long,
    val tracks: List<BackupTrackManifestEntry>,
    val favoriteHashes: List<String>,
    val playlists: List<BackupPlaylistEntry>,
    val history: List<BackupHistoryEntry>,
    val overrides: List<BackupOverrideEntry>,
    val customOrders: Map<String, List<String>>,
    val excludedPaths: List<String>,
    val preferencesJson: JSONObject,
    val equalizerJson: JSONObject,
    val customBackgroundDriveFileId: String? = null,
    val customBackgroundFileName: String? = null
) {
    companion object {
        const val CURRENT_MANIFEST_VERSION = 1

        fun toJsonString(manifest: BackupManifest): String {
            val root = JSONObject()
            root.put("version", manifest.version)
            root.put("backupId", manifest.backupId)
            root.put("createdAt", manifest.createdAt)
            root.put("deviceName", manifest.deviceName)
            root.put("totalSongs", manifest.totalSongs)
            root.put("totalBytes", manifest.totalBytes)
            manifest.customBackgroundDriveFileId?.let { root.put("customBackgroundDriveFileId", it) }
            manifest.customBackgroundFileName?.let { root.put("customBackgroundFileName", it) }

            val tracksArr = JSONArray()
            manifest.tracks.forEach { t ->
                tracksArr.put(
                    JSONObject().apply {
                        put("stableHash", t.stableHash)
                        put("fileName", t.fileName)
                        put("mimeType", t.mimeType)
                        put("sizeBytes", t.sizeBytes)
                        put("relativePath", t.relativePath)
                        put("title", t.title)
                        put("artist", t.artist)
                        put("album", t.album)
                        put("durationMs", t.durationMs)
                        put("dateModifiedSec", t.dateModifiedSec)
                        put("driveFileId", t.driveFileId)
                        t.customCoverDriveFileId?.let { put("customCoverDriveFileId", it) }
                        t.customCoverFileName?.let { put("customCoverFileName", it) }
                    }
                )
            }
            root.put("tracks", tracksArr)

            root.put("favoriteHashes", JSONArray(manifest.favoriteHashes))

            val playlistsArr = JSONArray()
            manifest.playlists.forEach { pl ->
                val fbArr = JSONArray()
                pl.fallbackTitlesAndArtists.forEach { (title, artist) ->
                    fbArr.put(
                        JSONObject().apply {
                            put("title", title)
                            put("artist", artist)
                        }
                    )
                }
                playlistsArr.put(
                    JSONObject().apply {
                        put("name", pl.name)
                        put("createdAt", pl.createdAt)
                        put("trackHashes", JSONArray(pl.trackHashes))
                        put("fallbackItems", fbArr)
                    }
                )
            }
            root.put("playlists", playlistsArr)

            val histArr = JSONArray()
            manifest.history.forEach { h ->
                histArr.put(
                    JSONObject().apply {
                        put("stableHash", h.stableHash)
                        put("playedAt", h.playedAt)
                        put("playCount", h.playCount)
                    }
                )
            }
            root.put("history", histArr)

            val overArr = JSONArray()
            manifest.overrides.forEach { o ->
                overArr.put(
                    JSONObject().apply {
                        put("stableHash", o.stableHash)
                        o.customTitle?.let { put("customTitle", it) }
                        o.customArtist?.let { put("customArtist", it) }
                        o.customAlbum?.let { put("customAlbum", it) }
                        o.customCoverDriveFileId?.let { put("customCoverDriveFileId", it) }
                        o.customCoverFileName?.let { put("customCoverFileName", it) }
                    }
                )
            }
            root.put("overrides", overArr)

            val ordersObj = JSONObject()
            manifest.customOrders.forEach { (k, v) ->
                ordersObj.put(k, JSONArray(v))
            }
            root.put("customOrders", ordersObj)
            root.put("excludedPaths", JSONArray(manifest.excludedPaths))
            root.put("preferences", manifest.preferencesJson)
            root.put("equalizer", manifest.equalizerJson)
            return root.toString(2)
        }

        fun fromJsonString(raw: String): BackupManifest {
            val root = JSONObject(raw)
            val tracks = mutableListOf<BackupTrackManifestEntry>()
            val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
            for (i in 0 until tracksArr.length()) {
                val obj = tracksArr.getJSONObject(i)
                tracks.add(
                    BackupTrackManifestEntry(
                        stableHash = obj.getString("stableHash"),
                        fileName = obj.optString("fileName", "audio_${i}.mp3"),
                        mimeType = obj.optString("mimeType", "audio/mpeg"),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        relativePath = obj.optString("relativePath", ""),
                        title = obj.optString("title", "Sin título"),
                        artist = obj.optString("artist", "Artista desconocido"),
                        album = obj.optString("album", "Álbum desconocido"),
                        durationMs = obj.optLong("durationMs", 0L),
                        dateModifiedSec = obj.optLong("dateModifiedSec", 0L),
                        driveFileId = obj.optString("driveFileId", ""),
                        customCoverDriveFileId = obj.optString("customCoverDriveFileId", "").ifBlank { null },
                        customCoverFileName = obj.optString("customCoverFileName", "").ifBlank { null }
                    )
                )
            }

            val favArr = root.optJSONArray("favoriteHashes") ?: JSONArray()
            val favorites = List(favArr.length()) { favArr.optString(it) }.filter { it.isNotBlank() }

            val playlists = mutableListOf<BackupPlaylistEntry>()
            val plArr = root.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until plArr.length()) {
                val obj = plArr.getJSONObject(i)
                val hashesArr = obj.optJSONArray("trackHashes") ?: JSONArray()
                val hashes = List(hashesArr.length()) { hashesArr.optString(it) }.filter { it.isNotBlank() }
                val fbArr = obj.optJSONArray("fallbackItems") ?: JSONArray()
                val fallbacks = mutableListOf<Pair<String, String>>()
                for (j in 0 until fbArr.length()) {
                    val fb = fbArr.getJSONObject(j)
                    fallbacks.add(fb.optString("title", "") to fb.optString("artist", ""))
                }
                playlists.add(
                    BackupPlaylistEntry(
                        name = obj.optString("name", "Playlist"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        trackHashes = hashes,
                        fallbackTitlesAndArtists = fallbacks
                    )
                )
            }

            val history = mutableListOf<BackupHistoryEntry>()
            val hArr = root.optJSONArray("history") ?: JSONArray()
            for (i in 0 until hArr.length()) {
                val obj = hArr.getJSONObject(i)
                val hash = obj.optString("stableHash", "")
                if (hash.isNotBlank()) {
                    history.add(
                        BackupHistoryEntry(
                            stableHash = hash,
                            playedAt = obj.optLong("playedAt", System.currentTimeMillis()),
                            playCount = obj.optInt("playCount", 1)
                        )
                    )
                }
            }

            val overrides = mutableListOf<BackupOverrideEntry>()
            val oArr = root.optJSONArray("overrides") ?: JSONArray()
            for (i in 0 until oArr.length()) {
                val obj = oArr.getJSONObject(i)
                val hash = obj.optString("stableHash", "")
                if (hash.isNotBlank()) {
                    overrides.add(
                        BackupOverrideEntry(
                            stableHash = hash,
                            customTitle = obj.optString("customTitle", "").ifBlank { null },
                            customArtist = obj.optString("customArtist", "").ifBlank { null },
                            customAlbum = obj.optString("customAlbum", "").ifBlank { null },
                            customCoverDriveFileId = obj.optString("customCoverDriveFileId", "").ifBlank { null },
                            customCoverFileName = obj.optString("customCoverFileName", "").ifBlank { null }
                        )
                    )
                }
            }

            val orders = mutableMapOf<String, List<String>>()
            val ordersObj = root.optJSONObject("customOrders")
            if (ordersObj != null) {
                val keys = ordersObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = ordersObj.optJSONArray(key) ?: continue
                    orders[key] = List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
                }
            }

            val exArr = root.optJSONArray("excludedPaths") ?: JSONArray()
            val excluded = List(exArr.length()) { exArr.optString(it) }.filter { it.isNotBlank() }

            return BackupManifest(
                version = root.optInt("version", CURRENT_MANIFEST_VERSION),
                backupId = root.optString("backupId", ""),
                createdAt = root.optLong("createdAt", 0L),
                deviceName = root.optString("deviceName", "Dispositivo Android"),
                totalSongs = root.optInt("totalSongs", tracks.size),
                totalBytes = root.optLong("totalBytes", tracks.sumOf { it.sizeBytes }),
                tracks = tracks,
                favoriteHashes = favorites,
                playlists = playlists,
                history = history,
                overrides = overrides,
                customOrders = orders,
                excludedPaths = excluded,
                preferencesJson = root.optJSONObject("preferences") ?: JSONObject(),
                equalizerJson = root.optJSONObject("equalizer") ?: JSONObject(),
                customBackgroundDriveFileId = root.optString("customBackgroundDriveFileId", "").ifBlank { null },
                customBackgroundFileName = root.optString("customBackgroundFileName", "").ifBlank { null }
            )
        }
    }
}

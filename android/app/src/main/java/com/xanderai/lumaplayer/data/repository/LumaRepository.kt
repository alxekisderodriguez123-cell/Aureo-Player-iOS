package com.xanderai.lumaplayer.data.repository

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.xanderai.lumaplayer.data.local.ExcludedPathEntity
import com.xanderai.lumaplayer.data.local.FavoriteEntity
import com.xanderai.lumaplayer.data.local.LumaDatabase
import com.xanderai.lumaplayer.data.local.PlayHistoryEntity
import com.xanderai.lumaplayer.data.local.PlaylistEntity
import com.xanderai.lumaplayer.data.local.PlaylistTrackCrossRef
import com.xanderai.lumaplayer.data.local.QueueItemEntity
import com.xanderai.lumaplayer.data.local.TrackMetadataOverrideEntity
import com.xanderai.lumaplayer.data.model.AlbumGroup
import com.xanderai.lumaplayer.data.model.ArtistGroup
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.DuplicateGroup
import com.xanderai.lumaplayer.data.model.LyricLine
import com.xanderai.lumaplayer.data.model.MediaKind
import com.xanderai.lumaplayer.data.model.Playlist
import com.xanderai.lumaplayer.data.model.QueueMediaItem
import com.xanderai.lumaplayer.data.model.VideoItem
import com.xanderai.lumaplayer.data.preferences.LumaPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class ScanSummary(
    val totalAudio: Int = 0,
    val totalVideos: Int = 0,
    val addedCount: Int = 0,
    val removedCount: Int = 0
)

class LumaRepository(
    private val context: Context,
    private val scanner: MediaStoreScanner,
    private val database: LumaDatabase,
    val artworkCacheManager: ArtworkCacheManager,
    private val preferences: LumaPreferences
) {
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val mediaNotifier = MediaLibraryNotifier(context)
    private var artworkHydrationJob: Job? = null

    private val _audioTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    val audioTracks: StateFlow<List<AudioTrack>> = _audioTracks.asStateFlow()

    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos: StateFlow<List<VideoItem>> = _videos.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lastScanSummary = MutableStateFlow(ScanSummary())
    val lastScanSummary: StateFlow<ScanSummary> = _lastScanSummary.asStateFlow()

    val excludedPathsFlow: Flow<List<String>> = database.libraryConfigDao()
        .observeExcludedPaths()
        .map { list -> list.map { it.pathPrefix } }

    val favoriteIdsFlow: Flow<Set<Long>> = database.favoriteDao()
        .observeFavoriteIds()
        .map { it.toSet() }

    val customOrdersFlow: Flow<Map<String, List<String>>> = database.customOrderDao()
        .observeAllOrders()
        .map { list ->
            list.groupBy { it.collectionKey }
                .mapValues { (_, entries) ->
                    entries.sortedBy { it.position }.map { it.itemKey }
                }
        }

    val playlistsFlow: Flow<List<Playlist>> = combine(
        database.playlistDao().observePlaylists(),
        database.playlistDao().observeAllPlaylistTracks(),
        _audioTracks
    ) { entities, crossRefs, tracks ->
        val trackMap = tracks.associateBy { it.id }
        val refsByPlaylist = crossRefs.groupBy { it.playlistId }
        entities.map { entity ->
            val playlistTracks = refsByPlaylist[entity.id]
                .orEmpty()
                .sortedBy { it.position }
                .mapNotNull { trackMap[it.trackId] }
            Playlist(
                id = entity.id,
                name = entity.name,
                createdAt = entity.createdAt,
                tracks = playlistTracks
            )
        }
    }

    val recentHistoryTracksFlow: Flow<List<AudioTrack>> = combine(
        database.historyDao().observeHistory(),
        _audioTracks
    ) { history, tracks ->
        val trackMap = tracks.associateBy { it.id }
        history.filter { it.kind == MediaKind.AUDIO.name }
            .mapNotNull { trackMap[it.mediaId] }
    }

    val albumsFlow: Flow<List<AlbumGroup>> = _audioTracks.map { tracks ->
        tracks.groupBy { it.albumId to it.album }
            .map { (key, albumTracks) ->
                AlbumGroup(
                    albumId = key.first,
                    name = key.second,
                    artist = albumTracks.firstOrNull()?.artist ?: "Varios artistas",
                    artUri = albumTracks.firstNotNullOfOrNull { it.albumArtUri },
                    tracks = albumTracks
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val artistsFlow: Flow<List<ArtistGroup>> = _audioTracks.map { tracks ->
        tracks.groupBy { it.artist }
            .map { (artist, artistTracks) ->
                ArtistGroup(
                    name = artist,
                    tracks = artistTracks,
                    artUri = artistTracks.firstNotNullOfOrNull { it.albumArtUri }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val duplicatesFlow: Flow<List<DuplicateGroup>> = _audioTracks.map { tracks ->
        tracks.groupBy {
            "${it.title.trim().lowercase()}|${it.artist.trim().lowercase()}|${it.durationMs / 1000L}"
        }
            .filter { it.value.size > 1 }
            .map { (sig, list) -> DuplicateGroup(signature = sig, tracks = list) }
    }

    fun ensureNotificationChannels() {
        mediaNotifier.ensureChannel()
    }

    fun observeMediaStoreChanges(): Flow<Unit> = scanner.observeMediaChanges()

    suspend fun refreshLibrary() = refreshMutex.withLock {
        _isScanning.value = true
        try {
            val prevIds = _audioTracks.value.map { it.id }.toSet()
            val excluded = database.libraryConfigDao().getExcludedPathsSync()
                .map { it.pathPrefix }.toSet()
            val overrides = database.libraryConfigDao().getOverridesSync()
                .associateBy { it.trackId }

            val scannedAudio = scanner.scanAudioTracks(excluded, overrides)
            val scannedVideos = scanner.scanVideos(excluded)

            val newIds = scannedAudio.map { it.id }.toSet()
            val added = if (prevIds.isEmpty()) 0 else (newIds - prevIds).size
            val removed = if (prevIds.isEmpty()) 0 else (prevIds - newIds).size

            _audioTracks.value = scannedAudio
            _videos.value = scannedVideos
            _lastScanSummary.value = ScanSummary(
                totalAudio = scannedAudio.size,
                totalVideos = scannedVideos.size,
                addedCount = added,
                removedCount = removed
            )

            val (audioGranted, videoGranted) = readMediaPermissionsGranted()
            val notificationsEnabled = runCatching {
                preferences.settingsFlow.first().notificationsEnabled
            }.getOrDefault(true)
            mediaNotifier.processScanAndNotifyIfEnabled(
                audioGranted = audioGranted,
                videoGranted = videoGranted,
                audioTracks = scannedAudio,
                videos = scannedVideos,
                notificationsEnabled = notificationsEnabled
            )

            hydrateEmbeddedArtworkAsync(scannedAudio, overrides)
        } finally {
            _isScanning.value = false
        }
    }

    private fun readMediaPermissionsGranted(): Pair<Boolean, Boolean> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val audio = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val video = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            audio to video
        } else {
            val storage = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            storage to storage
        }
    }

    private fun hydrateEmbeddedArtworkAsync(
        tracks: List<AudioTrack>,
        overrides: Map<Long, TrackMetadataOverrideEntity>
    ) {
        artworkHydrationJob?.cancel()
        artworkHydrationJob = bgScope.launch {
            val updated = tracks.toMutableList()
            var changedSinceBatch = 0
            var firstBatchPublished = false
            for (i in updated.indices) {
                val track = updated[i]
                if (track.albumArtUri != null) continue
                val customPath = overrides[track.id]?.customCoverPath
                val resolved = artworkCacheManager.resolveTrackArtwork(
                    trackId = track.id,
                    contentUri = track.contentUri,
                    dateModifiedSec = track.dateModifiedSec,
                    customCoverPath = customPath
                )
                if (resolved != null) {
                    updated[i] = track.copy(albumArtUri = resolved)
                    changedSinceBatch++
                    val threshold = if (!firstBatchPublished) 12 else 30
                    if (changedSinceBatch >= threshold) {
                        _audioTracks.value = updated.toList()
                        changedSinceBatch = 0
                        firstBatchPublished = true
                    }
                }
            }
            if (changedSinceBatch > 0) {
                _audioTracks.value = updated.toList()
            }
        }
    }

    suspend fun updateTrackMetadata(
        track: AudioTrack,
        newTitle: String,
        newArtist: String,
        newAlbum: String
    ) = withContext(Dispatchers.IO) {
        val cleanTitle = newTitle.trim().ifEmpty { track.title }
        val cleanArtist = newArtist.trim().ifEmpty { track.artist }
        val cleanAlbum = newAlbum.trim().ifEmpty { track.album }

        // Save local override so edits always persist immediately
        val existing = database.libraryConfigDao().getOverridesSync().find { it.trackId == track.id }
        database.libraryConfigDao().upsertOverride(
            TrackMetadataOverrideEntity(
                trackId = track.id,
                customTitle = cleanTitle,
                customArtist = cleanArtist,
                customAlbum = cleanAlbum,
                customCoverPath = existing?.customCoverPath
            )
        )

        // Attempt MediaStore metadata update when OS permissions permit
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, cleanTitle)
                put(MediaStore.Audio.Media.ARTIST, cleanArtist)
                put(MediaStore.Audio.Media.ALBUM, cleanAlbum)
            }
            context.contentResolver.update(track.contentUri, values, null, null)
        }

        refreshLibrary()
    }

    suspend fun setCustomTrackCover(track: AudioTrack, pickedImageUri: Uri): Boolean {
        val savedPath = artworkCacheManager.saveCustomCoverForTrack(track.id, pickedImageUri) ?: return false
        val existing = database.libraryConfigDao().getOverridesSync().find { it.trackId == track.id }
        database.libraryConfigDao().upsertOverride(
            TrackMetadataOverrideEntity(
                trackId = track.id,
                customTitle = existing?.customTitle,
                customArtist = existing?.customArtist,
                customAlbum = existing?.customAlbum,
                customCoverPath = savedPath
            )
        )
        refreshLibrary()
        return true
    }

    suspend fun addExcludedPath(pathPrefix: String) {
        val clean = pathPrefix.trim()
        if (clean.isEmpty()) return
        database.libraryConfigDao().addExcludedPath(ExcludedPathEntity(pathPrefix = clean))
        refreshLibrary()
    }

    suspend fun removeExcludedPath(pathPrefix: String) {
        database.libraryConfigDao().removeExcludedPath(pathPrefix)
        refreshLibrary()
    }

    suspend fun clearArtworkCache() {
        artworkCacheManager.clearCache()
        refreshLibrary()
    }

    suspend fun finalizeTrackDeletion(track: AudioTrack) = withContext(Dispatchers.IO) {
        val existingOverride = database.libraryConfigDao().getOverridesSync().find { it.trackId == track.id }
        database.favoriteDao().removeFavorite(track.id)
        database.playlistDao().removeTrackFromAllPlaylists(track.id)
        database.historyDao().deleteEntry(track.id, MediaKind.AUDIO.name)
        database.queueDao().deleteMediaFromQueue(track.id, MediaKind.AUDIO.name)
        database.libraryConfigDao().deleteOverride(track.id)
        database.customOrderDao().deleteItemKey("song_${track.id}")
        database.backupDao().deleteTrackState(track.id)
        artworkCacheManager.removeTrackCaches(track.id, existingOverride?.customCoverPath)

        _audioTracks.value = _audioTracks.value.filterNot { it.id == track.id }
        refreshLibrary()
    }

    suspend fun toggleFavorite(trackId: Long) {
        val dao = database.favoriteDao()
        if (dao.isFavorite(trackId)) {
            dao.removeFavorite(trackId)
        } else {
            dao.addFavorite(FavoriteEntity(trackId = trackId))
        }
    }

    suspend fun recordPlay(mediaId: Long, kind: MediaKind) {
        val dao = database.historyDao()
        val existing = dao.getById(mediaId)
        dao.upsert(
            PlayHistoryEntity(
                mediaId = mediaId,
                kind = kind.name,
                playedAt = System.currentTimeMillis(),
                playCount = (existing?.playCount ?: 0) + 1
            )
        )
    }

    suspend fun createPlaylist(name: String): Long {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return -1L
        return database.playlistDao().insertPlaylist(PlaylistEntity(name = cleanName))
    }

    suspend fun createPlaylistFromQueue(name: String, queue: List<QueueMediaItem>): Long {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return -1L
        val audioIds = queue.filter { it.kind == MediaKind.AUDIO }.map { it.mediaId }.distinct()
        if (audioIds.isEmpty()) return -1L
        val playlistId = database.playlistDao().insertPlaylist(PlaylistEntity(name = cleanName))
        if (playlistId > 0L) {
            database.playlistDao().replacePlaylistOrder(playlistId, audioIds)
        }
        return playlistId
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        database.playlistDao().updatePlaylist(PlaylistEntity(id = playlistId, name = clean))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        database.playlistDao().clearPlaylistTracks(playlistId)
        database.playlistDao().deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        val existing = database.playlistDao().getPlaylistTracksSync(playlistId)
        if (existing.any { it.trackId == trackId }) return
        val nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
        database.playlistDao().upsertPlaylistTrack(
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = nextPos)
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        database.playlistDao().removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun reorderPlaylist(playlistId: Long, orderedTrackIds: List<Long>) {
        database.playlistDao().replacePlaylistOrder(playlistId, orderedTrackIds)
    }

    suspend fun saveCustomOrder(collectionKey: String, orderedItemKeys: List<String>) {
        database.customOrderDao().replaceOrder(collectionKey, orderedItemKeys)
    }

    fun exportPlaylistToJson(playlist: Playlist): String {
        val root = JSONObject()
        root.put("name", playlist.name)
        root.put("app", "Aureo Player")
        val arr = JSONArray()
        playlist.tracks.forEach { t ->
            val obj = JSONObject()
            obj.put("title", t.title)
            obj.put("artist", t.artist)
            obj.put("album", t.album)
            obj.put("filePath", t.filePath)
            arr.put(obj)
        }
        root.put("tracks", arr)
        return root.toString(2)
    }

    suspend fun importPlaylistFromContent(rawContent: String, fallbackName: String): Long {
        val trimmed = rawContent.trim()
        val tracks = _audioTracks.value
        val matchedIds = mutableListOf<Long>()
        var playlistName = fallbackName.ifBlank { "Playlist importada" }

        if (trimmed.startsWith("{")) {
            runCatching {
                val root = JSONObject(trimmed)
                playlistName = root.optString("name", playlistName).ifBlank { playlistName }
                val arr = root.optJSONArray("tracks") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val path = obj.optString("filePath", "")
                    val title = obj.optString("title", "")
                    val artist = obj.optString("artist", "")
                    val match = tracks.find {
                        (path.isNotBlank() && it.filePath.equals(path, ignoreCase = true)) ||
                            (it.title.equals(title, ignoreCase = true) && it.artist.equals(artist, ignoreCase = true)) ||
                            it.title.equals(title, ignoreCase = true)
                    }
                    if (match != null && !matchedIds.contains(match.id)) matchedIds.add(match.id)
                }
            }
        } else {
            // M3U / M3U8 support
            trimmed.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .forEach { entry ->
                    val fileName = entry.substringAfterLast('/').substringAfterLast('\\')
                    val match = tracks.find {
                        it.filePath.equals(entry, ignoreCase = true) ||
                            it.filePath.endsWith(fileName, ignoreCase = true) ||
                            it.title.equals(fileName.substringBeforeLast('.'), ignoreCase = true)
                    }
                    if (match != null && !matchedIds.contains(match.id)) matchedIds.add(match.id)
                }
        }

        val id = createPlaylist(playlistName)
        if (id > 0 && matchedIds.isNotEmpty()) {
            database.playlistDao().replacePlaylistOrder(id, matchedIds)
        }
        return id
    }

    suspend fun saveQueue(items: List<QueueMediaItem>) {
        val entities = items.mapIndexed { index, item ->
            QueueItemEntity(
                mediaId = item.mediaId,
                kind = item.kind.name,
                title = item.title,
                subtitle = item.subtitle,
                durationMs = item.durationMs,
                contentUriString = item.contentUri.toString(),
                artUriString = item.artUri?.toString(),
                position = index
            )
        }
        database.queueDao().replaceQueue(entities)
    }

    suspend fun loadSavedQueue(): List<QueueMediaItem> {
        return database.queueDao().getSavedQueue().map { entity ->
            QueueMediaItem(
                mediaId = entity.mediaId,
                kind = runCatching { MediaKind.valueOf(entity.kind) }.getOrDefault(MediaKind.AUDIO),
                title = entity.title,
                subtitle = entity.subtitle,
                durationMs = entity.durationMs,
                contentUri = Uri.parse(entity.contentUriString),
                artUri = entity.artUriString?.let { Uri.parse(it) }
            )
        }
    }

    suspend fun loadLyrics(track: AudioTrack): List<LyricLine> = scanner.loadLyricsForTrack(track)
}

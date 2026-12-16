package com.xanderai.lumaplayer.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.xanderai.lumaplayer.data.local.TrackMetadataOverrideEntity
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.LyricLine
import com.xanderai.lumaplayer.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File

class MediaStoreScanner(
    private val context: Context,
    private val artworkCacheManager: ArtworkCacheManager
) {

    private val resolver: ContentResolver = context.contentResolver

    private fun hasAudioAccess(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return androidx.core.content.ContextCompat.checkSelfPermission(
            context, perm
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun hasVideoAccess(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_VIDEO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return androidx.core.content.ContextCompat.checkSelfPermission(
            context, perm
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun observeMediaChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: android.net.Uri?) {
                trySend(Unit)
            }
        }
        val audioUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val videoUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        resolver.registerContentObserver(audioUri, true, observer)
        resolver.registerContentObserver(videoUri, true, observer)
        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }

    suspend fun scanAudioTracks(
        excludedPrefixes: Set<String> = emptySet(),
        overrides: Map<Long, TrackMetadataOverrideEntity> = emptyMap()
    ): List<AudioTrack> = withContext(Dispatchers.IO) {
        if (!hasAudioAccess()) return@withContext emptyList()

        val tracks = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.BITRATE)
        }

        val selection = "${MediaStore.Audio.Media.SIZE} > 0 AND (${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 1500)"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            resolver.query(collection, projectionList.toTypedArray(), selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val modCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val displayCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                } else -1

                while (cursor.moveToNext()) {
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) ?: "" else ""
                    val displayName = if (displayCol >= 0) cursor.getString(displayCol) ?: "" else ""
                    val filePath = dataPath.ifBlank {
                        if (relPath.isNotBlank() || displayName.isNotBlank()) "/$relPath$displayName" else ""
                    }
                    if (filePath.isNotBlank() && excludedPrefixes.any { prefix ->
                            filePath.startsWith(prefix, ignoreCase = true)
                        }
                    ) {
                        continue
                    }

                    val id = cursor.getLong(idCol)
                    val albumId = cursor.getLong(albumIdCol)
                    val dateModifiedSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )

                    val override = overrides[id]
                    val rawTitle = cursor.getString(titleCol)
                        ?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.').ifBlank { "Pista sin título" }
                    val rawArtist = cursor.getString(artistCol)
                    val baseArtist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") {
                        "Artista desconocido"
                    } else rawArtist

                    val rawAlbum = cursor.getString(albumCol)
                    val baseAlbum = if (rawAlbum.isNullOrBlank() || rawAlbum == "<unknown>") {
                        "Álbum desconocido"
                    } else rawAlbum

                    val cachedArtUri = artworkCacheManager.getCachedArtworkUri(
                        trackId = id,
                        dateModifiedSec = dateModifiedSec,
                        customCoverPath = override?.customCoverPath
                    )
                    val bitrateBps = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0

                    tracks.add(
                        AudioTrack(
                            id = id,
                            contentUri = contentUri,
                            title = override?.customTitle?.takeIf { it.isNotBlank() } ?: rawTitle,
                            artist = override?.customArtist?.takeIf { it.isNotBlank() } ?: baseArtist,
                            album = override?.customAlbum?.takeIf { it.isNotBlank() } ?: baseAlbum,
                            albumId = albumId,
                            albumArtUri = cachedArtUri,
                            durationMs = cursor.getLong(durationCol),
                            dateAddedSec = cursor.getLong(dateCol),
                            dateModifiedSec = dateModifiedSec,
                            filePath = filePath,
                            sizeBytes = cursor.getLong(sizeCol),
                            mimeType = cursor.getString(mimeCol) ?: "audio/mpeg",
                            bitrateKbps = if (bitrateBps > 0) bitrateBps / 1000 else 0
                        )
                    )
                }
            }
        }
        tracks
    }

    suspend fun scanVideos(excludedPrefixes: Set<String> = emptySet()): List<VideoItem> = withContext(Dispatchers.IO) {
        if (!hasVideoAccess()) return@withContext emptyList()

        val videos = mutableListOf<VideoItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projectionList = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Video.Media.RELATIVE_PATH)
        }

        val selection = "${MediaStore.Video.Media.SIZE} > 0"
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            resolver.query(collection, projectionList.toTypedArray(), selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val displayCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) ?: "" else ""
                    val displayName = if (displayCol >= 0) cursor.getString(displayCol) ?: "" else ""
                    val filePath = dataPath.ifBlank {
                        if (relPath.isNotBlank() || displayName.isNotBlank()) "/$relPath$displayName" else ""
                    }
                    if (filePath.isNotBlank() && excludedPrefixes.any { prefix ->
                            filePath.startsWith(prefix, ignoreCase = true)
                        }
                    ) {
                        continue
                    }
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val title = cursor.getString(titleCol)
                        ?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.').ifBlank { "Vídeo sin título" }
                    videos.add(
                        VideoItem(
                            id = id,
                            contentUri = contentUri,
                            title = title,
                            durationMs = cursor.getLong(durationCol),
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            dateAddedSec = cursor.getLong(dateCol),
                            folderName = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "Vídeos" else "Vídeos",
                            filePath = filePath,
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4"
                        )
                    )
                }
            }
        }
        videos
    }

    suspend fun loadLyricsForTrack(track: AudioTrack): List<LyricLine> = withContext(Dispatchers.IO) {
        if (track.filePath.isNotBlank()) {
            val audioFile = File(track.filePath)
            val lrcFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
            if (lrcFile.exists() && lrcFile.canRead()) {
                val parsed = parseLrcContent(lrcFile.readText())
                if (parsed.isNotEmpty()) return@withContext parsed
            }
            val txtFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.txt")
            if (txtFile.exists() && txtFile.canRead()) {
                val lines = txtFile.readLines()
                    .filter { it.isNotBlank() }
                    .mapIndexed { idx, line -> LyricLine(timeMs = idx * 4000L, text = line.trim()) }
                if (lines.isNotEmpty()) return@withContext lines
            }
        }

        val embedded = extractId3Uslt(track)
        if (!embedded.isNullOrBlank()) {
            val lrcParsed = parseLrcContent(embedded)
            if (lrcParsed.isNotEmpty()) return@withContext lrcParsed
            return@withContext embedded.lines()
                .filter { it.isNotBlank() }
                .mapIndexed { idx, line -> LyricLine(timeMs = idx * 4000L, text = line.trim()) }
        }
        emptyList()
    }

    private fun extractId3Uslt(track: AudioTrack): String? {
        return runCatching {
            resolver.openInputStream(track.contentUri)?.use { stream ->
                val header = ByteArray(10)
                if (stream.read(header) != 10) return@use null
                if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                    return@use null
                }
                val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                    ((header[7].toInt() and 0x7F) shl 14) or
                    ((header[8].toInt() and 0x7F) shl 7) or
                    (header[9].toInt() and 0x7F)
                val safeSize = tagSize.coerceAtMost(512 * 1024)
                val tagBytes = ByteArray(safeSize)
                val readCount = stream.read(tagBytes)
                if (readCount <= 0) return@use null
                val raw = String(tagBytes, 0, readCount, Charsets.ISO_8859_1)
                val usltIdx = raw.indexOf("USLT")
                if (usltIdx < 0 || usltIdx + 14 >= readCount) return@use null
                val frameSize = ((tagBytes[usltIdx + 4].toInt() and 0xFF) shl 24) or
                    ((tagBytes[usltIdx + 5].toInt() and 0xFF) shl 16) or
                    ((tagBytes[usltIdx + 6].toInt() and 0xFF) shl 8) or
                    (tagBytes[usltIdx + 7].toInt() and 0xFF)
                val start = usltIdx + 10
                val end = (start + frameSize).coerceAtMost(readCount)
                if (end <= start + 4) return@use null
                val encodingByte = tagBytes[start].toInt() and 0xFF
                val charset = when (encodingByte) {
                    1, 2 -> Charsets.UTF_16
                    3 -> Charsets.UTF_8
                    else -> Charsets.ISO_8859_1
                }
                var textStart = start + 4
                while (textStart < end && tagBytes[textStart] != 0.toByte()) textStart++
                while (textStart < end && tagBytes[textStart] == 0.toByte()) textStart++
                if (textStart >= end) return@use null
                String(tagBytes, textStart, end - textStart, charset).trim('\u0000', ' ', '\r', '\n')
            }
        }.getOrNull()
    }

    private fun parseLrcContent(content: String): List<LyricLine> {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
        val result = mutableListOf<LyricLine>()
        content.lineSequence().forEach { line ->
            val match = regex.find(line.trim()) ?: return@forEach
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[3]
            val msPart = when (fracRaw.length) {
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                3 -> fracRaw.toLongOrNull() ?: 0L
                else -> 0L
            }
            val text = match.groupValues[4].trim()
            if (text.isNotEmpty()) {
                result.add(LyricLine(timeMs = min * 60_000L + sec * 1000L + msPart, text = text))
            }
        }
        return result.sortedBy { it.timeMs }
    }
}

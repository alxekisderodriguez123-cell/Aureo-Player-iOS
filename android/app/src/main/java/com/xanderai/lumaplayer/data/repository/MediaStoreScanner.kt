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
import com.xanderai.lumaplayer.data.model.LyricWord
import com.xanderai.lumaplayer.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset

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
            MediaStore.Video.Media.BUCKET_ID,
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
                val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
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
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            relativePath = relPath,
                            bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else 0L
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
                val parsed = parseLrcContent(lrcFile.readText(), track.durationMs)
                if (parsed.isNotEmpty()) return@withContext parsed
            }
            val txtFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.txt")
            if (txtFile.exists() && txtFile.canRead()) {
                val rawTxt = txtFile.readText()
                val lrcFromTxt = parseLrcContent(rawTxt, track.durationMs)
                if (lrcFromTxt.isNotEmpty()) return@withContext lrcFromTxt
                val lines = rawTxt.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { line ->
                        LyricLine(
                            timeMs = -1L,
                            text = line,
                            isSynchronized = false
                        )
                    }
                if (lines.isNotEmpty()) return@withContext lines
            }
        }

        val id3Lyrics = extractId3Lyrics(track)
        if (id3Lyrics.isNotEmpty()) return@withContext id3Lyrics
        emptyList()
    }

    private fun extractId3Lyrics(track: AudioTrack): List<LyricLine> {
        return runCatching {
            resolver.openInputStream(track.contentUri)?.use { stream ->
                val header = ByteArray(10)
                if (stream.read(header) != 10) return@use emptyList()
                if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                    return@use emptyList()
                }
                val majorVersion = header[3].toInt() and 0xFF
                val synchsafeFrames = majorVersion >= 4
                val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                    ((header[7].toInt() and 0x7F) shl 14) or
                    ((header[8].toInt() and 0x7F) shl 7) or
                    (header[9].toInt() and 0x7F)
                val safeSize = tagSize.coerceAtMost(768 * 1024)
                val tagBytes = ByteArray(safeSize)
                var readCount = 0
                while (readCount < safeSize) {
                    val r = stream.read(tagBytes, readCount, safeSize - readCount)
                    if (r <= 0) break
                    readCount += r
                }
                if (readCount <= 10) return@use emptyList()

                var pos = 0
                if ((header[5].toInt() and 0x40) != 0 && readCount > 4) {
                    pos += readId3Int32(tagBytes, 0, synchsafeFrames).coerceAtLeast(4)
                }

                var usltText: String? = null
                val syltLines = mutableListOf<LyricLine>()

                while (pos + 10 < readCount) {
                    val frameId = String(tagBytes, pos, 4, Charsets.ISO_8859_1)
                    if (frameId.all { it == '\u0000' }) break
                    val frameSize = readId3Int32(tagBytes, pos + 4, synchsafeFrames)
                    if (frameSize <= 0 || pos + 10 + frameSize > readCount) break
                    val start = pos + 10
                    val end = start + frameSize

                    if (frameId == "SYLT" && syltLines.isEmpty() && frameSize > 7) {
                        syltLines.addAll(parseSyltFrame(tagBytes, start, end))
                    } else if (frameId == "USLT" && usltText == null && frameSize > 4) {
                        usltText = parseUsltFrame(tagBytes, start, end)
                    }
                    pos += 10 + frameSize
                }

                if (syltLines.isNotEmpty()) {
                    return@use finalizeLyricTimings(syltLines, track.durationMs)
                }
                if (!usltText.isNullOrBlank()) {
                    val lrcParsed = parseLrcContent(usltText, track.durationMs)
                    if (lrcParsed.isNotEmpty()) return@use lrcParsed
                    return@use usltText.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { LyricLine(timeMs = -1L, text = it, isSynchronized = false) }
                }
                emptyList()
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun readId3Int32(buf: ByteArray, offset: Int, synchsafe: Boolean): Int {
        return if (synchsafe) {
            ((buf[offset].toInt() and 0x7F) shl 21) or
                ((buf[offset + 1].toInt() and 0x7F) shl 14) or
                ((buf[offset + 2].toInt() and 0x7F) shl 7) or
                (buf[offset + 3].toInt() and 0x7F)
        } else {
            ((buf[offset].toInt() and 0xFF) shl 24) or
                ((buf[offset + 1].toInt() and 0xFF) shl 16) or
                ((buf[offset + 2].toInt() and 0xFF) shl 8) or
                (buf[offset + 3].toInt() and 0xFF)
        }
    }

    private fun charsetForId3Encoding(encodingByte: Int): Charset = when (encodingByte) {
        1, 2 -> Charsets.UTF_16
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun parseUsltFrame(data: ByteArray, start: Int, end: Int): String? {
        val encodingByte = data[start].toInt() and 0xFF
        val charset = charsetForId3Encoding(encodingByte)
        var textStart = start + 4
        if (encodingByte == 1 || encodingByte == 2) {
            while (textStart + 1 < end && !(data[textStart] == 0.toByte() && data[textStart + 1] == 0.toByte())) {
                textStart += 2
            }
            textStart += 2
        } else {
            while (textStart < end && data[textStart] != 0.toByte()) textStart++
            textStart++
        }
        if (textStart >= end) return null
        return String(data, textStart, end - textStart, charset).trim('\u0000', ' ', '\r', '\n')
    }

    private fun parseSyltFrame(data: ByteArray, start: Int, end: Int): List<LyricLine> {
        val encodingByte = data[start].toInt() and 0xFF
        val timestampFormat = data[start + 4].toInt() and 0xFF
        // Format 2 = milliseconds as unit; format 1 = MPEG frames (skip if not ms)
        if (timestampFormat != 2) return emptyList()
        val charset = charsetForId3Encoding(encodingByte)
        var idx = start + 6
        if (encodingByte == 1 || encodingByte == 2) {
            while (idx + 1 < end && !(data[idx] == 0.toByte() && data[idx + 1] == 0.toByte())) idx += 2
            idx += 2
        } else {
            while (idx < end && data[idx] != 0.toByte()) idx++
            idx++
        }
        val lines = mutableListOf<LyricLine>()
        while (idx < end - 4) {
            val strStart = idx
            if (encodingByte == 1 || encodingByte == 2) {
                while (idx + 1 < end && !(data[idx] == 0.toByte() && data[idx + 1] == 0.toByte())) idx += 2
                val text = String(data, strStart, (idx - strStart).coerceAtLeast(0), charset).trim()
                idx += 2
                if (idx + 4 > end) break
                val ts = ((data[idx].toLong() and 0xFF) shl 24) or
                    ((data[idx + 1].toLong() and 0xFF) shl 16) or
                    ((data[idx + 2].toLong() and 0xFF) shl 8) or
                    (data[idx + 3].toLong() and 0xFF)
                idx += 4
                if (text.isNotEmpty()) lines.add(LyricLine(timeMs = ts, text = text, isSynchronized = true))
            } else {
                while (idx < end && data[idx] != 0.toByte()) idx++
                val text = String(data, strStart, (idx - strStart).coerceAtLeast(0), charset).trim()
                idx++
                if (idx + 4 > end) break
                val ts = ((data[idx].toLong() and 0xFF) shl 24) or
                    ((data[idx + 1].toLong() and 0xFF) shl 16) or
                    ((data[idx + 2].toLong() and 0xFF) shl 8) or
                    (data[idx + 3].toLong() and 0xFF)
                idx += 4
                if (text.isNotEmpty()) lines.add(LyricLine(timeMs = ts, text = text, isSynchronized = true))
            }
        }
        return lines
    }

    private fun parseLrcContent(content: String, trackDurationMs: Long): List<LyricLine> {
        val lineTagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val offsetRegex = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)
        val wordTagRegex = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")

        var globalOffsetMs = 0L
        val parsed = mutableListOf<LyricLine>()

        content.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            offsetRegex.find(trimmed)?.let { offMatch ->
                globalOffsetMs = offMatch.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }

            val lineMatches = lineTagRegex.findAll(trimmed).toList()
            if (lineMatches.isEmpty()) return@forEach

            val bodyStart = lineMatches.last().range.last + 1
            val rawBody = if (bodyStart < trimmed.length) trimmed.substring(bodyStart).trim() else ""
            if (rawBody.isEmpty()) return@forEach

            val wordMatches = wordTagRegex.findAll(rawBody).toList()
            val cleanText: String
            val words: List<LyricWord>
            if (wordMatches.isNotEmpty()) {
                val builtText = StringBuilder()
                val rawWords = mutableListOf<Pair<Long, String>>()
                wordMatches.forEach { wm ->
                    val ts = parseTagMs(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) + globalOffsetMs
                    val token = wm.groupValues[4]
                    if (token.isNotEmpty()) {
                        builtText.append(token)
                        rawWords.add(ts.coerceAtLeast(0L) to token)
                    }
                }
                cleanText = builtText.toString().trim()
                words = rawWords.mapIndexed { idx, (startMs, token) ->
                    val nextStart = rawWords.getOrNull(idx + 1)?.first ?: (startMs + 650L)
                    LyricWord(startMs = startMs, endMs = nextStart.coerceAtLeast(startMs + 80L), text = token)
                }
            } else {
                cleanText = rawBody
                words = emptyList()
            }

            if (cleanText.isNotEmpty()) {
                lineMatches.forEach { lm ->
                    val ts = (parseTagMs(lm.groupValues[1], lm.groupValues[2], lm.groupValues[3]) + globalOffsetMs)
                        .coerceAtLeast(0L)
                    parsed.add(
                        LyricLine(
                            timeMs = ts,
                            text = cleanText,
                            words = words,
                            isSynchronized = true
                        )
                    )
                }
            }
        }
        return finalizeLyricTimings(parsed, trackDurationMs)
    }

    private fun parseTagMs(minRaw: String, secRaw: String, fracRaw: String): Long {
        val min = minRaw.toLongOrNull() ?: 0L
        val sec = secRaw.toLongOrNull() ?: 0L
        val msPart = when (fracRaw.length) {
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            3 -> fracRaw.toLongOrNull() ?: 0L
            else -> 0L
        }
        return min * 60_000L + sec * 1000L + msPart
    }

    private fun finalizeLyricTimings(lines: List<LyricLine>, trackDurationMs: Long): List<LyricLine> {
        if (lines.isEmpty()) return emptyList()
        val sorted = lines.sortedBy { it.timeMs }
        return sorted.mapIndexed { idx, line ->
            val nextTime = sorted.getOrNull(idx + 1)?.timeMs
            val computedEnd = nextTime ?: if (trackDurationMs > line.timeMs) trackDurationMs else line.timeMs + 5000L
            val adjustedWords = if (line.words.isNotEmpty()) {
                line.words.mapIndexed { wIdx, w ->
                    val nextW = line.words.getOrNull(wIdx + 1)?.startMs ?: computedEnd
                    w.copy(endMs = nextW.coerceAtLeast(w.startMs + 80L))
                }
            } else emptyList()
            line.copy(endTimeMs = computedEnd, words = adjustedWords)
        }
    }
}

package com.xanderai.lumaplayer.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.ui.graphics.Color
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max

class ArtworkCacheManager(private val context: Context) {

    private val cacheDir = File(context.cacheDir, "luma_artwork_cache").apply { mkdirs() }
    private val noArtMarkerDir = File(context.cacheDir, "luma_no_art_markers").apply { mkdirs() }
    private val extractionSemaphore = Semaphore(3)

    fun getCachedArtworkUri(trackId: Long, dateModifiedSec: Long, customCoverPath: String?): Uri? {
        if (!customCoverPath.isNullOrBlank()) {
            val customFile = File(customCoverPath)
            if (customFile.exists() && customFile.length() > 0L) {
                return customFile.toUri()
            }
        }
        val cached = cacheFileFor(trackId, dateModifiedSec)
        return if (cached.exists() && cached.length() > 0L) cached.toUri() else null
    }

    suspend fun resolveTrackArtwork(
        trackId: Long,
        contentUri: Uri,
        dateModifiedSec: Long,
        customCoverPath: String? = null
    ): Uri? = withContext(Dispatchers.IO) {
        if (!customCoverPath.isNullOrBlank()) {
            val custom = File(customCoverPath)
            if (custom.exists() && custom.length() > 0L) return@withContext custom.toUri()
        }

        val cached = cacheFileFor(trackId, dateModifiedSec)
        if (cached.exists() && cached.length() > 0L) {
            return@withContext cached.toUri()
        }

        val noArtMarker = File(noArtMarkerDir, "${trackId}_${dateModifiedSec}.none")
        if (noArtMarker.exists()) {
            return@withContext null
        }

        extractionSemaphore.withPermit {
            if (cached.exists() && cached.length() > 0L) return@withPermit cached.toUri()

            // Remove stale cache files for older timestamps of this track
            cacheDir.listFiles { f -> f.name.startsWith("${trackId}_") }?.forEach { it.delete() }
            noArtMarkerDir.listFiles { f -> f.name.startsWith("${trackId}_") }?.forEach { it.delete() }

            val bytes = extractEmbeddedPicture(contentUri)
                ?: extractId3ApicFromStream(contentUri)

            val bitmap = when {
                bytes != null && bytes.isNotEmpty() -> decodeScaledBitmap(bytes, 600)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                    runCatching {
                        context.contentResolver.loadThumbnail(contentUri, Size(512, 512), null)
                    }.getOrNull()
                }
                else -> null
            }

            if (bitmap != null) {
                try {
                    val saved = runCatching {
                        FileOutputStream(cached).use { out ->
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                        }
                        true
                    }.getOrDefault(false)
                    if (saved) return@withPermit cached.toUri()
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }

            runCatching { noArtMarker.createNewFile() }
            null
        }
    }

    suspend fun saveCustomCoverForTrack(trackId: Long, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val destDir = File(context.filesDir, "custom_covers").apply { mkdirs() }
        val destFile = File(destDir, "cover_${trackId}_${System.currentTimeMillis()}.jpg")
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val raw = input.readBytes()
                val bmp = decodeScaledBitmap(raw, 800) ?: return@use null
                FileOutputStream(destFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                bmp.recycle()
                destFile.absolutePath
            }
        }.getOrNull()
    }

    suspend fun savePersistentBackgroundImage(sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val bgDir = File(context.filesDir, "custom_backgrounds").apply { mkdirs() }
        bgDir.listFiles()?.forEach { it.delete() }
        val destFile = File(bgDir, "luma_bg_${System.currentTimeMillis()}.jpg")
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val raw = input.readBytes()
                val bmp = decodeScaledBitmap(raw, 1920) ?: return@use null
                FileOutputStream(destFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                bmp.recycle()
                destFile.absolutePath
            }
        }.getOrNull()
    }

    suspend fun extractAmbientColors(artUri: Uri?): Pair<Color, Color>? = withContext(Dispatchers.IO) {
        if (artUri == null) return@withContext null
        runCatching {
            context.contentResolver.openInputStream(artUri)?.use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 16
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use null
                try {
                    val w = bmp.width
                    val h = bmp.height
                    if (w <= 0 || h <= 0) return@use null
                    var r1 = 0L; var g1 = 0L; var b1 = 0L; var c1 = 0L
                    var r2 = 0L; var g2 = 0L; var b2 = 0L; var c2 = 0L
                    for (y in 0 until h step 2) {
                        for (x in 0 until w step 2) {
                            val px = bmp.getPixel(x, y)
                            val r = android.graphics.Color.red(px)
                            val g = android.graphics.Color.green(px)
                            val b = android.graphics.Color.blue(px)
                            if (y < h / 2) {
                                r1 += r; g1 += g; b1 += b; c1++
                            } else {
                                r2 += r; g2 += g; b2 += b; c2++
                            }
                        }
                    }
                    val topColor = if (c1 > 0) {
                        Color((r1 / c1).toInt(), (g1 / c1).toInt(), (b1 / c1).toInt())
                    } else Color(0xFF3FA9FF)
                    val bottomColor = if (c2 > 0) {
                        Color((r2 / c2).toInt(), (g2 / c2).toInt(), (b2 / c2).toInt())
                    } else Color(0xFF6A4CFF)
                    topColor to bottomColor
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }.getOrNull()
    }

    fun clearCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
        noArtMarkerDir.listFiles()?.forEach { it.delete() }
    }

    private fun cacheFileFor(trackId: Long, dateModifiedSec: Long): File =
        File(cacheDir, "${trackId}_${dateModifiedSec}.jpg")

    private fun extractEmbeddedPicture(uri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractId3ApicFromStream(uri: Uri): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                parseId3v2Apic(stream)
            }
        }.getOrNull()
    }

    private fun parseId3v2Apic(stream: InputStream): ByteArray? {
        val header = ByteArray(10)
        if (stream.read(header) != 10) return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return null
        }
        val majorVersion = header[3].toInt() and 0xFF
        val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
            ((header[7].toInt() and 0x7F) shl 14) or
            ((header[8].toInt() and 0x7F) shl 7) or
            (header[9].toInt() and 0x7F)
        val maxRead = tagSize.coerceAtMost(4 * 1024 * 1024)
        val data = ByteArray(maxRead)
        var offset = 0
        while (offset < maxRead) {
            val r = stream.read(data, offset, maxRead - offset)
            if (r <= 0) break
            offset += r
        }
        if (offset < 16) return null

        var pos = 0
        // Skip extended header if flag bit 6 is set
        if ((header[5].toInt() and 0x40) != 0 && offset > 4) {
            val extSize = readInt32(data, 0, majorVersion >= 4)
            pos += extSize.coerceAtLeast(4)
        }

        while (pos + 10 < offset) {
            val frameId = String(data, pos, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = readInt32(data, pos + 4, majorVersion >= 4)
            if (frameSize <= 0 || pos + 10 + frameSize > offset) break
            if (frameId == "APIC") {
                val frameStart = pos + 10
                val frameEnd = frameStart + frameSize
                val encoding = data[frameStart].toInt() and 0xFF
                var idx = frameStart + 1
                // Skip MIME type (null-terminated ASCII)
                while (idx < frameEnd && data[idx] != 0.toByte()) idx++
                idx++ // skip null
                if (idx >= frameEnd) return null
                idx++ // skip picture type byte
                // Skip description (1 or 2-byte null-terminated)
                if (encoding == 1 || encoding == 2) {
                    while (idx + 1 < frameEnd && !(data[idx] == 0.toByte() && data[idx + 1] == 0.toByte())) {
                        idx += 2
                    }
                    idx += 2
                } else {
                    while (idx < frameEnd && data[idx] != 0.toByte()) idx++
                    idx++
                }
                if (idx < frameEnd) {
                    return data.copyOfRange(idx, frameEnd)
                }
            }
            pos += 10 + frameSize
        }
        return null
    }

    private fun readInt32(buf: ByteArray, offset: Int, synchsafe: Boolean): Int {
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

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}

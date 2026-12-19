package com.xanderai.lumaplayer.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import com.xanderai.lumaplayer.data.model.CustomBackgroundType
import com.xanderai.lumaplayer.data.model.DynamicArtworkPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

sealed interface BackgroundMediaSaveResult {
    data class Success(val filePath: String, val type: CustomBackgroundType) : BackgroundMediaSaveResult
    data class Error(val reason: String) : BackgroundMediaSaveResult
}

class ArtworkCacheManager(private val context: Context) {

    private val cacheDir = File(context.cacheDir, "luma_artwork_cache").apply { mkdirs() }
    private val noArtMarkerDir = File(context.cacheDir, "luma_no_art_markers").apply { mkdirs() }
    private val extractionSemaphore = Semaphore(3)
    private val paletteMemoryCache = LruCache<String, DynamicArtworkPalette>(128)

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

    suspend fun savePersistentBackgroundImage(sourceUri: Uri): String? {
        return when (val result = savePersistentBackgroundMedia(sourceUri)) {
            is BackgroundMediaSaveResult.Success -> result.filePath
            is BackgroundMediaSaveResult.Error -> null
        }
    }

    suspend fun savePersistentBackgroundMedia(sourceUri: Uri): BackgroundMediaSaveResult = withContext(Dispatchers.IO) {
        val maxBytes = 15L * 1024L * 1024L
        val maxVideoDurationMs = 15_000L

        val resolver = context.contentResolver
        val reportedSize = runCatching {
            resolver.query(sourceUri, arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        }.getOrDefault(-1L)

        if (reportedSize > maxBytes) {
            return@withContext BackgroundMediaSaveResult.Error(
                "El archivo supera el límite máximo de 15 MB para mantener la fluidez de la interfaz."
            )
        }

        val mime = resolver.getType(sourceUri)?.lowercase().orEmpty()
        val uriLower = sourceUri.toString().lowercase()
        val bgDir = File(context.filesDir, "custom_backgrounds").apply { mkdirs() }
        val tempFile = File(bgDir, "staging_${System.currentTimeMillis()}.tmp")

        try {
            val copiedBytes = resolver.openInputStream(sourceUri)?.use { input ->
                copyWithLimit(input, tempFile, maxBytes)
            } ?: return@withContext BackgroundMediaSaveResult.Error("No se pudo abrir el archivo seleccionado.")

            if (copiedBytes < 0L) {
                tempFile.delete()
                return@withContext BackgroundMediaSaveResult.Error(
                    "El archivo supera el límite máximo de 15 MB."
                )
            }

            val header = ByteArray(12)
            val headerLen = tempFile.inputStream().use { it.read(header) }
            val isGifHeader = headerLen >= 6 && (
                (header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte() &&
                    header[3] == '8'.code.toByte() && (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
                    header[5] == 'a'.code.toByte())
                )
            val isVideo = mime.startsWith("video/") ||
                uriLower.endsWith(".mp4") || uriLower.endsWith(".webm") || uriLower.endsWith(".mkv") ||
                uriLower.endsWith(".mov") || uriLower.endsWith(".3gp")
            val isGif = isGifHeader || mime == "image/gif" || uriLower.endsWith(".gif")

            return@withContext when {
                isVideo -> {
                    val retriever = MediaMetadataRetriever()
                    val validation = try {
                        retriever.setDataSource(tempFile.absolutePath)
                        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                        val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                            ?.toIntOrNull() ?: 0
                        val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                            ?.toIntOrNull() ?: 0
                        val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                        if (hasVideo == null && (w <= 0 || h <= 0)) {
                            "El vídeo seleccionado no contiene una pista visual compatible."
                        } else if (durationMs <= 0L || durationMs > maxVideoDurationMs) {
                            "La duración del vídeo debe ser de máximo 15 segundos para evitar consumo excesivo."
                        } else if (max(w, h) > 1920 || min(w, h) > 1080) {
                            "La resolución máxima permitida para fondos de vídeo es 1080p (1920×1080)."
                        } else {
                            null
                        }
                    } catch (_: Exception) {
                        "No se pudo validar el formato o la duración del vídeo seleccionado."
                    } finally {
                        runCatching { retriever.release() }
                    }

                    if (validation != null) {
                        tempFile.delete()
                        BackgroundMediaSaveResult.Error(validation)
                    } else {
                        val ext = when {
                            mime.contains("webm") -> "webm"
                            mime.contains("matroska") || mime.contains("mkv") -> "mkv"
                            else -> "mp4"
                        }
                        val destFile = File(bgDir, "luma_bg_${System.currentTimeMillis()}.$ext")
                        bgDir.listFiles()?.filter { it != tempFile }?.forEach { it.delete() }
                        if (!tempFile.renameTo(destFile)) {
                            tempFile.copyTo(destFile, overwrite = true)
                            tempFile.delete()
                        }
                        BackgroundMediaSaveResult.Success(destFile.absolutePath, CustomBackgroundType.VIDEO)
                    }
                }
                isGif -> {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        tempFile.delete()
                        BackgroundMediaSaveResult.Error("El GIF seleccionado está dañado o no es compatible.")
                    } else if (max(bounds.outWidth, bounds.outHeight) > 4096) {
                        tempFile.delete()
                        BackgroundMediaSaveResult.Error("La resolución del GIF es demasiado alta para usarse como fondo fluido.")
                    } else {
                        val destFile = File(bgDir, "luma_bg_${System.currentTimeMillis()}.gif")
                        bgDir.listFiles()?.filter { it != tempFile }?.forEach { it.delete() }
                        if (!tempFile.renameTo(destFile)) {
                            tempFile.copyTo(destFile, overwrite = true)
                            tempFile.delete()
                        }
                        BackgroundMediaSaveResult.Success(destFile.absolutePath, CustomBackgroundType.GIF)
                    }
                }
                else -> {
                    val raw = tempFile.readBytes()
                    tempFile.delete()
                    val bmp = decodeScaledBitmap(raw, 1920)
                        ?: return@withContext BackgroundMediaSaveResult.Error("El archivo de imagen no es válido o no se pudo decodificar.")
                    val destFile = File(bgDir, "luma_bg_${System.currentTimeMillis()}.jpg")
                    bgDir.listFiles()?.forEach { it.delete() }
                    try {
                        FileOutputStream(destFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                        }
                        BackgroundMediaSaveResult.Success(destFile.absolutePath, CustomBackgroundType.IMAGE)
                    } catch (_: Exception) {
                        destFile.delete()
                        BackgroundMediaSaveResult.Error("No se pudo guardar la imagen de fondo.")
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            }
        } catch (_: Exception) {
            tempFile.delete()
            BackgroundMediaSaveResult.Error("Error al procesar el archivo seleccionado.")
        }
    }

    fun clearCustomBackgrounds() {
        runCatching {
            val bgDir = File(context.filesDir, "custom_backgrounds")
            bgDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun copyWithLimit(input: InputStream, dest: File, maxBytes: Long): Long {
        var total = 0L
        val buffer = ByteArray(8192)
        FileOutputStream(dest).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return -1L
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    suspend fun extractDynamicPalette(
        artUri: Uri?,
        isDark: Boolean
    ): DynamicArtworkPalette? = withContext(Dispatchers.IO) {
        if (artUri == null) return@withContext null
        val cacheKey = "${artUri}_$isDark"
        paletteMemoryCache.get(cacheKey)?.let { return@withContext it }

        val extracted = runCatching {
            context.contentResolver.openInputStream(artUri)?.use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 12
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use null
                try {
                    computePaletteFromBitmap(bmp, isDark)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }.getOrNull()

        if (extracted != null) {
            paletteMemoryCache.put(cacheKey, extracted)
        }
        extracted
    }

    suspend fun extractAmbientColors(artUri: Uri?): Pair<Color, Color>? {
        val dyn = extractDynamicPalette(artUri, isDark = true) ?: return null
        return dyn.primary to dyn.complementary
    }

    private fun computePaletteFromBitmap(bmp: Bitmap, isDark: Boolean): DynamicArtworkPalette {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) {
            return DynamicArtworkPalette(
                primary = Color(0xFF3FA9FF),
                secondary = Color(0xFF7CE8FF),
                accent = Color(0xFF9C6BFF),
                complementary = Color(0xFF6A4CFF),
                contrast = if (isDark) Color.White else Color(0xFF0B1730),
                hasArtwork = false
            )
        }

        // Quantize pixels into 12 hue buckets + neutral bucket for representative multi-color selection
        val bucketCount = 13 // 0..11 hue sectors, 12 neutral
        val sumR = LongArray(bucketCount)
        val sumG = LongArray(bucketCount)
        val sumB = LongArray(bucketCount)
        val score = DoubleArray(bucketCount)
        val count = IntArray(bucketCount)
        val hsl = FloatArray(3)

        val stepX = (w / 28).coerceAtLeast(1)
        val stepY = (h / 28).coerceAtLeast(1)
        for (y in 0 until h step stepY) {
            for (x in 0 until w step stepX) {
                val px = bmp.getPixel(x, y)
                val r = android.graphics.Color.red(px)
                val g = android.graphics.Color.green(px)
                val b = android.graphics.Color.blue(px)
                ColorUtils.RGBToHSL(r, g, b, hsl)
                val sat = hsl[1]
                val lum = hsl[2]
                // Skip near-black & blown-out white pixels when scoring vibrant colors
                if (lum < 0.06f || lum > 0.96f) continue
                val bucket = if (sat < 0.14f) 12 else ((hsl[0] / 30f).toInt().coerceIn(0, 11))
                val weight = if (bucket == 12) 0.4 else (0.7 + sat * 2.2 + (1f - kotlin.math.abs(lum - 0.52f)) * 0.6)
                sumR[bucket] += r
                sumG[bucket] += g
                sumB[bucket] += b
                score[bucket] += weight
                count[bucket]++
            }
        }

        val ranked = (0 until bucketCount)
            .filter { count[it] > 0 }
            .sortedByDescending { score[it] }
            .map { idx ->
                android.graphics.Color.rgb(
                    (sumR[idx] / count[idx]).toInt(),
                    (sumG[idx] / count[idx]).toInt(),
                    (sumB[idx] / count[idx]).toInt()
                )
            }

        val basePrimary = ranked.firstOrNull() ?: android.graphics.Color.rgb(63, 169, 255)
        val baseSecondary = ranked.firstOrNull {
            hueDistance(basePrimary, it) >= 28f
        } ?: shiftHue(basePrimary, 36f)
        val baseAccent = ranked.firstOrNull {
            hueDistance(basePrimary, it) >= 65f && hueDistance(baseSecondary, it) >= 35f
        } ?: shiftHue(basePrimary, 145f)
        val baseComplementary = ranked.firstOrNull {
            hueDistance(basePrimary, it) >= 110f
        } ?: shiftHue(basePrimary, 180f)

        val primaryColor = adaptColorForSurface(basePrimary, isDark, minSat = 0.42f, minLumDark = 0.54f, maxLumLight = 0.44f)
        val secondaryColor = adaptColorForSurface(baseSecondary, isDark, minSat = 0.46f, minLumDark = 0.62f, maxLumLight = 0.48f)
        val accentColor = adaptColorForSurface(baseAccent, isDark, minSat = 0.52f, minLumDark = 0.64f, maxLumLight = 0.45f)
        val complementaryColor = adaptColorForSurface(baseComplementary, isDark, minSat = 0.44f, minLumDark = 0.56f, maxLumLight = 0.46f)

        val contrastColor = if (ColorUtils.calculateLuminance(primaryColor.toArgb()) > 0.42) {
            Color(0xFF0A1426)
        } else {
            Color(0xFFF9FBFF)
        }

        return DynamicArtworkPalette(
            primary = primaryColor,
            secondary = secondaryColor,
            accent = accentColor,
            complementary = complementaryColor,
            contrast = contrastColor,
            hasArtwork = true
        )
    }

    private fun hueDistance(c1: Int, c2: Int): Float {
        val h1 = FloatArray(3); ColorUtils.colorToHSL(c1, h1)
        val h2 = FloatArray(3); ColorUtils.colorToHSL(c2, h2)
        val diff = kotlin.math.abs(h1[0] - h2[0])
        return kotlin.math.min(diff, 360f - diff)
    }

    private fun shiftHue(colorInt: Int, deltaDeg: Float): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorInt, hsl)
        hsl[0] = (hsl[0] + deltaDeg) % 360f
        hsl[1] = hsl[1].coerceAtLeast(0.50f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun adaptColorForSurface(
        colorInt: Int,
        isDark: Boolean,
        minSat: Float,
        minLumDark: Float,
        maxLumLight: Float
    ): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorInt, hsl)
        hsl[1] = hsl[1].coerceIn(minSat, 0.92f)
        hsl[2] = if (isDark) {
            hsl[2].coerceIn(minLumDark, 0.78f)
        } else {
            hsl[2].coerceIn(0.26f, maxLumLight)
        }
        return Color(ColorUtils.HSLToColor(hsl))
    }

    fun clearCache() {
        paletteMemoryCache.evictAll()
        cacheDir.listFiles()?.forEach { it.delete() }
        noArtMarkerDir.listFiles()?.forEach { it.delete() }
    }

    fun removeTrackCaches(trackId: Long, customCoverPath: String?) {
        runCatching {
            cacheDir.listFiles { f -> f.name.startsWith("${trackId}_") }?.forEach { it.delete() }
            noArtMarkerDir.listFiles { f -> f.name.startsWith("${trackId}_") }?.forEach { it.delete() }
            if (!customCoverPath.isNullOrBlank()) {
                val customDir = File(context.filesDir, "custom_covers").canonicalFile
                val target = File(customCoverPath).canonicalFile
                if (target.path.startsWith(customDir.path + File.separator) && target.exists()) {
                    target.delete()
                }
            }
        }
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

package com.xanderai.lumaplayer.data.youtube

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.Html
import com.xanderai.lumaplayer.BuildConfig
import com.xanderai.lumaplayer.data.model.YouTubeErrorType
import com.xanderai.lumaplayer.data.model.YouTubeVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class YouTubeSearchPage(
    val items: List<YouTubeVideoItem>,
    val nextPageToken: String?
)

class YouTubeApiException(
    val type: YouTubeErrorType,
    override val message: String
) : Exception(message)

class YouTubeApiService(
    private val context: Context
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private val signingCertSha1Hex: String? by lazy { resolveSigningSha1Hex(context) }

    fun isApiKeyConfigured(): Boolean = BuildConfig.YOUTUBE_API_KEY.isNotBlank()

    suspend fun searchVideos(
        query: String,
        pageToken: String? = null,
        maxResults: Int = 20
    ): YouTubeSearchPage {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return YouTubeSearchPage(items = emptyList(), nextPageToken = null)
        }

        val apiKey = BuildConfig.YOUTUBE_API_KEY.trim()
        if (apiKey.isEmpty()) {
            throw YouTubeApiException(
                type = YouTubeErrorType.API_KEY_MISSING,
                message = "La clave de YouTube Data API v3 no está configurada en esta compilación. La reproducción local sigue funcionando con normalidad."
            )
        }

        val searchUrlBuilder = "https://www.googleapis.com/youtube/v3/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "video")
            .addQueryParameter("videoEmbeddable", "true")
            .addQueryParameter("maxResults", maxResults.coerceIn(1, 25).toString())
            .addQueryParameter("q", cleanQuery)
            .addQueryParameter("key", apiKey)

        if (!pageToken.isNullOrBlank()) {
            searchUrlBuilder.addQueryParameter("pageToken", pageToken)
        }

        val searchBody = executeGet(searchUrlBuilder.build().toString())
        val searchJson = JSONObject(searchBody)
        val nextToken = searchJson.optString("nextPageToken", "").takeIf { it.isNotBlank() }
        val rawItems = searchJson.optJSONArray("items")
            ?: return YouTubeSearchPage(items = emptyList(), nextPageToken = nextToken)

        val preliminary = mutableListOf<YouTubeVideoItem>()
        val ids = mutableListOf<String>()

        for (i in 0 until rawItems.length()) {
            val obj = rawItems.optJSONObject(i) ?: continue
            val idObj = obj.optJSONObject("id") ?: continue
            val videoId = idObj.optString("videoId", "").trim()
            if (videoId.isEmpty()) continue
            val snippet = obj.optJSONObject("snippet") ?: continue

            val title = decodeHtmlEntities(snippet.optString("title", "Vídeo de YouTube"))
            val channelTitle = decodeHtmlEntities(snippet.optString("channelTitle", "YouTube"))
            val channelId = snippet.optString("channelId", "")
            val description = decodeHtmlEntities(snippet.optString("description", ""))
            val publishedAt = snippet.optString("publishedAt", "")
            val liveFlag = snippet.optString("liveBroadcastContent", "none").equals("live", ignoreCase = true)

            val thumbs = snippet.optJSONObject("thumbnails")
            val thumbMedium = thumbs?.optJSONObject("medium")?.optString("url", "").orEmpty()
            val thumbDefault = thumbs?.optJSONObject("default")?.optString("url", "").orEmpty()
            val thumbHigh = thumbs?.optJSONObject("high")?.optString("url", "").orEmpty()

            val displayThumb = thumbMedium.ifBlank { thumbHigh.ifBlank { thumbDefault } }
            val highThumb = thumbHigh.ifBlank { displayThumb }

            preliminary.add(
                YouTubeVideoItem(
                    videoId = videoId,
                    title = title,
                    channelTitle = channelTitle,
                    channelId = channelId,
                    description = description,
                    thumbnailUrl = displayThumb,
                    highThumbnailUrl = highThumb,
                    publishedAtIso = publishedAt,
                    publishedLabel = formatPublishedDate(publishedAt),
                    durationMs = null,
                    durationLabel = if (liveFlag) "EN VIVO" else "",
                    viewCount = null,
                    viewCountLabel = "",
                    isLiveContent = liveFlag,
                    isEmbeddable = true
                )
            )
            ids.add(videoId)
        }

        if (ids.isEmpty()) {
            return YouTubeSearchPage(items = emptyList(), nextPageToken = nextToken)
        }

        // Enrich all IDs in a single videos.list call (1 quota unit) for duration, embeddable status and views
        val enrichedMap = runCatching { fetchVideoDetailsBatch(ids, apiKey) }.getOrNull().orEmpty()
        val finalItems = preliminary.mapNotNull { base ->
            val detail = enrichedMap[base.videoId]
            if (detail != null && !detail.isEmbeddable) {
                null
            } else if (detail != null) {
                base.copy(
                    title = detail.title.ifBlank { base.title },
                    channelTitle = detail.channelTitle.ifBlank { base.channelTitle },
                    thumbnailUrl = detail.thumbnailUrl.ifBlank { base.thumbnailUrl },
                    highThumbnailUrl = detail.highThumbnailUrl.ifBlank { base.highThumbnailUrl },
                    durationMs = detail.durationMs,
                    durationLabel = detail.durationLabel.ifBlank { base.durationLabel },
                    viewCount = detail.viewCount,
                    viewCountLabel = detail.viewCountLabel,
                    isLiveContent = detail.isLiveContent || base.isLiveContent,
                    isEmbeddable = detail.isEmbeddable
                )
            } else {
                base
            }
        }

        return YouTubeSearchPage(items = finalItems, nextPageToken = nextToken)
    }

    private suspend fun fetchVideoDetailsBatch(
        videoIds: List<String>,
        apiKey: String
    ): Map<String, YouTubeVideoItem> {
        val url = "https://www.googleapis.com/youtube/v3/videos".toHttpUrl().newBuilder()
            .addQueryParameter("part", "contentDetails,snippet,status,statistics")
            .addQueryParameter("id", videoIds.take(50).joinToString(","))
            .addQueryParameter("key", apiKey)
            .build()
            .toString()

        val body = executeGet(url)
        val json = JSONObject(body)
        val items = json.optJSONArray("items") ?: return emptyMap()

        val map = LinkedHashMap<String, YouTubeVideoItem>(items.length())
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isEmpty()) continue

            val snippet = obj.optJSONObject("snippet")
            val contentDetails = obj.optJSONObject("contentDetails")
            val status = obj.optJSONObject("status")
            val statistics = obj.optJSONObject("statistics")

            val embeddable = status?.optBoolean("embeddable", true) ?: true
            val liveFlag = snippet?.optString("liveBroadcastContent", "none")
                ?.equals("live", ignoreCase = true) == true
            val isoDuration = contentDetails?.optString("duration", "").orEmpty()
            val durationMs = parseIso8601DurationMs(isoDuration)
            val durationLabel = when {
                liveFlag -> "EN VIVO"
                durationMs != null && durationMs > 0L -> formatDurationLabel(durationMs)
                else -> ""
            }

            val views = statistics?.optString("viewCount", "")?.toLongOrNull()
            val thumbs = snippet?.optJSONObject("thumbnails")
            val thumbMedium = thumbs?.optJSONObject("medium")?.optString("url", "").orEmpty()
            val thumbHigh = thumbs?.optJSONObject("high")?.optString("url", "").orEmpty()
            val publishedAt = snippet?.optString("publishedAt", "").orEmpty()

            map[id] = YouTubeVideoItem(
                videoId = id,
                title = decodeHtmlEntities(snippet?.optString("title", "").orEmpty()),
                channelTitle = decodeHtmlEntities(snippet?.optString("channelTitle", "").orEmpty()),
                channelId = snippet?.optString("channelId", "").orEmpty(),
                description = decodeHtmlEntities(snippet?.optString("description", "").orEmpty()),
                thumbnailUrl = thumbMedium.ifBlank { thumbHigh },
                highThumbnailUrl = thumbHigh.ifBlank { thumbMedium },
                publishedAtIso = publishedAt,
                publishedLabel = formatPublishedDate(publishedAt),
                durationMs = durationMs,
                durationLabel = durationLabel,
                viewCount = views,
                viewCountLabel = views?.let { formatViewCount(it) }.orEmpty(),
                isLiveContent = liveFlag,
                isEmbeddable = embeddable
            )
        }
        return map
    }

    private suspend fun executeGet(url: String): String = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder()
            .url(url)
            .get()
            .addHeader("X-Android-Package", context.packageName)

        signingCertSha1Hex?.let { sha1 ->
            requestBuilder.addHeader("X-Android-Cert", sha1)
        }

        val call = client.newCall(requestBuilder.build())
        awaitCall(call)
    }

    private suspend fun awaitCall(call: Call): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            runCatching { call.cancel() }
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isCancelled || call.isCanceled()) return
                cont.resumeWithException(
                    YouTubeApiException(
                        type = YouTubeErrorType.NETWORK,
                        message = "No se pudo conectar con YouTube. Comprueba tu conexión a internet."
                    )
                )
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val rawBody = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        cont.resumeWithException(mapHttpError(res.code, rawBody))
                        return
                    }
                    cont.resume(rawBody)
                }
            }
        })
    }

    private fun mapHttpError(code: Int, rawBody: String): YouTubeApiException {
        val reason = runCatching {
            val errObj = JSONObject(rawBody).optJSONObject("error")
            val errorsArr = errObj?.optJSONArray("errors")
            errorsArr?.optJSONObject(0)?.optString("reason", "").orEmpty()
        }.getOrDefault("")

        return when {
            code == 403 && (reason.contains("quotaExceeded", ignoreCase = true) ||
                reason.contains("dailyLimitExceeded", ignoreCase = true)) -> {
                YouTubeApiException(
                    type = YouTubeErrorType.QUOTA_EXCEEDED,
                    message = "Se alcanzó temporalmente el límite diario de consultas de YouTube Data API v3. Tu biblioteca local sigue disponible."
                )
            }
            code == 403 -> {
                YouTubeApiException(
                    type = YouTubeErrorType.FORBIDDEN_OR_KEY_INVALID,
                    message = "Acceso rechazado por YouTube Data API v3 (HTTP 403). Verifica las restricciones de la clave en Google Cloud."
                )
            }
            code == 400 -> {
                YouTubeApiException(
                    type = YouTubeErrorType.BAD_REQUEST,
                    message = "La solicitud de búsqueda en YouTube no pudo procesarse (HTTP 400)."
                )
            }
            code == 429 -> {
                YouTubeApiException(
                    type = YouTubeErrorType.QUOTA_EXCEEDED,
                    message = "Demasiadas búsquedas seguidas en YouTube. Espera unos segundos e inténtalo de nuevo."
                )
            }
            else -> {
                YouTubeApiException(
                    type = YouTubeErrorType.UNKNOWN,
                    message = "Error temporal de YouTube (HTTP $code). Intenta actualizar de nuevo."
                )
            }
        }
    }

    private fun resolveSigningSha1Hex(ctx: Context): String? = runCatching {
        val pm = ctx.packageManager
        val signatureBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        }
        signatureBytes?.let { bytes ->
            val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
            digest.joinToString("") { "%02x".format(it) }
        }
    }.getOrNull()

    private fun decodeHtmlEntities(input: String): String {
        if (input.isEmpty() || !input.contains('&')) return input
        return Html.fromHtml(input, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }

    private fun parseIso8601DurationMs(iso: String): Long? {
        if (!iso.startsWith("PT") && !iso.startsWith("P")) return null
        val regex = Regex("^P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$")
        val match = regex.matchEntire(iso) ?: return null
        val days = match.groupValues[1].toLongOrNull() ?: 0L
        val hours = match.groupValues[2].toLongOrNull() ?: 0L
        val mins = match.groupValues[3].toLongOrNull() ?: 0L
        val secs = match.groupValues[4].toLongOrNull() ?: 0L
        val totalSecs = (days * 86400L) + (hours * 3600L) + (mins * 60L) + secs
        return totalSecs * 1000L
    }

    private fun formatDurationLabel(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    private fun formatViewCount(views: Long): String {
        return when {
            views >= 1_000_000_000L -> String.format(Locale.getDefault(), "%.1f B vistas", views / 1_000_000_000.0)
            views >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f M vistas", views / 1_000_000.0)
            views >= 1_000L -> String.format(Locale.getDefault(), "%.1f K vistas", views / 1_000.0)
            else -> "$views vistas"
        }
    }

    private fun formatPublishedDate(iso: String): String {
        if (iso.length < 10) return ""
        val datePart = iso.substring(0, 10) // yyyy-MM-dd
        val parts = datePart.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else datePart
    }
}

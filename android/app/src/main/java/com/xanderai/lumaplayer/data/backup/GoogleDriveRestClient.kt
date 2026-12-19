package com.xanderai.lumaplayer.data.backup

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class DriveUnauthorizedException(message: String) : IOException(message)
class DriveQuotaException(message: String) : IOException(message)
class DriveResumableSessionExpiredException(message: String) : IOException(message)
class BackupPausedException : IOException("Copia de seguridad pausada por el usuario.")
class DriveApiException(val code: Int, message: String) : IOException(message)

data class DriveFileMetadata(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val modifiedTimeMs: Long = 0L,
    val appProperties: Map<String, String> = emptyMap()
)

class GoogleDriveRestClient {

    companion object {
        const val ROOT_BACKUP_FOLDER_NAME = "Aureo Player Backups"
        const val AUDIO_SUBFOLDER_NAME = "Audio Files"
        const val ASSETS_SUBFOLDER_NAME = "Artwork & Assets"
        const val SNAPSHOTS_SUBFOLDER_NAME = "Snapshots"

        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val DRIVE_ABOUT_URL = "https://www.googleapis.com/drive/v3/about"
        private const val CHUNK_SIZE_BYTES = 524_288 // 512 KiB (exact multiple of Drive 256 KiB rule)
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun getRemainingQuotaBytes(accessToken: String): Long? = withContext(Dispatchers.IO) {
        val url = "$DRIVE_ABOUT_URL?fields=storageQuota(limit,usage)"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            handleCommonErrors(resp.code, body)
            val quota = JSONObject(body).optJSONObject("storageQuota") ?: return@withContext null
            val limit = quota.optString("limit", "").toLongOrNull() ?: return@withContext null
            val usage = quota.optString("usage", "").toLongOrNull() ?: 0L
            (limit - usage).coerceAtLeast(0L)
        }
    }

    suspend fun findOrCreateFolder(
        accessToken: String,
        folderName: String,
        parentFolderId: String? = null
    ): String = withContext(Dispatchers.IO) {
        val escapedName = folderName.replace("'", "\\'")
        val query = buildString {
            append("name = '$escapedName' and mimeType = '$FOLDER_MIME' and trashed = false")
            if (!parentFolderId.isNullOrBlank()) {
                append(" and '$parentFolderId' in parents")
            }
        }
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "$DRIVE_FILES_URL?q=$encodedQ&spaces=drive&fields=files(id,name)&pageSize=5"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(searchReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            handleCommonErrors(resp.code, body)
            val files = JSONObject(body).optJSONArray("files") ?: JSONArray()
            if (files.length() > 0) {
                return@withContext files.getJSONObject(0).getString("id")
            }
        }

        val payload = JSONObject().apply {
            put("name", folderName)
            put("mimeType", FOLDER_MIME)
            if (!parentFolderId.isNullOrBlank()) {
                put("parents", JSONArray().put(parentFolderId))
            }
        }
        val createReq = Request.Builder()
            .url("$DRIVE_FILES_URL?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(createReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            handleCommonErrors(resp.code, body)
            JSONObject(body).getString("id")
        }
    }

    suspend fun findFileByHashInFolder(
        accessToken: String,
        folderId: String,
        sha256: String
    ): DriveFileMetadata? = withContext(Dispatchers.IO) {
        val query = "'$folderId' in parents and trashed = false and appProperties has { key='lumaSha256' and value='$sha256' }"
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val url = "$DRIVE_FILES_URL?q=$encodedQ&spaces=drive&fields=files(id,name,mimeType,size,appProperties)&pageSize=5"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            handleCommonErrors(resp.code, body)
            val arr = JSONObject(body).optJSONArray("files") ?: return@withContext null
            if (arr.length() == 0) return@withContext null
            parseDriveFileMetadata(arr.getJSONObject(0))
        }
    }

    suspend fun listFolderFiles(
        accessToken: String,
        folderId: String
    ): List<DriveFileMetadata> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DriveFileMetadata>()
        var pageToken: String? = null
        val query = "'$folderId' in parents and trashed = false"
        val encodedQ = URLEncoder.encode(query, "UTF-8")

        do {
            val tokenParam = if (pageToken != null) "&pageToken=${URLEncoder.encode(pageToken, "UTF-8")}" else ""
            val url = "$DRIVE_FILES_URL?q=$encodedQ&spaces=drive&orderBy=createdTime%20desc&fields=nextPageToken,files(id,name,mimeType,size,createdTime,appProperties)&pageSize=100$tokenParam"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                handleCommonErrors(resp.code, body)
                val root = JSONObject(body)
                val arr = root.optJSONArray("files") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    results.add(parseDriveFileMetadata(arr.getJSONObject(i)))
                }
                pageToken = root.optString("nextPageToken", "").ifBlank { null }
            }
        } while (pageToken != null)

        results
    }

    suspend fun uploadSmallJsonFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        jsonContent: String,
        appProperties: Map<String, String> = emptyMap()
    ): DriveFileMetadata = withContext(Dispatchers.IO) {
        val contentBytes = jsonContent.toByteArray(Charsets.UTF_8)
        val sessionUri = initiateResumableSession(
            accessToken = accessToken,
            folderId = folderId,
            fileName = fileName,
            mimeType = "application/json",
            totalBytes = contentBytes.size.toLong(),
            appProperties = appProperties
        )
        uploadByteArrayToSession(sessionUri, contentBytes, "application/json")
    }

    suspend fun uploadLocalFileResumable(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
        sha256: String,
        existingSessionUri: String?,
        onSessionCreated: suspend (String) -> Unit,
        onChunkProgress: suspend (uploadedBytes: Long) -> Unit,
        shouldPause: () -> Boolean,
        openStream: () -> InputStream?
    ): DriveFileMetadata = withContext(Dispatchers.IO) {
        if (totalBytes <= 0L) {
            throw DriveApiException(400, "El archivo \"$fileName\" está vacío o no es accesible.")
        }

        var sessionUri = existingSessionUri
        var startOffset = 0L

        if (!sessionUri.isNullOrBlank()) {
            val status = queryResumableStatus(sessionUri, totalBytes)
            when {
                status.completedFile != null -> return@withContext status.completedFile
                status.sessionExpired -> sessionUri = null
                else -> startOffset = status.nextByteOffset
            }
        }

        if (sessionUri.isNullOrBlank()) {
            val newUri = initiateResumableSession(
                accessToken = accessToken,
                folderId = folderId,
                fileName = fileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                appProperties = mapOf("lumaSha256" to sha256)
            )
            sessionUri = newUri
            startOffset = 0L
            onSessionCreated(newUri)
        }

        val stream = openStream() ?: throw IOException("No se pudo abrir el flujo de lectura para \"$fileName\".")
        stream.use { input ->
            skipExact(input, startOffset)
            var offset = startOffset
            val buffer = ByteArray(CHUNK_SIZE_BYTES)

            while (offset < totalBytes) {
                coroutineContext.ensureActive()
                if (shouldPause()) {
                    throw BackupPausedException()
                }

                val remaining = (totalBytes - offset).coerceAtMost(CHUNK_SIZE_BYTES.toLong()).toInt()
                val read = readFullyChunk(input, buffer, remaining)
                if (read <= 0) {
                    throw IOException("Fin inesperado del archivo \"$fileName\" antes de completar la subida.")
                }

                val rangeEnd = offset + read - 1
                val chunkBody = object : RequestBody() {
                    override fun contentType() = mimeType.toMediaType()
                    override fun contentLength() = read.toLong()
                    override fun writeTo(sink: BufferedSink) {
                        sink.write(buffer, 0, read)
                    }
                }
                val chunkReq = Request.Builder()
                    .url(sessionUri)
                    .header("Content-Range", "bytes $offset-$rangeEnd/$totalBytes")
                    .put(chunkBody)
                    .build()

                client.newCall(chunkReq).execute().use { resp ->
                    val code = resp.code
                    val body = resp.body?.string().orEmpty()
                    when (code) {
                        200, 201 -> {
                            onChunkProgress(totalBytes)
                            return@withContext parseDriveFileMetadata(JSONObject(body))
                        }
                        308 -> {
                            val confirmedNext = parseRangeNextByte(resp.header("Range")) ?: (offset + read)
                            offset = confirmedNext
                            onChunkProgress(offset)
                        }
                        404, 410 -> {
                            throw DriveResumableSessionExpiredException("La sesión reanudable expiró; se reiniciará el envío de \"$fileName\".")
                        }
                        else -> {
                            handleCommonErrors(code, body)
                            throw DriveApiException(code, "Error HTTP $code al subir \"$fileName\".")
                        }
                    }
                }
            }
        }
        throw IOException("No se recibió confirmación final de Google Drive para \"$fileName\".")
    }

    suspend fun downloadFileText(
        accessToken: String,
        fileId: String
    ): String = withContext(Dispatchers.IO) {
        val url = "$DRIVE_FILES_URL/$fileId?alt=media"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            handleCommonErrors(resp.code, body)
            body
        }
    }

    suspend fun downloadFileStreamed(
        accessToken: String,
        fileId: String,
        destination: OutputStream,
        onBytesRead: suspend (Long) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val url = "$DRIVE_FILES_URL/$fileId?alt=media"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                handleCommonErrors(resp.code, errBody)
                throw DriveApiException(resp.code, "Error HTTP ${resp.code} al descargar archivo.")
            }
            val body = resp.body ?: throw IOException("Respuesta vacía al descargar archivo de Drive.")
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var totalRead = 0L
            body.byteStream().use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count == -1) break
                    destination.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    totalRead += count
                    onBytesRead(totalRead)
                }
            }
            destination.flush()
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    suspend fun computeContentSha256(
        contentResolver: ContentResolver,
        uri: Uri
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = stream.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
        }.getOrNull()
    }

    private fun initiateResumableSession(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
        appProperties: Map<String, String>
    ): String {
        val meta = JSONObject().apply {
            put("name", fileName)
            put("mimeType", mimeType)
            put("parents", JSONArray().put(folderId))
            if (appProperties.isNotEmpty()) {
                val props = JSONObject()
                appProperties.forEach { (k, v) -> props.put(k, v) }
                put("appProperties", props)
            }
        }
        val req = Request.Builder()
            .url("$DRIVE_UPLOAD_URL?uploadType=resumable&fields=id,name,mimeType,size,appProperties")
            .header("Authorization", "Bearer $accessToken")
            .header("X-Upload-Content-Type", mimeType)
            .header("X-Upload-Content-Length", totalBytes.toString())
            .post(meta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            handleCommonErrors(resp.code, body)
            return resp.header("Location")?.takeIf { it.isNotBlank() }
                ?: throw IOException("Google Drive no devolvió URL de subida reanudable.")
        }
    }

    private fun uploadByteArrayToSession(
        sessionUri: String,
        bytes: ByteArray,
        mimeType: String
    ): DriveFileMetadata {
        val req = Request.Builder()
            .url(sessionUri)
            .put(bytes.toRequestBody(mimeType.toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            handleCommonErrors(resp.code, body)
            return parseDriveFileMetadata(JSONObject(body))
        }
    }

    private data class ResumableStatus(
        val nextByteOffset: Long = 0L,
        val completedFile: DriveFileMetadata? = null,
        val sessionExpired: Boolean = false
    )

    private fun queryResumableStatus(sessionUri: String, totalBytes: Long): ResumableStatus {
        val req = Request.Builder()
            .url(sessionUri)
            .header("Content-Range", "bytes */$totalBytes")
            .put(ByteArray(0).toRequestBody(null))
            .build()
        return client.newCall(req).execute().use { resp ->
            val code = resp.code
            val body = resp.body?.string().orEmpty()
            when (code) {
                200, 201 -> ResumableStatus(completedFile = parseDriveFileMetadata(JSONObject(body)))
                308 -> ResumableStatus(nextByteOffset = parseRangeNextByte(resp.header("Range")) ?: 0L)
                404, 410 -> ResumableStatus(sessionExpired = true)
                else -> {
                    handleCommonErrors(code, body)
                    ResumableStatus(sessionExpired = true)
                }
            }
        }
    }

    private fun parseRangeNextByte(rangeHeader: String?): Long? {
        if (rangeHeader.isNullOrBlank()) return null
        val dashIdx = rangeHeader.indexOf('-')
        if (dashIdx < 0) return null
        val endByte = rangeHeader.substring(dashIdx + 1).trim().toLongOrNull() ?: return null
        return endByte + 1L
    }

    private fun parseDriveFileMetadata(obj: JSONObject): DriveFileMetadata {
        val propsObj = obj.optJSONObject("appProperties")
        val props = mutableMapOf<String, String>()
        if (propsObj != null) {
            val keys = propsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                props[k] = propsObj.optString(k, "")
            }
        }
        return DriveFileMetadata(
            id = obj.getString("id"),
            name = obj.optString("name", ""),
            mimeType = obj.optString("mimeType", ""),
            sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L,
            appProperties = props
        )
    }

    private fun handleCommonErrors(code: Int, body: String) {
        if (code in 200..299 || code == 308) return
        if (code == 401) {
            throw DriveUnauthorizedException("La sesión o el permiso de Google Drive expiró. Vuelve a autorizar tu cuenta.")
        }
        val lower = body.lowercase()
        if (code == 507 || lower.contains("storagequotaexceeded") || lower.contains("quota")) {
            throw DriveQuotaException("Sin espacio suficiente o límite alcanzado en tu cuenta de Google Drive.")
        }
        if (code == 403 && lower.contains("accessnotconfigured")) {
            throw DriveApiException(code, "La API de Google Drive no está habilitada en el proyecto de Google Cloud.")
        }
        if (code == 403) {
            throw DriveUnauthorizedException("Google Drive rechazó la operación por falta de permisos (403).")
        }
        throw DriveApiException(code, "Error de Google Drive (HTTP $code).")
    }

    private fun skipExact(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val skipBuf = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val toRead = remaining.coerceAtMost(skipBuf.size.toLong()).toInt()
            val n = input.read(skipBuf, 0, toRead)
            if (n <= 0) break
            remaining -= n
        }
    }

    private fun readFullyChunk(input: InputStream, buffer: ByteArray, maxBytes: Int): Int {
        var offset = 0
        while (offset < maxBytes) {
            val n = input.read(buffer, offset, maxBytes - offset)
            if (n == -1) break
            offset += n
        }
        return offset
    }
}

package com.xanderai.lumaplayer.data.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class OAuthMetadataDiscovery(
    val resourceUrl: String,
    val issuer: String,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val registrationEndpoint: String?,
    val revocationEndpoint: String?,
    val supportedScopes: List<String>
)

sealed interface McpOAuthStartResult {
    data class BrowserLaunched(val pluginId: String, val accountHint: String? = null) : McpOAuthStartResult
    data class CompletedViaLoopback(val pluginId: String, val credentials: LumaPluginCredentials) : McpOAuthStartResult
    data class Error(val message: String) : McpOAuthStartResult
}

sealed interface McpOAuthCallbackOutcome {
    data class Success(val pluginId: String, val credentials: LumaPluginCredentials) : McpOAuthCallbackOutcome
    data class Error(val pluginId: String?, val message: String) : McpOAuthCallbackOutcome
}

private data class PendingPkceSession(
    val pluginId: String,
    val state: String,
    val codeVerifier: String,
    val redirectUri: String,
    val clientId: String,
    val metadata: OAuthMetadataDiscovery
)

class McpOAuthManager(
    private val context: Context,
    private val credentialStore: LumaSecureCredentialStore,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val TAG = "LumaAI"
        const val CUSTOM_REDIRECT_URI = "com.xanderai.lumaplayer://oauth/mcp"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private val random = SecureRandom()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pendingSession: PendingPkceSession? = null

    @Volatile
    private var activeLoopbackSocket: ServerSocket? = null

    suspend fun discoverOAuthMetadata(mcpEndpointUrl: String): Result<OAuthMetadataDiscovery> =
        withContext(Dispatchers.IO) {
            val validUrl = LumaRemoteUrlValidator.validateHttpsEndpoint(mcpEndpointUrl).getOrElse {
                return@withContext Result.failure(it)
            }
            val parsed = validUrl.toHttpUrlOrNull()
                ?: return@withContext Result.failure(IllegalArgumentException("URL MCP inválida."))
            val origin = "${parsed.scheme}://${parsed.host}" + if (parsed.port != 443) ":${parsed.port}" else ""

            // 1. RFC 9728 Protected Resource Metadata
            val prmCandidates = listOf(
                "$origin/.well-known/oauth-protected-resource${parsed.encodedPath.trimEnd('/')}",
                "$origin/.well-known/oauth-protected-resource"
            ).distinct()

            var resourceUrl = validUrl
            var authServerBase = origin
            var prmScopes = emptyList<String>()

            for (prmUrl in prmCandidates) {
                val prmObj = fetchJsonObject(prmUrl) ?: continue
                prmObj.optString("resource").takeIf { it.isNotBlank() }?.let { resourceUrl = it }
                val servers = prmObj.optJSONArray("authorization_servers")
                if (servers != null && servers.length() > 0) {
                    servers.optString(0).takeIf { it.isNotBlank() }?.let { authServerBase = it.trimEnd('/') }
                }
                prmScopes = parseStringArray(prmObj.optJSONArray("scopes_supported"))
                break
            }

            // 2. RFC 8414 Authorization Server Metadata (con fallback a OpenID configuration)
            val asCandidates = listOf(
                "$authServerBase/.well-known/oauth-authorization-server",
                "$authServerBase/.well-known/openid-configuration"
            ).distinct()

            var asObj: JSONObject? = null
            for (asUrl in asCandidates) {
                asObj = fetchJsonObject(asUrl)
                if (asObj != null) break
            }
            if (asObj == null) {
                return@withContext Result.failure(
                    IllegalStateException("El servidor MCP no expone metadatos OAuth 2.1 estándar (.well-known/oauth-authorization-server).")
                )
            }

            val authEndpoint = asObj.optString("authorization_endpoint").trim()
            val tokenEndpoint = asObj.optString("token_endpoint").trim()
            if (authEndpoint.isBlank() || tokenEndpoint.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Los metadatos OAuth del servidor no incluyen authorization_endpoint o token_endpoint.")
                )
            }
            LumaRemoteUrlValidator.validateHttpsEndpoint(authEndpoint).getOrElse {
                return@withContext Result.failure(it)
            }
            LumaRemoteUrlValidator.validateHttpsEndpoint(tokenEndpoint).getOrElse {
                return@withContext Result.failure(it)
            }

            val asScopes = parseStringArray(asObj.optJSONArray("scopes_supported"))
            val mergedScopes = (prmScopes.ifEmpty { asScopes }).distinct()

            Result.success(
                OAuthMetadataDiscovery(
                    resourceUrl = resourceUrl,
                    issuer = asObj.optString("issuer", authServerBase),
                    authorizationEndpoint = authEndpoint,
                    tokenEndpoint = tokenEndpoint,
                    registrationEndpoint = asObj.optString("registration_endpoint").takeIf { it.isNotBlank() },
                    revocationEndpoint = asObj.optString("revocation_endpoint").takeIf { it.isNotBlank() },
                    supportedScopes = mergedScopes
                )
            )
        }

    suspend fun startBrowserOAuthFlow(
        pluginId: String,
        endpointUrl: String,
        requestedScopes: List<String>,
        manualClientId: String? = null,
        onLoopbackCompleted: suspend (McpOAuthCallbackOutcome) -> Unit = {}
    ): McpOAuthStartResult = withContext(Dispatchers.IO) {
        closeLoopbackSocket()

        val metadata = discoverOAuthMetadata(endpointUrl).getOrElse { err ->
            return@withContext McpOAuthStartResult.Error(
                err.message ?: "No se pudieron descubrir los endpoints OAuth del servidor MCP."
            )
        }

        val existingCreds = credentialStore.loadCredentials(pluginId)
        var redirectUri = CUSTOM_REDIRECT_URI
        var clientId = manualClientId?.trim()?.takeIf { it.isNotBlank() }
            ?: existingCreds?.clientId?.takeIf { it.isNotBlank() }

        var loopbackServer: ServerSocket? = null

        if (clientId.isNullOrBlank()) {
            val regEndpoint = metadata.registrationEndpoint
            if (regEndpoint.isNullOrBlank()) {
                return@withContext McpOAuthStartResult.Error(
                    "Este servidor MCP no soporta registro dinámico OAuth (RFC 7591). Introduce un Client ID o usa un token Bearer."
                )
            }

            val customAttempt = registerDynamicClient(regEndpoint, CUSTOM_REDIRECT_URI)
            if (customAttempt.isSuccess) {
                clientId = customAttempt.getOrThrow()
                redirectUri = CUSTOM_REDIRECT_URI
            } else {
                // Fallback RFC 8252 loopback 127.0.0.1 si el servidor rechaza URI schemes personalizados
                val socket = runCatching {
                    ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))
                }.getOrNull()
                if (socket == null) {
                    return@withContext McpOAuthStartResult.Error(
                        customAttempt.exceptionOrNull()?.message
                            ?: "No se pudo registrar Luma Player como cliente OAuth."
                    )
                }
                val loopbackUri = "http://127.0.0.1:${socket.localPort}/oauth/mcp"
                val loopbackAttempt = registerDynamicClient(regEndpoint, loopbackUri)
                if (loopbackAttempt.isSuccess) {
                    clientId = loopbackAttempt.getOrThrow()
                    redirectUri = loopbackUri
                    loopbackServer = socket
                } else {
                    runCatching { socket.close() }
                    return@withContext McpOAuthStartResult.Error(
                        loopbackAttempt.exceptionOrNull()?.message
                            ?: customAttempt.exceptionOrNull()?.message
                            ?: "El servidor OAuth rechazó el registro de la app móvil."
                    )
                }
            }
        }

        val state = generateRandomUrlSafe(24)
        val codeVerifier = generateRandomUrlSafe(48)
        val codeChallenge = sha256Base64Url(codeVerifier)
        val scopeStr = (requestedScopes.ifEmpty { metadata.supportedScopes }).joinToString(" ").trim()

        val session = PendingPkceSession(
            pluginId = pluginId,
            state = state,
            codeVerifier = codeVerifier,
            redirectUri = redirectUri,
            clientId = clientId,
            metadata = metadata
        )
        pendingSession = session

        // Persistir metadata/clientId parciales antes de abrir el navegador
        credentialStore.saveCredentials(
            pluginId,
            (existingCreds ?: LumaPluginCredentials()).copy(
                clientId = clientId,
                redirectUri = redirectUri,
                authorizationEndpoint = metadata.authorizationEndpoint,
                tokenEndpoint = metadata.tokenEndpoint,
                revocationEndpoint = metadata.revocationEndpoint,
                resourceUrl = metadata.resourceUrl,
                scope = scopeStr.ifBlank { null }
            )
        )

        val authUriBuilder = Uri.parse(metadata.authorizationEndpoint).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("resource", metadata.resourceUrl)
        if (scopeStr.isNotBlank()) {
            authUriBuilder.appendQueryParameter("scope", scopeStr)
        }
        val authUri = authUriBuilder.build()

        if (loopbackServer != null) {
            activeLoopbackSocket = loopbackServer
            val callbackDeferred = CompletableDeferred<Uri?>()
            scope.launch {
                val uri = listenOnceForLoopbackRedirect(loopbackServer)
                callbackDeferred.complete(uri)
                val outcome = if (uri != null) {
                    handleOAuthCallbackUri(uri)
                } else {
                    McpOAuthCallbackOutcome.Error(pluginId, "Se agotó el tiempo esperando la autorización OAuth.")
                }
                onLoopbackCompleted(outcome)
            }
        }

        val launched = withContext(Dispatchers.Main) {
            runCatching {
                val browserIntent = Intent(Intent.ACTION_VIEW, authUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                true
            }.getOrDefault(false)
        }

        if (!launched) {
            pendingSession = null
            closeLoopbackSocket()
            return@withContext McpOAuthStartResult.Error(
                "No se pudo abrir el navegador del dispositivo para completar el inicio de sesión OAuth."
            )
        }

        McpOAuthStartResult.BrowserLaunched(pluginId)
    }

    suspend fun handleOAuthCallbackUri(uri: Uri): McpOAuthCallbackOutcome = withContext(Dispatchers.IO) {
        val session = pendingSession
            ?: return@withContext McpOAuthCallbackOutcome.Error(null, "No hay ninguna autorización OAuth pendiente.")

        val errorParam = uri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            pendingSession = null
            closeLoopbackSocket()
            val desc = uri.getQueryParameter("error_description")?.takeIf { it.isNotBlank() }
                ?: "Autorización cancelada o rechazada ($errorParam)."
            return@withContext McpOAuthCallbackOutcome.Error(session.pluginId, desc)
        }

        val returnedState = uri.getQueryParameter("state")
        if (returnedState != session.state) {
            pendingSession = null
            closeLoopbackSocket()
            return@withContext McpOAuthCallbackOutcome.Error(
                session.pluginId,
                "La validación de seguridad (state) de OAuth no coincidió. Intenta conectar de nuevo."
            )
        }

        val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
            ?: run {
                pendingSession = null
                closeLoopbackSocket()
                return@withContext McpOAuthCallbackOutcome.Error(
                    session.pluginId,
                    "El servidor no devolvió un código de autorización válido."
                )
            }

        pendingSession = null
        closeLoopbackSocket()

        exchangeCodeForTokens(session, code)
    }

    suspend fun refreshAccessToken(pluginId: String): Result<LumaPluginCredentials> = withContext(Dispatchers.IO) {
        val creds = credentialStore.loadCredentials(pluginId)
            ?: return@withContext Result.failure(IllegalStateException("No hay credenciales guardadas para $pluginId."))
        val refreshToken = creds.refreshToken?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("La sesión expiró y no hay refresh_token disponible."))
        val tokenEndpoint = creds.tokenEndpoint?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Falta el endpoint de tokens OAuth."))

        val formBuilder = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
        creds.clientId?.takeIf { it.isNotBlank() }?.let { formBuilder.add("client_id", it) }
        creds.resourceUrl?.takeIf { it.isNotBlank() }?.let { formBuilder.add("resource", it) }

        val req = Request.Builder()
            .url(tokenEndpoint)
            .header("Accept", "application/json")
            .post(formBuilder.build())
            .build()

        try {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errDesc = parseOAuthError(raw) ?: "No se pudo renovar el acceso OAuth (HTTP ${resp.code})."
                    return@withContext Result.failure(IllegalStateException(errDesc))
                }
                val obj = JSONObject(raw)
                val access = obj.optString("access_token").takeIf { it.isNotBlank() }
                    ?: return@withContext Result.failure(IllegalStateException("Respuesta de renovación sin access_token."))
                val expiresIn = obj.optLong("expires_in", 0L)
                val updated = creds.copy(
                    accessToken = access,
                    refreshToken = obj.optString("refresh_token").takeIf { it.isNotBlank() } ?: creds.refreshToken,
                    expiresAtMs = if (expiresIn > 0L) System.currentTimeMillis() + expiresIn * 1000L else null,
                    scope = obj.optString("scope").takeIf { it.isNotBlank() } ?: creds.scope
                )
                credentialStore.saveCredentials(pluginId, updated)
                Result.success(updated)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun revokeCredentials(pluginId: String) = withContext(Dispatchers.IO) {
        val creds = credentialStore.loadCredentials(pluginId)
        val revokeUrl = creds?.revocationEndpoint
        val secretToRevoke = creds?.refreshToken ?: creds?.accessToken
        if (!revokeUrl.isNullOrBlank() && !secretToRevoke.isNullOrBlank()) {
            runCatching {
                val formBuilder = FormBody.Builder().add("token", secretToRevoke)
                creds.clientId?.takeIf { it.isNotBlank() }?.let { formBuilder.add("client_id", it) }
                val req = Request.Builder()
                    .url(revokeUrl)
                    .post(formBuilder.build())
                    .build()
                okHttpClient.newCall(req).execute().close()
            }.onFailure { err ->
                Log.w(TAG, "Token revocation request failed cleanly: ${err::class.java.simpleName}")
            }
        }
        credentialStore.clearCredentials(pluginId)
    }

    private fun exchangeCodeForTokens(
        session: PendingPkceSession,
        code: String
    ): McpOAuthCallbackOutcome {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", session.redirectUri)
            .add("client_id", session.clientId)
            .add("code_verifier", session.codeVerifier)
            .add("resource", session.metadata.resourceUrl)
            .build()

        val req = Request.Builder()
            .url(session.metadata.tokenEndpoint)
            .header("Accept", "application/json")
            .post(form)
            .build()

        return try {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = parseOAuthError(raw)
                        ?: "No se pudo canjear el código OAuth por tokens (HTTP ${resp.code})."
                    return McpOAuthCallbackOutcome.Error(session.pluginId, errMsg)
                }
                val obj = JSONObject(raw)
                val accessToken = obj.optString("access_token").takeIf { it.isNotBlank() }
                    ?: return McpOAuthCallbackOutcome.Error(
                        session.pluginId,
                        "El servidor OAuth no devolvió un access_token."
                    )
                val expiresIn = obj.optLong("expires_in", 0L)
                val creds = LumaPluginCredentials(
                    clientId = session.clientId,
                    accessToken = accessToken,
                    refreshToken = obj.optString("refresh_token").takeIf { it.isNotBlank() },
                    tokenType = obj.optString("token_type", "Bearer").ifBlank { "Bearer" },
                    expiresAtMs = if (expiresIn > 0L) System.currentTimeMillis() + expiresIn * 1000L else null,
                    scope = obj.optString("scope").takeIf { it.isNotBlank() },
                    redirectUri = session.redirectUri,
                    authorizationEndpoint = session.metadata.authorizationEndpoint,
                    tokenEndpoint = session.metadata.tokenEndpoint,
                    revocationEndpoint = session.metadata.revocationEndpoint,
                    resourceUrl = session.metadata.resourceUrl
                )
                credentialStore.saveCredentials(session.pluginId, creds)
                McpOAuthCallbackOutcome.Success(session.pluginId, creds)
            }
        } catch (t: Throwable) {
            McpOAuthCallbackOutcome.Error(
                session.pluginId,
                t.localizedMessage ?: "Error de red completando el intercambio OAuth."
            )
        }
    }

    private fun registerDynamicClient(registrationEndpoint: String, redirectUri: String): Result<String> {
        LumaRemoteUrlValidator.validateHttpsEndpoint(registrationEndpoint).getOrElse {
            return Result.failure(it)
        }
        val bodyObj = JSONObject().apply {
            put("client_name", "Luma Player (Android)")
            put("redirect_uris", JSONArray(listOf(redirectUri)))
            put("grant_types", JSONArray(listOf("authorization_code", "refresh_token")))
            put("response_types", JSONArray(listOf("code")))
            put("token_endpoint_auth_method", "none")
        }
        val req = Request.Builder()
            .url(registrationEndpoint)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
            .build()

        return try {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = parseOAuthError(raw) ?: "Registro dinámico OAuth rechazado (HTTP ${resp.code})."
                    return Result.failure(IllegalStateException(err))
                }
                val obj = JSONObject(raw)
                val cid = obj.optString("client_id").takeIf { it.isNotBlank() }
                    ?: return Result.failure(IllegalStateException("Respuesta de registro OAuth sin client_id."))
                Result.success(cid)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun listenOnceForLoopbackRedirect(serverSocket: ServerSocket): Uri? =
        withTimeoutOrNull(180_000L) {
            runCatching {
                serverSocket.soTimeout = 180_000
                serverSocket.accept().use { client ->
                    val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                    val requestLine = reader.readLine().orEmpty()
                    val path = requestLine.split(" ").getOrNull(1).orEmpty()
                    val html = """
                        <!doctype html><html><body style="font-family:sans-serif;background:#12101a;color:#fff;padding:32px;text-align:center;">
                        <h2>Autorización completada</h2>
                        <p>Ya puedes volver a Luma Player.</p>
                        <script>window.location.href="com.xanderai.lumaplayer://oauth/mcp";</script>
                        </body></html>
                    """.trimIndent()
                    val response = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${html.toByteArray().size}\r\nConnection: close\r\n\r\n$html"
                    client.getOutputStream().write(response.toByteArray(Charsets.UTF_8))
                    client.getOutputStream().flush()
                    if (path.startsWith("/")) Uri.parse("http://127.0.0.1:${serverSocket.localPort}$path") else null
                }
            }.getOrNull()
        }

    private fun closeLoopbackSocket() {
        runCatching { activeLoopbackSocket?.close() }
        activeLoopbackSocket = null
    }

    private fun fetchJsonObject(url: String): JSONObject? {
        LumaRemoteUrlValidator.validateHttpsEndpoint(url).getOrNull() ?: return null
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) null else JSONObject(raw)
            }
        }.getOrNull()
    }

    private fun parseStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            arr.optString(idx).takeIf { it.isNotBlank() }
        }
    }

    private fun parseOAuthError(raw: String): String? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            obj.optString("error_description").takeIf { it.isNotBlank() }
                ?: obj.optString("error").takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}

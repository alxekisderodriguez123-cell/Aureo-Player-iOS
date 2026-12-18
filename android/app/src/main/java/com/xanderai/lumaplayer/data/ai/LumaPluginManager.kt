package com.xanderai.lumaplayer.data.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.xanderai.lumaplayer.data.local.AiPluginDao
import com.xanderai.lumaplayer.data.local.AiPluginStateEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed interface PluginToolExecutionResult {
    data class Success(
        val payload: JsonObject,
        val playableAudios: List<LumaPlayableExternalAudio> = emptyList()
    ) : PluginToolExecutionResult

    data class NeedsCreditConfirmation(
        val plugin: LumaPluginRuntimeState,
        val tool: LumaDiscoveredTool,
        val creditWarning: String
    ) : PluginToolExecutionResult

    data class Error(val message: String, val httpCode: Int? = null) : PluginToolExecutionResult
}

class LumaPluginManager(
    context: Context,
    private val pluginDao: AiPluginDao
) {
    private companion object {
        const val TAG = "LumaAI"
    }

    private val appContext = context.applicationContext
    private val credentialStore = LumaSecureCredentialStore(appContext)
    private val mcpClient = McpStreamableHttpClient()
    private val oauthManager = McpOAuthManager(appContext, credentialStore)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _plugins = MutableStateFlow<List<LumaPluginRuntimeState>>(emptyList())
    val plugins: StateFlow<List<LumaPluginRuntimeState>> = _plugins.asStateFlow()

    @Volatile
    private var seeded = false

    init {
        scope.launch {
            ensureCatalogSeeded()
            pluginDao.observePluginStates().collect { entities ->
                _plugins.value = entities.map { entityToState(it) }
            }
        }
    }

    suspend fun ensureCatalogSeeded() = withContext(Dispatchers.IO) {
        if (seeded) return@withContext
        val existingAce = pluginDao.getPluginState(LumaPluginCatalog.ACE_MUSIC_PLUGIN_ID)
        if (existingAce == null) {
            pluginDao.upsertPluginState(stateToEntity(LumaPluginCatalog.BUILT_IN_ACE_MUSIC))
        }
        seeded = true
    }

    fun getEnabledConnectedPlugins(): List<LumaPluginRuntimeState> =
        _plugins.value.filter { it.isConnected && it.isEnabled }

    fun getPluginById(pluginId: String): LumaPluginRuntimeState? =
        _plugins.value.find { it.pluginId == pluginId }

    suspend fun startOAuthConnection(
        pluginId: String,
        manualClientId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        ensureCatalogSeeded()
        val plugin = pluginDao.getPluginState(pluginId)?.let { entityToState(it) }
            ?: return@withContext Result.failure(IllegalArgumentException("Plugin no encontrado."))

        updateStatus(pluginId, status = LumaPluginConnectionStatus.AUTHORIZING, lastError = null)

        val scopes = plugin.requestedPermissions.map { it.scope }
        when (
            val start = oauthManager.startBrowserOAuthFlow(
                pluginId = pluginId,
                endpointUrl = plugin.endpointUrl,
                requestedScopes = scopes,
                manualClientId = manualClientId,
                onLoopbackCompleted = { callbackOutcome ->
                    processOAuthCallbackOutcome(callbackOutcome)
                }
            )
        ) {
            is McpOAuthStartResult.BrowserLaunched -> {
                Result.success("Completa la autorización oficial de ${plugin.displayName} en el navegador.")
            }
            is McpOAuthStartResult.CompletedViaLoopback -> {
                refreshToolsInternal(pluginId)
                Result.success("${plugin.displayName} conectado.")
            }
            is McpOAuthStartResult.Error -> {
                updateStatus(
                    pluginId,
                    status = LumaPluginConnectionStatus.ERROR,
                    isConnected = false,
                    lastError = start.message
                )
                Result.failure(IllegalStateException(start.message))
            }
        }
    }

    suspend fun handleOAuthRedirect(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        val outcome = oauthManager.handleOAuthCallbackUri(uri)
        processOAuthCallbackOutcome(outcome)
    }

    private suspend fun processOAuthCallbackOutcome(outcome: McpOAuthCallbackOutcome): Result<String> {
        return when (outcome) {
            is McpOAuthCallbackOutcome.Success -> {
                val refreshResult = refreshToolsInternal(outcome.pluginId)
                if (refreshResult.isSuccess) {
                    Result.success("Plugin conectado y herramientas sincronizadas.")
                } else {
                    Result.failure(
                        refreshResult.exceptionOrNull()
                            ?: IllegalStateException("Autorizado, pero falló el descubrimiento de herramientas MCP.")
                    )
                }
            }
            is McpOAuthCallbackOutcome.Error -> {
                outcome.pluginId?.let { id ->
                    updateStatus(
                        pluginId = id,
                        status = LumaPluginConnectionStatus.ERROR,
                        isConnected = false,
                        lastError = outcome.message
                    )
                }
                Result.failure(IllegalStateException(outcome.message))
            }
        }
    }

    suspend fun connectWithBearerToken(
        pluginId: String,
        bearerToken: String,
        accountLabel: String? = null
    ): Result<List<LumaDiscoveredTool>> = withContext(Dispatchers.IO) {
        val cleanToken = bearerToken.trim()
        if (cleanToken.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Introduce un token válido."))
        }
        val existingCreds = credentialStore.loadCredentials(pluginId) ?: LumaPluginCredentials()
        credentialStore.saveCredentials(
            pluginId,
            existingCreds.copy(
                accessToken = cleanToken,
                apiKey = cleanToken,
                expiresAtMs = null
            )
        )
        val entity = pluginDao.getPluginState(pluginId)
        if (entity != null && !accountLabel.isNullOrBlank()) {
            pluginDao.upsertPluginState(entity.copy(accountLabel = accountLabel.trim()))
        }
        refreshToolsInternal(pluginId)
    }

    suspend fun connectNoAuthPlugin(pluginId: String): Result<List<LumaDiscoveredTool>> =
        withContext(Dispatchers.IO) {
            refreshToolsInternal(pluginId)
        }

    suspend fun refreshPluginTools(pluginId: String): Result<List<LumaDiscoveredTool>> =
        withContext(Dispatchers.IO) {
            refreshToolsInternal(pluginId)
        }

    private suspend fun refreshToolsInternal(pluginId: String): Result<List<LumaDiscoveredTool>> {
        val entity = pluginDao.getPluginState(pluginId)
            ?: return Result.failure(IllegalArgumentException("Plugin no encontrado."))
        val plugin = entityToState(entity)

        updateStatus(pluginId, status = LumaPluginConnectionStatus.CONNECTING, lastError = null)

        if (plugin.transport == LumaPluginTransport.REST_ADAPTER) {
            // Para adaptadores REST declarados no hay tools/list MCP; se valida URL y credenciales
            val valid = LumaRemoteUrlValidator.validateHttpsEndpoint(plugin.endpointUrl)
            if (valid.isFailure) {
                val msg = valid.exceptionOrNull()?.message ?: "URL REST inválida."
                updateStatus(pluginId, status = LumaPluginConnectionStatus.ERROR, isConnected = false, lastError = msg)
                return Result.failure(IllegalStateException(msg))
            }
            val currentTools = parseToolsJson(entity.discoveredToolsJson)
            pluginDao.upsertPluginState(
                entity.copy(
                    isConnected = true,
                    isEnabled = true,
                    lastError = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
            return Result.success(currentTools)
        }

        val bearer = resolveFreshBearerSecret(pluginId, plugin.authMode)
        if (plugin.authMode != LumaPluginAuthMode.NONE && bearer.isNullOrBlank()) {
            val msg = "Autoriza tu cuenta para conectar ${plugin.displayName}."
            updateStatus(pluginId, status = LumaPluginConnectionStatus.DISCONNECTED, isConnected = false, lastError = msg)
            return Result.failure(IllegalStateException(msg))
        }

        var toolsResult = mcpClient.listAllTools(pluginId, plugin.endpointUrl, bearer)
        val firstErr = toolsResult.exceptionOrNull()
        if (firstErr is McpUnauthorizedException && plugin.authMode == LumaPluginAuthMode.OAUTH_PKCE) {
            val refreshed = oauthManager.refreshAccessToken(pluginId)
            if (refreshed.isSuccess) {
                toolsResult = mcpClient.listAllTools(
                    pluginId,
                    plugin.endpointUrl,
                    refreshed.getOrNull()?.activeBearerSecret()
                )
            }
        }

        return toolsResult.fold(
            onSuccess = { tools ->
                val updatedEntity = pluginDao.getPluginState(pluginId) ?: entity
                pluginDao.upsertPluginState(
                    updatedEntity.copy(
                        isConnected = true,
                        isEnabled = true,
                        lastError = null,
                        discoveredToolsJson = serializeToolsJson(tools),
                        accountLabel = updatedEntity.accountLabel ?: if (plugin.authMode == LumaPluginAuthMode.OAUTH_PKCE) "Cuenta OAuth conectada" else "Conectado",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                Log.i(TAG, "Plugin $pluginId connected: ${tools.size} MCP tools discovered")
                Result.success(tools)
            },
            onFailure = { err ->
                val message = when (err) {
                    is McpUnauthorizedException -> "Sesión expirada o sin autorización (HTTP ${err.httpCode}). Vuelve a autorizar ${plugin.displayName}."
                    else -> err.message ?: "No se pudo conectar con ${plugin.displayName}."
                }
                Log.e(TAG, "Plugin $pluginId tools discovery failed: ${err::class.java.simpleName}: $message")
                updateStatus(
                    pluginId = pluginId,
                    status = LumaPluginConnectionStatus.ERROR,
                    isConnected = false,
                    lastError = message
                )
                Result.failure(IllegalStateException(message))
            }
        )
    }

    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        val entity = pluginDao.getPluginState(pluginId) ?: return@withContext
        if (enabled && !entity.isConnected) return@withContext
        pluginDao.upsertPluginState(
            entity.copy(
                isEnabled = enabled,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun disconnectPlugin(pluginId: String) = withContext(Dispatchers.IO) {
        val entity = pluginDao.getPluginState(pluginId) ?: return@withContext
        mcpClient.clearSession(entity.endpointUrl)
        pluginDao.upsertPluginState(
            entity.copy(
                isConnected = false,
                isEnabled = false,
                lastError = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun revokePluginCredentials(pluginId: String) = withContext(Dispatchers.IO) {
        val entity = pluginDao.getPluginState(pluginId) ?: return@withContext
        mcpClient.clearSession(entity.endpointUrl)
        oauthManager.revokeCredentials(pluginId)
        pluginDao.upsertPluginState(
            entity.copy(
                isConnected = false,
                isEnabled = false,
                accountLabel = null,
                lastError = null,
                discoveredToolsJson = if (entity.transportType == LumaPluginTransport.MCP_STREAMABLE_HTTP.name) "[]" else entity.discoveredToolsJson,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addCustomPlugin(
        displayName: String,
        description: String,
        endpointUrl: String,
        transport: LumaPluginTransport,
        authMode: LumaPluginAuthMode,
        restToolName: String = "query_service",
        restToolDescription: String = ""
    ): Result<LumaPluginRuntimeState> = withContext(Dispatchers.IO) {
        val cleanName = displayName.trim()
        if (cleanName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Escribe un nombre para el plugin."))
        }
        val validUrl = LumaRemoteUrlValidator.validateHttpsEndpoint(endpointUrl).getOrElse {
            return@withContext Result.failure(it)
        }
        val id = "custom_" + UUID.randomUUID().toString().take(8)
        val initialTools = if (transport == LumaPluginTransport.REST_ADAPTER) {
            listOf(
                LumaDiscoveredTool(
                    serverId = id,
                    name = restToolName.trim().ifBlank { "query_service" },
                    title = cleanName,
                    description = restToolDescription.trim().ifBlank { "Consulta al adaptador REST $cleanName" },
                    inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string","description":"Parámetro o consulta principal"}},"required":[]}""",
                    readOnlyHint = false,
                    destructiveOrCostHint = false
                )
            )
        } else emptyList()

        val permissions = listOf(
            LumaPluginPermissionInfo(
                scope = "remote:tools",
                title = "Ejecutar herramientas externas",
                description = "Permite a Luma AI enviar parámetros de consulta únicamente a $validUrl.",
                consumesCreditsOrWrites = false
            )
        )

        val entity = AiPluginStateEntity(
            pluginId = id,
            displayName = cleanName,
            description = description.trim().ifBlank { "Conector externo ($validUrl)" },
            transportType = transport.name,
            endpointUrl = validUrl,
            authMode = authMode.name,
            isBuiltIn = false,
            isConnected = false,
            isEnabled = false,
            accountLabel = null,
            lastError = null,
            discoveredToolsJson = serializeToolsJson(initialTools),
            requestedPermissionsJson = serializePermissionsJson(permissions),
            updatedAt = System.currentTimeMillis()
        )
        pluginDao.upsertPluginState(entity)
        Result.success(entityToState(entity))
    }

    suspend fun removeCustomPlugin(pluginId: String) = withContext(Dispatchers.IO) {
        val entity = pluginDao.getPluginState(pluginId) ?: return@withContext
        if (entity.isBuiltIn) return@withContext
        revokePluginCredentials(pluginId)
        pluginDao.deletePluginState(pluginId)
    }

    suspend fun executePluginTool(
        pluginId: String,
        toolName: String,
        arguments: Map<String, JsonElement>,
        confirmedByUser: Boolean
    ): PluginToolExecutionResult = withContext(Dispatchers.IO) {
        val entity = pluginDao.getPluginState(pluginId)
            ?: return@withContext PluginToolExecutionResult.Error("El plugin $pluginId no está registrado.")
        val plugin = entityToState(entity)
        if (!plugin.isConnected || !plugin.isEnabled) {
            return@withContext PluginToolExecutionResult.Error(
                "El plugin ${plugin.displayName} está ${if (!plugin.isConnected) "desconectado" else "desactivado"}. Conéctalo y actívalo primero en el Administrador de plugins."
            )
        }

        val tool = plugin.discoveredTools.find { it.name == toolName }
            ?: return@withContext PluginToolExecutionResult.Error(
                "La herramienta '$toolName' no está disponible en ${plugin.displayName}."
            )

        if (!confirmedByUser && requiresCostOrWriteAuthorization(plugin, tool)) {
            val warning = if (plugin.pluginId == LumaPluginCatalog.ACE_MUSIC_PLUGIN_ID) {
                "Esta acción en ACE Music (${tool.title ?: tool.name}) puede consumir créditos de tu cuenta según tu plan."
            } else {
                "Esta herramienta de ${plugin.displayName} modificará datos externos o consumirá recursos de tu cuenta."
            }
            return@withContext PluginToolExecutionResult.NeedsCreditConfirmation(
                plugin = plugin,
                tool = tool,
                creditWarning = warning
            )
        }

        var bearer = resolveFreshBearerSecret(pluginId, plugin.authMode)
        if (plugin.authMode != LumaPluginAuthMode.NONE && bearer.isNullOrBlank()) {
            return@withContext PluginToolExecutionResult.Error(
                "No hay credenciales válidas para ${plugin.displayName}. Conecta tu cuenta nuevamente."
            )
        }

        val outcome = when (plugin.transport) {
            LumaPluginTransport.MCP_STREAMABLE_HTTP -> {
                var first = mcpClient.callTool(plugin.endpointUrl, toolName, arguments, bearer)
                if (first is McpCallOutcome.Unauthorized && plugin.authMode == LumaPluginAuthMode.OAUTH_PKCE) {
                    val refreshed = oauthManager.refreshAccessToken(pluginId)
                    if (refreshed.isSuccess) {
                        bearer = refreshed.getOrNull()?.activeBearerSecret()
                        first = mcpClient.callTool(plugin.endpointUrl, toolName, arguments, bearer)
                    }
                }
                first
            }
            LumaPluginTransport.REST_ADAPTER -> {
                mcpClient.callRestJson(plugin.endpointUrl, "POST", arguments, bearer)
            }
        }

        when (outcome) {
            is McpCallOutcome.Success -> {
                val isToolError = (outcome.result["isError"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() == true
                val playable = extractPlayableAudios(outcome.result, plugin.displayName)
                if (isToolError) {
                    val msg = extractMcpTextSummary(outcome.result) ?: "El servidor devolvió un error al ejecutar $toolName."
                    PluginToolExecutionResult.Error(msg)
                } else {
                    PluginToolExecutionResult.Success(
                        payload = outcome.result,
                        playableAudios = playable
                    )
                }
            }
            is McpCallOutcome.Unauthorized -> {
                updateStatus(
                    pluginId = pluginId,
                    status = LumaPluginConnectionStatus.ERROR,
                    isConnected = false,
                    lastError = outcome.message
                )
                PluginToolExecutionResult.Error(
                    "Autorización rechazada por ${plugin.displayName} (HTTP ${outcome.httpCode}). Reconecta tu cuenta.",
                    httpCode = outcome.httpCode
                )
            }
            is McpCallOutcome.Failure -> {
                val enriched = when (outcome.httpCode) {
                    402 -> "Créditos insuficientes o función no disponible en tu plan actual de ${plugin.displayName}."
                    403 -> "Tu plan o permisos actuales en ${plugin.displayName} no permiten esta operación (HTTP 403)."
                    else -> outcome.message
                }
                Log.e(TAG, "Plugin $pluginId tool '$toolName' failed: http=${outcome.httpCode}, msg=$enriched")
                PluginToolExecutionResult.Error(enriched, httpCode = outcome.httpCode)
            }
        }
    }

    private fun requiresCostOrWriteAuthorization(
        plugin: LumaPluginRuntimeState,
        tool: LumaDiscoveredTool
    ): Boolean {
        if (tool.readOnlyHint) return false
        if (tool.destructiveOrCostHint) return true
        val lower = tool.name.lowercase()
        return plugin.pluginId == LumaPluginCatalog.ACE_MUSIC_PLUGIN_ID && (
            "generate" in lower || "create" in lower || "cover" in lower || "mashup" in lower || "extend" in lower
            )
    }

    private suspend fun resolveFreshBearerSecret(
        pluginId: String,
        authMode: LumaPluginAuthMode
    ): String? {
        val creds = credentialStore.loadCredentials(pluginId) ?: return null
        if (authMode == LumaPluginAuthMode.OAUTH_PKCE && creds.isAccessTokenExpired() && !creds.refreshToken.isNullOrBlank()) {
            val refreshed = oauthManager.refreshAccessToken(pluginId).getOrNull()
            if (refreshed != null) return refreshed.activeBearerSecret()
        }
        return creds.activeBearerSecret()
    }

    private suspend fun updateStatus(
        pluginId: String,
        status: LumaPluginConnectionStatus,
        isConnected: Boolean? = null,
        lastError: String? = null
    ) {
        val entity = pluginDao.getPluginState(pluginId) ?: return
        val nextConnected = isConnected ?: entity.isConnected
        pluginDao.upsertPluginState(
            entity.copy(
                isConnected = nextConnected,
                isEnabled = if (!nextConnected) false else entity.isEnabled,
                lastError = lastError,
                updatedAt = System.currentTimeMillis()
            )
        )
        // Actualizar estado transitorio (AUTHORIZING/CONNECTING/ERROR) en el StateFlow inmediatamente
        _plugins.update { list ->
            list.map { item ->
                if (item.pluginId == pluginId) {
                    item.copy(
                        isConnected = nextConnected,
                        isEnabled = if (!nextConnected) false else item.isEnabled,
                        status = status,
                        lastError = lastError
                    )
                } else item
            }
        }
    }

    private fun extractMcpTextSummary(result: JsonObject): String? {
        val contentArr = result["content"] as? kotlinx.serialization.json.JsonArray ?: return null
        return contentArr.mapNotNull { el ->
            (el as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
        }.joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun extractPlayableAudios(result: JsonObject, sourceName: String): List<LumaPlayableExternalAudio> {
        val urls = linkedSetOf<String>()
        collectHttpsAudioUrls(result, urls)
        return urls.take(6).mapIndexed { index, url ->
            LumaPlayableExternalAudio(
                title = "Pista generada ${index + 1} ($sourceName)",
                subtitle = sourceName,
                audioUrl = url,
                sourcePluginName = sourceName,
                downloadable = url.endsWith(".mp3", ignoreCase = true) ||
                    url.endsWith(".wav", ignoreCase = true) ||
                    url.endsWith(".m4a", ignoreCase = true) ||
                    "download" in url.lowercase()
            )
        }
    }

    private fun collectHttpsAudioUrls(element: JsonElement, out: MutableSet<String>) {
        when (element) {
            is JsonPrimitive -> {
                val content = element.contentOrNull?.trim().orEmpty()
                if (content.startsWith("https://", ignoreCase = true) &&
                    LumaRemoteUrlValidator.validateHttpsEndpoint(content).isSuccess &&
                    (content.contains(".mp3", ignoreCase = true) ||
                        content.contains(".wav", ignoreCase = true) ||
                        content.contains(".m4a", ignoreCase = true) ||
                        content.contains(".aac", ignoreCase = true) ||
                        content.contains("audio", ignoreCase = true))
                ) {
                    out.add(content)
                }
            }
            is kotlinx.serialization.json.JsonArray -> {
                element.forEach { collectHttpsAudioUrls(it, out) }
            }
            is JsonObject -> {
                element.forEach { (k, v) ->
                    if (v is JsonPrimitive && (k.contains("audio", ignoreCase = true) || k.contains("stream", ignoreCase = true))) {
                        val content = v.contentOrNull?.trim().orEmpty()
                        if (content.startsWith("https://", ignoreCase = true) &&
                            LumaRemoteUrlValidator.validateHttpsEndpoint(content).isSuccess
                        ) {
                            out.add(content)
                        }
                    } else {
                        collectHttpsAudioUrls(v, out)
                    }
                }
            }
        }
    }

    private fun entityToState(entity: AiPluginStateEntity): LumaPluginRuntimeState {
        val transport = runCatching { LumaPluginTransport.valueOf(entity.transportType) }
            .getOrDefault(LumaPluginTransport.MCP_STREAMABLE_HTTP)
        val authMode = runCatching { LumaPluginAuthMode.valueOf(entity.authMode) }
            .getOrDefault(LumaPluginAuthMode.OAUTH_PKCE)
        val hasCreds = credentialStore.loadCredentials(entity.pluginId)?.hasUsableCredential() == true
        val status = when {
            entity.isConnected -> LumaPluginConnectionStatus.CONNECTED
            !entity.lastError.isNullOrBlank() -> LumaPluginConnectionStatus.ERROR
            else -> LumaPluginConnectionStatus.DISCONNECTED
        }
        val builtIn = entity.pluginId == LumaPluginCatalog.ACE_MUSIC_PLUGIN_ID
        val permissions = parsePermissionsJson(entity.requestedPermissionsJson).ifEmpty {
            if (builtIn) LumaPluginCatalog.ACE_MUSIC_PERMISSIONS else emptyList()
        }
        return LumaPluginRuntimeState(
            pluginId = entity.pluginId,
            displayName = entity.displayName,
            subtitle = if (builtIn) LumaPluginCatalog.BUILT_IN_ACE_MUSIC.subtitle else transport.label,
            description = entity.description,
            transport = transport,
            authMode = authMode,
            endpointUrl = entity.endpointUrl,
            documentationUrl = if (builtIn) LumaPluginCatalog.ACE_MUSIC_DOCS_URL else null,
            isBuiltIn = entity.isBuiltIn,
            isConnected = entity.isConnected,
            isEnabled = entity.isEnabled && entity.isConnected,
            hasStoredCredentials = hasCreds,
            status = status,
            accountLabel = entity.accountLabel,
            lastError = entity.lastError,
            requestedPermissions = permissions,
            discoveredTools = parseToolsJson(entity.discoveredToolsJson),
            updatedAt = entity.updatedAt,
            planAndCreditNotes = if (builtIn) LumaPluginCatalog.BUILT_IN_ACE_MUSIC.planAndCreditNotes else ""
        )
    }

    private fun stateToEntity(state: LumaPluginRuntimeState): AiPluginStateEntity = AiPluginStateEntity(
        pluginId = state.pluginId,
        displayName = state.displayName,
        description = state.description,
        transportType = state.transport.name,
        endpointUrl = state.endpointUrl,
        authMode = state.authMode.name,
        isBuiltIn = state.isBuiltIn,
        isConnected = state.isConnected,
        isEnabled = state.isEnabled,
        accountLabel = state.accountLabel,
        lastError = state.lastError,
        discoveredToolsJson = serializeToolsJson(state.discoveredTools),
        requestedPermissionsJson = serializePermissionsJson(state.requestedPermissions),
        updatedAt = state.updatedAt
    )

    private fun serializeToolsJson(tools: List<LumaDiscoveredTool>): String {
        val arr = JSONArray()
        tools.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("serverId", t.serverId)
                    put("name", t.name)
                    put("title", t.title.orEmpty())
                    put("description", t.description)
                    put("inputSchemaJson", t.inputSchemaJson)
                    put("readOnlyHint", t.readOnlyHint)
                    put("destructiveOrCostHint", t.destructiveOrCostHint)
                }
            )
        }
        return arr.toString()
    }

    private fun parseToolsJson(raw: String?): List<LumaDiscoveredTool> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                LumaDiscoveredTool(
                    serverId = obj.optString("serverId"),
                    name = name,
                    title = obj.optString("title").takeIf { it.isNotBlank() },
                    description = obj.optString("description"),
                    inputSchemaJson = obj.optString("inputSchemaJson", "{}"),
                    readOnlyHint = obj.optBoolean("readOnlyHint", false),
                    destructiveOrCostHint = obj.optBoolean("destructiveOrCostHint", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun serializePermissionsJson(list: List<LumaPluginPermissionInfo>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("scope", p.scope)
                    put("title", p.title)
                    put("description", p.description)
                    put("consumesCreditsOrWrites", p.consumesCreditsOrWrites)
                }
            )
        }
        return arr.toString()
    }

    private fun parsePermissionsJson(raw: String?): List<LumaPluginPermissionInfo> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                LumaPluginPermissionInfo(
                    scope = obj.optString("scope"),
                    title = obj.optString("title"),
                    description = obj.optString("description"),
                    consumesCreditsOrWrites = obj.optBoolean("consumesCreditsOrWrites", false)
                )
            }
        }.getOrDefault(emptyList())
    }
}

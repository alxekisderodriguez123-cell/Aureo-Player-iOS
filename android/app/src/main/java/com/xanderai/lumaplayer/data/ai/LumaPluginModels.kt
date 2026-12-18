package com.xanderai.lumaplayer.data.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class LumaPluginTransport(val label: String) {
    MCP_STREAMABLE_HTTP("MCP (Streamable HTTP)"),
    REST_ADAPTER("Adaptador REST")
}

enum class LumaPluginAuthMode(val label: String) {
    OAUTH_PKCE("OAuth 2.1 + PKCE oficial"),
    BEARER_TOKEN("Token Bearer"),
    NONE("Sin autenticación")
}

enum class LumaPluginConnectionStatus(val label: String) {
    DISCONNECTED("Desconectado"),
    AUTHORIZING("Esperando autorización"),
    CONNECTING("Conectando…"),
    CONNECTED("Conectado"),
    ERROR("Error de conexión")
}

data class LumaPluginPermissionInfo(
    val scope: String,
    val title: String,
    val description: String,
    val consumesCreditsOrWrites: Boolean = false
)

data class LumaDiscoveredTool(
    val serverId: String,
    val name: String,
    val title: String? = null,
    val description: String,
    val inputSchemaJson: String = "{}",
    val readOnlyHint: Boolean = false,
    val destructiveOrCostHint: Boolean = false
)

data class LumaPluginRuntimeState(
    val pluginId: String,
    val displayName: String,
    val subtitle: String,
    val description: String,
    val transport: LumaPluginTransport,
    val authMode: LumaPluginAuthMode,
    val endpointUrl: String,
    val documentationUrl: String? = null,
    val isBuiltIn: Boolean = false,
    val isConnected: Boolean = false,
    val isEnabled: Boolean = false,
    val hasStoredCredentials: Boolean = false,
    val status: LumaPluginConnectionStatus = LumaPluginConnectionStatus.DISCONNECTED,
    val accountLabel: String? = null,
    val lastError: String? = null,
    val requestedPermissions: List<LumaPluginPermissionInfo> = emptyList(),
    val discoveredTools: List<LumaDiscoveredTool> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    val planAndCreditNotes: String = ""
)

object LumaPluginCatalog {
    const val ACE_MUSIC_PLUGIN_ID = "ace_music"
    const val ACE_MUSIC_MCP_URL = "https://acemusic.ai/mcp"
    const val ACE_MUSIC_DOCS_URL = "https://acemusic.ai/help/"

    val ACE_MUSIC_PERMISSIONS = listOf(
        LumaPluginPermissionInfo(
            scope = "songs:read",
            title = "Leer biblioteca y tareas",
            description = "Permite consultar tus canciones generadas, modelos disponibles y el estado de tareas de generación.",
            consumesCreditsOrWrites = false
        ),
        LumaPluginPermissionInfo(
            scope = "songs:create",
            title = "Crear música y letras",
            description = "Permite solicitar nuevas canciones, covers o mashups en tu cuenta. Las generaciones de audio consumen créditos según tu plan.",
            consumesCreditsOrWrites = true
        )
    )

    val BUILT_IN_ACE_MUSIC = LumaPluginRuntimeState(
        pluginId = ACE_MUSIC_PLUGIN_ID,
        displayName = "ACE Music",
        subtitle = "Generación musical por MCP oficial",
        description = "Conector MCP oficial de ACE Music para crear canciones, letras, covers y consultar tus generaciones musicales.",
        transport = LumaPluginTransport.MCP_STREAMABLE_HTTP,
        authMode = LumaPluginAuthMode.OAUTH_PKCE,
        endpointUrl = ACE_MUSIC_MCP_URL,
        documentationUrl = ACE_MUSIC_DOCS_URL,
        isBuiltIn = true,
        isConnected = false,
        isEnabled = false,
        hasStoredCredentials = false,
        status = LumaPluginConnectionStatus.DISCONNECTED,
        requestedPermissions = ACE_MUSIC_PERMISSIONS,
        discoveredTools = emptyList(),
        planAndCreditNotes = "La generación de canciones en ACE Music puede consumir créditos de tu cuenta. El acceso a reproducción o descarga depende de tu plan y de los permisos devueltos por el servidor."
    )
}

internal object LumaJsonBridge {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseObjectOrEmpty(raw: String?): JsonObject {
        if (raw.isNullOrBlank()) return buildJsonObject {}
        return runCatching {
            json.parseToJsonElement(raw) as? JsonObject ?: buildJsonObject {}
        }.getOrDefault(buildJsonObject {})
    }

    fun jsonElementToAny(el: JsonElement): Any? = when (el) {
        is JsonPrimitive -> {
            if (el.isString) el.content
            else el.content.toBooleanStrictOrNull()
                ?: el.content.toLongOrNull()
                ?: el.content.toDoubleOrNull()
                ?: el.content
        }
        is JsonArray -> el.map { jsonElementToAny(it) }
        is JsonObject -> el.mapValues { jsonElementToAny(it.value) }
    }

    fun anyToJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonPrimitive("")
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is Map<*, *> -> buildJsonObject {
            value.forEach { (k, v) ->
                if (k != null && v != null) put(k.toString(), anyToJsonElement(v))
            }
        }
        is Iterable<*> -> JsonArray(value.map { anyToJsonElement(it) })
        else -> JsonPrimitive(value.toString())
    }

    fun errorObject(message: String, code: String? = null): JsonObject = buildJsonObject {
        put("status", "error")
        put("error", message)
        if (!code.isNullOrBlank()) put("code", code)
    }
}

package com.xanderai.lumaplayer.data.ai

/**
 * Contratos extensibles y desacoplados preparados para fases futuras de Luma AI.
 *
 * En Fase 1 estas interfaces y modelos permanecen desconectados (sin ejecución automática
 * ni llamadas reales a herramientas, plugins o servidores MCP).
 */
enum class LumaToolCategory {
    LIBRARY,
    PLAYBACK,
    PLAYLISTS,
    PLUGINS,
    MCP_EXTERNAL
}

data class LumaAiToolParameter(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = false
)

data class LumaAiToolDescriptor(
    val name: String,
    val category: LumaToolCategory,
    val description: String,
    val parameters: List<LumaAiToolParameter> = emptyList(),
    val requiresUserConfirmation: Boolean = false
)

sealed interface LumaAiToolResult {
    data class Success(val summary: String, val payload: Map<String, String> = emptyMap()) : LumaAiToolResult
    data class RequiresConfirmation(val prompt: String) : LumaAiToolResult
    data class Unavailable(val reason: String) : LumaAiToolResult
    data class Error(val message: String) : LumaAiToolResult
}

/**
 * Puerto base para herramientas nativas futuras invocables desde Luma AI.
 */
interface LumaAiToolPort {
    val descriptor: LumaAiToolDescriptor
    fun isAvailable(): Boolean
    suspend fun execute(arguments: Map<String, Any?>): LumaAiToolResult
}

/** Contrato reservado para consultas y gestión de la biblioteca multimedia local (Fase 2+). */
interface LumaLibraryToolPort : LumaAiToolPort

/** Contrato reservado para control directo de reproducción, cola y ecualizador (Fase 2+). */
interface LumaPlaybackToolPort : LumaAiToolPort

/** Contrato reservado para creación y edición de playlists (Fase 2+). */
interface LumaPlaylistToolPort : LumaAiToolPort

enum class LumaPluginCapability {
    AUDIO_ANALYSIS,
    LIBRARY_ENRICHMENT,
    LYRICS_PROVIDER,
    MUSIC_GENERATION,
    CUSTOM_ACTION
}

data class LumaPluginDescriptor(
    val pluginId: String,
    val name: String,
    val version: String,
    val capabilities: Set<LumaPluginCapability>
)

/**
 * Puerto base para el sistema futuro de Luma Plugins.
 */
interface LumaPluginPort {
    val descriptor: LumaPluginDescriptor
    val isEnabled: Boolean
    fun exportedTools(): List<LumaAiToolPort>
}

enum class McpTransportType {
    STREAMABLE_HTTP,
    SSE
}

data class McpServerConfig(
    val serverId: String,
    val displayName: String,
    val description: String,
    val endpointUrl: String? = null,
    val transport: McpTransportType = McpTransportType.STREAMABLE_HTTP,
    val enabled: Boolean = false
)

data class McpToolDefinition(
    val serverId: String,
    val toolName: String,
    val description: String
)

/**
 * Puerto de conexión reservado para servidores MCP externos (p. ej. ACE Music).
 */
interface McpServerPort {
    val config: McpServerConfig
    suspend fun discoverTools(): List<McpToolDefinition>
    suspend fun invokeTool(toolName: String, arguments: Map<String, Any?>): LumaAiToolResult
}

object LumaMcpPresets {
    val ACE_MUSIC_SERVER_TEMPLATE = McpServerConfig(
        serverId = "ace_music",
        displayName = "ACE Music",
        description = "Servidor MCP externo futuro para generación y composición musical en Luma Player.",
        endpointUrl = null,
        transport = McpTransportType.STREAMABLE_HTTP,
        enabled = false
    )
}

/**
 * Registro desacoplado de extensiones de Luma AI.
 * Permanece vacío e inactivo en Fase 1 y listo para registrar implementaciones reales en fases futuras.
 */
class LumaAiExtensionRegistry(
    val nativeTools: List<LumaAiToolPort> = emptyList(),
    val plugins: List<LumaPluginPort> = emptyList(),
    val mcpServers: List<McpServerPort> = emptyList(),
    val plannedMcpTemplates: List<McpServerConfig> = listOf(LumaMcpPresets.ACE_MUSIC_SERVER_TEMPLATE)
)

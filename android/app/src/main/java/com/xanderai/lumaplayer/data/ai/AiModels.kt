package com.xanderai.lumaplayer.data.ai

import android.net.Uri
import kotlinx.serialization.json.JsonElement
import java.util.UUID

object LumaAiConstants {
    const val ASSISTANT_NAME = "Luma AI"
    const val DEFAULT_MODEL_ID = "gemini-4-hydrogen"
    const val DEFAULT_CONVERSATION_TITLE = "Nueva conversación"
    const val INITIAL_GREETING =
        "Hola 👋 Soy Luma, tu asistente de IA de Luma Player. ¿Qué hacemos hoy?"
}

enum class LumaAiRole {
    USER,
    ASSISTANT
}

data class LumaAiConversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = LumaAiConstants.DEFAULT_CONVERSATION_TITLE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val previewText: String = LumaAiConstants.INITIAL_GREETING,
    val messageCount: Int = 1,
    val isPinned: Boolean = false
)

data class LumaAiMessage(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String = "",
    val role: LumaAiRole,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isError: Boolean = false,
    val modelId: String? = null,
    val toolSummaries: List<String> = emptyList()
)

data class LumaAiDiagnosticRecord(
    val timestampMs: Long = System.currentTimeMillis(),
    val modelId: String,
    val thinkingLevel: String,
    val buildType: String,
    val appCheckStatus: String,
    val exceptionType: String,
    val exceptionMessage: String?,
    val httpStatusCode: Int?,
    val rootCauseType: String?,
    val rootCauseMessage: String?,
    val elapsedMs: Long
)

data class PendingTrackDeletionConfirmation(
    val requestId: String = UUID.randomUUID().toString(),
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val artUri: Uri?,
    val durationMs: Long
)

data class PendingPluginActionConfirmation(
    val requestId: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val pluginId: String,
    val pluginName: String,
    val toolName: String,
    val fullGeminiToolName: String,
    val callId: String?,
    val actionTitle: String,
    val argumentsSummary: String,
    val creditWarning: String,
    val rawArguments: Map<String, JsonElement>
)

data class LumaPlayableExternalAudio(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subtitle: String,
    val audioUrl: String,
    val sourcePluginName: String,
    val downloadable: Boolean = false
)

data class LumaAiUiState(
    val conversations: List<LumaAiConversation> = emptyList(),
    val activeConversationId: String = "",
    val activeConversationTitle: String = LumaAiConstants.DEFAULT_CONVERSATION_TITLE,
    val messages: List<LumaAiMessage> = listOf(
        LumaAiMessage(
            id = "luma_initial_greeting",
            role = LumaAiRole.ASSISTANT,
            text = LumaAiConstants.INITIAL_GREETING,
            modelId = LumaAiConstants.DEFAULT_MODEL_ID
        )
    ),
    val inputDraft: String = "",
    val isGenerating: Boolean = false,
    val generationStatusLabel: String = "Luma está pensando",
    val isFirebaseConfigured: Boolean = false,
    val activeModelId: String = LumaAiConstants.DEFAULT_MODEL_ID,
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null,
    val diagnosticLogs: List<LumaAiDiagnosticRecord> = emptyList(),
    val pendingTrackDeletion: PendingTrackDeletionConfirmation? = null,
    val pendingPluginConfirmation: PendingPluginActionConfirmation? = null,
    val plugins: List<LumaPluginRuntimeState> = emptyList(),
    val playableExternalAudios: List<LumaPlayableExternalAudio> = emptyList()
)

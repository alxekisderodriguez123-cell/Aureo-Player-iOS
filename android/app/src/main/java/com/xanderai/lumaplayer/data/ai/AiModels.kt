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

enum class LumaAiAttachmentKind(val label: String) {
    IMAGE("Imagen"),
    AUDIO("Audio"),
    VIDEO("Vídeo")
}

data class LumaAiAttachment(
    val localPath: String,
    val displayName: String,
    val mimeType: String,
    val kind: LumaAiAttachmentKind,
    val sizeBytes: Long
)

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
    val isStreaming: Boolean = false,
    val modelId: String? = null,
    val toolSummaries: List<String> = emptyList(),
    val attachmentPath: String? = null,
    val attachmentMimeType: String? = null,
    val generatedImagePath: String? = null
)

data class LumaAiDiagnosticRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long = System.currentTimeMillis(),
    val operation: String = "CHAT",
    val succeeded: Boolean = false,
    val modelId: String,
    val thinkingLevel: String,
    val buildType: String,
    val appCheckProvider: String = "",
    val appCheckStatus: String,
    val exceptionType: String? = null,
    val exceptionMessage: String? = null,
    val httpStatusCode: Int? = null,
    val rootCauseType: String? = null,
    val rootCauseMessage: String? = null,
    val elapsedMs: Long,
    val firstTokenMs: Long? = null,
    val summaryNote: String? = null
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
    val pendingAttachment: LumaAiAttachment? = null,
    val isGenerating: Boolean = false,
    val generationStatusLabel: String = "Luma está pensando",
    val isFirebaseConfigured: Boolean = false,
    val activeModelId: String = LumaAiConstants.DEFAULT_MODEL_ID,
    val activeModelSpec: LumaAiModelSpec = LumaAiModelCatalog.resolveSelectablePrimary(LumaAiConstants.DEFAULT_MODEL_ID),
    val imageSpecialistEnabled: Boolean = true,
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null,
    val diagnosticLogs: List<LumaAiDiagnosticRecord> = emptyList(),
    val lastConnectionTest: LumaAiDiagnosticRecord? = null,
    val isRunningConnectionTest: Boolean = false,
    val liveAppCheckStatus: String? = null,
    val lastResponseDurationMs: Long? = null,
    val lastFirstTokenMs: Long? = null,
    val pendingTrackDeletion: PendingTrackDeletionConfirmation? = null,
    val pendingPluginConfirmation: PendingPluginActionConfirmation? = null,
    val plugins: List<LumaPluginRuntimeState> = emptyList(),
    val playableExternalAudios: List<LumaPlayableExternalAudio> = emptyList()
)

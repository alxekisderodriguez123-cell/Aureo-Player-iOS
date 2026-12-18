package com.xanderai.lumaplayer.data.ai

import java.util.UUID

object LumaAiConstants {
    const val ASSISTANT_NAME = "Luma AI"
    const val DEFAULT_MODEL_ID = "gemini-4-hydrogen"
    const val INITIAL_GREETING =
        "Hola 👋 Soy Luma, tu asistente de IA de Luma Player. Dime, ¿quieres hablar o crear música?"
}

enum class LumaAiRole {
    USER,
    ASSISTANT
}

data class LumaAiMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: LumaAiRole,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isError: Boolean = false,
    val modelId: String? = null
)

data class LumaAiUiState(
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
    val isFirebaseConfigured: Boolean = false,
    val activeModelId: String = LumaAiConstants.DEFAULT_MODEL_ID,
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null
)

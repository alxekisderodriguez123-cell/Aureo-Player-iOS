package com.xanderai.lumaplayer.data.ai

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LumaAiRepository(
    context: Context,
    val extensionRegistry: LumaAiExtensionRegistry = LumaAiExtensionRegistry()
) {
    private val service = LumaFirebaseAiService(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(LumaAiUiState())
    val uiState: StateFlow<LumaAiUiState> = _uiState.asStateFlow()

    fun initialize() {
        val ready = service.ensureInitialized()
        _uiState.update { it.copy(isFirebaseConfigured = ready) }
    }

    fun updateInputDraft(draft: String) {
        _uiState.update { it.copy(inputDraft = draft) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun sendMessage(overrideText: String? = null) {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.isGenerating) return

        val prompt = (overrideText ?: stateSnapshot.inputDraft).trim()
        if (prompt.isEmpty()) return

        val userMessage = LumaAiMessage(
            role = LumaAiRole.USER,
            text = prompt
        )

        _uiState.update { current ->
            current.copy(
                messages = current.messages + userMessage,
                inputDraft = if (overrideText == null) "" else current.inputDraft,
                isGenerating = true,
                errorMessage = null,
                lastFailedPrompt = null
            )
        }

        performSend(prompt)
    }

    fun retryLastFailedMessage() {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.isGenerating) return
        val failedPrompt = stateSnapshot.lastFailedPrompt?.trim().orEmpty()
        if (failedPrompt.isEmpty()) return

        _uiState.update { current ->
            val trimmedMessages = if (current.messages.lastOrNull()?.isError == true) {
                current.messages.dropLast(1)
            } else {
                current.messages
            }
            current.copy(
                messages = trimmedMessages,
                isGenerating = true,
                errorMessage = null,
                lastFailedPrompt = null
            )
        }

        performSend(failedPrompt)
    }

    fun resetConversation() {
        if (_uiState.value.isGenerating) return
        scope.launch {
            service.resetConversation()
            val ready = service.ensureInitialized()
            _uiState.value = LumaAiUiState(
                isFirebaseConfigured = ready
            )
        }
    }

    private fun performSend(prompt: String) {
        scope.launch {
            when (val result = service.sendMessage(prompt)) {
                is LumaAiGenerationResult.Success -> {
                    val replyMessage = LumaAiMessage(
                        role = LumaAiRole.ASSISTANT,
                        text = result.replyText,
                        modelId = result.modelId
                    )
                    _uiState.update { current ->
                        current.copy(
                            messages = current.messages + replyMessage,
                            isGenerating = false,
                            isFirebaseConfigured = true,
                            errorMessage = null,
                            lastFailedPrompt = null
                        )
                    }
                }

                is LumaAiGenerationResult.Failure -> {
                    val errorBubble = LumaAiMessage(
                        role = LumaAiRole.ASSISTANT,
                        text = result.userMessage,
                        isError = true
                    )
                    _uiState.update { current ->
                        current.copy(
                            messages = current.messages + errorBubble,
                            isGenerating = false,
                            isFirebaseConfigured = if (result.isConfigurationIssue) false else current.isFirebaseConfigured,
                            errorMessage = result.userMessage,
                            lastFailedPrompt = prompt
                        )
                    }
                }
            }
        }
    }
}

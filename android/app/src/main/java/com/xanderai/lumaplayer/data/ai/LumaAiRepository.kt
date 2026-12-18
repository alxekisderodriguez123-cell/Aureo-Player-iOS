package com.xanderai.lumaplayer.data.ai

import android.content.Context
import android.net.Uri
import com.xanderai.lumaplayer.data.local.AiConversationEntity
import com.xanderai.lumaplayer.data.local.AiMessageEntity
import com.xanderai.lumaplayer.data.local.LumaDatabase
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.repository.LumaRepository
import com.xanderai.lumaplayer.playback.PlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.UUID

class LumaAiRepository(
    context: Context,
    private val database: LumaDatabase,
    private val mediaRepository: LumaRepository,
    private val playbackController: PlaybackController
) {
    private val appContext = context.applicationContext
    private val chatDao = database.aiChatDao()

    val pluginManager = LumaPluginManager(appContext, database.aiPluginDao())
    private val toolExecutor = LumaNativeToolExecutor(
        context = appContext,
        mediaRepository = mediaRepository,
        playbackController = playbackController,
        pluginManager = pluginManager
    )
    private val service = LumaFirebaseAiService(
        context = appContext,
        toolExecutor = toolExecutor
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeGenerationJob: Job? = null

    private val _uiState = MutableStateFlow(LumaAiUiState())
    val uiState: StateFlow<LumaAiUiState> = _uiState.asStateFlow()

    private val _oauthStatusMessage = MutableStateFlow<String?>(null)
    val oauthStatusMessage: StateFlow<String?> = _oauthStatusMessage.asStateFlow()

    @Volatile
    private var initializedConversations = false

    init {
        scope.launch {
            pluginManager.plugins.collect { pluginList ->
                _uiState.update { it.copy(plugins = pluginList) }
            }
        }
        scope.launch {
            ensureConversationsLoaded()
            chatDao.observeConversations().collect { entities ->
                val mapped = buildConversationListWithPreviews(entities)
                _uiState.update { state ->
                    val currentTitle = mapped.find { it.id == state.activeConversationId }?.title
                        ?: state.activeConversationTitle
                    state.copy(
                        conversations = mapped,
                        activeConversationTitle = currentTitle
                    )
                }
            }
        }
    }

    fun initialize() {
        val ready = service.ensureInitialized()
        _uiState.update { it.copy(isFirebaseConfigured = ready) }
        scope.launch {
            pluginManager.ensureCatalogSeeded()
            ensureConversationsLoaded()
        }
    }

    fun updateInputDraft(draft: String) {
        _uiState.update { it.copy(inputDraft = draft) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearOAuthStatusMessage() {
        _oauthStatusMessage.value = null
    }

    fun handleOAuthRedirect(uri: Uri) {
        scope.launch {
            val result = pluginManager.handleOAuthRedirect(uri)
            _oauthStatusMessage.value = result.fold(
                onSuccess = { it },
                onFailure = { it.message ?: "No se pudo completar la autorización OAuth." }
            )
        }
    }

    fun createNewConversation() {
        cancelActiveGenerationInternal()
        scope.launch {
            val convId = withContext(Dispatchers.IO) {
                createFreshConversationInDb()
            }
            loadConversationIntoState(convId)
        }
    }

    fun selectConversation(conversationId: String) {
        if (conversationId == _uiState.value.activeConversationId) return
        cancelActiveGenerationInternal()
        scope.launch {
            loadConversationIntoState(conversationId)
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        val clean = newTitle.trim().take(60)
        if (clean.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            chatDao.renameConversation(conversationId, clean, System.currentTimeMillis())
        }
        _uiState.update { current ->
            if (current.activeConversationId == conversationId) {
                current.copy(activeConversationTitle = clean)
            } else current
        }
    }

    fun deleteConversation(conversationId: String) {
        if (conversationId == _uiState.value.activeConversationId) {
            cancelActiveGenerationInternal()
        }
        scope.launch {
            val nextConvId = withContext(Dispatchers.IO) {
                chatDao.deleteConversationWithMessages(conversationId)
                val remaining = chatDao.getConversationsSync()
                if (remaining.isEmpty()) {
                    createFreshConversationInDb()
                } else if (_uiState.value.activeConversationId == conversationId) {
                    remaining.first().id
                } else {
                    null
                }
            }
            if (nextConvId != null) {
                loadConversationIntoState(nextConvId)
            }
        }
    }

    fun stopGeneration() {
        if (!_uiState.value.isGenerating) return
        cancelActiveGenerationInternal()
        _uiState.update {
            it.copy(
                isGenerating = false,
                generationStatusLabel = "Luma está pensando"
            )
        }
    }

    fun sendMessage(overrideText: String? = null) {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.isGenerating) return

        val prompt = (overrideText ?: stateSnapshot.inputDraft).trim()
        if (prompt.isEmpty()) return

        scope.launch {
            ensureConversationsLoaded()
            val convId = _uiState.value.activeConversationId.ifBlank {
                withContext(Dispatchers.IO) { createFreshConversationInDb() }
            }
            val currentMessages = _uiState.value.messages
            val priorForGemini = currentMessages.toList()

            val userMessage = LumaAiMessage(
                conversationId = convId,
                role = LumaAiRole.USER,
                text = prompt
            )

            // Auto-titular conversación nueva a partir del primer mensaje del usuario
            val currentTitle = _uiState.value.activeConversationTitle
            val autoTitle = if (currentTitle == LumaAiConstants.DEFAULT_CONVERSATION_TITLE) {
                deriveConversationTitle(prompt)
            } else currentTitle

            withContext(Dispatchers.IO) {
                val orderIdx = chatDao.getMessagesSync(convId).size
                chatDao.upsertMessage(messageToEntity(userMessage, orderIdx))
                if (autoTitle != currentTitle) {
                    chatDao.renameConversation(convId, autoTitle, userMessage.timestampMs)
                } else {
                    chatDao.touchConversation(convId, userMessage.timestampMs)
                }
            }

            _uiState.update { current ->
                current.copy(
                    activeConversationId = convId,
                    activeConversationTitle = autoTitle,
                    messages = current.messages + userMessage,
                    inputDraft = if (overrideText == null) "" else current.inputDraft,
                    isGenerating = true,
                    generationStatusLabel = "Luma está pensando",
                    errorMessage = null,
                    lastFailedPrompt = null
                )
            }

            performSend(
                conversationId = convId,
                priorMessages = priorForGemini,
                prompt = prompt
            )
        }
    }

    fun retryLastFailedMessage() {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.isGenerating) return
        val failedPrompt = stateSnapshot.lastFailedPrompt?.trim().orEmpty()
        if (failedPrompt.isEmpty()) return
        val convId = stateSnapshot.activeConversationId
        if (convId.isBlank()) return

        scope.launch {
            val lastErr = _uiState.value.messages.lastOrNull()?.takeIf { it.isError }
            if (lastErr != null) {
                withContext(Dispatchers.IO) {
                    chatDao.deleteMessage(lastErr.id)
                }
            }
            val remainingMessages = if (lastErr != null) {
                _uiState.value.messages.dropLast(1)
            } else {
                _uiState.value.messages
            }
            // No duplicar el último mensaje del usuario en el historial previo para Gemini
            val priorForGemini = if (remainingMessages.lastOrNull()?.role == LumaAiRole.USER) {
                remainingMessages.dropLast(1)
            } else {
                remainingMessages
            }

            _uiState.update { current ->
                current.copy(
                    messages = remainingMessages,
                    isGenerating = true,
                    generationStatusLabel = "Reintentando consulta",
                    errorMessage = null,
                    lastFailedPrompt = null
                )
            }

            performSend(
                conversationId = convId,
                priorMessages = priorForGemini,
                prompt = failedPrompt
            )
        }
    }

    fun consumePendingTrackDeletion(): AudioTrack? {
        val pending = _uiState.value.pendingTrackDeletion ?: return null
        _uiState.update { it.copy(pendingTrackDeletion = null) }
        return mediaRepository.audioTracks.value.find { it.id == pending.trackId }
    }

    fun dismissPendingTrackDeletion() {
        val pending = _uiState.value.pendingTrackDeletion ?: return
        _uiState.update { it.copy(pendingTrackDeletion = null) }
        appendSystemAssistantNotice(
            conversationId = _uiState.value.activeConversationId,
            text = "Eliminación cancelada: «${pending.title}» se mantiene en tu dispositivo."
        )
    }

    fun confirmPendingPluginAction() {
        val pending = _uiState.value.pendingPluginConfirmation ?: return
        if (_uiState.value.isGenerating) return

        _uiState.update {
            it.copy(
                pendingPluginConfirmation = null,
                isGenerating = true,
                generationStatusLabel = "Ejecutando ${pending.pluginName}"
            )
        }

        activeGenerationJob?.cancel()
        activeGenerationJob = scope.launch {
            try {
                val outcome = toolExecutor.executeConfirmedPluginCall(pending)
                val convId = pending.conversationId
                val prior = _uiState.value.messages.toList()
                val summaryResult = service.summarizeConfirmedPluginExecution(prior, pending, outcome)

                val assistantMsg = when (summaryResult) {
                    is LumaAiGenerationResult.Success -> LumaAiMessage(
                        conversationId = convId,
                        role = LumaAiRole.ASSISTANT,
                        text = summaryResult.replyText,
                        modelId = summaryResult.modelId,
                        toolSummaries = summaryResult.toolSummaries
                    )
                    is LumaAiGenerationResult.Failure -> LumaAiMessage(
                        conversationId = convId,
                        role = LumaAiRole.ASSISTANT,
                        text = summaryResult.userMessage,
                        isError = true
                    )
                }

                withContext(Dispatchers.IO) {
                    val idx = chatDao.getMessagesSync(convId).size
                    chatDao.upsertMessage(messageToEntity(assistantMsg, idx))
                    chatDao.touchConversation(convId, assistantMsg.timestampMs)
                }

                _uiState.update { current ->
                    val mergedAudio = (current.playableExternalAudios + outcome.playableAudios)
                        .distinctBy { it.audioUrl }
                        .takeLast(10)
                    current.copy(
                        messages = if (current.activeConversationId == convId) current.messages + assistantMsg else current.messages,
                        isGenerating = false,
                        generationStatusLabel = "Luma está pensando",
                        playableExternalAudios = mergedAudio
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationStatusLabel = "Luma está pensando"
                    )
                }
            }
        }
    }

    fun dismissPendingPluginAction() {
        val pending = _uiState.value.pendingPluginConfirmation ?: return
        _uiState.update { it.copy(pendingPluginConfirmation = null) }
        appendSystemAssistantNotice(
            conversationId = pending.conversationId,
            text = "Operación en ${pending.pluginName} (${pending.actionTitle}) cancelada por el usuario."
        )
    }

    private fun performSend(
        conversationId: String,
        priorMessages: List<LumaAiMessage>,
        prompt: String
    ) {
        activeGenerationJob?.cancel()
        activeGenerationJob = scope.launch {
            try {
                val result = service.sendMessage(
                    conversationId = conversationId,
                    priorMessages = priorMessages,
                    userText = prompt,
                    onStatusUpdate = { statusLabel ->
                        _uiState.update {
                            if (it.activeConversationId == conversationId && it.isGenerating) {
                                it.copy(generationStatusLabel = statusLabel)
                            } else it
                        }
                    }
                )

                when (result) {
                    is LumaAiGenerationResult.Success -> {
                        val replyMessage = LumaAiMessage(
                            conversationId = conversationId,
                            role = LumaAiRole.ASSISTANT,
                            text = result.replyText,
                            modelId = result.modelId,
                            toolSummaries = result.toolSummaries
                        )
                        withContext(Dispatchers.IO) {
                            val idx = chatDao.getMessagesSync(conversationId).size
                            chatDao.upsertMessage(messageToEntity(replyMessage, idx))
                            chatDao.touchConversation(conversationId, replyMessage.timestampMs)
                        }
                        _uiState.update { current ->
                            val mergedAudios = (current.playableExternalAudios + result.playableAudios)
                                .distinctBy { it.audioUrl }
                                .takeLast(10)
                            current.copy(
                                messages = if (current.activeConversationId == conversationId) {
                                    current.messages + replyMessage
                                } else current.messages,
                                isGenerating = false,
                                generationStatusLabel = "Luma está pensando",
                                isFirebaseConfigured = true,
                                errorMessage = null,
                                lastFailedPrompt = null,
                                pendingTrackDeletion = result.pendingTrackDeletion ?: current.pendingTrackDeletion,
                                pendingPluginConfirmation = result.pendingPluginConfirmation ?: current.pendingPluginConfirmation,
                                playableExternalAudios = mergedAudios
                            )
                        }
                    }

                    is LumaAiGenerationResult.Failure -> {
                        val errorBubble = LumaAiMessage(
                            conversationId = conversationId,
                            role = LumaAiRole.ASSISTANT,
                            text = result.userMessage,
                            isError = true
                        )
                        withContext(Dispatchers.IO) {
                            val idx = chatDao.getMessagesSync(conversationId).size
                            chatDao.upsertMessage(messageToEntity(errorBubble, idx))
                            chatDao.touchConversation(conversationId, errorBubble.timestampMs)
                        }
                        _uiState.update { current ->
                            val updatedLogs = if (result.diagnostic != null) {
                                (current.diagnosticLogs + result.diagnostic).takeLast(20)
                            } else {
                                current.diagnosticLogs
                            }
                            current.copy(
                                messages = if (current.activeConversationId == conversationId) {
                                    current.messages + errorBubble
                                } else current.messages,
                                isGenerating = false,
                                generationStatusLabel = "Luma está pensando",
                                isFirebaseConfigured = if (result.isConfigurationIssue) false else current.isFirebaseConfigured,
                                errorMessage = result.userMessage,
                                lastFailedPrompt = prompt,
                                diagnosticLogs = updatedLogs
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationStatusLabel = "Luma está pensando"
                    )
                }
            }
        }
    }

    private fun cancelActiveGenerationInternal() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
    }

    private fun appendSystemAssistantNotice(conversationId: String, text: String) {
        if (conversationId.isBlank()) return
        scope.launch {
            val msg = LumaAiMessage(
                conversationId = conversationId,
                role = LumaAiRole.ASSISTANT,
                text = text,
                modelId = service.modelId
            )
            withContext(Dispatchers.IO) {
                val idx = chatDao.getMessagesSync(conversationId).size
                chatDao.upsertMessage(messageToEntity(msg, idx))
                chatDao.touchConversation(conversationId, msg.timestampMs)
            }
            _uiState.update { current ->
                if (current.activeConversationId == conversationId) {
                    current.copy(messages = current.messages + msg)
                } else current
            }
        }
    }

    private suspend fun ensureConversationsLoaded() {
        if (initializedConversations) return
        val firstConvId = withContext(Dispatchers.IO) {
            val existing = chatDao.getConversationsSync()
            if (existing.isEmpty()) {
                createFreshConversationInDb()
            } else {
                existing.first().id
            }
        }
        initializedConversations = true
        if (_uiState.value.activeConversationId.isBlank()) {
            loadConversationIntoState(firstConvId)
        }
    }

    private suspend fun createFreshConversationInDb(): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val convEntity = AiConversationEntity(
            id = id,
            title = LumaAiConstants.DEFAULT_CONVERSATION_TITLE,
            createdAt = now,
            updatedAt = now,
            isPinned = false
        )
        val greeting = AiMessageEntity(
            id = "luma_initial_greeting_$id",
            conversationId = id,
            role = LumaAiRole.ASSISTANT.name,
            text = LumaAiConstants.INITIAL_GREETING,
            timestampMs = now,
            isError = false,
            modelId = LumaAiConstants.DEFAULT_MODEL_ID,
            toolSummaries = null,
            orderIndex = 0
        )
        chatDao.upsertConversation(convEntity)
        chatDao.upsertMessage(greeting)
        return id
    }

    private suspend fun loadConversationIntoState(conversationId: String) {
        val (conv, messageEntities, allConvs) = withContext(Dispatchers.IO) {
            val c = chatDao.getConversation(conversationId)
            val msgs = chatDao.getMessagesSync(conversationId)
            val convList = buildConversationListWithPreviews(chatDao.getConversationsSync())
            Triple(c, msgs, convList)
        }

        val mappedMessages = messageEntities.map { entityToMessage(it) }.ifEmpty {
            listOf(
                LumaAiMessage(
                    id = "luma_initial_greeting_$conversationId",
                    conversationId = conversationId,
                    role = LumaAiRole.ASSISTANT,
                    text = LumaAiConstants.INITIAL_GREETING,
                    modelId = LumaAiConstants.DEFAULT_MODEL_ID
                )
            )
        }

        _uiState.update { current ->
            current.copy(
                conversations = allConvs,
                activeConversationId = conv?.id ?: conversationId,
                activeConversationTitle = conv?.title ?: LumaAiConstants.DEFAULT_CONVERSATION_TITLE,
                messages = mappedMessages,
                isGenerating = false,
                generationStatusLabel = "Luma está pensando",
                errorMessage = null,
                lastFailedPrompt = null,
                pendingTrackDeletion = null,
                pendingPluginConfirmation = null
            )
        }
    }

    private suspend fun buildConversationListWithPreviews(
        entities: List<AiConversationEntity>
    ): List<LumaAiConversation> = withContext(Dispatchers.IO) {
        entities.map { c ->
            val msgs = chatDao.getMessagesSync(c.id)
            val preview = msgs.lastOrNull { !it.isError }?.text ?: LumaAiConstants.INITIAL_GREETING
            LumaAiConversation(
                id = c.id,
                title = c.title,
                createdAt = c.createdAt,
                updatedAt = c.updatedAt,
                previewText = preview.take(90),
                messageCount = msgs.size,
                isPinned = c.isPinned
            )
        }
    }

    private fun deriveConversationTitle(firstPrompt: String): String {
        val collapsed = firstPrompt.replace(Regex("\\s+"), " ").trim()
        return if (collapsed.length <= 38) collapsed else collapsed.take(35).trimEnd() + "…"
    }

    private fun messageToEntity(msg: LumaAiMessage, orderIndex: Int): AiMessageEntity {
        val summariesJson = if (msg.toolSummaries.isNotEmpty()) {
            JSONArray(msg.toolSummaries).toString()
        } else null
        return AiMessageEntity(
            id = msg.id,
            conversationId = msg.conversationId,
            role = msg.role.name,
            text = msg.text,
            timestampMs = msg.timestampMs,
            isError = msg.isError,
            modelId = msg.modelId,
            toolSummaries = summariesJson,
            orderIndex = orderIndex
        )
    }

    private fun entityToMessage(entity: AiMessageEntity): LumaAiMessage {
        val summaries = runCatching {
            val raw = entity.toolSummaries
            if (raw.isNullOrBlank()) emptyList()
            else {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
            }
        }.getOrDefault(emptyList())
        return LumaAiMessage(
            id = entity.id,
            conversationId = entity.conversationId,
            role = runCatching { LumaAiRole.valueOf(entity.role) }.getOrDefault(LumaAiRole.ASSISTANT),
            text = entity.text,
            timestampMs = entity.timestampMs,
            isError = entity.isError,
            modelId = entity.modelId,
            toolSummaries = summaries
        )
    }
}

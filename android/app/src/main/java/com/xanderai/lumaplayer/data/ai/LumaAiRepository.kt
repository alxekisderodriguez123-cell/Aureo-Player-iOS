package com.xanderai.lumaplayer.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.xanderai.lumaplayer.data.local.AiConversationEntity
import com.xanderai.lumaplayer.data.local.AiMessageEntity
import com.xanderai.lumaplayer.data.local.LumaDatabase
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.preferences.LumaPreferences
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

class LumaAiRepository(
    context: Context,
    private val database: LumaDatabase,
    private val mediaRepository: LumaRepository,
    private val playbackController: PlaybackController,
    private val preferences: LumaPreferences? = null
) {
    private val appContext = context.applicationContext
    private val chatDao = database.aiChatDao()
    private val diagnosticsStore = LumaAiDiagnosticsStore(appContext)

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
    private val generationSeq = AtomicLong(0L)
    private var lastFailedAttachment: LumaAiAttachment? = null

    private val _uiState = MutableStateFlow(LumaAiUiState())
    val uiState: StateFlow<LumaAiUiState> = _uiState.asStateFlow()

    private val _oauthStatusMessage = MutableStateFlow<String?>(null)
    val oauthStatusMessage: StateFlow<String?> = _oauthStatusMessage.asStateFlow()

    @Volatile
    private var initializedConversations = false

    init {
        preferences?.let { prefs ->
            scope.launch {
                prefs.settingsFlow
                    .map { it.lumaAiModelId to it.lumaAiImageSpecialistEnabled }
                    .distinctUntilChanged()
                    .collect { (savedModelId, specialistEnabled) ->
                        val resolvedSpec = service.setPrimaryModel(savedModelId)
                        _uiState.update {
                            it.copy(
                                activeModelId = resolvedSpec.id,
                                activeModelSpec = resolvedSpec,
                                imageSpecialistEnabled = specialistEnabled
                            )
                        }
                    }
            }
        }
        scope.launch {
            val (savedErrors, savedConnTest) = withContext(Dispatchers.IO) {
                diagnosticsStore.loadErrorLogs() to diagnosticsStore.loadLastConnectionTest()
            }
            _uiState.update {
                it.copy(
                    diagnosticLogs = savedErrors,
                    lastConnectionTest = savedConnTest
                )
            }
        }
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
            if (ready) {
                val status = withContext(Dispatchers.IO) { service.probeAppCheckStatus() }
                _uiState.update { it.copy(liveAppCheckStatus = status) }
            }
        }
    }

    fun refreshAppCheckStatus() {
        scope.launch {
            val ready = service.ensureInitialized()
            val status = if (ready) {
                withContext(Dispatchers.IO) { service.probeAppCheckStatus() }
            } else {
                "NO_FIREBASE_APP"
            }
            _uiState.update {
                it.copy(
                    isFirebaseConfigured = ready,
                    liveAppCheckStatus = status
                )
            }
        }
    }

    fun runConnectionTest() {
        if (_uiState.value.isRunningConnectionTest || _uiState.value.isGenerating) return
        _uiState.update { it.copy(isRunningConnectionTest = true) }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                service.testConnection()
            }
            val savedTest = withContext(Dispatchers.IO) {
                diagnosticsStore.saveLastConnectionTest(result)
            }
            val updatedLogs = if (!result.succeeded) {
                withContext(Dispatchers.IO) {
                    diagnosticsStore.appendErrorRecord(result)
                }
            } else {
                _uiState.value.diagnosticLogs
            }
            _uiState.update { current ->
                current.copy(
                    isRunningConnectionTest = false,
                    lastConnectionTest = savedTest,
                    liveAppCheckStatus = savedTest.appCheckStatus,
                    diagnosticLogs = updatedLogs,
                    isFirebaseConfigured = if (savedTest.succeeded) true else current.isFirebaseConfigured
                )
            }
        }
    }

    fun clearDiagnosticLogs() {
        scope.launch {
            withContext(Dispatchers.IO) {
                diagnosticsStore.clearErrorLogs()
            }
            _uiState.update { it.copy(diagnosticLogs = emptyList()) }
        }
    }

    fun buildDiagnosticReport(): String {
        val snapshot = _uiState.value
        return diagnosticsStore.formatFullReport(
            uiState = snapshot,
            liveAppCheckStatus = snapshot.liveAppCheckStatus
        )
    }

    fun updateInputDraft(draft: String) {
        _uiState.update { it.copy(inputDraft = draft) }
    }

    fun selectPrimaryModel(candidateModelId: String) {
        if (!LumaAiModelCatalog.isSelectablePrimary(candidateModelId)) return
        val resolved = service.setPrimaryModel(candidateModelId)
        _uiState.update {
            it.copy(
                activeModelId = resolved.id,
                activeModelSpec = resolved,
                errorMessage = null
            )
        }
        scope.launch {
            preferences?.setLumaAiModelId(resolved.id)
        }
    }

    fun setImageSpecialistEnabled(enabled: Boolean) {
        _uiState.update { it.copy(imageSpecialistEnabled = enabled) }
        service.clearAllCachedSessions()
        scope.launch {
            preferences?.setLumaAiImageSpecialistEnabled(enabled)
        }
    }

    fun clearPendingAttachment() {
        _uiState.update { it.copy(pendingAttachment = null) }
    }

    fun attachMediaFromUri(uri: Uri) {
        scope.launch {
            val resolver = appContext.contentResolver
            val rawMime = resolver.getType(uri)
            val extFromUri = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            val guessedMime = rawMime ?: extFromUri?.takeIf { it.isNotBlank() }?.let {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase())
            }
            val mimeType = guessedMime ?: "application/octet-stream"
            val kind = when {
                mimeType.startsWith("image/", ignoreCase = true) -> LumaAiAttachmentKind.IMAGE
                mimeType.startsWith("audio/", ignoreCase = true) -> LumaAiAttachmentKind.AUDIO
                mimeType.startsWith("video/", ignoreCase = true) -> LumaAiAttachmentKind.VIDEO
                else -> {
                    _uiState.update {
                        it.copy(errorMessage = "Formato no compatible. Adjunta una imagen, audio o vídeo.")
                    }
                    return@launch
                }
            }

            val spec = _uiState.value.activeModelSpec
            val supported = when (kind) {
                LumaAiAttachmentKind.IMAGE -> spec.supportsImageInput
                LumaAiAttachmentKind.AUDIO -> spec.supportsAudioInput
                LumaAiAttachmentKind.VIDEO -> spec.supportsVideoInput
            }
            if (!supported) {
                _uiState.update {
                    it.copy(errorMessage = "${spec.displayName} no admite entradas de ${kind.label.lowercase()}.")
                }
                return@launch
            }

            val attachmentResult = withContext(Dispatchers.IO) {
                runCatching {
                    var displayName = "archivo_${kind.name.lowercase()}"
                    var declaredSize = -1L
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                            }
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0) {
                                declaredSize = cursor.getLong(sizeIdx)
                            }
                        }
                    }

                    val maxBytes = 8 * 1024 * 1024L
                    val dir = File(appContext.cacheDir, "luma_ai_attachments").apply { mkdirs() }

                    if (kind == LumaAiAttachmentKind.IMAGE) {
                        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("No se pudo abrir la imagen seleccionada.")
                        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                            ?: error("No se pudo decodificar la imagen.")
                        val maxDim = 1280
                        val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
                            val ratio = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height)
                            val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
                            val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(decoded, w, h, true).also {
                                if (it !== decoded) decoded.recycle()
                            }
                        } else decoded

                        val outFile = File(dir, "att_${UUID.randomUUID()}.jpg")
                        FileOutputStream(outFile).use { out ->
                            scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                        }
                        scaled.recycle()
                        LumaAiAttachment(
                            localPath = outFile.absolutePath,
                            displayName = displayName,
                            mimeType = "image/jpeg",
                            kind = kind,
                            sizeBytes = outFile.length()
                        )
                    } else {
                        if (declaredSize > maxBytes) {
                            error("El archivo supera el límite de 8 MB para envío directo.")
                        }
                        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
                        val outFile = File(dir, "att_${UUID.randomUUID()}.$ext")
                        var totalCopied = 0L
                        resolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(outFile).use { output ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buf)
                                    if (read < 0) break
                                    totalCopied += read
                                    if (totalCopied > maxBytes) {
                                        outFile.delete()
                                        error("El archivo supera el límite de 8 MB para envío directo.")
                                    }
                                    output.write(buf, 0, read)
                                }
                            }
                        } ?: error("No se pudo leer el archivo seleccionado.")
                        LumaAiAttachment(
                            localPath = outFile.absolutePath,
                            displayName = displayName,
                            mimeType = mimeType,
                            kind = kind,
                            sizeBytes = outFile.length()
                        )
                    }
                }
            }

            attachmentResult.onSuccess { prepared ->
                _uiState.update { it.copy(pendingAttachment = prepared, errorMessage = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "No se pudo adjuntar el archivo.")
                }
            }
        }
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
        val previousId = _uiState.value.activeConversationId
        cancelActiveGenerationInternal()
        if (previousId.isNotBlank()) {
            service.invalidateConversationSession(previousId)
        }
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
        service.invalidateConversationSession(conversationId)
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
        val activeConvId = _uiState.value.activeConversationId
        cancelActiveGenerationInternal()
        if (activeConvId.isNotBlank()) {
            service.invalidateConversationSession(activeConvId)
        }
        var stoppedPartialToPersist: LumaAiMessage? = null
        _uiState.update { current ->
            val updatedMessages = current.messages.mapNotNull { msg ->
                if (!msg.isStreaming) {
                    msg
                } else if (msg.text.isBlank()) {
                    null
                } else {
                    msg.copy(isStreaming = false).also { stoppedPartialToPersist = it }
                }
            }
            current.copy(
                messages = updatedMessages,
                isGenerating = false,
                generationStatusLabel = "Luma está pensando"
            )
        }
        stoppedPartialToPersist?.let { partialMsg ->
            scope.launch(Dispatchers.IO) {
                val idx = chatDao.getMessagesSync(partialMsg.conversationId).size
                chatDao.upsertMessage(messageToEntity(partialMsg, idx))
                chatDao.touchConversation(partialMsg.conversationId, partialMsg.timestampMs)
            }
        }
    }

    fun sendMessage(overrideText: String? = null) {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.isGenerating) return

        val attachment = if (overrideText == null) stateSnapshot.pendingAttachment else null
        val rawPrompt = (overrideText ?: stateSnapshot.inputDraft).trim()
        if (rawPrompt.isEmpty() && attachment == null) return
        val prompt = rawPrompt.ifEmpty {
            when (attachment?.kind) {
                LumaAiAttachmentKind.IMAGE -> "Analiza esta imagen."
                LumaAiAttachmentKind.AUDIO -> "Analiza este audio."
                LumaAiAttachmentKind.VIDEO -> "Analiza este vídeo."
                null -> ""
            }
        }

        // Marcar generación activa de inmediato para evitar envíos duplicados ante toques rápidos
        val myGenId = generationSeq.incrementAndGet()
        lastFailedAttachment = null
        _uiState.update { current ->
            current.copy(
                inputDraft = if (overrideText == null) "" else current.inputDraft,
                pendingAttachment = if (overrideText == null) null else current.pendingAttachment,
                isGenerating = true,
                generationStatusLabel = if (attachment != null) "Analizando ${attachment.kind.label.lowercase()}" else "Luma está pensando",
                errorMessage = null,
                lastFailedPrompt = null
            )
        }

        scope.launch {
            ensureConversationsLoaded()
            if (generationSeq.get() != myGenId) return@launch

            val convId = _uiState.value.activeConversationId.ifBlank {
                withContext(Dispatchers.IO) { createFreshConversationInDb() }
            }
            val currentMessages = _uiState.value.messages.filterNot { it.isStreaming }
            val priorForGemini = currentMessages.toList()

            val userMessage = LumaAiMessage(
                conversationId = convId,
                role = LumaAiRole.USER,
                text = prompt,
                attachmentPath = attachment?.localPath,
                attachmentMimeType = attachment?.mimeType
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

            if (generationSeq.get() != myGenId) return@launch

            _uiState.update { current ->
                current.copy(
                    activeConversationId = convId,
                    activeConversationTitle = autoTitle,
                    messages = current.messages.filterNot { it.isStreaming } + userMessage
                )
            }

            performSend(
                generationId = myGenId,
                conversationId = convId,
                priorMessages = priorForGemini,
                prompt = prompt,
                attachment = attachment
            )
        }
    }

    fun retryLastFailedMessage() {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.isGenerating) return
        val failedPrompt = stateSnapshot.lastFailedPrompt?.trim().orEmpty()
        val failedAttachment = lastFailedAttachment
        if (failedPrompt.isEmpty() && failedAttachment == null) return
        val convId = stateSnapshot.activeConversationId
        if (convId.isBlank()) return

        val myGenId = generationSeq.incrementAndGet()
        lastFailedAttachment = null
        _uiState.update { current ->
            current.copy(
                isGenerating = true,
                generationStatusLabel = "Reintentando consulta",
                errorMessage = null,
                lastFailedPrompt = null
            )
        }

        scope.launch {
            if (generationSeq.get() != myGenId) return@launch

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
            }.filterNot { it.isStreaming }

            // No duplicar el último mensaje del usuario en el historial previo para Gemini
            val priorForGemini = if (remainingMessages.lastOrNull()?.role == LumaAiRole.USER) {
                remainingMessages.dropLast(1)
            } else {
                remainingMessages
            }

            service.invalidateConversationSession(convId)

            _uiState.update { current ->
                current.copy(messages = remainingMessages)
            }

            performSend(
                generationId = myGenId,
                conversationId = convId,
                priorMessages = priorForGemini,
                prompt = failedPrompt,
                attachment = failedAttachment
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

        val myGenId = generationSeq.incrementAndGet()
        val streamingMsgId = "stream_${UUID.randomUUID()}"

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
                val prior = _uiState.value.messages.filterNot { it.isStreaming }
                val summaryResult = service.summarizeConfirmedPluginExecution(
                    conversationId = convId,
                    priorMessages = prior,
                    confirmation = pending,
                    outcome = outcome,
                    onPartialText = { accumulatedText, firstTokenMs ->
                        if (generationSeq.get() != myGenId) return@summarizeConfirmedPluginExecution
                        applyStreamingChunk(
                            conversationId = convId,
                            streamingMsgId = streamingMsgId,
                            accumulatedText = accumulatedText,
                            firstTokenMs = firstTokenMs
                        )
                    }
                )

                if (generationSeq.get() != myGenId) return@launch

                val assistantMsg = when (summaryResult) {
                    is LumaAiGenerationResult.Success -> LumaAiMessage(
                        id = streamingMsgId,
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

                val updatedLogs = if (summaryResult is LumaAiGenerationResult.Failure && summaryResult.diagnostic != null) {
                    withContext(Dispatchers.IO) {
                        diagnosticsStore.appendErrorRecord(summaryResult.diagnostic)
                    }
                } else {
                    _uiState.value.diagnosticLogs
                }

                _uiState.update { current ->
                    val mergedAudio = (current.playableExternalAudios + outcome.playableAudios)
                        .distinctBy { it.audioUrl }
                        .takeLast(10)
                    val updatedMessages = if (current.activeConversationId == convId) {
                        val withoutTransient = current.messages.filterNot { it.id == streamingMsgId }
                        withoutTransient + assistantMsg
                    } else current.messages
                    current.copy(
                        messages = updatedMessages,
                        isGenerating = false,
                        generationStatusLabel = "Luma está pensando",
                        playableExternalAudios = mergedAudio,
                        diagnosticLogs = updatedLogs,
                        lastResponseDurationMs = (summaryResult as? LumaAiGenerationResult.Success)?.elapsedMs
                            ?: current.lastResponseDurationMs,
                        lastFirstTokenMs = (summaryResult as? LumaAiGenerationResult.Success)?.firstTokenMs
                            ?: current.lastFirstTokenMs
                    )
                }
            } catch (_: CancellationException) {
                if (generationSeq.get() == myGenId) {
                    _uiState.update { current ->
                        current.copy(
                            messages = current.messages.filterNot { it.id == streamingMsgId && it.text.isBlank() }
                                .map { if (it.id == streamingMsgId) it.copy(isStreaming = false) else it },
                            isGenerating = false,
                            generationStatusLabel = "Luma está pensando"
                        )
                    }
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
        generationId: Long,
        conversationId: String,
        priorMessages: List<LumaAiMessage>,
        prompt: String,
        attachment: LumaAiAttachment? = null
    ) {
        val streamingMsgId = "stream_${UUID.randomUUID()}"
        activeGenerationJob?.cancel()
        activeGenerationJob = scope.launch {
            try {
                val result = service.sendMessage(
                    conversationId = conversationId,
                    priorMessages = priorMessages,
                    userText = prompt,
                    attachment = attachment,
                    imageSpecialistEnabled = _uiState.value.imageSpecialistEnabled,
                    onStatusUpdate = { statusLabel ->
                        if (generationSeq.get() != generationId) return@sendMessage
                        _uiState.update {
                            if (it.activeConversationId == conversationId && it.isGenerating) {
                                it.copy(generationStatusLabel = statusLabel)
                            } else it
                        }
                    },
                    onPartialText = { accumulatedText, firstTokenMs ->
                        if (generationSeq.get() != generationId) return@sendMessage
                        applyStreamingChunk(
                            conversationId = conversationId,
                            streamingMsgId = streamingMsgId,
                            accumulatedText = accumulatedText,
                            firstTokenMs = firstTokenMs
                        )
                    }
                )

                if (generationSeq.get() != generationId) return@launch

                when (result) {
                    is LumaAiGenerationResult.Success -> {
                        lastFailedAttachment = null
                        val replyMessage = LumaAiMessage(
                            id = streamingMsgId,
                            conversationId = conversationId,
                            role = LumaAiRole.ASSISTANT,
                            text = result.replyText,
                            isStreaming = false,
                            modelId = result.modelId,
                            toolSummaries = result.toolSummaries,
                            generatedImagePath = result.generatedImagePath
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
                            val updatedMessages = if (current.activeConversationId == conversationId) {
                                val withoutTransient = current.messages.filterNot { it.id == streamingMsgId }
                                withoutTransient + replyMessage
                            } else current.messages

                            current.copy(
                                messages = updatedMessages,
                                isGenerating = false,
                                generationStatusLabel = "Luma está pensando",
                                isFirebaseConfigured = true,
                                errorMessage = null,
                                lastFailedPrompt = null,
                                lastResponseDurationMs = result.elapsedMs,
                                lastFirstTokenMs = result.firstTokenMs ?: current.lastFirstTokenMs,
                                pendingTrackDeletion = result.pendingTrackDeletion ?: current.pendingTrackDeletion,
                                pendingPluginConfirmation = result.pendingPluginConfirmation ?: current.pendingPluginConfirmation,
                                playableExternalAudios = mergedAudios
                            )
                        }
                    }

                    is LumaAiGenerationResult.Failure -> {
                        lastFailedAttachment = attachment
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
                        val persistedLogs = if (result.diagnostic != null) {
                            withContext(Dispatchers.IO) {
                                diagnosticsStore.appendErrorRecord(result.diagnostic)
                            }
                        } else {
                            _uiState.value.diagnosticLogs
                        }
                        _uiState.update { current ->
                            val updatedMessages = if (current.activeConversationId == conversationId) {
                                current.messages.filterNot { it.id == streamingMsgId } + errorBubble
                            } else current.messages
                            current.copy(
                                messages = updatedMessages,
                                isGenerating = false,
                                generationStatusLabel = "Luma está pensando",
                                isFirebaseConfigured = if (result.isConfigurationIssue) false else current.isFirebaseConfigured,
                                errorMessage = result.userMessage,
                                lastFailedPrompt = prompt,
                                diagnosticLogs = persistedLogs,
                                liveAppCheckStatus = result.diagnostic?.appCheckStatus ?: current.liveAppCheckStatus
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                if (generationSeq.get() == generationId) {
                    _uiState.update { current ->
                        current.copy(
                            messages = current.messages
                                .filterNot { it.id == streamingMsgId && it.text.isBlank() }
                                .map { if (it.id == streamingMsgId) it.copy(isStreaming = false) else it },
                            isGenerating = false,
                            generationStatusLabel = "Luma está pensando"
                        )
                    }
                }
            }
        }
    }

    private fun applyStreamingChunk(
        conversationId: String,
        streamingMsgId: String,
        accumulatedText: String,
        firstTokenMs: Long?
    ) {
        if (accumulatedText.isEmpty()) return
        _uiState.update { current ->
            if (current.activeConversationId != conversationId || !current.isGenerating) {
                return@update current
            }
            val existingIdx = current.messages.indexOfFirst { it.id == streamingMsgId }
            val updatedList = if (existingIdx >= 0) {
                current.messages.toMutableList().apply {
                    this[existingIdx] = this[existingIdx].copy(
                        text = accumulatedText,
                        isStreaming = true
                    )
                }
            } else {
                current.messages + LumaAiMessage(
                    id = streamingMsgId,
                    conversationId = conversationId,
                    role = LumaAiRole.ASSISTANT,
                    text = accumulatedText,
                    isStreaming = true,
                    modelId = service.modelId
                )
            }
            current.copy(
                messages = updatedList,
                lastFirstTokenMs = firstTokenMs ?: current.lastFirstTokenMs
            )
        }
    }

    private fun cancelActiveGenerationInternal() {
        generationSeq.incrementAndGet()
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
            orderIndex = orderIndex,
            attachmentPath = msg.attachmentPath,
            attachmentMimeType = msg.attachmentMimeType,
            generatedImagePath = msg.generatedImagePath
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
            toolSummaries = summaries,
            attachmentPath = entity.attachmentPath,
            attachmentMimeType = entity.attachmentMimeType,
            generatedImagePath = entity.generatedImagePath
        )
    }
}


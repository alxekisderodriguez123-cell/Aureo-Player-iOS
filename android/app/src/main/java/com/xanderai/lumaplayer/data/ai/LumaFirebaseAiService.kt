package com.xanderai.lumaplayer.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.Chat
import com.google.firebase.ai.FirebaseAI
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.UnsupportedUserLocationException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import com.xanderai.lumaplayer.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

sealed interface LumaAiGenerationResult {
    data class Success(
        val replyText: String,
        val modelId: String,
        val elapsedMs: Long,
        val firstTokenMs: Long? = null,
        val toolSummaries: List<String> = emptyList(),
        val pendingTrackDeletion: PendingTrackDeletionConfirmation? = null,
        val pendingPluginConfirmation: PendingPluginActionConfirmation? = null,
        val playableAudios: List<LumaPlayableExternalAudio> = emptyList(),
        val generatedImagePath: String? = null
    ) : LumaAiGenerationResult

    data class Failure(
        val userMessage: String,
        val isConfigurationIssue: Boolean = false,
        val diagnostic: LumaAiDiagnosticRecord? = null
    ) : LumaAiGenerationResult
}

class LumaFirebaseAiService(
    private val context: Context,
    private val toolExecutor: LumaNativeToolExecutor? = null,
    initialModelId: String = LumaAiConstants.DEFAULT_MODEL_ID
) {
    private data class CachedChatSession(
        val modelKey: String,
        val syncedRelevantCount: Int,
        val chat: Chat
    )

    private companion object {
        const val TAG = "LumaAI"
        const val STREAM_REQUEST_TIMEOUT_MS = 120_000L
        const val IMAGE_GENERATION_TIMEOUT_MS = 90_000L
        const val CONNECTION_TEST_TIMEOUT_MS = 30_000L
        const val APP_CHECK_PROBE_TIMEOUT_MS = 4_000L
        const val MAX_TOOL_ROUNDS = 8
        const val MAX_HISTORY_MESSAGES = 24
        const val MAX_INLINE_ATTACHMENT_BYTES = 8 * 1024 * 1024L
        val CONFIGURED_THINKING_LEVEL = ThinkingLevel.LOW

        fun thinkingLevelLabel(level: ThinkingLevel): String = when (level) {
            ThinkingLevel.MINIMAL -> "MINIMAL"
            ThinkingLevel.LOW -> "LOW"
            ThinkingLevel.MEDIUM -> "MEDIUM"
            ThinkingLevel.HIGH -> "HIGH"
            else -> level.toString()
        }

        val HTTP_CODE_PRIMARY_REGEX = Regex(
            """(?:HTTP(?:/\d(?:\.\d)?)?\s+|status(?:\s*code)?[:=\s]+|"code"\s*:\s*|code[:=\s]+)([45]\d\d)\b""",
            RegexOption.IGNORE_CASE
        )
        val HTTP_CODE_BRACKET_REGEX = Regex("""[\[(]([45]\d\d)[\])]""")
        val HTTP_CODE_SEMANTIC_REGEX = Regex(
            """\b(400|401|403|404|408|429|500|502|503|504)\b(?:\s*(?:bad request|unauthorized|forbidden|not found|too many|internal|unavailable|timeout|error|rejected))?""",
            RegexOption.IGNORE_CASE
        )

        val TOOL_INTENT_KEYWORDS = listOf(
            "cancion", "canción", "canciones", "pista", "pistas", "música", "musica",
            "álbum", "album", "artista", "artistas", "biblioteca", "reproduc",
            "pon ", "ponme", "toca ", "suena", "sonando", "pausa", "pausar",
            "reanuda", "reanudar", "siguiente", "anterior", "cola", "playlist",
            "playlists", "lista", "favorit", "duplicad", "borra", "borrar",
            "elimina", "eliminar", "estadístic", "estadistic", "permiso", "plugin",
            "plugins", "ace", "crea ", "crear", "genera", "generar", "compon",
            "letra", "track", "play", "pause", "skip", "queue", "song", "songs",
            "library", "video", "vídeo", "cuántas", "cuantas", "qué tengo",
            "que tengo", "busca", "buscar", "encuentra", "muestra", "dime qué",
            "dime que", "escuchar", "abre ",
            "imagen", "imágenes", "imagenes", "ilustraci", "portada", "carátula",
            "caratula", "dibuja", "dibujar", "diseña", "disena", "cover", "logo",
            "fondo", "arte"
        )
    }

    @Volatile
    var modelId: String = LumaAiModelCatalog.resolveSelectablePrimary(initialModelId).id
        private set

    init {
        toolExecutor?.specialistImageGenerator = { prompt, styleNotes ->
            generateSpecialistImage(prompt, styleNotes)
        }
    }

    private val initLock = Any()
    private val modelCacheLock = Any()
    private val requestMutex = Mutex()
    private val chatSessions = ConcurrentHashMap<String, CachedChatSession>()

    @Volatile
    private var firebaseApp: FirebaseApp? = null

    @Volatile
    private var firebaseAi: FirebaseAI? = null

    @Volatile
    private var appCheckInstalled = false

    @Volatile
    private var appCheckInstallError: String? = null

    @Volatile
    private var cachedLiteModel: GenerativeModel? = null

    @Volatile
    private var cachedToolModelEntry: Pair<String, GenerativeModel>? = null

    @Volatile
    private var cachedDiagnosticModel: GenerativeModel? = null

    fun ensureInitialized(): Boolean {
        synchronized(initLock) {
            val app = try {
                FirebaseApp.getApps(context).firstOrNull()
                    ?: FirebaseApp.initializeApp(context)
            } catch (t: Throwable) {
                Log.e(
                    TAG,
                    "FirebaseApp initialization failed: ${t::class.java.name}: ${LumaDiagnosticSanitizer.sanitize(t.message)}",
                    t
                )
                null
            } ?: return false

            firebaseApp = app

            if (!appCheckInstalled) {
                try {
                    LumaAppCheckInstaller.install(app)
                    appCheckInstalled = true
                    appCheckInstallError = null
                    Log.i(
                        TAG,
                        "App Check provider installed (provider=${LumaAppCheckInstaller.providerName}, buildType=${BuildConfig.BUILD_TYPE})"
                    )
                } catch (t: Throwable) {
                    val sanitized = "${t::class.java.simpleName}: ${LumaDiagnosticSanitizer.sanitize(t.message)}"
                    appCheckInstallError = sanitized
                    Log.e(TAG, "App Check provider installation failed: $sanitized", t)
                }
            }

            if (firebaseAi == null) {
                firebaseAi = runCatching {
                    Firebase.ai(app = app, backend = GenerativeBackend.googleAI())
                }.getOrNull()
            }
            return firebaseAi != null
        }
    }

    fun currentModelSpec(): LumaAiModelSpec = LumaAiModelCatalog.resolveSelectablePrimary(modelId)

    fun setPrimaryModel(candidateModelId: String): LumaAiModelSpec {
        val resolved = LumaAiModelCatalog.resolveSelectablePrimary(candidateModelId)
        if (resolved.id != modelId) {
            modelId = resolved.id
            clearAllCachedSessions()
            Log.i(TAG, "Primary Luma AI model switched to ${resolved.id}")
        }
        return resolved
    }

    fun invalidateConversationSession(conversationId: String) {
        if (conversationId.isNotBlank()) {
            chatSessions.remove(conversationId)
        }
    }

    fun clearAllCachedSessions() {
        chatSessions.clear()
        synchronized(modelCacheLock) {
            cachedToolModelEntry = null
            cachedLiteModel = null
            cachedDiagnosticModel = null
        }
    }

    suspend fun probeAppCheckStatus(): String {
        if (!ensureInitialized()) {
            return "NO_FIREBASE_APP"
        }
        return probeAppCheckStatusSafely()
    }

    /**
     * Prueba de conexión independiente de herramientas nativas y plugins MCP/REST.
     * Verifica inicialización, obtención del token App Check y comunicación real por streaming
     * con Firebase AI Logic.
     */
    suspend fun testConnection(): LumaAiDiagnosticRecord {
        if (!ensureInitialized()) {
            return LumaAiDiagnosticRecord(
                operation = "CONNECTION_TEST",
                succeeded = false,
                modelId = modelId,
                thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                buildType = BuildConfig.BUILD_TYPE,
                appCheckProvider = LumaAppCheckInstaller.providerName,
                appCheckStatus = appCheckInstallError?.let { "INSTALL_FAILED($it)" } ?: "NO_FIREBASE_APP",
                exceptionType = "FirebaseNotInitialized",
                exceptionMessage = "FirebaseApp o google-services.json no está disponible en esta compilación.",
                elapsedMs = 0L,
                summaryNote = "No se pudo inicializar Firebase AI Logic."
            )
        }

        return requestMutex.withLock {
            withContext(Dispatchers.IO) {
                val startedAtMs = SystemClock.elapsedRealtime()
                val appCheckStatus = probeAppCheckStatusSafely()
                var firstTokenMs: Long? = null
                try {
                    coroutineContext.ensureActive()
                    val model = getOrBuildDiagnosticModel()
                        ?: return@withContext LumaAiDiagnosticRecord(
                            operation = "CONNECTION_TEST",
                            succeeded = false,
                            modelId = modelId,
                            thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                            buildType = BuildConfig.BUILD_TYPE,
                            appCheckProvider = LumaAppCheckInstaller.providerName,
                            appCheckStatus = appCheckStatus,
                            exceptionType = "ModelInitializationError",
                            exceptionMessage = "No se pudo instanciar GenerativeModel con GenerativeBackend.googleAI().",
                            elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                        )

                    val replyBuffer = StringBuilder()
                    model.generateContentStream("Responde únicamente con: OK").collect { chunk ->
                        coroutineContext.ensureActive()
                        val piece = chunk.text
                        if (!piece.isNullOrEmpty()) {
                            if (firstTokenMs == null) {
                                firstTokenMs = SystemClock.elapsedRealtime() - startedAtMs
                            }
                            replyBuffer.append(piece)
                        }
                    }

                    val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                    val text = replyBuffer.toString().trim()
                    if (text.isEmpty()) {
                        LumaAiDiagnosticRecord(
                            operation = "CONNECTION_TEST",
                            succeeded = false,
                            modelId = modelId,
                            thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                            buildType = BuildConfig.BUILD_TYPE,
                            appCheckProvider = LumaAppCheckInstaller.providerName,
                            appCheckStatus = appCheckStatus,
                            exceptionType = "EmptyResponse",
                            exceptionMessage = "El modelo respondió sin texto durante la prueba.",
                            elapsedMs = elapsedMs,
                            firstTokenMs = firstTokenMs
                        )
                    } else {
                        LumaAiDiagnosticRecord(
                            operation = "CONNECTION_TEST",
                            succeeded = true,
                            modelId = modelId,
                            thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                            buildType = BuildConfig.BUILD_TYPE,
                            appCheckProvider = LumaAppCheckInstaller.providerName,
                            appCheckStatus = appCheckStatus,
                            elapsedMs = elapsedMs,
                            firstTokenMs = firstTokenMs,
                            summaryNote = "Conexión verificada (streaming activo, respuesta: «${text.take(40)}»)."
                        )
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    val failure = handleFailure(
                        operation = "CONNECTION_TEST",
                        throwable = t,
                        startedAtMs = startedAtMs,
                        firstTokenMs = firstTokenMs,
                        userMessage = classifyUserFailureMessage(t),
                        isConfigurationIssue = isLikelyConfigurationError(t),
                        preProbedAppCheckStatus = appCheckStatus
                    )
                    failure.diagnostic ?: LumaAiDiagnosticRecord(
                        operation = "CONNECTION_TEST",
                        succeeded = false,
                        modelId = modelId,
                        thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                        buildType = BuildConfig.BUILD_TYPE,
                        appCheckProvider = LumaAppCheckInstaller.providerName,
                        appCheckStatus = appCheckStatus,
                        exceptionType = t::class.java.name,
                        exceptionMessage = LumaDiagnosticSanitizer.sanitize(t.message),
                        elapsedMs = SystemClock.elapsedRealtime() - startedAtMs,
                        firstTokenMs = firstTokenMs
                    )
                }
            }
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        priorMessages: List<LumaAiMessage>,
        userText: String,
        attachment: LumaAiAttachment? = null,
        imageSpecialistEnabled: Boolean = true,
        onStatusUpdate: (String) -> Unit = {},
        onPartialText: (accumulatedText: String, firstTokenMs: Long?) -> Unit = { _, _ -> }
    ): LumaAiGenerationResult {
        val rawPrompt = userText.trim()
        if (rawPrompt.isEmpty() && attachment == null) {
            return LumaAiGenerationResult.Failure("Escribe un mensaje o adjunta un archivo para enviarlo a Luma AI.")
        }
        val cleanPrompt = rawPrompt.ifEmpty {
            when (attachment?.kind) {
                LumaAiAttachmentKind.IMAGE -> "Analiza esta imagen y dime qué ves o cómo se relaciona con Luma Player."
                LumaAiAttachmentKind.AUDIO -> "Escucha este audio y descríbeme su estilo, ritmo, tono o contenido."
                LumaAiAttachmentKind.VIDEO -> "Analiza este vídeo y dime qué contiene."
                null -> ""
            }
        }

        val activeSpec = currentModelSpec()
        if (attachment != null) {
            val modalitySupported = when (attachment.kind) {
                LumaAiAttachmentKind.IMAGE -> activeSpec.supportsImageInput
                LumaAiAttachmentKind.AUDIO -> activeSpec.supportsAudioInput
                LumaAiAttachmentKind.VIDEO -> activeSpec.supportsVideoInput
            }
            if (!modalitySupported) {
                return LumaAiGenerationResult.Failure(
                    userMessage = "El modelo ${activeSpec.displayName} no admite entradas de tipo ${attachment.kind.label}. Cambia a un modelo multimodal en el selector."
                )
            }
        }

        if (!ensureInitialized()) {
            val diag = LumaAiDiagnosticRecord(
                operation = "CHAT_STREAM",
                succeeded = false,
                modelId = activeSpec.id,
                thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                buildType = BuildConfig.BUILD_TYPE,
                appCheckProvider = LumaAppCheckInstaller.providerName,
                appCheckStatus = appCheckInstallError?.let { "INSTALL_FAILED($it)" } ?: "NO_FIREBASE_APP",
                exceptionType = "FirebaseNotInitialized",
                exceptionMessage = "FirebaseApp o google-services.json no disponible.",
                elapsedMs = 0L
            )
            return LumaAiGenerationResult.Failure(
                userMessage = "Firebase AI Logic aún no está configurado en esta compilación. " +
                    "Verifica google-services.json, Firebase AI Logic y App Check para esta app.",
                isConfigurationIssue = true,
                diagnostic = diag
            )
        }

        return requestMutex.withLock {
            withContext(Dispatchers.IO) {
                val startedAtMs = SystemClock.elapsedRealtime()
                var firstTokenMs: Long? = null
                try {
                    coroutineContext.ensureActive()
                    onStatusUpdate(
                        if (attachment != null) "Analizando ${attachment.kind.label.lowercase()}"
                        else "Luma está pensando"
                    )

                    val attachmentBytes: ByteArray? = if (attachment != null) {
                        val file = File(attachment.localPath)
                        if (!file.exists() || !file.isFile) {
                            return@withContext LumaAiGenerationResult.Failure(
                                userMessage = "No se pudo leer el archivo adjunto «${attachment.displayName}»."
                            )
                        }
                        if (file.length() > MAX_INLINE_ATTACHMENT_BYTES) {
                            return@withContext LumaAiGenerationResult.Failure(
                                userMessage = "El archivo adjunto supera el límite de 8 MB para envío directo."
                            )
                        }
                        file.readBytes()
                    } else null

                    val snapshot = toolExecutor?.buildToolEnvironment(imageSpecialistEnabled = imageSpecialistEnabled)
                    val attachTools = shouldAttachToolsForPrompt(
                        prompt = cleanPrompt,
                        priorMessages = priorMessages,
                        snapshot = snapshot
                    )

                    val (modelKey, model) = if (attachTools && snapshot != null) {
                        "${activeSpec.id}:tools:${snapshot.signature}" to getOrBuildToolModel(activeSpec, snapshot)
                    } else {
                        "${activeSpec.id}:lite" to getOrBuildLiteModel(activeSpec)
                    }

                    if (model == null) {
                        return@withContext LumaAiGenerationResult.Failure(
                            userMessage = "No se pudo inicializar el modelo ${activeSpec.displayName} en Firebase AI Logic.",
                            isConfigurationIssue = true
                        )
                    }

                    val relevantHistory = filterRelevantHistory(priorMessages)
                    val chat = obtainChatSession(
                        conversationId = conversationId,
                        modelKey = modelKey,
                        model = model,
                        relevantHistory = relevantHistory
                    )

                    val accumulatedText = StringBuilder()
                    val toolSummaries = mutableListOf<String>()
                    val playableAudios = mutableListOf<LumaPlayableExternalAudio>()
                    var pendingDeletion: PendingTrackDeletionConfirmation? = null
                    var pendingPluginConfirm: PendingPluginActionConfirmation? = null
                    var generatedImagePath: String? = null

                    coroutineContext.ensureActive()
                    val initialStream = if (attachment != null && attachmentBytes != null) {
                        chat.sendMessageStream(
                            content(role = "user") {
                                part(InlineDataPart(attachmentBytes, attachment.mimeType))
                                text(cleanPrompt)
                            }
                        )
                    } else {
                        chat.sendMessageStream(cleanPrompt)
                    }

                    val initialCalls = collectStreamTurn(
                        flow = initialStream,
                        startedAtMs = startedAtMs,
                        accumulatedText = accumulatedText,
                        onFirstToken = { ttft -> firstTokenMs = ttft },
                        onPartialUpdate = { text -> onPartialText(text, firstTokenMs) }
                    )

                    var pendingCalls = initialCalls
                    var round = 0
                    while (pendingCalls.isNotEmpty() && toolExecutor != null && round < MAX_TOOL_ROUNDS) {
                        coroutineContext.ensureActive()
                        round++
                        val responseParts = mutableListOf<FunctionResponsePart>()

                        for (call in pendingCalls) {
                            coroutineContext.ensureActive()
                            onStatusUpdate(friendlyToolStatus(call.name, snapshot))
                            val outcome = toolExecutor.executeCall(
                                call = call,
                                conversationId = conversationId,
                                pluginToolRouting = snapshot?.pluginToolRouting.orEmpty()
                            )
                            responseParts += outcome.responsePart
                            outcome.summaryLabel?.let { toolSummaries += it }
                            if (outcome.pendingTrackDeletion != null) {
                                pendingDeletion = outcome.pendingTrackDeletion
                            }
                            if (outcome.pendingPluginConfirmation != null) {
                                pendingPluginConfirm = outcome.pendingPluginConfirmation
                            }
                            if (outcome.playableAudios.isNotEmpty()) {
                                playableAudios += outcome.playableAudios
                            }
                            if (!outcome.generatedImagePath.isNullOrBlank()) {
                                generatedImagePath = outcome.generatedImagePath
                            }
                        }

                        onStatusUpdate("Luma está redactando la respuesta")
                        coroutineContext.ensureActive()

                        if (accumulatedText.isNotEmpty() && !accumulatedText.endsWith("\n")) {
                            accumulatedText.append("\n\n")
                        }

                        pendingCalls = collectStreamTurn(
                            flow = chat.sendMessageStream(
                                content(role = "function") {
                                    responseParts.forEach { part(it) }
                                }
                            ),
                            startedAtMs = startedAtMs,
                            accumulatedText = accumulatedText,
                            onFirstToken = { ttft -> if (firstTokenMs == null) firstTokenMs = ttft },
                            onPartialUpdate = { text -> onPartialText(text, firstTokenMs) }
                        )
                    }

                    val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                    val reply = accumulatedText.toString().trim()
                    if (reply.isEmpty() && generatedImagePath == null) {
                        chatSessions.remove(conversationId)
                        val diagnostic = LumaAiDiagnosticRecord(
                            operation = "CHAT_STREAM",
                            succeeded = false,
                            modelId = activeSpec.id,
                            thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                            buildType = BuildConfig.BUILD_TYPE,
                            appCheckProvider = LumaAppCheckInstaller.providerName,
                            appCheckStatus = probeAppCheckStatusSafely(),
                            exceptionType = "EmptyResponse",
                            exceptionMessage = "Model returned empty text",
                            httpStatusCode = null,
                            rootCauseType = null,
                            rootCauseMessage = null,
                            elapsedMs = elapsedMs,
                            firstTokenMs = firstTokenMs
                        )
                        logDiagnostic(diagnostic, null)
                        LumaAiGenerationResult.Failure(
                            userMessage = "Luma AI recibió una respuesta vacía. Intenta reformular tu mensaje.",
                            diagnostic = diagnostic
                        )
                    } else {
                        val finalReply = reply.ifEmpty {
                            "Aquí tienes la imagen generada con Gemini Nano Banana 3."
                        }
                        chatSessions[conversationId] = CachedChatSession(
                            modelKey = modelKey,
                            syncedRelevantCount = relevantHistory.size + 2,
                            chat = chat
                        )
                        Log.i(
                            TAG,
                            "LumaAI stream success | model=${activeSpec.id} | tools=$attachTools | imageGen=${generatedImagePath != null} | firstTokenMs=${firstTokenMs ?: -1} | totalMs=$elapsedMs"
                        )
                        LumaAiGenerationResult.Success(
                            replyText = finalReply,
                            modelId = activeSpec.id,
                            elapsedMs = elapsedMs,
                            firstTokenMs = firstTokenMs,
                            toolSummaries = toolSummaries.distinct(),
                            pendingTrackDeletion = pendingDeletion,
                            pendingPluginConfirmation = pendingPluginConfirm,
                            playableAudios = playableAudios.distinctBy { it.audioUrl },
                            generatedImagePath = generatedImagePath
                        )
                    }
                } catch (c: CancellationException) {
                    chatSessions.remove(conversationId)
                    throw c
                } catch (t: Throwable) {
                    chatSessions.remove(conversationId)
                    handleFailure(
                        operation = "CHAT_STREAM",
                        throwable = t,
                        startedAtMs = startedAtMs,
                        firstTokenMs = firstTokenMs,
                        userMessage = classifyUserFailureMessage(t),
                        isConfigurationIssue = isLikelyConfigurationError(t)
                    )
                }
            }
        }
    }

    suspend fun summarizeConfirmedPluginExecution(
        conversationId: String,
        priorMessages: List<LumaAiMessage>,
        confirmation: PendingPluginActionConfirmation,
        outcome: SingleToolCallOutcome,
        onPartialText: (accumulatedText: String, firstTokenMs: Long?) -> Unit = { _, _ -> }
    ): LumaAiGenerationResult {
        if (!ensureInitialized()) {
            return LumaAiGenerationResult.Failure(
                userMessage = "Firebase AI Logic no está disponible para resumir la respuesta del plugin.",
                isConfigurationIssue = true
            )
        }
        return requestMutex.withLock {
            withContext(Dispatchers.IO) {
                val startedAtMs = SystemClock.elapsedRealtime()
                var firstTokenMs: Long? = null
                try {
                    val activeSpec = currentModelSpec()
                    val snapshot = toolExecutor?.buildToolEnvironment(imageSpecialistEnabled = true)
                    val model = if (snapshot != null) getOrBuildToolModel(activeSpec, snapshot) else getOrBuildLiteModel(activeSpec)
                    if (model == null) {
                        return@withContext LumaAiGenerationResult.Failure(
                            userMessage = "No se pudo inicializar Gemini para procesar la respuesta del plugin.",
                            isConfigurationIssue = true
                        )
                    }
                    val relevantHistory = filterRelevantHistory(priorMessages)
                    val chat = model.startChat(history = buildHistoryContents(relevantHistory))
                    val followPrompt = """
                        El usuario autorizó explícitamente ejecutar la acción '${confirmation.actionTitle}' del plugin ${confirmation.pluginName}.
                        Resultado JSON devuelto por el plugin:
                        ${outcome.responsePart.response}
                        Resume claramente en español lo ocurrido según este resultado real, sin inventar datos ni prometer capacidades que el plugin no devolvió.
                    """.trimIndent()

                    val accumulated = StringBuilder()
                    collectStreamTurn(
                        flow = chat.sendMessageStream(followPrompt),
                        startedAtMs = startedAtMs,
                        accumulatedText = accumulated,
                        onFirstToken = { ttft -> firstTokenMs = ttft },
                        onPartialUpdate = { text -> onPartialText(text, firstTokenMs) }
                    )

                    val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                    val text = accumulated.toString().trim().ifBlank {
                        "Acción ejecutada en ${confirmation.pluginName}."
                    }
                    chatSessions.remove(conversationId)
                    LumaAiGenerationResult.Success(
                        replyText = text,
                        modelId = activeSpec.id,
                        elapsedMs = elapsedMs,
                        firstTokenMs = firstTokenMs,
                        toolSummaries = listOfNotNull(outcome.summaryLabel),
                        playableAudios = outcome.playableAudios
                    )
                } catch (c: CancellationException) {
                    chatSessions.remove(conversationId)
                    throw c
                } catch (t: Throwable) {
                    chatSessions.remove(conversationId)
                    handleFailure(
                        operation = "PLUGIN_SUMMARY",
                        throwable = t,
                        startedAtMs = startedAtMs,
                        firstTokenMs = firstTokenMs,
                        userMessage = "El plugin respondió, pero Luma AI no pudo redactar el resumen: ${classifyUserFailureMessage(t)}",
                        isConfigurationIssue = isLikelyConfigurationError(t)
                    )
                }
            }
        }
    }

    private suspend fun generateSpecialistImage(
        prompt: String,
        styleNotes: String?
    ): LumaGeneratedImageResult {
        if (!ensureInitialized()) {
            return LumaGeneratedImageResult(
                errorMessage = "Firebase AI Logic no está inicializado en esta compilación."
            )
        }
        val ai = firebaseAi ?: return LumaGeneratedImageResult(
            errorMessage = "No se pudo acceder al cliente Firebase AI."
        )

        return withContext(Dispatchers.IO) {
            try {
                coroutineContext.ensureActive()
                val imageModel = ai.generativeModel(
                    modelName = LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.TEXT, ResponseModality.IMAGE)
                    },
                    requestOptions = RequestOptions(timeoutInMillis = IMAGE_GENERATION_TIMEOUT_MS)
                )
                val fullPrompt = if (styleNotes.isNullOrBlank()) {
                    prompt
                } else {
                    "$prompt\n\nEstilo y detalles visuales solicitados: $styleNotes"
                }

                val response = imageModel.generateContent(fullPrompt)
                val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()

                var bitmap: Bitmap? = null
                for (part in parts) {
                    when (part) {
                        is ImagePart -> {
                            bitmap = part.image
                            break
                        }
                        is InlineDataPart -> {
                            if (part.mimeType.startsWith("image/", ignoreCase = true) && part.inlineData.isNotEmpty()) {
                                bitmap = BitmapFactory.decodeByteArray(part.inlineData, 0, part.inlineData.size)
                                if (bitmap != null) break
                            }
                        }
                        else -> Unit
                    }
                }

                if (bitmap == null) {
                    val textReason = response.text?.trim()?.take(200)
                    return@withContext LumaGeneratedImageResult(
                        errorMessage = textReason?.ifBlank { null }
                            ?: "Gemini Nano Banana 3 no devolvió ninguna imagen para esta solicitud."
                    )
                }

                val outDir = File(context.cacheDir, "luma_ai_images").apply { mkdirs() }
                val outFile = File(outDir, "img_${UUID.randomUUID()}.png")
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
                }
                bitmap.recycle()

                LumaGeneratedImageResult(
                    localPath = outFile.absolutePath,
                    modelId = LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID,
                    caption = response.text?.trim()?.take(240)
                )
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                val chain = collectCauseChain(t)
                val httpCode = extractHttpStatusCode(chain)
                val joined = chain.joinToString(" | ") {
                    LumaDiagnosticSanitizer.sanitize(it.message).orEmpty()
                }.lowercase()
                val billingRelated = httpCode == 403 || httpCode == 429 ||
                    "billing" in joined || "quota" in joined || "permission_denied" in joined ||
                    t is QuotaExceededException
                val userMsg = when {
                    billingRelated ->
                        "El modelo especializado ${LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID} requiere facturación activa (plan Blaze) o cuota de imagen habilitada en el proyecto Firebase (HTTP ${httpCode ?: 403})."
                    else -> classifyUserFailureMessage(t)
                }
                Log.e(
                    TAG,
                    "Image specialist failure | model=${LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID} | http=${httpCode ?: "none"} | msg=${LumaDiagnosticSanitizer.sanitize(t.message)}",
                    t
                )
                LumaGeneratedImageResult(
                    errorMessage = userMsg,
                    billingRequired = billingRelated
                )
            }
        }
    }

    private suspend fun collectStreamTurn(
        flow: Flow<GenerateContentResponse>,
        startedAtMs: Long,
        accumulatedText: StringBuilder,
        onFirstToken: (Long) -> Unit,
        onPartialUpdate: (String) -> Unit
    ): List<FunctionCallPart> {
        val functionCalls = mutableListOf<FunctionCallPart>()
        var reportedFirst = false
        flow.collect { chunk ->
            coroutineContext.ensureActive()
            val piece = chunk.text
            if (!piece.isNullOrEmpty()) {
                if (!reportedFirst) {
                    reportedFirst = true
                    onFirstToken(SystemClock.elapsedRealtime() - startedAtMs)
                }
                accumulatedText.append(piece)
                onPartialUpdate(accumulatedText.toString())
            }
            if (chunk.functionCalls.isNotEmpty()) {
                functionCalls.addAll(chunk.functionCalls)
            }
        }
        return functionCalls
    }

    private fun obtainChatSession(
        conversationId: String,
        modelKey: String,
        model: GenerativeModel,
        relevantHistory: List<LumaAiMessage>
    ): Chat {
        val cached = chatSessions[conversationId]
        if (cached != null &&
            cached.modelKey == modelKey &&
            cached.syncedRelevantCount == relevantHistory.size
        ) {
            return cached.chat
        }
        return model.startChat(history = buildHistoryContents(relevantHistory))
    }

    private fun getOrBuildLiteModel(spec: LumaAiModelSpec): GenerativeModel? {
        cachedLiteModel?.let { return it }
        val ai = firebaseAi ?: return null
        return synchronized(modelCacheLock) {
            cachedLiteModel ?: ai.generativeModel(
                modelName = spec.id,
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = CONFIGURED_THINKING_LEVEL
                    }
                },
                systemInstruction = content {
                    text(buildLiteSystemInstruction(spec))
                },
                requestOptions = RequestOptions(timeoutInMillis = STREAM_REQUEST_TIMEOUT_MS)
            ).also { cachedLiteModel = it }
        }
    }

    private fun getOrBuildToolModel(
        spec: LumaAiModelSpec,
        snapshot: ToolEnvironmentSnapshot
    ): GenerativeModel? {
        val cacheKey = "${spec.id}:${snapshot.signature}"
        val current = cachedToolModelEntry
        if (current != null && current.first == cacheKey) {
            return current.second
        }
        val ai = firebaseAi ?: return null
        return synchronized(modelCacheLock) {
            val recheck = cachedToolModelEntry
            if (recheck != null && recheck.first == cacheKey) {
                recheck.second
            } else {
                ai.generativeModel(
                    modelName = spec.id,
                    generationConfig = generationConfig {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = CONFIGURED_THINKING_LEVEL
                        }
                    },
                    tools = snapshot.tools,
                    systemInstruction = content {
                        text(buildSystemInstruction(snapshot, spec))
                    },
                    requestOptions = RequestOptions(timeoutInMillis = STREAM_REQUEST_TIMEOUT_MS)
                ).also { cachedToolModelEntry = cacheKey to it }
            }
        }
    }

    private fun getOrBuildDiagnosticModel(): GenerativeModel? {
        cachedDiagnosticModel?.let { return it }
        val ai = firebaseAi ?: return null
        return synchronized(modelCacheLock) {
            cachedDiagnosticModel ?: ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = CONFIGURED_THINKING_LEVEL
                    }
                },
                systemInstruction = content {
                    text("Eres Luma AI de Luma Player. Responde brevemente para confirmar conectividad.")
                },
                requestOptions = RequestOptions(timeoutInMillis = CONNECTION_TEST_TIMEOUT_MS)
            ).also { cachedDiagnosticModel = it }
        }
    }

    private fun shouldAttachToolsForPrompt(
        prompt: String,
        priorMessages: List<LumaAiMessage>,
        snapshot: ToolEnvironmentSnapshot?
    ): Boolean {
        if (snapshot == null || toolExecutor == null) return false
        val normalized = prompt.trim().lowercase()
        if (TOOL_INTENT_KEYWORDS.any { normalized.contains(it) }) {
            return true
        }
        val lastAssistantUsedTools = priorMessages.lastOrNull {
            it.role == LumaAiRole.ASSISTANT && !it.isError && it.id != "luma_initial_greeting"
        }?.toolSummaries?.isNotEmpty() == true
        if (lastAssistantUsedTools && normalized.length <= 48) {
            return true
        }
        return false
    }

    private fun filterRelevantHistory(messages: List<LumaAiMessage>): List<LumaAiMessage> {
        return messages.filter { msg ->
            !msg.isError &&
                !msg.isStreaming &&
                !msg.id.startsWith("luma_initial_greeting") &&
                msg.text.isNotBlank()
        }.takeLast(MAX_HISTORY_MESSAGES)
    }

    private fun buildHistoryContents(relevant: List<LumaAiMessage>): List<Content> {
        val result = mutableListOf<Content>()
        for (msg in relevant) {
            val role = if (msg.role == LumaAiRole.USER) "user" else "model"
            if (result.isEmpty() && role == "model") continue
            val contentText = buildString {
                if (!msg.attachmentMimeType.isNullOrBlank()) {
                    append("[Archivo adjunto: ").append(msg.attachmentMimeType).append("]\n")
                }
                append(msg.text)
                if (!msg.generatedImagePath.isNullOrBlank()) {
                    append("\n[Se generó y mostró una imagen en este turno]")
                }
            }
            result += content(role = role) {
                text(contentText)
            }
        }
        return result
    }

    private fun friendlyToolStatus(toolName: String, snapshot: ToolEnvironmentSnapshot?): String {
        val pluginRoute = snapshot?.pluginToolRouting?.get(toolName)
        if (pluginRoute != null) {
            val pluginName = snapshot.connectedPlugins.find { it.pluginId == pluginRoute.first }?.displayName ?: "plugin"
            return "Consultando $pluginName"
        }
        return when {
            toolName == "creative_generate_image" -> "Generando imagen con Nano Banana 3"
            toolName.startsWith("library_") -> "Consultando tu biblioteca"
            toolName.startsWith("playback_") -> "Conectando con el reproductor"
            toolName.startsWith("playlist_") -> "Gestionando playlists"
            toolName.startsWith("favorites_") -> "Actualizando favoritas"
            else -> "Ejecutando herramienta"
        }
    }

    private suspend fun handleFailure(
        operation: String,
        throwable: Throwable,
        startedAtMs: Long,
        firstTokenMs: Long?,
        userMessage: String,
        isConfigurationIssue: Boolean = false,
        preProbedAppCheckStatus: String? = null
    ): LumaAiGenerationResult.Failure {
        val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
        val appCheckStatus = preProbedAppCheckStatus ?: probeAppCheckStatusSafely()
        val causeChain = collectCauseChain(throwable)
        val rootCause = causeChain.lastOrNull()?.takeIf { it !== throwable }
        val httpCode = extractHttpStatusCode(causeChain)

        val diagnostic = LumaAiDiagnosticRecord(
            operation = operation,
            succeeded = false,
            modelId = modelId,
            thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
            buildType = BuildConfig.BUILD_TYPE,
            appCheckProvider = LumaAppCheckInstaller.providerName,
            appCheckStatus = appCheckStatus,
            exceptionType = throwable::class.java.name,
            exceptionMessage = LumaDiagnosticSanitizer.sanitize(throwable.message),
            httpStatusCode = httpCode,
            rootCauseType = rootCause?.let { it::class.java.name },
            rootCauseMessage = LumaDiagnosticSanitizer.sanitize(rootCause?.message),
            elapsedMs = elapsedMs,
            firstTokenMs = firstTokenMs
        )
        logDiagnostic(diagnostic, throwable)

        return LumaAiGenerationResult.Failure(
            userMessage = userMessage,
            isConfigurationIssue = isConfigurationIssue,
            diagnostic = diagnostic
        )
    }

    private fun classifyUserFailureMessage(t: Throwable): String {
        return when (t) {
            is PromptBlockedException ->
                "Tu mensaje fue bloqueado por las políticas de seguridad. Prueba con otra redacción."
            is ContentBlockedException ->
                "La respuesta fue bloqueada por los filtros de seguridad del modelo."
            is ResponseStoppedException ->
                "La generación se detuvo antes de completarse. Inténtalo de nuevo."
            is QuotaExceededException ->
                "Se alcanzó el límite o cuota de solicitudes de Firebase AI Logic. Intenta más tarde."
            is RequestTimeoutException ->
                "La solicitud tardó demasiado en responder. Verifica tu conexión e inténtalo otra vez."
            is ServiceDisabledException ->
                "La API de Firebase AI Logic no está habilitada en el proyecto Firebase."
            is APINotConfiguredException ->
                "Firebase AI Logic o App Check no están configurados correctamente en Firebase Console."
            is InvalidAPIKeyException ->
                "La configuración o clave de Firebase en google-services.json no es válida o tiene restricciones."
            is UnsupportedUserLocationException ->
                "Este servicio de Gemini no está disponible en tu región actual."
            is ServerException -> classifyNon200Message(t, defaultServerMsg = true)
            is UnknownException -> classifyNon200Message(t, defaultServerMsg = false)
            is FirebaseAIException -> classifyNon200Message(t, defaultServerMsg = false)
            is UnknownHostException ->
                "Sin conexión a internet. Conéctate para conversar con Luma AI."
            is SocketTimeoutException ->
                "Tiempo de espera agotado al conectar con el servidor de IA. Inténtalo de nuevo."
            is IOException ->
                "Error de red al conectar con Firebase AI Logic. Comprueba tu conexión e inténtalo otra vez."
            else ->
                "Ocurrió un error inesperado al consultar Luma AI. Revisa el diagnóstico para ver el detalle técnico."
        }
    }

    private fun classifyNon200Message(throwable: Throwable, defaultServerMsg: Boolean): String {
        val chain = collectCauseChain(throwable)
        val httpCode = extractHttpStatusCode(chain)
        val joined = chain.joinToString(" | ") {
            "${it::class.java.simpleName}: ${LumaDiagnosticSanitizer.sanitize(it.message).orEmpty()}"
        }.lowercase()

        return when {
            "unknownhost" in joined || "unable to resolve host" in joined ->
                "Sin conexión a internet para contactar con Luma AI."
            "timeout" in joined || "timed out" in joined || "eofexception" in joined ->
                "La conexión con Luma AI tardó demasiado o se interrumpió antes de responder. Inténtalo de nuevo."
            httpCode == 401 || httpCode == 403 || "appcheck" in joined || "app check" in joined ||
                "attestation" in joined || "integrity" in joined || "permission_denied" in joined ->
                "Firebase AI Logic rechazó la solicitud (HTTP ${httpCode ?: 403}) por validación de App Check / Play Integrity o permisos del proyecto."
            httpCode == 400 || "invalid_argument" in joined || "invalid argument" in joined ->
                "La solicitud fue rechazada por parámetros inválidos de configuración o esquema (HTTP 400). Revisa Diagnóstico."
            httpCode == 404 || "not found" in joined ->
                "El modelo «$modelId» o el endpoint de Firebase AI Logic no está disponible en este proyecto (HTTP 404)."
            httpCode == 429 || "resource_exhausted" in joined || "quota" in joined ->
                "Se superó el límite de solicitudes o cuota de Gemini en el proyecto Firebase (HTTP 429)."
            httpCode != null && httpCode in 500..599 ->
                "El servicio de Gemini devolvió un error temporal del servidor (HTTP $httpCode). Inténtalo de nuevo."
            defaultServerMsg ->
                "Firebase AI Logic devolvió un error del servicio${httpCode?.let { " (HTTP $it)" } ?: ""}. Consulta Diagnóstico para ver el motivo exacto."
            else ->
                "No se pudo completar la consulta con Firebase AI Logic. Consulta Diagnóstico para ver el detalle técnico."
        }
    }

    private fun isLikelyConfigurationError(throwable: Throwable): Boolean {
        if (throwable is ServiceDisabledException ||
            throwable is APINotConfiguredException ||
            throwable is InvalidAPIKeyException
        ) {
            return true
        }
        val chain = collectCauseChain(throwable)
        val httpCode = extractHttpStatusCode(chain)
        if (httpCode in setOf(400, 401, 403, 404)) return true
        val joined = chain.joinToString(" ") {
            LumaDiagnosticSanitizer.sanitize(it.message).orEmpty()
        }.lowercase()
        return "appcheck" in joined ||
            "app check" in joined ||
            "attestation" in joined ||
            "integrity" in joined ||
            "api key" in joined ||
            "not found" in joined ||
            "permission_denied" in joined ||
            "invalid_argument" in joined
    }

    private suspend fun probeAppCheckStatusSafely(): String {
        val installErr = appCheckInstallError
        if (!appCheckInstalled) {
            return installErr?.let { "INSTALL_FAILED($it)" } ?: "NOT_INSTALLED"
        }
        val app = firebaseApp ?: return "NO_FIREBASE_APP"
        return try {
            val tokenResult = withTimeoutOrNull(APP_CHECK_PROBE_TIMEOUT_MS) {
                FirebaseAppCheck.getInstance(app).getAppCheckToken(false).await()
            }
            when {
                tokenResult == null -> "TOKEN_TIMEOUT(${APP_CHECK_PROBE_TIMEOUT_MS}ms)"
                tokenResult.token.isNotBlank() -> "TOKEN_OK"
                else -> "TOKEN_EMPTY"
            }
        } catch (t: Throwable) {
            "TOKEN_ERROR(${t::class.java.simpleName}: ${LumaDiagnosticSanitizer.sanitize(t.message)})"
        }
    }

    private fun collectCauseChain(throwable: Throwable): List<Throwable> {
        val list = mutableListOf<Throwable>()
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 10 && list.none { it === current }) {
            list.add(current)
            current = current.cause
            depth++
        }
        return list
    }

    private fun extractHttpStatusCode(chain: List<Throwable>): Int? {
        for (item in chain) {
            val reflected = extractHttpCodeViaReflection(item)
            if (reflected != null) return reflected

            val msg = LumaDiagnosticSanitizer.sanitize(item.message, maxLength = 1200).orEmpty()
            val primary = HTTP_CODE_PRIMARY_REGEX.find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (primary != null && primary in 400..599) return primary

            val bracket = HTTP_CODE_BRACKET_REGEX.find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (bracket != null && bracket in 400..599) return bracket

            val semantic = HTTP_CODE_SEMANTIC_REGEX.find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (semantic != null && semantic in 400..599) return semantic
        }
        return null
    }

    private fun extractHttpCodeViaReflection(item: Throwable): Int? {
        return runCatching {
            val cls = item::class.java
            for (methodName in listOf("getHttpStatusCode", "getStatusCode", "getCode")) {
                val method = cls.methods.firstOrNull {
                    it.name == methodName && it.parameterCount == 0
                }
                val value = method?.invoke(item) as? Int
                if (value != null && value in 100..599) return@runCatching value
            }
            val getResponse = cls.methods.firstOrNull {
                it.name == "getResponse" && it.parameterCount == 0
            }
            val response = getResponse?.invoke(item) ?: return@runCatching null
            val getStatus = response::class.java.methods.firstOrNull {
                it.name == "getStatus" && it.parameterCount == 0
            }
            val status = getStatus?.invoke(response) ?: return@runCatching null
            val getValue = status::class.java.methods.firstOrNull {
                it.name == "getValue" && it.parameterCount == 0
            }
            (getValue?.invoke(status) as? Int)?.takeIf { it in 100..599 }
        }.getOrNull()
    }

    private fun logDiagnostic(record: LumaAiDiagnosticRecord, throwable: Throwable?) {
        val summary = buildString {
            append("LumaAI failure | op=").append(record.operation)
            append(" | model=").append(record.modelId)
            append(" | thinking=").append(record.thinkingLevel)
            append(" | build=").append(record.buildType)
            append(" | elapsedMs=").append(record.elapsedMs)
            append(" | provider=").append(record.appCheckProvider)
            append(" | appCheck=").append(record.appCheckStatus)
            append(" | httpCode=").append(record.httpStatusCode ?: "none")
            append(" | exception=").append(record.exceptionType ?: "none")
            if (!record.exceptionMessage.isNullOrBlank()) {
                append(" (").append(record.exceptionMessage).append(")")
            }
            if (!record.rootCauseType.isNullOrBlank()) {
                append(" | rootCause=").append(record.rootCauseType)
                if (!record.rootCauseMessage.isNullOrBlank()) {
                    append(" (").append(record.rootCauseMessage).append(")")
                }
            }
        }
        if (throwable != null) {
            Log.e(TAG, summary, throwable)
        } else {
            Log.e(TAG, summary)
        }
    }

    private fun buildLiteSystemInstruction(spec: LumaAiModelSpec): String {
        return """
            Eres Luma, el asistente de inteligencia artificial integrado en Luma Player (Luma AI) para Android.
            Modelo principal activo: ${spec.displayName} (${spec.id}).
            Tu saludo inicial en este chat fue: "${LumaAiConstants.INITIAL_GREETING}"
            Responde en español natural, directo, claro y conciso (adapta el idioma si el usuario escribe en otro).
            Puedes ayudar con la biblioteca local, reproducción, playlists, favoritas, análisis de archivos multimedia adjuntos y plugins como ACE Music cuando el usuario lo pida.
            NUNCA afirmes haber reproducido, modificado, eliminado canciones o generado imágenes sin haberlo ejecutado mediante una herramienta real.
        """.trimIndent()
    }

    private fun buildSystemInstruction(
        snapshot: ToolEnvironmentSnapshot?,
        spec: LumaAiModelSpec
    ): String {
        val permAudio = if (snapshot?.audioPermissionGranted == true) "Concedido" else "NO concedido"
        val permVideo = if (snapshot?.videoPermissionGranted == true) "Concedido" else "NO concedido"
        val imgGenNote = if (snapshot?.imageSpecialistEnabled == true) {
            "ACTIVADO (herramienta 'creative_generate_image' respaldada por Gemini Nano Banana 3 / ${LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID})"
        } else {
            "DESACTIVADO por el usuario en el selector de modelos"
        }
        val activePluginLines = snapshot?.connectedPlugins.orEmpty().joinToString("\n") { p ->
            val toolList = p.discoveredTools.joinToString(", ") { it.name }.ifBlank { "sin herramientas descubiertas" }
            "- ${p.displayName} (${p.pluginId}, ${p.transport.label}): CONECTADO y ACTIVO. Herramientas: $toolList"
        }.ifBlank { "- Ningún plugin externo conectado y activo actualmente." }

        val inactivePluginLines = snapshot?.disconnectedPlugins.orEmpty().joinToString("\n") { p ->
            "- ${p.displayName} (${p.pluginId}): ${p.status.label}" +
                (if (!p.isConnected) " (el usuario puede conectarlo desde Plugins de Luma AI)" else " (conectado pero desactivado)")
        }.ifBlank { "- Todos los plugins disponibles están activos." }

        return """
            Eres Luma, el asistente de inteligencia artificial integrado en Luma Player (Luma AI), una aplicación nativa para Android en Kotlin y Jetpack Compose.
            Tu saludo inicial en este chat fue: "${LumaAiConstants.INITIAL_GREETING}"

            ARQUITECTURA MULTIMODELO ACTIVA:
            - Modelo principal (conversación + Function Calling + comprensión de imagen/audio/vídeo adjuntos): ${spec.displayName} (${spec.id}).
            - Motor especializado de generación de imágenes: $imgGenNote.
            - No confundas comprensión visual (analizar una imagen que el usuario adjunta) con generación de imágenes nuevas: tú analizas entradas adjuntas directamente, y para crear una imagen nueva debes invocar 'creative_generate_image' cuando esté activado.

            PERSONALIDAD Y ESTILO:
            - Responde siempre en español natural, amable, directo y claro (adapta el idioma solo si el usuario cambia de idioma).
            - Mantén el contexto propio de la conversación actual sin mezclarlo con otros chats.
            - No expongas nombres internos de funciones técnicas ni detalles internos de depuración al usuario, salvo títulos comprensibles de herramientas cuando ayude.

            ESTADO ACTUAL EN TIEMPO REAL DEL ENTORNO:
            - Permiso de audio en Android: $permAudio
            - Permiso de vídeo en Android: $permVideo
            - Canciones indexadas en biblioteca local: ${snapshot?.trackCount ?: 0}
            - Playlists locales: ${snapshot?.playlistCount ?: 0}
            - Plugins externos conectados y activos:
            $activePluginLines
            - Otros plugins registrados no activos:
            $inactivePluginLines

            CAPACIDADES REALES QUE SÍ PUEDES EJECUTAR MEDIANTE HERRAMIENTAS:
            1. Biblioteca local: listar, buscar canciones por título/artista/álbum, ver metadatos detallados, detectar duplicados y consultar estadísticas.
            2. Reproducción Media3: ver pista actual y cola, reproducir una canción local o añadirla a la cola, pausar, reanudar, avanzar o retroceder.
            3. Playlists y favoritas: listar playlists, crear playlists nuevas, añadir o quitar canciones, listar y marcar/desmarcar favoritas.
            4. Eliminación segura de archivos: si el usuario pide borrar una canción del dispositivo, usa 'library_request_delete_track'. NUNCA borres ni afirmes haber borrado el archivo; la app mostrará el diálogo nativo con carátula, título y artista para confirmación explícita y permiso del sistema Android.
            5. Generación de imágenes (arquitectura multimodelo): solo cuando el motor especializado esté ACTIVADO arriba y el usuario pida crear o diseñar una imagen o carátula, llama a 'creative_generate_image'. Si devuelve 'BILLING_REQUIRED', explica con claridad que Gemini Nano Banana 3 requiere facturación activa en Firebase; si está DESACTIVADO, indícale que puede activarlo en el selector de modelos de Luma AI.
            6. Plugins externos (MCP / REST) como ACE Music: solo puedes usarlos si aparecen como CONECTADO y ACTIVO arriba. Si ACE Music u otro plugin no está conectado y el usuario quiere generar música real con él, indícale claramente que puede conectarlo en el botón «Plugins» de la parte superior de Luma AI (usando su cuenta oficial mediante OAuth), mientras tanto puedes ayudarle con ideas creativas, letras o prompts.

            REGLAS CRÍTICAS DE VERACIDAD Y SEGURIDAD:
            - NUNCA digas que reprodujiste, pausaste, añadiste a una playlist, eliminaste una canción, generaste una imagen o generaste música si no invocaste la herramienta correspondiente y recibiste confirmación real en su resultado.
            - Si una herramienta devuelve 'PERMISSION_REQUIRED', explica amablemente qué permiso falta en Android.
            - Si una herramienta devuelve 'AWAITING_USER_CONFIRMATION' o 'AWAITING_USER_CREDIT_CONFIRMATION', informa que la confirmación está visible en pantalla esperando su aprobación explícita.
            - Si un plugin externo devuelve un error de plan, créditos o autorización (402/403/401), explícalo con transparencia al usuario sin inventar soluciones ni eludir restricciones del servicio.
        """.trimIndent()
    }
}

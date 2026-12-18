package com.xanderai.lumaplayer.data.ai

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.Chat
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.coroutines.coroutineContext

sealed interface LumaAiGenerationResult {
    data class Success(
        val replyText: String,
        val modelId: String,
        val toolSummaries: List<String> = emptyList(),
        val pendingTrackDeletion: PendingTrackDeletionConfirmation? = null,
        val pendingPluginConfirmation: PendingPluginActionConfirmation? = null,
        val playableAudios: List<LumaPlayableExternalAudio> = emptyList()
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
    val modelId: String = LumaAiConstants.DEFAULT_MODEL_ID
) {
    private companion object {
        const val TAG = "LumaAI"
        const val REQUEST_TIMEOUT_MS = 45_000L
        const val APP_CHECK_PROBE_TIMEOUT_MS = 4_000L
        const val MAX_TOOL_ROUNDS = 8
        val CONFIGURED_THINKING_LEVEL = ThinkingLevel.LOW

        fun thinkingLevelLabel(level: ThinkingLevel): String = when (level) {
            ThinkingLevel.MINIMAL -> "MINIMAL"
            ThinkingLevel.LOW -> "LOW"
            ThinkingLevel.MEDIUM -> "MEDIUM"
            ThinkingLevel.HIGH -> "HIGH"
            else -> "ORDINAL_${level.ordinal}"
        }

        val SECRET_KEY_REGEX = Regex("""AIza[0-9A-Za-z_-]{16,}""")
        val BEARER_REGEX = Regex("""Bearer\s+[A-Za-z0-9._-]+""", RegexOption.IGNORE_CASE)
        val QUERY_KEY_REGEX = Regex("""([?&]key=)[^&\s]+""", RegexOption.IGNORE_CASE)
        val HTTP_CODE_REGEX = Regex("""(?:HTTP(?:/\d(?:\.\d)?)?\s+|status(?:\s*code)?[:=\s]+)(4\d\d|5\d\d)\b""", RegexOption.IGNORE_CASE)
    }

    private val initLock = Any()
    private val requestMutex = Mutex()

    @Volatile
    private var firebaseApp: FirebaseApp? = null

    @Volatile
    private var appCheckInstalled = false

    @Volatile
    private var appCheckInstallError: String? = null

    fun ensureInitialized(): Boolean {
        synchronized(initLock) {
            val app = try {
                FirebaseApp.getApps(context).firstOrNull()
                    ?: FirebaseApp.initializeApp(context)
            } catch (t: Throwable) {
                Log.e(TAG, "FirebaseApp initialization failed: ${t::class.java.name}: ${sanitizeMessage(t.message)}", t)
                null
            } ?: return false

            firebaseApp = app

            if (!appCheckInstalled) {
                try {
                    LumaAppCheckInstaller.install(app)
                    appCheckInstalled = true
                    appCheckInstallError = null
                    Log.i(TAG, "App Check provider installed (buildType=${BuildConfig.BUILD_TYPE})")
                } catch (t: Throwable) {
                    val sanitized = "${t::class.java.simpleName}: ${sanitizeMessage(t.message)}"
                    appCheckInstallError = sanitized
                    Log.e(TAG, "App Check provider installation failed: $sanitized", t)
                }
            }
            return true
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        priorMessages: List<LumaAiMessage>,
        userText: String,
        onStatusUpdate: (String) -> Unit = {}
    ): LumaAiGenerationResult {
        val cleanPrompt = userText.trim()
        if (cleanPrompt.isEmpty()) {
            return LumaAiGenerationResult.Failure("Escribe un mensaje para enviarlo a Luma AI.")
        }

        if (!ensureInitialized()) {
            return LumaAiGenerationResult.Failure(
                userMessage = "Firebase AI Logic aún no está configurado en esta compilación. " +
                    "Verifica google-services.json, Firebase AI Logic y App Check para esta app.",
                isConfigurationIssue = true
            )
        }

        return requestMutex.withLock {
            withContext(Dispatchers.IO) {
                val startedAtMs = SystemClock.elapsedRealtime()
                try {
                    coroutineContext.ensureActive()
                    onStatusUpdate("Luma está pensando")

                    val snapshot = toolExecutor?.buildToolEnvironment()
                    val model = buildConfiguredModel(snapshot)
                        ?: return@withContext LumaAiGenerationResult.Failure(
                            userMessage = "No se pudo inicializar el modelo de Gemini en Firebase AI Logic.",
                            isConfigurationIssue = true
                        )

                    val sdkHistory = buildHistoryContents(priorMessages)
                    val chat: Chat = model.startChat(history = sdkHistory)

                    coroutineContext.ensureActive()
                    var response = chat.sendMessage(cleanPrompt)

                    val toolSummaries = mutableListOf<String>()
                    val playableAudios = mutableListOf<LumaPlayableExternalAudio>()
                    var pendingDeletion: PendingTrackDeletionConfirmation? = null
                    var pendingPluginConfirm: PendingPluginActionConfirmation? = null

                    var round = 0
                    while (response.functionCalls.isNotEmpty() && toolExecutor != null && round < MAX_TOOL_ROUNDS) {
                        coroutineContext.ensureActive()
                        round++
                        val calls = response.functionCalls
                        val responseParts = mutableListOf<com.google.firebase.ai.type.FunctionResponsePart>()

                        for (call in calls) {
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
                        }

                        onStatusUpdate("Luma está redactando la respuesta")
                        coroutineContext.ensureActive()
                        response = chat.sendMessage(
                            content(role = "function") {
                                responseParts.forEach { part(it) }
                            }
                        )
                    }

                    val reply = response.text?.trim().orEmpty()
                    if (reply.isEmpty()) {
                        val elapsed = SystemClock.elapsedRealtime() - startedAtMs
                        val diagnostic = LumaAiDiagnosticRecord(
                            modelId = modelId,
                            thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
                            buildType = BuildConfig.BUILD_TYPE,
                            appCheckStatus = if (appCheckInstalled) "INSTALLED" else (appCheckInstallError ?: "NOT_INSTALLED"),
                            exceptionType = "EmptyResponse",
                            exceptionMessage = "Model returned empty text",
                            httpStatusCode = null,
                            rootCauseType = null,
                            rootCauseMessage = null,
                            elapsedMs = elapsed
                        )
                        logDiagnostic(diagnostic, null)
                        LumaAiGenerationResult.Failure(
                            userMessage = "Luma AI recibió una respuesta vacía. Intenta reformular tu mensaje.",
                            diagnostic = diagnostic
                        )
                    } else {
                        LumaAiGenerationResult.Success(
                            replyText = reply,
                            modelId = modelId,
                            toolSummaries = toolSummaries.distinct(),
                            pendingTrackDeletion = pendingDeletion,
                            pendingPluginConfirmation = pendingPluginConfirm,
                            playableAudios = playableAudios.distinctBy { it.audioUrl }
                        )
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: PromptBlockedException) {
                    handleFailure(e, startedAtMs, "Tu mensaje fue bloqueado por las políticas de seguridad. Prueba con otra redacción.")
                } catch (e: ContentBlockedException) {
                    handleFailure(e, startedAtMs, "La respuesta fue bloqueada por los filtros de seguridad del modelo.")
                } catch (e: ResponseStoppedException) {
                    handleFailure(e, startedAtMs, "La generación se detuvo antes de completarse. Inténtalo de nuevo.")
                } catch (e: QuotaExceededException) {
                    handleFailure(e, startedAtMs, "Se alcanzó el límite temporal de solicitudes de Firebase AI Logic. Intenta más tarde.")
                } catch (e: RequestTimeoutException) {
                    handleFailure(e, startedAtMs, "La solicitud tardó demasiado en responder. Verifica tu conexión e inténtalo otra vez.")
                } catch (e: ServiceDisabledException) {
                    handleFailure(
                        e,
                        startedAtMs,
                        "La API de Firebase AI Logic no está habilitada en el proyecto Firebase.",
                        isConfigurationIssue = true
                    )
                } catch (e: APINotConfiguredException) {
                    handleFailure(
                        e,
                        startedAtMs,
                        "Firebase AI Logic o App Check no están configurados correctamente en Firebase Console.",
                        isConfigurationIssue = true
                    )
                } catch (e: InvalidAPIKeyException) {
                    handleFailure(
                        e,
                        startedAtMs,
                        "La configuración del proyecto Firebase en google-services.json no es válida.",
                        isConfigurationIssue = true
                    )
                } catch (e: UnsupportedUserLocationException) {
                    handleFailure(e, startedAtMs, "Este servicio de Gemini no está disponible en tu región actual.")
                } catch (e: ServerException) {
                    handleFailure(e, startedAtMs, "El servicio de Gemini devolvió un error temporal del servidor. Inténtalo de nuevo.")
                } catch (e: UnknownException) {
                    handleFailure(e, startedAtMs, inferFriendlyMessageForUnknown(e))
                } catch (e: FirebaseAIException) {
                    handleFailure(
                        e,
                        startedAtMs,
                        "No se pudo completar la consulta con Firebase AI Logic. Revisa tu conexión o la configuración de App Check."
                    )
                } catch (e: UnknownHostException) {
                    handleFailure(e, startedAtMs, "Sin conexión a internet. Conéctate para conversar con Luma AI.")
                } catch (e: SocketTimeoutException) {
                    handleFailure(e, startedAtMs, "Tiempo de espera agotado al conectar con el servidor de IA. Inténtalo de nuevo.")
                } catch (e: IOException) {
                    handleFailure(e, startedAtMs, "Error de red al conectar con Firebase AI Logic. Comprueba tu conexión e inténtalo otra vez.")
                } catch (e: Exception) {
                    handleFailure(e, startedAtMs, "Ocurrió un error al consultar Luma AI. Inténtalo de nuevo en unos momentos.")
                }
            }
        }
    }

    suspend fun summarizeConfirmedPluginExecution(
        priorMessages: List<LumaAiMessage>,
        confirmation: PendingPluginActionConfirmation,
        outcome: SingleToolCallOutcome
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
                try {
                    val snapshot = toolExecutor?.buildToolEnvironment()
                    val model = buildConfiguredModel(snapshot)
                        ?: return@withContext LumaAiGenerationResult.Failure(
                            userMessage = "No se pudo inicializar Gemini para procesar la respuesta del plugin.",
                            isConfigurationIssue = true
                        )
                    val chat = model.startChat(history = buildHistoryContents(priorMessages))
                    val followPrompt = """
                        El usuario autorizó explícitamente ejecutar la acción '${confirmation.actionTitle}' del plugin ${confirmation.pluginName}.
                        Resultado JSON devuelto por el plugin:
                        ${outcome.responsePart.response}
                        Resume claramente en español lo ocurrido según este resultado real, sin inventar datos ni prometer capacidades que el plugin no devolvió.
                    """.trimIndent()
                    val response = chat.sendMessage(followPrompt)
                    val text = response.text?.trim().orEmpty().ifBlank {
                        "Acción ejecutada en ${confirmation.pluginName}."
                    }
                    LumaAiGenerationResult.Success(
                        replyText = text,
                        modelId = modelId,
                        toolSummaries = listOfNotNull(outcome.summaryLabel),
                        playableAudios = outcome.playableAudios
                    )
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    handleFailure(e, startedAtMs, "El plugin respondió, pero Luma AI no pudo redactar el resumen.")
                }
            }
        }
    }

    private fun buildConfiguredModel(snapshot: ToolEnvironmentSnapshot?): GenerativeModel? {
        val app = firebaseApp ?: return null
        return Firebase.ai(
            app = app,
            backend = GenerativeBackend.googleAI()
        ).generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = CONFIGURED_THINKING_LEVEL
                }
            },
            tools = snapshot?.tools,
            systemInstruction = content {
                text(buildSystemInstruction(snapshot))
            },
            requestOptions = RequestOptions(timeoutInMillis = REQUEST_TIMEOUT_MS)
        )
    }

    private fun buildHistoryContents(messages: List<LumaAiMessage>): List<Content> {
        // Excluir el saludo inicial sintético y burbujas de error; mantener el contexto real del chat
        val relevant = messages.filter { msg ->
            !msg.isError && msg.id != "luma_initial_greeting" && msg.text.isNotBlank()
        }.takeLast(24)

        val result = mutableListOf<Content>()
        for (msg in relevant) {
            val role = if (msg.role == LumaAiRole.USER) "user" else "model"
            // Evitar que el historial empiece con turno de modelo si fuese huérfano
            if (result.isEmpty() && role == "model") continue
            result += content(role = role) {
                text(msg.text)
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
            toolName.startsWith("library_") -> "Consultando tu biblioteca"
            toolName.startsWith("playback_") -> "Conectando con el reproductor"
            toolName.startsWith("playlist_") -> "Gestionando playlists"
            toolName.startsWith("favorites_") -> "Actualizando favoritas"
            else -> "Ejecutando herramienta"
        }
    }

    private suspend fun handleFailure(
        throwable: Throwable,
        startedAtMs: Long,
        userMessage: String,
        isConfigurationIssue: Boolean = false
    ): LumaAiGenerationResult.Failure {
        val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
        val appCheckStatus = probeAppCheckStatusSafely()
        val causeChain = collectCauseChain(throwable)
        val rootCause = causeChain.lastOrNull()?.takeIf { it !== throwable }
        val httpCode = extractHttpStatusCode(causeChain)

        val diagnostic = LumaAiDiagnosticRecord(
            modelId = modelId,
            thinkingLevel = thinkingLevelLabel(CONFIGURED_THINKING_LEVEL),
            buildType = BuildConfig.BUILD_TYPE,
            appCheckStatus = appCheckStatus,
            exceptionType = throwable::class.java.name,
            exceptionMessage = sanitizeMessage(throwable.message),
            httpStatusCode = httpCode,
            rootCauseType = rootCause?.let { it::class.java.name },
            rootCauseMessage = sanitizeMessage(rootCause?.message),
            elapsedMs = elapsedMs
        )
        logDiagnostic(diagnostic, throwable)

        return LumaAiGenerationResult.Failure(
            userMessage = userMessage,
            isConfigurationIssue = isConfigurationIssue,
            diagnostic = diagnostic
        )
    }

    private suspend fun probeAppCheckStatusSafely(): String {
        val installErr = appCheckInstallError
        if (!appCheckInstalled) {
            return "INSTALL_FAILED($installErr)"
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
            "TOKEN_ERROR(${t::class.java.simpleName}: ${sanitizeMessage(t.message)})"
        }
    }

    private fun inferFriendlyMessageForUnknown(throwable: Throwable): String {
        val chain = collectCauseChain(throwable)
        val joined = chain.joinToString(" | ") {
            "${it::class.java.simpleName}: ${sanitizeMessage(it.message).orEmpty()}"
        }.lowercase()

        return when {
            "unknownhost" in joined || "unable to resolve host" in joined ->
                "Sin conexión a internet para contactar con Luma AI."
            "timeout" in joined || "timed out" in joined || "eofexception" in joined ->
                "La conexión con Luma AI tardó demasiado o se interrumpió antes de responder. Inténtalo de nuevo."
            "integrity" in joined || "appcheck" in joined || "app check" in joined ->
                "No se pudo validar la integridad de la app con Firebase App Check en esta versión."
            "403" in joined || "permission" in joined ->
                "Firebase AI Logic rechazó la solicitud por permisos o validación de App Check."
            "404" in joined || "not found" in joined ->
                "El modelo o servicio configurado en Firebase AI Logic no está disponible en este proyecto."
            else ->
                "No se pudo obtener respuesta de Luma AI por un error inesperado de conexión o del servicio. Inténtalo de nuevo."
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

            val msg = sanitizeMessage(item.message).orEmpty()
            val match = HTTP_CODE_REGEX.find(msg)
            val parsed = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (parsed != null && parsed in 400..599) return parsed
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
            append("LumaAI failure | model=").append(record.modelId)
            append(" | thinking=").append(record.thinkingLevel)
            append(" | build=").append(record.buildType)
            append(" | elapsedMs=").append(record.elapsedMs)
            append(" | appCheck=").append(record.appCheckStatus)
            append(" | httpCode=").append(record.httpStatusCode ?: "none")
            append(" | exception=").append(record.exceptionType)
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

    private fun sanitizeMessage(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw
            .replace(SECRET_KEY_REGEX, "[REDACTED_KEY]")
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(QUERY_KEY_REGEX, "$1[REDACTED]")
            .take(500)
    }

    private fun buildSystemInstruction(snapshot: ToolEnvironmentSnapshot?): String {
        val permAudio = if (snapshot?.audioPermissionGranted == true) "Concedido" else "NO concedido"
        val permVideo = if (snapshot?.videoPermissionGranted == true) "Concedido" else "NO concedido"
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
            5. Plugins externos (MCP / REST) como ACE Music: solo puedes usarlos si aparecen como CONECTADO y ACTIVO arriba. Si ACE Music u otro plugin no está conectado y el usuario quiere generar música real con él, indícale claramente que puede conectarlo en el botón «Plugins» de la parte superior de Luma AI (usando su cuenta oficial mediante OAuth), mientras tanto puedes ayudarle con ideas creativas, letras o prompts.

            REGLAS CRÍTICAS DE VERACIDAD Y SEGURIDAD:
            - NUNCA digas que reprodujiste, pausaste, añadiste a una playlist, eliminaste una canción o generaste música si no invocaste la herramienta correspondiente y recibiste confirmación real en su resultado.
            - Si una herramienta devuelve 'PERMISSION_REQUIRED', explica amablemente qué permiso falta en Android.
            - Si una herramienta devuelve 'AWAITING_USER_CONFIRMATION' o 'AWAITING_USER_CREDIT_CONFIRMATION', informa que la confirmación está visible en pantalla esperando su aprobación explícita.
            - Si un plugin externo devuelve un error de plan, créditos o autorización (402/403/401), explícalo con transparencia al usuario sin inventar soluciones ni eludir restricciones del servicio.
        """.trimIndent()
    }
}

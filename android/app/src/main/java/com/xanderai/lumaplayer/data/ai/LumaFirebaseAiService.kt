package com.xanderai.lumaplayer.data.ai

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.Chat
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException
import com.google.firebase.ai.type.UnsupportedUserLocationException
import com.google.firebase.ai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.UnknownHostException

sealed interface LumaAiGenerationResult {
    data class Success(val replyText: String, val modelId: String) : LumaAiGenerationResult
    data class Failure(val userMessage: String, val isConfigurationIssue: Boolean = false) : LumaAiGenerationResult
}

class LumaFirebaseAiService(
    private val context: Context,
    val modelId: String = LumaAiConstants.DEFAULT_MODEL_ID
) {
    private val initLock = Any()
    private val chatMutex = Mutex()

    @Volatile
    private var appCheckInstalled = false

    @Volatile
    private var generativeModel: GenerativeModel? = null

    @Volatile
    private var activeChat: Chat? = null

    fun ensureInitialized(): Boolean {
        synchronized(initLock) {
            val app = try {
                FirebaseApp.getApps(context).firstOrNull()
                    ?: FirebaseApp.initializeApp(context)
            } catch (_: Throwable) {
                null
            } ?: return false

            if (!appCheckInstalled) {
                runCatching {
                    LumaAppCheckInstaller.install(app)
                    appCheckInstalled = true
                }
            }

            if (generativeModel == null) {
                val model = Firebase.ai(
                    app = app,
                    backend = GenerativeBackend.googleAI()
                ).generativeModel(
                    modelName = modelId,
                    systemInstruction = content {
                        text(buildSystemInstruction())
                    }
                )
                generativeModel = model
                activeChat = model.startChat()
            }
            return true
        }
    }

    suspend fun resetConversation() {
        chatMutex.withLock {
            val model = generativeModel ?: if (ensureInitialized()) generativeModel else null
            activeChat = model?.startChat()
        }
    }

    suspend fun sendMessage(userText: String): LumaAiGenerationResult {
        val cleanPrompt = userText.trim()
        if (cleanPrompt.isEmpty()) {
            return LumaAiGenerationResult.Failure("Escribe un mensaje para enviarlo a Luma AI.")
        }

        if (!ensureInitialized()) {
            return LumaAiGenerationResult.Failure(
                userMessage = "Firebase AI Logic aún no está configurado en esta compilación. " +
                    "Falta vincular el proyecto Firebase (google-services.json), habilitar Firebase AI Logic " +
                    "y registrar App Check para esta app.",
                isConfigurationIssue = true
            )
        }

        return chatMutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val chat = activeChat ?: run {
                        val model = generativeModel
                            ?: return@withContext LumaAiGenerationResult.Failure(
                                userMessage = "No se pudo inicializar el modelo de Gemini en Firebase AI Logic.",
                                isConfigurationIssue = true
                            )
                        model.startChat().also { activeChat = it }
                    }

                    val response = chat.sendMessage(cleanPrompt)
                    val reply = response.text?.trim().orEmpty()
                    if (reply.isEmpty()) {
                        LumaAiGenerationResult.Failure(
                            "Luma AI recibió una respuesta vacía. Intenta reformular tu mensaje."
                        )
                    } else {
                        LumaAiGenerationResult.Success(
                            replyText = reply,
                            modelId = modelId
                        )
                    }
                } catch (_: PromptBlockedException) {
                    LumaAiGenerationResult.Failure(
                        "Tu mensaje fue bloqueado por las políticas de seguridad. Prueba con otra redacción."
                    )
                } catch (_: ContentBlockedException) {
                    LumaAiGenerationResult.Failure(
                        "La respuesta fue bloqueada por los filtros de seguridad del modelo."
                    )
                } catch (_: ResponseStoppedException) {
                    LumaAiGenerationResult.Failure(
                        "La generación se detuvo antes de completarse. Inténtalo de nuevo."
                    )
                } catch (_: QuotaExceededException) {
                    LumaAiGenerationResult.Failure(
                        "Se alcanzó el límite temporal de solicitudes de Firebase AI Logic. Intenta más tarde."
                    )
                } catch (_: RequestTimeoutException) {
                    LumaAiGenerationResult.Failure(
                        "La solicitud tardó demasiado en responder. Verifica tu conexión e inténtalo otra vez."
                    )
                } catch (_: ServiceDisabledException) {
                    LumaAiGenerationResult.Failure(
                        userMessage = "La API de Firebase AI Logic no está habilitada en el proyecto Firebase.",
                        isConfigurationIssue = true
                    )
                } catch (_: APINotConfiguredException) {
                    LumaAiGenerationResult.Failure(
                        userMessage = "Firebase AI Logic o App Check no están configurados correctamente en Firebase Console.",
                        isConfigurationIssue = true
                    )
                } catch (_: InvalidAPIKeyException) {
                    LumaAiGenerationResult.Failure(
                        userMessage = "La configuración del proyecto Firebase en google-services.json no es válida.",
                        isConfigurationIssue = true
                    )
                } catch (_: UnsupportedUserLocationException) {
                    LumaAiGenerationResult.Failure(
                        "Este servicio de Gemini no está disponible en tu región actual."
                    )
                } catch (e: ServerException) {
                    LumaAiGenerationResult.Failure(
                        e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "El servidor de Firebase AI Logic devolvió un error temporal. Inténtalo de nuevo."
                    )
                } catch (e: FirebaseAIException) {
                    LumaAiGenerationResult.Failure(
                        e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Error de Firebase AI Logic o validación de App Check al procesar la consulta."
                    )
                } catch (_: UnknownHostException) {
                    LumaAiGenerationResult.Failure(
                        "Sin conexión a internet. Conéctate para conversar con Luma AI."
                    )
                } catch (e: IOException) {
                    LumaAiGenerationResult.Failure(
                        "Error de red al conectar con Firebase AI Logic: ${e.localizedMessage ?: "comprueba tu conexión"}."
                    )
                } catch (e: Exception) {
                    LumaAiGenerationResult.Failure(
                        e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "No se pudo obtener respuesta de Luma AI."
                    )
                }
            }
        }
    }

    private fun buildSystemInstruction(): String = """
        Eres Luma, el asistente de inteligencia artificial integrado en Luma Player (Luma AI), una aplicación nativa para Android desarrollada en Kotlin y Jetpack Compose.
        Tu saludo inicial ya mostrado al usuario en pantalla fue: "${LumaAiConstants.INITIAL_GREETING}"

        IDENTIDAD Y ESTILO:
        - Responde en español de forma clara, cercana, útil y natural (adapta el idioma si el usuario escribe en otro idioma).
        - Mantén el contexto de la conversación durante la sesión.
        - Nunca inventes funciones ni afirmes haber ejecutado acciones sobre el dispositivo o la biblioteca.

        ARQUITECTURA Y FUNCIONES REALES ACTUALES DE LUMA PLAYER:
        - Reproductor multimedia local con Media3 / ExoPlayer para música y vídeos del dispositivo (reproducción en segundo plano, gapless, crossfade, cola de reproducción y temporizador de apagado).
        - Procesamiento de audio avanzado: ecualizador de 10 bandas, refuerzo de graves (BassBoost), audio espacial/Virtualizer 3D, reverberación y visualizadores de espectro FFT en tiempo real.
        - Biblioteca local gestionada con Room y MediaStore: canciones, álbumes, artistas, vídeos, playlists personalizadas, favoritos, historial reciente, letras sincronizadas/karaoke (LRC y USLT incrustadas), eliminación definitiva de pistas con confirmación del sistema, estilos visuales (Cover Flow 3D, Rueda 3D vertical, Stack vertical, vista tradicional), gestos de pellizco y reordenación táctil.
        - Diseño Liquid Glass / Frosted Glass con modo claro/oscuro, fondos personalizados y colores dinámicos extraídos de la carátula.
        - Copias de seguridad y restauración con cuenta de Google y Google Drive.
        - Búsqueda online y reproducción oficial de música y vídeos mediante YouTube (YouTube Data API v3 y reproductor IFrame integrado), independiente del motor local.

        LÍMITES STRICTOS DE FASE 1 (MUY IMPORTANTE):
        - En esta Fase 1 eres exclusivamente un asistente conversacional conectado mediante Firebase AI Logic y protegido con App Check.
        - TODAVÍA NO puedes reproducir/pausar música, buscar ni modificar canciones locales, crear o editar playlists, ejecutar plugins ni generar pistas de audio reales.
        - Si el usuario elige «crear música», ayúdalo con creatividad a idear conceptos, letras, estructura, género, estilo, BPM, instrumentos o prompts detallados para futura creación musical, y aclara con honestidad que la generación directa de pistas (mediante la futura integración con ACE Music por MCP) y el control de la app llegarán en fases posteriores.
    """.trimIndent()
}

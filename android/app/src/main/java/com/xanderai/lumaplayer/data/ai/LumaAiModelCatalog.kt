package com.xanderai.lumaplayer.data.ai

enum class LumaAiModelRole(val label: String) {
    PRIMARY_ASSISTANT("Asistente principal + Herramientas"),
    IMAGE_SPECIALIST("Especialista en generación de imágenes"),
    LIVE_API_REALTIME("Live API en tiempo real (WebSocket)"),
    DEPRECATED("En transición / No recomendado")
}

data class LumaAiModelSpec(
    val id: String,
    val displayName: String,
    val tierLabel: String,
    val summary: String,
    val role: LumaAiModelRole,
    val availableInFirebaseAiLogic: Boolean,
    val firebaseBackendMode: String,
    val supportsConversation: Boolean,
    val supportsFunctionCalling: Boolean,
    val supportsMultiTurnTools: Boolean,
    val supportsStreaming: Boolean,
    val supportsImageInput: Boolean,
    val supportsAudioInput: Boolean,
    val supportsVideoInput: Boolean,
    val supportsImageGeneration: Boolean,
    val billingRequired: Boolean,
    val billingNote: String,
    val supportsLowThinkingLevel: Boolean,
    val supportsCustomSamplingParams: Boolean,
    val knownLimitations: List<String>,
    val blockedPrimaryReason: String? = null
) {
    val isSelectableAsPrimary: Boolean
        get() = role == LumaAiModelRole.PRIMARY_ASSISTANT &&
            availableInFirebaseAiLogic &&
            supportsConversation &&
            supportsFunctionCalling &&
            supportsMultiTurnTools
}

object LumaAiModelCatalog {

    const val IMAGE_SPECIALIST_MODEL_ID = "gemini-nano-banana-3"

    val allModels: List<LumaAiModelSpec> = listOf(
        LumaAiModelSpec(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            tierLabel = "Recomendado · Equilibrado",
            summary = "Modelo principal recomendado por velocidad, comprensión multimodal y fiabilidad con herramientas nativas y plugins.",
            role = LumaAiModelRole.PRIMARY_ASSISTANT,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "GenerativeBackend.googleAI() · Chat",
            supportsConversation = true,
            supportsFunctionCalling = true,
            supportsMultiTurnTools = true,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsAudioInput = true,
            supportsVideoInput = true,
            supportsImageGeneration = false,
            billingRequired = false,
            billingNote = "Sin facturación obligatoria (nivel gratuito Gemini Developer API; sujeto a cuotas RPM/TPM/RPD).",
            supportsLowThinkingLevel = true,
            supportsCustomSamplingParams = true,
            knownLimitations = listOf(
                "No genera imágenes por sí mismo (delega la creación visual al modelo especializado si está activado).",
                "Admite Thinking LOW/MEDIUM/HIGH/XHIGH; no admite ThinkingLevel.MINIMAL ni thinking_budget."
            )
        ),
        LumaAiModelSpec(
            id = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            tierLabel = "Rápido · Alto rendimiento",
            summary = "Alternativa rápida con ventana de 1M de entrada y soporte completo para herramientas multi-turno.",
            role = LumaAiModelRole.PRIMARY_ASSISTANT,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "GenerativeBackend.googleAI() · Chat",
            supportsConversation = true,
            supportsFunctionCalling = true,
            supportsMultiTurnTools = true,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsAudioInput = true,
            supportsVideoInput = true,
            supportsImageGeneration = false,
            billingRequired = false,
            billingNote = "Sin facturación obligatoria (nivel gratuito Gemini Developer API; sujeto a cuotas del proyecto).",
            supportsLowThinkingLevel = true,
            supportsCustomSamplingParams = true,
            knownLimitations = listOf(
                "Generación previa a la serie Gemini 4.",
                "No genera imágenes ni audio nativo; salida máxima de 64K tokens."
            )
        ),
        LumaAiModelSpec(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            tierLabel = "Ligero · Baja latencia",
            summary = "Modelo ultraligero para respuestas breves y consultas de biblioteca con mínima latencia.",
            role = LumaAiModelRole.PRIMARY_ASSISTANT,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "GenerativeBackend.googleAI() · Chat",
            supportsConversation = true,
            supportsFunctionCalling = true,
            supportsMultiTurnTools = true,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsAudioInput = true,
            supportsVideoInput = true,
            supportsImageGeneration = false,
            billingRequired = false,
            billingNote = "Sin facturación obligatoria (nivel gratuito Gemini Developer API; sujeto a límites del proyecto).",
            supportsLowThinkingLevel = true,
            supportsCustomSamplingParams = false,
            knownLimitations = listOf(
                "No admite valores personalizados de temperature, topK, topP, frequencyPenalty ni presencePenalty.",
                "El último turno enviado al modelo no puede tener rol 'model'.",
                "Razonamiento más compacto que Hydrogen, Neon o Carbon."
            )
        ),
        LumaAiModelSpec(
            id = "gemini-4-neon",
            displayName = "Gemini 4 Neon",
            tierLabel = "Avanzado · Uso general",
            summary = "Modelo de gama alta para tareas analíticas exigentes y flujos agénticos complejos con herramientas.",
            role = LumaAiModelRole.PRIMARY_ASSISTANT,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "GenerativeBackend.googleAI() · Chat",
            supportsConversation = true,
            supportsFunctionCalling = true,
            supportsMultiTurnTools = true,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsAudioInput = true,
            supportsVideoInput = true,
            supportsImageGeneration = false,
            billingRequired = true,
            billingNote = "Requiere facturación activa (plan Blaze / cuenta de pago en Gemini Developer API).",
            supportsLowThinkingLevel = true,
            supportsCustomSamplingParams = true,
            knownLimitations = listOf(
                "Devolverá error de permisos/cuota (403/429) si el proyecto Firebase no tiene facturación habilitada.",
                "No genera imágenes directamente (usa delegación al modelo especializado)."
            )
        ),
        LumaAiModelSpec(
            id = "gemini-4-carbon",
            displayName = "Gemini 4 Carbon",
            tierLabel = "Máximo razonamiento",
            summary = "Modelo insignia de razonamiento profundo y contexto multimodal de 1M tokens.",
            role = LumaAiModelRole.PRIMARY_ASSISTANT,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "GenerativeBackend.googleAI() · Chat",
            supportsConversation = true,
            supportsFunctionCalling = true,
            supportsMultiTurnTools = true,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsAudioInput = true,
            supportsVideoInput = true,
            supportsImageGeneration = false,
            billingRequired = true,
            billingNote = "Requiere facturación activa (plan Blaze / cuenta de pago en Gemini Developer API).",
            supportsLowThinkingLevel = true,
            supportsCustomSamplingParams = true,
            knownLimitations = listOf(
                "Requiere facturación activa y presenta mayor latencia y coste por solicitud.",
                "No genera imágenes directamente."
            )
        ),
        LumaAiModelSpec(
            id = IMAGE_SPECIALIST_MODEL_ID,
            displayName = "Gemini Nano Banana 3",
            tierLabel = "Especialista · Imagen",
            summary = "Motor dedicado de generación y edición de imágenes (1K–8K, transparencia RGBA y máscaras) usado bajo demanda mediante herramienta.",
            role = LumaAiModelRole.IMAGE_SPECIALIST,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "GenerativeBackend.googleAI() · generateContent (TEXT+IMAGE)",
            supportsConversation = true,
            supportsFunctionCalling = false,
            supportsMultiTurnTools = false,
            supportsStreaming = false,
            supportsImageInput = true,
            supportsAudioInput = false,
            supportsVideoInput = false,
            supportsImageGeneration = true,
            billingRequired = true,
            billingNote = "Requiere facturación activa (plan Blaze / pago por imagen generada).",
            supportsLowThinkingLevel = false,
            supportsCustomSamplingParams = true,
            knownLimitations = listOf(
                "No admite Function Calling ni puede ejecutar herramientas de LumaNativeToolExecutor o plugins MCP.",
                "No procesa entradas de audio ni vídeo como asistente general."
            ),
            blockedPrimaryReason = "No compatible con Function Calling ni con las herramientas nativas/plugins de Luma. Solo actúa como motor secundario para generar imágenes."
        ),
        LumaAiModelSpec(
            id = "gemini-4-live",
            displayName = "Gemini 4 Live",
            tierLabel = "Live API · Tiempo real",
            summary = "Modelo bidireccional de voz y vídeo en tiempo real mediante Live API (WebSocket).",
            role = LumaAiModelRole.LIVE_API_REALTIME,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "GenerativeBackend.googleAI() · liveModel() (Developer Preview)",
            supportsConversation = true,
            supportsFunctionCalling = true,
            supportsMultiTurnTools = false,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsAudioInput = true,
            supportsVideoInput = true,
            supportsImageGeneration = false,
            billingRequired = false,
            billingNote = "Disponible en Gemini Developer API sin facturación obligatoria (Developer Preview).",
            supportsLowThinkingLevel = false,
            supportsCustomSamplingParams = true,
            knownLimitations = listOf(
                "Requiere LiveGenerativeModel/LiveSession por WebSocket; no funciona con GenerativeModel.startChat ni sendMessageStream.",
                "No admite thinkingConfig en Firebase AI Logic y se encuentra en Developer Preview."
            ),
            blockedPrimaryReason = "Usa Live API (WebSocket de audio continuo) y no el motor conversacional estándar Chat + Function Calling de Luma AI."
        ),
        LumaAiModelSpec(
            id = "gemini-4-argon",
            displayName = "Gemini 4 Argon",
            tierLabel = "En transición",
            summary = "Modelo anterior de razonamiento Gemini 4 en proceso de migración hacia Gemini 4 Carbon.",
            role = LumaAiModelRole.DEPRECATED,
            availableInFirebaseAiLogic = true,
            firebaseBackendMode = "En transición hacia gemini-4-carbon",
            supportsConversation = true,
            supportsFunctionCalling = true,
            supportsMultiTurnTools = true,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsAudioInput = true,
            supportsVideoInput = true,
            supportsImageGeneration = false,
            billingRequired = true,
            billingNote = "Requiere facturación activa; en transición hacia gemini-4-carbon.",
            supportsLowThinkingLevel = true,
            supportsCustomSamplingParams = true,
            knownLimitations = listOf(
                "Documentado en transición/deprecación hacia gemini-4-carbon."
            ),
            blockedPrimaryReason = "Modelo en transición hacia gemini-4-carbon; usa Gemini 4 Carbon en su lugar."
        )
    )

    val selectablePrimaryModels: List<LumaAiModelSpec>
        get() = allModels.filter { it.isSelectableAsPrimary }

    val nonPrimaryModels: List<LumaAiModelSpec>
        get() = allModels.filterNot { it.isSelectableAsPrimary }

    val imageSpecialistSpec: LumaAiModelSpec
        get() = findById(IMAGE_SPECIALIST_MODEL_ID)!!

    fun findById(modelId: String?): LumaAiModelSpec? {
        if (modelId.isNullOrBlank()) return null
        return allModels.firstOrNull { it.id == modelId }
    }

    fun isSelectablePrimary(modelId: String?): Boolean {
        return findById(modelId)?.isSelectableAsPrimary == true
    }

    fun resolveSelectablePrimary(modelId: String?): LumaAiModelSpec {
        val candidate = findById(modelId)
        if (candidate != null && candidate.isSelectableAsPrimary) {
            return candidate
        }
        return findById(LumaAiConstants.DEFAULT_MODEL_ID) ?: selectablePrimaryModels.first()
    }
}

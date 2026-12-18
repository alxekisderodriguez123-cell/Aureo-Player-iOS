package com.xanderai.lumaplayer.data.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Persiste localmente los últimos 20 errores técnicos saneados y el resultado de la última prueba
 * de conexión de Luma AI sin almacenar contenido privado de chats ni credenciales.
 */
class LumaAiDiagnosticsStore(context: Context) {

    private companion object {
        const val PREFS_NAME = "luma_ai_diagnostics_v1"
        const val KEY_ERROR_LOGS = "error_logs_json"
        const val KEY_LAST_CONNECTION_TEST = "last_connection_test_json"
        const val MAX_ERROR_RECORDS = 20
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun loadErrorLogs(): List<LumaAiDiagnosticRecord> {
        val raw = synchronized(lock) { prefs.getString(KEY_ERROR_LOGS, null) } ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let(::fromJson)
            }.sortedByDescending { it.timestampMs }.take(MAX_ERROR_RECORDS)
        }.getOrDefault(emptyList())
    }

    fun appendErrorRecord(record: LumaAiDiagnosticRecord): List<LumaAiDiagnosticRecord> {
        val sanitized = sanitizeRecord(record.copy(succeeded = false))
        return synchronized(lock) {
            val current = loadErrorLogsInternal()
            val updated = (listOf(sanitized) + current)
                .distinctBy { it.id }
                .sortedByDescending { it.timestampMs }
                .take(MAX_ERROR_RECORDS)
            val arr = JSONArray()
            updated.forEach { arr.put(toJson(it)) }
            prefs.edit().putString(KEY_ERROR_LOGS, arr.toString()).apply()
            updated
        }
    }

    fun clearErrorLogs() {
        synchronized(lock) {
            prefs.edit().remove(KEY_ERROR_LOGS).apply()
        }
    }

    fun loadLastConnectionTest(): LumaAiDiagnosticRecord? {
        val raw = synchronized(lock) { prefs.getString(KEY_LAST_CONNECTION_TEST, null) } ?: return null
        return runCatching { fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun saveLastConnectionTest(record: LumaAiDiagnosticRecord): LumaAiDiagnosticRecord {
        val sanitized = sanitizeRecord(record)
        synchronized(lock) {
            prefs.edit().putString(KEY_LAST_CONNECTION_TEST, toJson(sanitized).toString()).apply()
        }
        return sanitized
    }

    fun formatFullReport(
        uiState: LumaAiUiState,
        liveAppCheckStatus: String?
    ): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val lastError = uiState.diagnosticLogs.firstOrNull()
        val connTest = uiState.lastConnectionTest

        return buildString {
            appendLine("=== Luma AI — Informe de Diagnóstico ===")
            appendLine("Generado: ${dateFmt.format(Date())}")
            appendLine("Modelo configurado: ${uiState.activeModelId}")
            appendLine("Firebase configurado: ${uiState.isFirebaseConfigured}")
            appendLine("Estado App Check actual: ${liveAppCheckStatus ?: connTest?.appCheckStatus ?: lastError?.appCheckStatus ?: "Sin verificar"}")
            if (uiState.lastResponseDurationMs != null || uiState.lastFirstTokenMs != null) {
                appendLine(
                    "Última respuesta exitosa: total=${uiState.lastResponseDurationMs ?: "-"} ms, primer fragmento=${uiState.lastFirstTokenMs ?: "-"} ms"
                )
            }
            appendLine()

            appendLine("--- Última prueba de conexión (sin herramientas) ---")
            if (connTest == null) {
                appendLine("No se ha ejecutado ninguna prueba de conexión.")
            } else {
                appendRecordBlock(connTest, dateFmt)
            }
            appendLine()

            appendLine("--- Último error registrado ---")
            if (lastError == null) {
                appendLine("No hay errores registrados.")
            } else {
                appendRecordBlock(lastError, dateFmt)
            }
            appendLine()

            appendLine("--- Historial de errores (${uiState.diagnosticLogs.size}/$MAX_ERROR_RECORDS) ---")
            if (uiState.diagnosticLogs.isEmpty()) {
                appendLine("Historial vacío.")
            } else {
                uiState.diagnosticLogs.forEachIndexed { idx, rec ->
                    appendLine("[${idx + 1}] ${dateFmt.format(Date(rec.timestampMs))} | ${rec.operation} | build=${rec.buildType} | model=${rec.modelId}")
                    appendRecordBlock(rec, dateFmt, indent = "    ")
                }
            }
        }
    }

    private fun StringBuilder.appendRecordBlock(
        rec: LumaAiDiagnosticRecord,
        dateFmt: SimpleDateFormat,
        indent: String = ""
    ) {
        append(indent).appendLine("Fecha: ${dateFmt.format(Date(rec.timestampMs))}")
        append(indent).appendLine("Operación: ${rec.operation} | Resultado: ${if (rec.succeeded) "OK" else "ERROR"}")
        append(indent).appendLine("Modelo: ${rec.modelId} | Thinking: ${rec.thinkingLevel} | Compilación: ${rec.buildType}")
        if (rec.appCheckProvider.isNotBlank()) {
            append(indent).appendLine("Proveedor App Check: ${rec.appCheckProvider}")
        }
        append(indent).appendLine("Estado App Check / Token: ${rec.appCheckStatus}")
        append(indent).appendLine("Duración: ${rec.elapsedMs} ms" + (rec.firstTokenMs?.let { " | Primer fragmento: $it ms" } ?: ""))
        rec.httpStatusCode?.let { append(indent).appendLine("Código HTTP: $it") }
        rec.exceptionType?.let { append(indent).appendLine("Excepción: $it") }
        rec.exceptionMessage?.takeIf { it.isNotBlank() }?.let { append(indent).appendLine("Mensaje técnico: $it") }
        rec.rootCauseType?.let { append(indent).appendLine("Causa raíz: $it") }
        rec.rootCauseMessage?.takeIf { it.isNotBlank() }?.let { append(indent).appendLine("Mensaje causa raíz: $it") }
        rec.summaryNote?.takeIf { it.isNotBlank() }?.let { append(indent).appendLine("Nota: $it") }
    }

    private fun loadErrorLogsInternal(): List<LumaAiDiagnosticRecord> {
        val raw = prefs.getString(KEY_ERROR_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let(::fromJson)
            }
        }.getOrDefault(emptyList())
    }

    private fun sanitizeRecord(record: LumaAiDiagnosticRecord): LumaAiDiagnosticRecord {
        return record.copy(
            appCheckStatus = LumaDiagnosticSanitizer.sanitize(record.appCheckStatus).orEmpty(),
            exceptionMessage = LumaDiagnosticSanitizer.sanitize(record.exceptionMessage),
            rootCauseMessage = LumaDiagnosticSanitizer.sanitize(record.rootCauseMessage),
            summaryNote = LumaDiagnosticSanitizer.sanitize(record.summaryNote)
        )
    }

    private fun toJson(record: LumaAiDiagnosticRecord): JSONObject = JSONObject().apply {
        put("id", record.id)
        put("timestampMs", record.timestampMs)
        put("operation", record.operation)
        put("succeeded", record.succeeded)
        put("modelId", record.modelId)
        put("thinkingLevel", record.thinkingLevel)
        put("buildType", record.buildType)
        put("appCheckProvider", record.appCheckProvider)
        put("appCheckStatus", record.appCheckStatus)
        put("exceptionType", record.exceptionType.orEmpty())
        put("exceptionMessage", record.exceptionMessage.orEmpty())
        put("httpStatusCode", record.httpStatusCode ?: -1)
        put("rootCauseType", record.rootCauseType.orEmpty())
        put("rootCauseMessage", record.rootCauseMessage.orEmpty())
        put("elapsedMs", record.elapsedMs)
        put("firstTokenMs", record.firstTokenMs ?: -1L)
        put("summaryNote", record.summaryNote.orEmpty())
    }

    private fun fromJson(obj: JSONObject): LumaAiDiagnosticRecord {
        val http = obj.optInt("httpStatusCode", -1).takeIf { it in 100..599 }
        val ttft = obj.optLong("firstTokenMs", -1L).takeIf { it >= 0L }
        return LumaAiDiagnosticRecord(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
            operation = obj.optString("operation", "CHAT").ifBlank { "CHAT" },
            succeeded = obj.optBoolean("succeeded", false),
            modelId = obj.optString("modelId", LumaAiConstants.DEFAULT_MODEL_ID),
            thinkingLevel = obj.optString("thinkingLevel", "LOW"),
            buildType = obj.optString("buildType", "unknown"),
            appCheckProvider = obj.optString("appCheckProvider", ""),
            appCheckStatus = obj.optString("appCheckStatus", "UNKNOWN"),
            exceptionType = obj.optString("exceptionType").takeIf { it.isNotBlank() },
            exceptionMessage = obj.optString("exceptionMessage").takeIf { it.isNotBlank() },
            httpStatusCode = http,
            rootCauseType = obj.optString("rootCauseType").takeIf { it.isNotBlank() },
            rootCauseMessage = obj.optString("rootCauseMessage").takeIf { it.isNotBlank() },
            elapsedMs = obj.optLong("elapsedMs", 0L),
            firstTokenMs = ttft,
            summaryNote = obj.optString("summaryNote").takeIf { it.isNotBlank() }
        )
    }
}

internal object LumaDiagnosticSanitizer {
    private val GOOGLE_API_KEY_REGEX = Regex("""AIza[0-9A-Za-z_-]{16,}""")
    private val BEARER_REGEX = Regex("""Bearer\s+[A-Za-z0-9._~+/=-]+""", RegexOption.IGNORE_CASE)
    private val HEADER_SECRET_REGEX = Regex(
        """((?:x-firebase-appcheck|x-goog-api-key|authorization|cookie|set-cookie)\s*[:=]\s*)[^\r\n,;]+""",
        RegexOption.IGNORE_CASE
    )
    private val QUERY_SECRET_REGEX = Regex(
        """([?&](?:key|api_key|token|access_token|refresh_token|client_secret|code)=)[^&\s]+""",
        RegexOption.IGNORE_CASE
    )
    private val JSON_SECRET_REGEX = Regex(
        """("(?:api_?key|access_?token|refresh_?token|client_?secret|app_?check_?token|token)"\s*:\s*")[^"]+(")""",
        RegexOption.IGNORE_CASE
    )
    private val JWT_REGEX = Regex("""\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\b""")

    fun sanitize(raw: String?, maxLength: Int = 550): String? {
        if (raw.isNullOrBlank()) return null
        return raw
            .replace(GOOGLE_API_KEY_REGEX, "[REDACTED_KEY]")
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(HEADER_SECRET_REGEX, "$1[REDACTED]")
            .replace(QUERY_SECRET_REGEX, "$1[REDACTED]")
            .replace(JSON_SECRET_REGEX, "$1[REDACTED]$2")
            .replace(JWT_REGEX, "[REDACTED_JWT]")
            .trim()
            .take(maxLength)
    }
}

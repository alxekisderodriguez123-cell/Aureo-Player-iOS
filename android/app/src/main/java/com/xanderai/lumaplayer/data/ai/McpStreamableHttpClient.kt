package com.xanderai.lumaplayer.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

sealed interface McpCallOutcome {
    data class Success(
        val result: JsonObject,
        val sessionId: String? = null
    ) : McpCallOutcome

    data class Unauthorized(
        val httpCode: Int,
        val wwwAuthenticate: String?,
        val message: String
    ) : McpCallOutcome

    data class Failure(
        val httpCode: Int?,
        val jsonRpcCode: Int? = null,
        val message: String
    ) : McpCallOutcome
}

object LumaRemoteUrlValidator {
    fun validateHttpsEndpoint(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("URL inválida."))
        if (!parsed.isHttps) {
            return Result.failure(IllegalArgumentException("Solo se permiten conexiones seguras HTTPS."))
        }
        val host = parsed.host.lowercase()
        if (host.isBlank() ||
            host == "localhost" ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            isPrivateOrLoopbackIp(host)
        ) {
            return Result.failure(IllegalArgumentException("Host local o privado no permitido para plugins remotos."))
        }
        return Result.success(parsed.toString())
    }

    private fun isPrivateOrLoopbackIp(host: String): Boolean {
        val stripped = host.trim('[', ']')
        if (stripped == "::1" || stripped.startsWith("fe80:") || stripped.startsWith("fc") || stripped.startsWith("fd")) {
            return true
        }
        // Solo validar literales IP directos sin resolver DNS externo en hilo principal
        val looksLikeIp = stripped.all { it.isDigit() || it == '.' } || stripped.contains(':')
        if (!looksLikeIp) return false
        return runCatching {
            val addr = InetAddress.getByName(stripped)
            addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isAnyLocalAddress ||
                (addr is Inet4Address && addr.address.let { b ->
                    val first = b[0].toInt() and 0xFF
                    val second = b[1].toInt() and 0xFF
                    first == 10 ||
                        first == 127 ||
                        (first == 169 && second == 254) ||
                        (first == 172 && second in 16..31) ||
                        (first == 192 && second == 168)
                })
        }.getOrDefault(false)
    }
}

class McpStreamableHttpClient(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
) {
    private companion object {
        const val MCP_PROTOCOL_VERSION = "2025-03-26"
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private val idCounter = AtomicLong(1L)
    private val sessionIds = ConcurrentHashMap<String, String>()

    fun clearSession(endpointUrl: String) {
        sessionIds.remove(endpointUrl)
    }

    suspend fun initializeSession(
        endpointUrl: String,
        bearerToken: String?
    ): McpCallOutcome = withContext(Dispatchers.IO) {
        val validUrl = LumaRemoteUrlValidator.validateHttpsEndpoint(endpointUrl).getOrElse {
            return@withContext McpCallOutcome.Failure(null, message = it.message ?: "Endpoint MCP inválido.")
        }
        val params = buildJsonObject {
            put("protocolVersion", MCP_PROTOCOL_VERSION)
            put("capabilities", buildJsonObject {})
            put(
                "clientInfo",
                buildJsonObject {
                    put("name", "Luma Player")
                    put("version", "1.0.0")
                }
            )
        }
        val initOutcome = sendRpc(
            endpointUrl = validUrl,
            method = "initialize",
            params = params,
            bearerToken = bearerToken,
            isNotification = false
        )
        if (initOutcome is McpCallOutcome.Success) {
            // Enviar notifications/initialized según especificación MCP (best-effort)
            sendRpc(
                endpointUrl = validUrl,
                method = "notifications/initialized",
                params = buildJsonObject {},
                bearerToken = bearerToken,
                isNotification = true
            )
        }
        initOutcome
    }

    suspend fun listAllTools(
        pluginId: String,
        endpointUrl: String,
        bearerToken: String?
    ): Result<List<LumaDiscoveredTool>> = withContext(Dispatchers.IO) {
        val init = initializeSession(endpointUrl, bearerToken)
        if (init is McpCallOutcome.Unauthorized) {
            return@withContext Result.failure(McpUnauthorizedException(init.httpCode, init.wwwAuthenticate, init.message))
        }
        if (init is McpCallOutcome.Failure) {
            return@withContext Result.failure(IllegalStateException(init.message))
        }

        val collected = mutableListOf<LumaDiscoveredTool>()
        var cursor: String? = null
        var pageCount = 0
        do {
            val params = buildJsonObject {
                if (!cursor.isNullOrBlank()) put("cursor", cursor)
            }
            when (val outcome = sendRpc(endpointUrl, "tools/list", params, bearerToken, false)) {
                is McpCallOutcome.Success -> {
                    val toolsArr = outcome.result["tools"] as? JsonArray
                    toolsArr?.forEach { elem ->
                        val obj = elem as? JsonObject ?: return@forEach
                        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (name.isBlank()) return@forEach
                        val description = obj["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        val inputSchema = obj["inputSchema"]?.toString() ?: "{}"
                        val annotations = obj["annotations"] as? JsonObject
                        val title = obj["title"]?.jsonPrimitive?.contentOrNull
                            ?: annotations?.get("title")?.jsonPrimitive?.contentOrNull
                        val readOnly = annotations?.get("readOnlyHint")?.jsonPrimitive?.booleanOrNull == true
                        val destructiveHint = annotations?.get("destructiveHint")?.jsonPrimitive?.booleanOrNull == true
                        val likelyCostOrWrite = !readOnly && (
                            destructiveHint ||
                                name.contains("generate", ignoreCase = true) ||
                                name.contains("create", ignoreCase = true) ||
                                name.contains("cover", ignoreCase = true) ||
                                name.contains("mashup", ignoreCase = true) ||
                                name.contains("upload", ignoreCase = true) ||
                                name.contains("delete", ignoreCase = true)
                            )

                        collected += LumaDiscoveredTool(
                            serverId = pluginId,
                            name = name,
                            title = title,
                            description = description.ifBlank { "Herramienta MCP $name" },
                            inputSchemaJson = inputSchema,
                            readOnlyHint = readOnly,
                            destructiveOrCostHint = likelyCostOrWrite
                        )
                    }
                    cursor = outcome.result["nextCursor"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                }
                is McpCallOutcome.Unauthorized -> {
                    return@withContext Result.failure(
                        McpUnauthorizedException(outcome.httpCode, outcome.wwwAuthenticate, outcome.message)
                    )
                }
                is McpCallOutcome.Failure -> {
                    return@withContext Result.failure(IllegalStateException(outcome.message))
                }
            }
            pageCount++
        } while (!cursor.isNullOrBlank() && pageCount < 8)

        Result.success(collected)
    }

    suspend fun callTool(
        endpointUrl: String,
        toolName: String,
        arguments: Map<String, JsonElement>,
        bearerToken: String?
    ): McpCallOutcome = withContext(Dispatchers.IO) {
        val validUrl = LumaRemoteUrlValidator.validateHttpsEndpoint(endpointUrl).getOrElse {
            return@withContext McpCallOutcome.Failure(null, message = it.message ?: "Endpoint MCP inválido.")
        }
        if (sessionIds[validUrl].isNullOrBlank()) {
            val init = initializeSession(validUrl, bearerToken)
            if (init !is McpCallOutcome.Success) return@withContext init
        }

        val params = buildJsonObject {
            put("name", toolName)
            put("arguments", JsonObject(arguments))
        }
        sendRpc(validUrl, "tools/call", params, bearerToken, false)
    }

    suspend fun callRestJson(
        endpointUrl: String,
        method: String,
        arguments: Map<String, JsonElement>,
        bearerToken: String?
    ): McpCallOutcome = withContext(Dispatchers.IO) {
        val validUrl = LumaRemoteUrlValidator.validateHttpsEndpoint(endpointUrl).getOrElse {
            return@withContext McpCallOutcome.Failure(null, message = it.message ?: "URL REST inválida.")
        }
        val cleanMethod = method.uppercase().takeIf { it in setOf("GET", "POST") } ?: "POST"
        val finalUrl = if (cleanMethod == "GET" && arguments.isNotEmpty()) {
            val builder = validUrl.toHttpUrlOrNull()?.newBuilder()
            arguments.forEach { (k, v) ->
                val str = (v as? JsonPrimitive)?.contentOrNull ?: v.toString()
                builder?.addQueryParameter(k, str)
            }
            builder?.build()?.toString() ?: validUrl
        } else validUrl

        val reqBuilder = Request.Builder()
            .url(finalUrl)
            .header("Accept", "application/json")
        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }
        if (cleanMethod == "POST") {
            val bodyJson = JsonObject(arguments).toString()
            reqBuilder.post(bodyJson.toRequestBody(JSON_MEDIA))
        } else {
            reqBuilder.get()
        }

        try {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val code = resp.code
                val raw = resp.body?.string().orEmpty()
                if (code == 401 || code == 403) {
                    return@withContext McpCallOutcome.Unauthorized(
                        httpCode = code,
                        wwwAuthenticate = resp.header("WWW-Authenticate"),
                        message = extractErrorMessage(raw) ?: "El servicio REST rechazó la autorización (HTTP $code)."
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext McpCallOutcome.Failure(
                        httpCode = code,
                        message = extractErrorMessage(raw) ?: "El adaptador REST devolvió HTTP $code."
                    )
                }
                val parsed = runCatching { LumaJsonBridge.json.parseToJsonElement(raw) }.getOrNull()
                val obj = when (parsed) {
                    is JsonObject -> parsed
                    is JsonArray -> buildJsonObject { put("items", parsed) }
                    else -> buildJsonObject { put("text", raw) }
                }
                McpCallOutcome.Success(obj)
            }
        } catch (t: Throwable) {
            McpCallOutcome.Failure(null, message = t.localizedMessage ?: "Error de red al consultar adaptador REST.")
        }
    }

    private fun sendRpc(
        endpointUrl: String,
        method: String,
        params: JsonObject,
        bearerToken: String?,
        isNotification: Boolean
    ): McpCallOutcome {
        val rpcId = if (isNotification) null else idCounter.getAndIncrement()
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            if (rpcId != null) put("id", rpcId)
            put("method", method)
            put("params", params)
        }.toString()

        val reqBuilder = Request.Builder()
            .url(endpointUrl)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", MCP_PROTOCOL_VERSION)
            .post(payload.toRequestBody(JSON_MEDIA))

        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }
        sessionIds[endpointUrl]?.let { sid ->
            reqBuilder.header("Mcp-Session-Id", sid)
        }

        return try {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val code = resp.code
                val newSessionId = resp.header("Mcp-Session-Id")?.takeIf { it.isNotBlank() }
                if (newSessionId != null) {
                    sessionIds[endpointUrl] = newSessionId
                }

                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val rawBody = resp.body?.string().orEmpty()

                if (code == 401) {
                    return McpCallOutcome.Unauthorized(
                        httpCode = code,
                        wwwAuthenticate = resp.header("WWW-Authenticate"),
                        message = extractJsonRpcErrorMessage(rawBody) ?: "Autorización requerida por el servidor MCP (HTTP 401)."
                    )
                }

                if (isNotification && code in 200..299) {
                    return McpCallOutcome.Success(buildJsonObject {}, newSessionId)
                }

                if (!resp.isSuccessful) {
                    return McpCallOutcome.Failure(
                        httpCode = code,
                        message = extractJsonRpcErrorMessage(rawBody) ?: "Error HTTP $code del servidor MCP."
                    )
                }

                val rpcObject = parseRpcPayload(rawBody, contentType, rpcId)
                    ?: return McpCallOutcome.Failure(
                        httpCode = code,
                        message = "Respuesta vacía o no válida del servidor MCP."
                    )

                val rpcError = rpcObject["error"] as? JsonObject
                if (rpcError != null) {
                    val errCode = rpcError["code"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                    val errMsg = rpcError["message"]?.jsonPrimitive?.contentOrNull ?: "Error JSON-RPC del servidor MCP."
                    return McpCallOutcome.Failure(httpCode = code, jsonRpcCode = errCode, message = errMsg)
                }

                val result = (rpcObject["result"] as? JsonObject) ?: buildJsonObject {
                    put("raw", rpcObject)
                }
                McpCallOutcome.Success(result, newSessionId)
            }
        } catch (t: Throwable) {
            McpCallOutcome.Failure(
                httpCode = null,
                message = t.localizedMessage ?: "No se pudo conectar con el servidor MCP."
            )
        }
    }

    private fun parseRpcPayload(rawBody: String, contentType: String, expectedId: Long?): JsonObject? {
        if (rawBody.isBlank()) return null
        if ("text/event-stream" in contentType || rawBody.trimStart().startsWith("event:") || rawBody.trimStart().startsWith("data:")) {
            var lastJson: JsonObject? = null
            val currentData = StringBuilder()
            rawBody.lineSequence().forEach { line ->
                if (line.startsWith("data:")) {
                    currentData.append(line.removePrefix("data:").trimStart()).append('\n')
                } else if (line.isBlank() && currentData.isNotEmpty()) {
                    val candidate = runCatching {
                        LumaJsonBridge.json.parseToJsonElement(currentData.toString().trim()) as? JsonObject
                    }.getOrNull()
                    currentData.clear()
                    if (candidate != null) {
                        val idMatch = expectedId == null || candidate["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() == expectedId
                        if (idMatch) return candidate
                        lastJson = candidate
                    }
                }
            }
            if (currentData.isNotEmpty()) {
                val candidate = runCatching {
                    LumaJsonBridge.json.parseToJsonElement(currentData.toString().trim()) as? JsonObject
                }.getOrNull()
                if (candidate != null) return candidate
            }
            return lastJson
        }
        return runCatching {
            val parsed = LumaJsonBridge.json.parseToJsonElement(rawBody)
            when (parsed) {
                is JsonObject -> parsed
                is JsonArray -> parsed.firstOrNull { it is JsonObject }?.jsonObject
                else -> null
            }
        }.getOrNull()
    }

    private fun extractJsonRpcErrorMessage(raw: String): String? {
        if (raw.isBlank()) return null
        val obj = runCatching { LumaJsonBridge.json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        val err = obj?.get("error") as? JsonObject
        return err?.get("message")?.jsonPrimitive?.contentOrNull
            ?: obj?.get("message")?.jsonPrimitive?.contentOrNull
            ?: obj?.get("error_description")?.jsonPrimitive?.contentOrNull
    }

    private fun extractErrorMessage(raw: String): String? {
        if (raw.isBlank()) return null
        return extractJsonRpcErrorMessage(raw) ?: raw.take(220)
    }
}

class McpUnauthorizedException(
    val httpCode: Int,
    val wwwAuthenticate: String?,
    override val message: String
) : Exception(message)

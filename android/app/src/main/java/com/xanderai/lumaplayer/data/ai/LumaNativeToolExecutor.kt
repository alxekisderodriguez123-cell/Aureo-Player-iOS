package com.xanderai.lumaplayer.data.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.Playlist
import com.xanderai.lumaplayer.data.repository.LumaRepository
import com.xanderai.lumaplayer.playback.PlaybackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class LumaGeneratedImageResult(
    val localPath: String? = null,
    val modelId: String = LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID,
    val caption: String? = null,
    val errorMessage: String? = null,
    val billingRequired: Boolean = false
)

data class ToolEnvironmentSnapshot(
    val signature: String,
    val tools: List<Tool>,
    val pluginToolRouting: Map<String, Pair<String, String>>,
    val audioPermissionGranted: Boolean,
    val videoPermissionGranted: Boolean,
    val imageSpecialistEnabled: Boolean,
    val trackCount: Int,
    val playlistCount: Int,
    val connectedPlugins: List<LumaPluginRuntimeState>,
    val disconnectedPlugins: List<LumaPluginRuntimeState>
)

data class SingleToolCallOutcome(
    val responsePart: FunctionResponsePart,
    val summaryLabel: String? = null,
    val pendingTrackDeletion: PendingTrackDeletionConfirmation? = null,
    val pendingPluginConfirmation: PendingPluginActionConfirmation? = null,
    val playableAudios: List<LumaPlayableExternalAudio> = emptyList(),
    val generatedImagePath: String? = null
)

class LumaNativeToolExecutor(
    context: Context,
    private val mediaRepository: LumaRepository,
    private val playbackController: PlaybackController,
    private val pluginManager: LumaPluginManager
) {
    private val appContext = context.applicationContext
    private val nativeDeclarations: List<FunctionDeclaration> by lazy { buildNativeDeclarations() }
    private val imageSpecialistDeclaration: FunctionDeclaration by lazy { buildImageSpecialistDeclaration() }

    @Volatile
    var specialistImageGenerator: (suspend (prompt: String, styleNotes: String?) -> LumaGeneratedImageResult)? = null

    @Volatile
    private var cachedSnapshot: ToolEnvironmentSnapshot? = null

    fun hasAudioReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasVideoReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun buildToolEnvironment(
        imageSpecialistEnabled: Boolean = true,
        forceRefresh: Boolean = false
    ): ToolEnvironmentSnapshot {
        val audioPerm = hasAudioReadPermission()
        val videoPerm = hasVideoReadPermission()
        val trackCount = mediaRepository.audioTracks.value.size
        val playlistCount = runCatching { mediaRepository.playlistsFlow.first().size }.getOrDefault(0)

        val allPlugins = pluginManager.plugins.value
        val activePlugins = allPlugins.filter { it.isConnected && it.isEnabled }
        val inactivePlugins = allPlugins.filter { !it.isConnected || !it.isEnabled }

        val pluginKey = allPlugins.joinToString(";") { p ->
            "${p.pluginId}:${p.isConnected}:${p.isEnabled}:${p.updatedAt}:${p.discoveredTools.size}"
        }
        val signature = "a=$audioPerm|v=$videoPerm|img=$imageSpecialistEnabled|t=$trackCount|pl=$playlistCount|p=$pluginKey"

        val existing = cachedSnapshot
        if (!forceRefresh && existing != null && existing.signature == signature) {
            return existing
        }

        val extraImg = if (imageSpecialistEnabled) 1 else 0
        val declarations = ArrayList<FunctionDeclaration>(
            nativeDeclarations.size + extraImg + activePlugins.sumOf { it.discoveredTools.size }
        )
        declarations.addAll(nativeDeclarations)
        if (imageSpecialistEnabled) {
            declarations.add(imageSpecialistDeclaration)
        }

        val pluginRouting = linkedMapOf<String, Pair<String, String>>()
        activePlugins.forEach { plugin ->
            plugin.discoveredTools.forEach { tool ->
                val geminiName = makeSafeGeminiFunctionName(
                    pluginId = plugin.pluginId,
                    toolName = tool.name,
                    existingNames = pluginRouting.keys
                )
                pluginRouting[geminiName] = plugin.pluginId to tool.name
                declarations += buildDynamicPluginDeclaration(
                    geminiToolName = geminiName,
                    plugin = plugin,
                    tool = tool
                )
            }
        }

        return ToolEnvironmentSnapshot(
            signature = signature,
            tools = listOf(Tool.functionDeclarations(declarations)),
            pluginToolRouting = pluginRouting,
            audioPermissionGranted = audioPerm,
            videoPermissionGranted = videoPerm,
            imageSpecialistEnabled = imageSpecialistEnabled,
            trackCount = trackCount,
            playlistCount = playlistCount,
            connectedPlugins = activePlugins,
            disconnectedPlugins = inactivePlugins
        ).also { cachedSnapshot = it }
    }

    suspend fun executeCall(
        call: FunctionCallPart,
        conversationId: String,
        pluginToolRouting: Map<String, Pair<String, String>>
    ): SingleToolCallOutcome {
        val args = call.args
        val pluginRoute = pluginToolRouting[call.name]
        if (pluginRoute != null) {
            return executePluginCall(
                call = call,
                conversationId = conversationId,
                pluginId = pluginRoute.first,
                toolName = pluginRoute.second,
                confirmedByUser = false
            )
        }

        return when (call.name) {
            "library_list_tracks" -> executeListTracks(call, args)
            "library_search_tracks" -> executeSearchTracks(call, args)
            "library_get_track_info" -> executeGetTrackInfo(call, args)
            "library_find_duplicates" -> executeFindDuplicates(call, args)
            "library_get_stats" -> executeGetStats(call)
            "playback_get_status" -> executeGetPlaybackStatus(call)
            "playback_play_track" -> executePlayTrack(call, args)
            "playback_control" -> executePlaybackControl(call, args)
            "playlist_list" -> executeListPlaylists(call)
            "playlist_create" -> executeCreatePlaylist(call, args)
            "playlist_add_track" -> executeAddTrackToPlaylist(call, args)
            "playlist_remove_track" -> executeRemoveTrackFromPlaylist(call, args)
            "favorites_list" -> executeListFavorites(call, args)
            "favorites_set" -> executeSetFavorite(call, args)
            "library_request_delete_track" -> executeRequestDeleteTrack(call, args)
            "creative_generate_image" -> executeCreativeGenerateImage(call, args)
            else -> SingleToolCallOutcome(
                responsePart = FunctionResponsePart(
                    name = call.name,
                    response = LumaJsonBridge.errorObject("Herramienta no reconocida: ${call.name}"),
                    id = call.id
                )
            )
        }
    }

    suspend fun executeConfirmedPluginCall(
        confirmation: PendingPluginActionConfirmation
    ): SingleToolCallOutcome {
        val syntheticCall = FunctionCallPart(
            name = confirmation.fullGeminiToolName,
            args = confirmation.rawArguments,
            id = confirmation.callId
        )
        return executePluginCall(
            call = syntheticCall,
            conversationId = confirmation.conversationId,
            pluginId = confirmation.pluginId,
            toolName = confirmation.toolName,
            confirmedByUser = true
        )
    }

    private suspend fun executePluginCall(
        call: FunctionCallPart,
        conversationId: String,
        pluginId: String,
        toolName: String,
        confirmedByUser: Boolean
    ): SingleToolCallOutcome {
        return when (
            val result = pluginManager.executePluginTool(
                pluginId = pluginId,
                toolName = toolName,
                arguments = call.args,
                confirmedByUser = confirmedByUser
            )
        ) {
            is PluginToolExecutionResult.Success -> {
                val pluginName = pluginManager.getPluginById(pluginId)?.displayName ?: pluginId
                SingleToolCallOutcome(
                    responsePart = FunctionResponsePart(
                        name = call.name,
                        response = buildJsonObject {
                            put("status", "ok")
                            put("plugin", pluginName)
                            put("tool", toolName)
                            put("result", result.payload)
                        },
                        id = call.id
                    ),
                    summaryLabel = "$pluginName: $toolName",
                    playableAudios = result.playableAudios
                )
            }
            is PluginToolExecutionResult.NeedsCreditConfirmation -> {
                val argsPreview = call.args.entries.joinToString(", ") { (k, v) ->
                    val valStr = (v as? JsonPrimitive)?.contentOrNull ?: v.toString()
                    "$k: ${valStr.take(60)}"
                }.ifBlank { "Sin parámetros adicionales" }

                val pending = PendingPluginActionConfirmation(
                    conversationId = conversationId,
                    pluginId = result.plugin.pluginId,
                    pluginName = result.plugin.displayName,
                    toolName = result.tool.name,
                    fullGeminiToolName = call.name,
                    callId = call.id,
                    actionTitle = result.tool.title ?: result.tool.name,
                    argumentsSummary = argsPreview,
                    creditWarning = result.creditWarning,
                    rawArguments = call.args
                )
                SingleToolCallOutcome(
                    responsePart = FunctionResponsePart(
                        name = call.name,
                        response = buildJsonObject {
                            put("status", "AWAITING_USER_CREDIT_CONFIRMATION")
                            put("executed", false)
                            put("plugin", result.plugin.displayName)
                            put("tool", result.tool.name)
                            put(
                                "message",
                                "Se solicitó confirmación explícita al usuario antes de consumir créditos o ejecutar ${result.tool.name} en ${result.plugin.displayName}."
                            )
                        },
                        id = call.id
                    ),
                    summaryLabel = "${result.plugin.displayName}: esperando autorización",
                    pendingPluginConfirmation = pending
                )
            }
            is PluginToolExecutionResult.Error -> {
                SingleToolCallOutcome(
                    responsePart = FunctionResponsePart(
                        name = call.name,
                        response = LumaJsonBridge.errorObject(
                            result.message,
                            code = result.httpCode?.toString()
                        ),
                        id = call.id
                    ),
                    summaryLabel = "Plugin con error (${toolName})"
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Native Library Tools (READ & Safe Confirmation)
    // -------------------------------------------------------------------------

    private fun executeListTracks(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "lectura de audio")
        val offset = (argInt(args, "offset") ?: 0).coerceAtLeast(0)
        val limit = (argInt(args, "limit") ?: 20).coerceIn(1, 50)
        val sortBy = argString(args, "sort_by")?.lowercase().orEmpty()

        val sorted = when (sortBy) {
            "artist" -> mediaRepository.audioTracks.value.sortedBy { it.artist.lowercase() }
            "album" -> mediaRepository.audioTracks.value.sortedBy { it.album.lowercase() }
            "duration" -> mediaRepository.audioTracks.value.sortedByDescending { it.durationMs }
            "recent" -> mediaRepository.audioTracks.value.sortedByDescending { it.dateAddedSec }
            else -> mediaRepository.audioTracks.value.sortedBy { it.title.lowercase() }
        }

        val page = sorted.drop(offset).take(limit)
        val payload = buildJsonObject {
            put("status", "ok")
            put("total_tracks", sorted.size)
            put("offset", offset)
            put("returned_count", page.size)
            put("tracks", buildJsonArray { page.forEach { add(trackToJson(it, false)) } })
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Biblioteca: ${page.size} pistas"
        )
    }

    private suspend fun executeSearchTracks(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "lectura de audio")
        val query = argString(args, "query")?.trim().orEmpty()
        if (query.isBlank()) {
            return invalidArgOutcome(call, "El parámetro 'query' no puede estar vacío.")
        }
        val limit = (argInt(args, "limit") ?: 20).coerceIn(1, 40)
        val favIds = runCatching { mediaRepository.favoriteIdsFlow.first() }.getOrDefault(emptySet())
        val matches = searchTracksInternal(mediaRepository.audioTracks.value, query).take(limit)

        val payload = buildJsonObject {
            put("status", "ok")
            put("query", query)
            put("match_count", matches.size)
            put("tracks", buildJsonArray {
                matches.forEach { add(trackToJson(it, favIds.contains(it.id))) }
            })
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Búsqueda: ${matches.size} resultado(s)"
        )
    }

    private suspend fun executeGetTrackInfo(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "lectura de audio")
        val track = resolveSingleTrack(args)
            ?: return notFoundOutcome(call, "No se encontró ninguna canción coincidente en la biblioteca.")
        val favIds = runCatching { mediaRepository.favoriteIdsFlow.first() }.getOrDefault(emptySet())
        val payload = buildJsonObject {
            put("status", "ok")
            put("track", trackToJson(track, favIds.contains(track.id), detailed = true))
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Info: ${track.title}"
        )
    }

    private suspend fun executeFindDuplicates(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "lectura de audio")
        val limit = (argInt(args, "limit") ?: 15).coerceIn(1, 40)
        val groups = runCatching { mediaRepository.duplicatesFlow.first() }.getOrDefault(emptyList())
        val slice = groups.take(limit)
        val payload = buildJsonObject {
            put("status", "ok")
            put("total_duplicate_groups", groups.size)
            put("groups", buildJsonArray {
                slice.forEach { g ->
                    add(
                        buildJsonObject {
                            put("signature", g.signature)
                            put("count", g.tracks.size)
                            put("tracks", buildJsonArray {
                                g.tracks.forEach { add(trackToJson(it, false)) }
                            })
                        }
                    )
                }
            })
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Duplicados: ${groups.size} grupo(s)"
        )
    }

    private suspend fun executeGetStats(call: FunctionCallPart): SingleToolCallOutcome {
        val audioPerm = hasAudioReadPermission()
        val videoPerm = hasVideoReadPermission()
        val tracks = mediaRepository.audioTracks.value
        val videos = mediaRepository.videos.value
        val albums = runCatching { mediaRepository.albumsFlow.first().size }.getOrDefault(0)
        val artists = runCatching { mediaRepository.artistsFlow.first().size }.getOrDefault(0)
        val playlists = runCatching { mediaRepository.playlistsFlow.first().size }.getOrDefault(0)
        val favorites = runCatching { mediaRepository.favoriteIdsFlow.first().size }.getOrDefault(0)
        val duplicates = runCatching { mediaRepository.duplicatesFlow.first().size }.getOrDefault(0)
        val totalDurationMs = tracks.sumOf { it.durationMs }

        val payload = buildJsonObject {
            put("status", "ok")
            put("audio_permission_granted", audioPerm)
            put("video_permission_granted", videoPerm)
            put("audio_tracks_count", tracks.size)
            put("albums_count", albums)
            put("artists_count", artists)
            put("videos_count", videos.size)
            put("playlists_count", playlists)
            put("favorites_count", favorites)
            put("duplicate_groups_count", duplicates)
            put("total_audio_duration_formatted", formatDurationReadable(totalDurationMs))
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Biblioteca: ${tracks.size} canciones"
        )
    }

    // -------------------------------------------------------------------------
    // Native Playback Tools
    // -------------------------------------------------------------------------

    private fun executeGetPlaybackStatus(call: FunctionCallPart): SingleToolCallOutcome {
        val s = playbackController.uiState.value
        val progress = playbackController.progressState.value
        val payload = buildJsonObject {
            put("status", "ok")
            put("has_active_media", s.currentMediaId != null)
            put("current_media_id", s.currentMediaId ?: -1L)
            put("current_kind", s.currentKind.name)
            put("current_title", s.currentTitle)
            put("current_artist_or_subtitle", s.currentSubtitle)
            put("is_playing", s.isPlaying)
            put("position_ms", progress.positionMs)
            put("duration_ms", progress.durationMs.takeIf { it > 0L } ?: s.durationMs)
            put("shuffle_enabled", s.shuffleEnabled)
            put("repeat_mode", s.repeatMode.name)
            put("queue_size", s.queue.size)
            put("current_queue_index", s.currentQueueIndex)
            put("upcoming_queue", buildJsonArray {
                val start = (s.currentQueueIndex + 1).coerceAtLeast(0)
                s.queue.drop(start).take(10).forEach { q ->
                    add(
                        buildJsonObject {
                            put("media_id", q.mediaId)
                            put("title", q.title)
                            put("artist", q.subtitle)
                        }
                    )
                }
            })
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = if (s.currentMediaId != null) "Reproductor: ${s.currentTitle}" else "Reproductor inactivo"
        )
    }

    private suspend fun executePlayTrack(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "reproducción de biblioteca local")
        val allTracks = mediaRepository.audioTracks.value
        if (allTracks.isEmpty()) {
            return notFoundOutcome(call, "No hay canciones escaneadas en la biblioteca local.")
        }
        val target = resolveSingleTrack(args)
            ?: return notFoundOutcome(call, "No encontré esa canción en tu biblioteca local.")
        val mode = argString(args, "enqueue_mode")?.lowercase() ?: "play_now"

        withContext(Dispatchers.Main.immediate) {
            playbackController.connect()
            when (mode) {
                "play_next" -> playbackController.enqueueNext(target)
                "add_to_end" -> playbackController.enqueueAtEnd(target)
                else -> {
                    val idx = allTracks.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
                    playbackController.playTracks(allTracks, idx)
                }
            }
        }

        val actionLabel = when (mode) {
            "play_next" -> "Añadida a continuación"
            "add_to_end" -> "Añadida al final de la cola"
            else -> "Reproduciendo"
        }
        val payload = buildJsonObject {
            put("status", "ok")
            put("action", mode)
            put("track", trackToJson(target, false))
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "$actionLabel: ${target.title}"
        )
    }

    private suspend fun executePlaybackControl(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        val action = argString(args, "action")?.lowercase()?.trim().orEmpty()
        if (action !in setOf("pause", "resume", "toggle", "next", "previous")) {
            return invalidArgOutcome(call, "Acción de reproducción inválida: '$action'. Usa pause, resume, toggle, next o previous.")
        }

        val stateBefore = playbackController.uiState.value
        var appliedMessage = ""
        var changed = true

        withContext(Dispatchers.Main.immediate) {
            playbackController.connect()
            when (action) {
                "pause" -> {
                    if (stateBefore.isPlaying) {
                        playbackController.togglePlayPause()
                        appliedMessage = "Reproducción pausada."
                    } else {
                        changed = false
                        appliedMessage = "La reproducción ya estaba en pausa."
                    }
                }
                "resume" -> {
                    if (stateBefore.currentMediaId == null) {
                        val tracks = mediaRepository.audioTracks.value
                        if (tracks.isNotEmpty()) {
                            playbackController.playTracks(tracks, 0)
                            appliedMessage = "Iniciada la reproducción con «${tracks.first().title}»."
                        } else {
                            changed = false
                            appliedMessage = "No hay una pista en cola ni canciones en la biblioteca."
                        }
                    } else if (!stateBefore.isPlaying) {
                        playbackController.togglePlayPause()
                        appliedMessage = "Reproducción reanudada."
                    } else {
                        changed = false
                        appliedMessage = "Ya se estaba reproduciendo «${stateBefore.currentTitle}»."
                    }
                }
                "toggle" -> {
                    if (stateBefore.currentMediaId != null) {
                        playbackController.togglePlayPause()
                        appliedMessage = if (stateBefore.isPlaying) "Reproducción pausada." else "Reproducción reanudada."
                    } else {
                        changed = false
                        appliedMessage = "No hay ninguna pista activa en la cola."
                    }
                }
                "next" -> {
                    if (stateBefore.queue.isEmpty()) {
                        changed = false
                        appliedMessage = "No hay cola de reproducción activa."
                    } else {
                        playbackController.seekNext()
                        appliedMessage = "Saltando a la siguiente pista."
                    }
                }
                "previous" -> {
                    if (stateBefore.queue.isEmpty()) {
                        changed = false
                        appliedMessage = "No hay cola de reproducción activa."
                    } else {
                        playbackController.seekPrevious()
                        appliedMessage = "Volviendo a la pista anterior."
                    }
                }
            }
        }

        val payload = buildJsonObject {
            put("status", if (changed) "ok" else "no_change")
            put("action", action)
            put("message", appliedMessage)
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Control: $action"
        )
    }

    // -------------------------------------------------------------------------
    // Playlists & Favorites Tools
    // -------------------------------------------------------------------------

    private suspend fun executeListPlaylists(call: FunctionCallPart): SingleToolCallOutcome {
        val playlists = runCatching { mediaRepository.playlistsFlow.first() }.getOrDefault(emptyList())
        val payload = buildJsonObject {
            put("status", "ok")
            put("count", playlists.size)
            put("playlists", buildJsonArray {
                playlists.forEach { pl ->
                    add(
                        buildJsonObject {
                            put("playlist_id", pl.id)
                            put("name", pl.name)
                            put("track_count", pl.tracks.size)
                            put("tracks_preview", buildJsonArray {
                                pl.tracks.take(15).forEach { add(trackToJson(it, false)) }
                            })
                        }
                    )
                }
            })
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Playlists: ${playlists.size}"
        )
    }

    private suspend fun executeCreatePlaylist(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        val rawName = argString(args, "name")?.trim().orEmpty()
        if (rawName.isBlank()) return invalidArgOutcome(call, "El nombre de la playlist es obligatorio.")
        val safeName = rawName.take(80)
        val initialTrackIds = argLongList(args, "initial_track_ids")

        val playlistId = mediaRepository.createPlaylist(safeName)
        if (playlistId <= 0L) {
            return SingleToolCallOutcome(
                responsePart = FunctionResponsePart(
                    call.name,
                    LumaJsonBridge.errorObject("No se pudo crear la playlist '$safeName'."),
                    call.id
                )
            )
        }

        val validTrackIds = mediaRepository.audioTracks.value.map { it.id }.toSet()
        var addedCount = 0
        initialTrackIds.forEach { tid ->
            if (validTrackIds.contains(tid)) {
                mediaRepository.addTrackToPlaylist(playlistId, tid)
                addedCount++
            }
        }

        val payload = buildJsonObject {
            put("status", "ok")
            put("playlist_id", playlistId)
            put("name", safeName)
            put("added_tracks", addedCount)
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Playlist creada: $safeName"
        )
    }

    private suspend fun executeAddTrackToPlaylist(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "lectura de audio")
        val playlists = runCatching { mediaRepository.playlistsFlow.first() }.getOrDefault(emptyList())
        val playlist = resolvePlaylist(playlists, args)
            ?: return notFoundOutcome(call, "No se encontró la playlist especificada.")
        val track = resolveSingleTrack(args)
            ?: return notFoundOutcome(call, "No se encontró la canción especificada para añadir.")

        mediaRepository.addTrackToPlaylist(playlist.id, track.id)
        val payload = buildJsonObject {
            put("status", "ok")
            put("playlist_id", playlist.id)
            put("playlist_name", playlist.name)
            put("track", trackToJson(track, false))
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "+1 en «${playlist.name}»"
        )
    }

    private suspend fun executeRemoveTrackFromPlaylist(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        val playlists = runCatching { mediaRepository.playlistsFlow.first() }.getOrDefault(emptyList())
        val playlist = resolvePlaylist(playlists, args)
            ?: return notFoundOutcome(call, "No se encontró la playlist especificada.")
        val track = resolveSingleTrack(args, subset = playlist.tracks)
            ?: return notFoundOutcome(call, "Esa canción no está dentro de la playlist «${playlist.name}».")

        mediaRepository.removeTrackFromPlaylist(playlist.id, track.id)
        val payload = buildJsonObject {
            put("status", "ok")
            put("playlist_id", playlist.id)
            put("playlist_name", playlist.name)
            put("removed_track", trackToJson(track, false))
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Quitada de «${playlist.name}»"
        )
    }

    private suspend fun executeListFavorites(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "lectura de audio")
        val limit = (argInt(args, "limit") ?: 30).coerceIn(1, 60)
        val favIds = runCatching { mediaRepository.favoriteIdsFlow.first() }.getOrDefault(emptySet())
        val favTracks = mediaRepository.audioTracks.value.filter { favIds.contains(it.id) }.take(limit)
        val payload = buildJsonObject {
            put("status", "ok")
            put("total_favorites", favIds.size)
            put("tracks", buildJsonArray {
                favTracks.forEach { add(trackToJson(it, true)) }
            })
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Favoritas: ${favIds.size}"
        )
    }

    private suspend fun executeSetFavorite(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "lectura de audio")
        val targetFav = argBoolean(args, "favorite")
            ?: return invalidArgOutcome(call, "Especifica 'favorite' como true o false.")
        val track = resolveSingleTrack(args)
            ?: return notFoundOutcome(call, "No se encontró esa canción en la biblioteca.")
        val favIds = runCatching { mediaRepository.favoriteIdsFlow.first() }.getOrDefault(emptySet())
        val alreadyFav = favIds.contains(track.id)

        if (alreadyFav != targetFav) {
            mediaRepository.toggleFavorite(track.id)
        }
        val payload = buildJsonObject {
            put("status", "ok")
            put("is_favorite", targetFav)
            put("track", trackToJson(track, targetFav))
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = if (targetFav) "Añadida a favoritas" else "Quitada de favoritas"
        )
    }

    // -------------------------------------------------------------------------
    // Safe Track Deletion Request (NEVER auto-deletes)
    // -------------------------------------------------------------------------

    private fun executeRequestDeleteTrack(call: FunctionCallPart, args: Map<String, JsonElement>): SingleToolCallOutcome {
        if (!hasAudioReadPermission()) return permissionDeniedOutcome(call, "gestión de biblioteca")
        val track = resolveSingleTrack(args)
            ?: return notFoundOutcome(call, "No encontré esa canción en tu biblioteca para preparar su eliminación.")

        val confirmation = PendingTrackDeletionConfirmation(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artUri = track.albumArtUri,
            durationMs = track.durationMs
        )

        val payload = buildJsonObject {
            put("status", "AWAITING_USER_CONFIRMATION")
            put("deleted", false)
            put("track", trackToJson(track, false))
            put(
                "message",
                "NO se ha eliminado el archivo todavía. Se ha mostrado un diálogo explícito en pantalla con carátula, título y artista para que el usuario confirme «Eliminar definitivamente» y autorice la solicitud oficial de Android."
            )
        }
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(call.name, payload, call.id),
            summaryLabel = "Confirmación requerida: ${track.title}",
            pendingTrackDeletion = confirmation
        )
    }

    // -------------------------------------------------------------------------
    // Multimodel Delegation: Image Specialist (Gemini Nano Banana 3)
    // -------------------------------------------------------------------------

    private suspend fun executeCreativeGenerateImage(
        call: FunctionCallPart,
        args: Map<String, JsonElement>
    ): SingleToolCallOutcome {
        val prompt = argString(args, "prompt")?.trim().orEmpty()
        if (prompt.isBlank()) {
            return invalidArgOutcome(call, "El parámetro 'prompt' es obligatorio para generar una imagen.")
        }
        val styleNotes = argString(args, "style_notes")?.trim()?.takeIf { it.isNotEmpty() }
        val generator = specialistImageGenerator
            ?: return SingleToolCallOutcome(
                responsePart = FunctionResponsePart(
                    name = call.name,
                    response = LumaJsonBridge.errorObject(
                        "El motor especializado de imagen (${LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID}) no está disponible en esta sesión.",
                        "IMAGE_ENGINE_UNAVAILABLE"
                    ),
                    id = call.id
                ),
                summaryLabel = "Imagen no disponible"
            )

        val result = generator(prompt, styleNotes)
        return if (!result.localPath.isNullOrBlank()) {
            val payload = buildJsonObject {
                put("status", "ok")
                put("specialist_model", result.modelId)
                put("generated_image_saved", true)
                result.caption?.takeIf { it.isNotBlank() }?.let { put("model_caption", it) }
                put("message", "Imagen generada correctamente con ${result.modelId} y adjuntada en el chat para el usuario.")
            }
            SingleToolCallOutcome(
                responsePart = FunctionResponsePart(call.name, payload, call.id),
                summaryLabel = "Imagen: Nano Banana 3",
                generatedImagePath = result.localPath
            )
        } else {
            val code = if (result.billingRequired) "BILLING_REQUIRED" else "IMAGE_GENERATION_FAILED"
            val errMsg = result.errorMessage ?: "No se pudo generar la imagen con ${result.modelId}."
            SingleToolCallOutcome(
                responsePart = FunctionResponsePart(
                    name = call.name,
                    response = LumaJsonBridge.errorObject(errMsg, code = code),
                    id = call.id
                ),
                summaryLabel = if (result.billingRequired) "Imagen: requiere facturación" else "Error de imagen"
            )
        }
    }

    private fun buildImageSpecialistDeclaration(): FunctionDeclaration = FunctionDeclaration(
        name = "creative_generate_image",
        description = "Genera una imagen, ilustración o carátula nueva delegando la tarea al modelo especializado Gemini Nano Banana 3 (${LumaAiModelCatalog.IMAGE_SPECIALIST_MODEL_ID}). Úsala solo cuando el usuario pida crear o diseñar una imagen.",
        parameters = mapOf(
            "prompt" to Schema.string("Descripción visual detallada de la imagen o carátula a generar"),
            "style_notes" to Schema.string("Notas opcionales de estilo, iluminación, composición o paleta de colores")
        ),
        optionalParameters = listOf("style_notes")
    )

    // -------------------------------------------------------------------------
    // Declarations & Dynamic MCP Schema Converter
    // -------------------------------------------------------------------------

    private fun buildNativeDeclarations(): List<FunctionDeclaration> = listOf(
        FunctionDeclaration(
            name = "library_list_tracks",
            description = "Lista canciones de la biblioteca multimedia local de Luma Player con paginación y ordenación.",
            parameters = mapOf(
                "offset" to Schema.integer("Índice inicial (por defecto 0)"),
                "limit" to Schema.integer("Cantidad máxima de pistas a devolver (1 a 50, por defecto 20)"),
                "sort_by" to Schema.enumeration(
                    values = listOf("title", "artist", "album", "duration", "recent"),
                    description = "Criterio de ordenación"
                )
            ),
            optionalParameters = listOf("offset", "limit", "sort_by")
        ),
        FunctionDeclaration(
            name = "library_search_tracks",
            description = "Busca canciones en la biblioteca local por título, artista, álbum o metadatos.",
            parameters = mapOf(
                "query" to Schema.string("Texto a buscar (título, artista o álbum)"),
                "limit" to Schema.integer("Cantidad máxima de resultados (1 a 40)")
            ),
            optionalParameters = listOf("limit")
        ),
        FunctionDeclaration(
            name = "library_get_track_info",
            description = "Obtiene información detallada de una canción de la biblioteca por su ID o nombre.",
            parameters = mapOf(
                "track_id" to Schema.integer("ID numérico exacto de la pista"),
                "query" to Schema.string("Título o artista si no se conoce el ID")
            ),
            optionalParameters = listOf("track_id", "query")
        ),
        FunctionDeclaration(
            name = "library_find_duplicates",
            description = "Detecta posibles canciones duplicadas en la biblioteca local.",
            parameters = mapOf(
                "limit" to Schema.integer("Número máximo de grupos duplicados a devolver")
            ),
            optionalParameters = listOf("limit")
        ),
        FunctionDeclaration(
            name = "library_get_stats",
            description = "Devuelve estadísticas generales de la biblioteca local (canciones, álbumes, artistas, vídeos, playlists, favoritas, duplicados y permisos).",
            parameters = emptyMap(),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "playback_get_status",
            description = "Consulta el estado actual de reproducción de Luma Player (pista actual, estado play/pausa, tiempo, cola, aleatorio y repetición).",
            parameters = emptyMap(),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "playback_play_track",
            description = "Reproduce o encola una canción local en el reproductor Media3 de Luma Player.",
            parameters = mapOf(
                "track_id" to Schema.integer("ID exacto de la canción"),
                "query" to Schema.string("Búsqueda por título o artista si no tienes el ID"),
                "enqueue_mode" to Schema.enumeration(
                    values = listOf("play_now", "play_next", "add_to_end"),
                    description = "Modo: reproducir ahora, insertar a continuación o añadir al final"
                )
            ),
            optionalParameters = listOf("track_id", "query", "enqueue_mode")
        ),
        FunctionDeclaration(
            name = "playback_control",
            description = "Controla la reproducción actual (pausar, reanudar, alternar, siguiente o anterior).",
            parameters = mapOf(
                "action" to Schema.enumeration(
                    values = listOf("pause", "resume", "toggle", "next", "previous"),
                    description = "Acción de control de reproducción"
                )
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "playlist_list",
            description = "Lista las playlists creadas en Luma Player junto con sus canciones.",
            parameters = emptyMap(),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "playlist_create",
            description = "Crea una nueva playlist en Luma Player y opcionalmente añade canciones existentes.",
            parameters = mapOf(
                "name" to Schema.string("Nombre de la nueva playlist"),
                "initial_track_ids" to Schema.array(
                    items = Schema.integer("ID de canción"),
                    description = "Lista opcional de IDs de canciones locales"
                )
            ),
            optionalParameters = listOf("initial_track_ids")
        ),
        FunctionDeclaration(
            name = "playlist_add_track",
            description = "Añade una canción local existente a una playlist de Luma Player.",
            parameters = mapOf(
                "playlist_id" to Schema.integer("ID de la playlist"),
                "playlist_name" to Schema.string("Nombre de la playlist"),
                "track_id" to Schema.integer("ID de la canción"),
                "query" to Schema.string("Título o artista de la canción")
            ),
            optionalParameters = listOf("playlist_id", "playlist_name", "track_id", "query")
        ),
        FunctionDeclaration(
            name = "playlist_remove_track",
            description = "Quita una canción de una playlist sin borrar el archivo del dispositivo.",
            parameters = mapOf(
                "playlist_id" to Schema.integer("ID de la playlist"),
                "playlist_name" to Schema.string("Nombre de la playlist"),
                "track_id" to Schema.integer("ID de la canción"),
                "query" to Schema.string("Título o artista de la canción")
            ),
            optionalParameters = listOf("playlist_id", "playlist_name", "track_id", "query")
        ),
        FunctionDeclaration(
            name = "favorites_list",
            description = "Lista las canciones marcadas como favoritas en Luma Player.",
            parameters = mapOf(
                "limit" to Schema.integer("Cantidad máxima a devolver")
            ),
            optionalParameters = listOf("limit")
        ),
        FunctionDeclaration(
            name = "favorites_set",
            description = "Marca o desmarca una canción local como favorita.",
            parameters = mapOf(
                "track_id" to Schema.integer("ID de la canción"),
                "query" to Schema.string("Título o artista de la canción"),
                "favorite" to Schema.boolean("true para añadir a favoritas, false para quitarla")
            ),
            optionalParameters = listOf("track_id", "query")
        ),
        FunctionDeclaration(
            name = "library_request_delete_track",
            description = "Prepara la eliminación permanente de una canción del dispositivo mostrando primero el diálogo obligatorio de confirmación explícita al usuario (NUNCA borra automáticamente).",
            parameters = mapOf(
                "track_id" to Schema.integer("ID exacto de la canción a proponer para eliminación"),
                "query" to Schema.string("Título o artista de la canción si no se conoce el ID")
            ),
            optionalParameters = listOf("track_id", "query")
        )
    )

    private fun buildDynamicPluginDeclaration(
        geminiToolName: String,
        plugin: LumaPluginRuntimeState,
        tool: LumaDiscoveredTool
    ): FunctionDeclaration {
        val schemaObj = LumaJsonBridge.parseObjectOrEmpty(tool.inputSchemaJson)
        val propsObj = schemaObj["properties"] as? JsonObject
        val requiredList = (schemaObj["required"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.toSet()
            .orEmpty()

        val parameters = linkedMapOf<String, Schema>()
        val optionalParams = mutableListOf<String>()
        propsObj?.entries?.forEach { (paramName, paramSchemaEl) ->
            val converted = convertJsonSchemaToFirebaseSchema(paramSchemaEl as? JsonObject)
            parameters[paramName] = converted
            if (paramName !in requiredList) {
                optionalParams += paramName
            }
        }

        val enrichedDesc = buildString {
            append("[Plugin conectado: ").append(plugin.displayName).append("] ")
            append(tool.description.ifBlank { tool.title ?: tool.name })
            if (tool.destructiveOrCostHint) {
                append(" (Requiere confirmación del usuario si consume créditos o modifica recursos)")
            }
        }

        return FunctionDeclaration(
            name = geminiToolName,
            description = enrichedDesc.take(512),
            parameters = parameters,
            optionalParameters = optionalParams
        )
    }

    private fun convertJsonSchemaToFirebaseSchema(obj: JsonObject?, depth: Int = 0): Schema {
        if (obj == null || depth > 4) return Schema.string()
        val desc = obj["description"]?.jsonPrimitive?.contentOrNull?.take(200)
        val enumArr = obj["enum"] as? JsonArray
        if (enumArr != null && enumArr.isNotEmpty()) {
            val values = enumArr.mapNotNull { it.jsonPrimitive.contentOrNull }.distinct()
            if (values.isNotEmpty()) {
                return Schema.enumeration(values = values, description = desc)
            }
        }

        val typeStr = when (val t = obj["type"]) {
            is JsonPrimitive -> t.contentOrNull?.lowercase()
            is JsonArray -> t.firstOrNull { (it as? JsonPrimitive)?.contentOrNull != "null" }?.jsonPrimitive?.contentOrNull?.lowercase()
            else -> null
        }

        return when (typeStr) {
            "integer" -> Schema.integer(description = desc)
            "number" -> Schema.double(description = desc)
            "boolean" -> Schema.boolean(description = desc)
            "array" -> {
                val itemsObj = obj["items"] as? JsonObject
                Schema.array(
                    items = convertJsonSchemaToFirebaseSchema(itemsObj, depth + 1),
                    description = desc
                )
            }
            "object" -> {
                val props = (obj["properties"] as? JsonObject)?.entries?.associate { (k, v) ->
                    k to convertJsonSchemaToFirebaseSchema(v as? JsonObject, depth + 1)
                }.orEmpty()
                if (props.isEmpty()) {
                    Schema.string(description = desc ?: "Objeto JSON serializado")
                } else {
                    val req = (obj["required"] as? JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                        ?.toSet()
                        .orEmpty()
                    val optional = props.keys.filter { it !in req }
                    Schema.obj(
                        properties = props,
                        optionalProperties = optional,
                        description = desc
                    )
                }
            }
            else -> Schema.string(description = desc)
        }
    }

    private fun makeSafeGeminiFunctionName(
        pluginId: String,
        toolName: String,
        existingNames: Set<String>
    ): String {
        val cleanPlugin = pluginId.replace(Regex("[^a-zA-Z0-9_]"), "_").take(18)
        val cleanTool = toolName.replace(Regex("[^a-zA-Z0-9_.:-]"), "_").take(36)
        var candidate = "ext_${cleanPlugin}_${cleanTool}".take(62)
        var counter = 2
        while (candidate in existingNames) {
            candidate = "ext_${cleanPlugin}_${counter}_${cleanTool}".take(62)
            counter++
        }
        return candidate
    }

    // -------------------------------------------------------------------------
    // Lookup & Helpers
    // -------------------------------------------------------------------------

    private fun resolveSingleTrack(
        args: Map<String, JsonElement>,
        subset: List<AudioTrack>? = null
    ): AudioTrack? {
        val pool = subset ?: mediaRepository.audioTracks.value
        val trackId = argLong(args, "track_id")
        if (trackId != null) {
            pool.find { it.id == trackId }?.let { return it }
        }
        val query = (argString(args, "query") ?: argString(args, "title_or_query"))?.trim().orEmpty()
        if (query.isBlank()) return null
        return searchTracksInternal(pool, query).firstOrNull()
    }

    private fun searchTracksInternal(pool: List<AudioTrack>, query: String): List<AudioTrack> {
        val clean = query.trim().lowercase()
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        return pool.mapNotNull { track ->
            val t = track.title.lowercase()
            val a = track.artist.lowercase()
            val al = track.album.lowercase()
            val combined = "$t $a $al"
            val score = when {
                t == clean -> 100
                t.startsWith(clean) -> 85
                clean in t -> 70
                clean in a -> 55
                clean in al -> 45
                tokens.isNotEmpty() && tokens.all { it in combined } -> 35
                else -> 0
            }
            if (score > 0) score to track else null
        }.sortedByDescending { it.first }.map { it.second }
    }

    private fun resolvePlaylist(playlists: List<Playlist>, args: Map<String, JsonElement>): Playlist? {
        val id = argLong(args, "playlist_id")
        if (id != null) {
            playlists.find { it.id == id }?.let { return it }
        }
        val name = argString(args, "playlist_name")?.trim().orEmpty()
        if (name.isBlank()) return null
        return playlists.find { it.name.equals(name, ignoreCase = true) }
            ?: playlists.find { it.name.contains(name, ignoreCase = true) }
    }

    private fun trackToJson(track: AudioTrack, isFavorite: Boolean, detailed: Boolean = false): JsonObject =
        buildJsonObject {
            put("track_id", track.id)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album)
            put("duration_ms", track.durationMs)
            put("duration_formatted", formatDurationReadable(track.durationMs))
            put("is_favorite", isFavorite)
            if (detailed) {
                put("album_id", track.albumId)
                put("mime_type", track.mimeType)
                put("bitrate_kbps", track.bitrateKbps)
                put("size_mb", String.format("%.2f", track.sizeBytes / (1024.0 * 1024.0)))
                put("has_artwork", track.albumArtUri != null)
            }
        }

    private fun permissionDeniedOutcome(call: FunctionCallPart, scopeLabel: String): SingleToolCallOutcome {
        return SingleToolCallOutcome(
            responsePart = FunctionResponsePart(
                name = call.name,
                response = buildJsonObject {
                    put("status", "PERMISSION_REQUIRED")
                    put(
                        "error",
                        "No se concedió el permiso multimedia de Android para $scopeLabel. Pídele al usuario que otorgue el permiso en Luma Player antes de reintentar."
                    )
                },
                id = call.id
            ),
            summaryLabel = "Permiso requerido"
        )
    }

    private fun invalidArgOutcome(call: FunctionCallPart, msg: String) = SingleToolCallOutcome(
        responsePart = FunctionResponsePart(call.name, LumaJsonBridge.errorObject(msg, "INVALID_ARGUMENT"), call.id)
    )

    private fun notFoundOutcome(call: FunctionCallPart, msg: String) = SingleToolCallOutcome(
        responsePart = FunctionResponsePart(call.name, LumaJsonBridge.errorObject(msg, "NOT_FOUND"), call.id)
    )

    private fun argString(args: Map<String, JsonElement>, key: String): String? =
        (args[key] as? JsonPrimitive)?.contentOrNull

    private fun argInt(args: Map<String, JsonElement>, key: String): Int? =
        (args[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }

    private fun argLong(args: Map<String, JsonElement>, key: String): Long? =
        (args[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }

    private fun argBoolean(args: Map<String, JsonElement>, key: String): Boolean? =
        (args[key] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() }

    private fun argLongList(args: Map<String, JsonElement>, key: String): List<Long> {
        val arr = args[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            (el as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
        }
    }

    private fun formatDurationReadable(ms: Long): String {
        val sec = (ms / 1000L).coerceAtLeast(0L)
        val hours = sec / 3600L
        val mins = (sec % 3600L) / 60L
        val rem = sec % 60L
        return if (hours > 0) String.format("%d:%02d:%02d", hours, mins, rem)
        else String.format("%02d:%02d", mins, rem)
    }
}

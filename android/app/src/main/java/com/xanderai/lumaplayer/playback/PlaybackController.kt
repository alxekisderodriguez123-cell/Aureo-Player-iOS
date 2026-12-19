package com.xanderai.lumaplayer.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.MediaKind
import com.xanderai.lumaplayer.data.model.PlaybackProgress
import com.xanderai.lumaplayer.data.model.PlaybackUiState
import com.xanderai.lumaplayer.data.model.QueueBehavior
import com.xanderai.lumaplayer.data.model.QueueMediaItem
import com.xanderai.lumaplayer.data.model.RepeatMode
import com.xanderai.lumaplayer.data.model.SleepTimerState
import com.xanderai.lumaplayer.data.model.VideoItem
import com.xanderai.lumaplayer.data.preferences.LumaPreferences
import com.xanderai.lumaplayer.data.repository.LumaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlaybackController(
    private val context: Context,
    private val repository: LumaRepository,
    private val preferences: LumaPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var sessionRestored = false
    private var targetVolume = 0.85f
    private var crossfadeSeconds = 0
    private var queueBehavior = QueueBehavior.REPLACE_WITH_LIST
    private var resumeOnStart = true
    private var isCrossfadingOut = false

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _progressState = MutableStateFlow(PlaybackProgress())
    val progressState: StateFlow<PlaybackProgress> = _progressState.asStateFlow()

    val playerInstance: Player?
        get() = mediaController ?: LumaMediaService.activePlayer

    init {
        scope.launch {
            preferences.settingsFlow.collect { settings ->
                crossfadeSeconds = settings.crossfadeSeconds
                queueBehavior = settings.queueBehavior
                resumeOnStart = settings.resumePlaybackOnStart
            }
        }
        // Keep queue/current artwork URI and non-playing Media3 items in sync as background ID3 extraction completes
        scope.launch {
            repository.audioTracks.collect { tracks ->
                if (tracks.isEmpty()) return@collect
                val currentSnapshot = _uiState.value
                if (currentSnapshot.queue.isEmpty() && currentSnapshot.currentMediaId == null) return@collect
                val trackMap = tracks.associateBy { it.id }
                var changedQueueForController: List<QueueMediaItem>? = null
                _uiState.update { state ->
                    var changed = false
                    val updatedQueue = state.queue.map { q ->
                        if (q.kind == MediaKind.AUDIO) {
                            val t = trackMap[q.mediaId]
                            if (t != null && (t.albumArtUri != q.artUri || t.title != q.title || t.artist != q.subtitle || t.album != q.album)) {
                                changed = true
                                q.copy(artUri = t.albumArtUri, title = t.title, subtitle = t.artist, album = t.album)
                            } else q
                        } else q
                    }
                    if (changed) changedQueueForController = updatedQueue
                    val currentT = state.currentMediaId?.let { trackMap[it] }
                    val newArt = if (state.currentKind == MediaKind.AUDIO && currentT != null) currentT.albumArtUri else state.currentArtUri
                    val newTitle = if (state.currentKind == MediaKind.AUDIO && currentT != null) currentT.title else state.currentTitle
                    val newSub = if (state.currentKind == MediaKind.AUDIO && currentT != null) currentT.artist else state.currentSubtitle
                    if (!changed && newArt == state.currentArtUri && newTitle == state.currentTitle && newSub == state.currentSubtitle) {
                        state
                    } else {
                        state.copy(
                            queue = if (changed) updatedQueue else state.queue,
                            currentArtUri = newArt,
                            currentTitle = newTitle,
                            currentSubtitle = newSub
                        )
                    }
                }
                val controller = mediaController
                val syncedList = changedQueueForController
                if (controller != null && syncedList != null) {
                    val activeIdx = controller.currentMediaItemIndex
                    syncedList.forEachIndexed { idx, qItem ->
                        if (idx != activeIdx && idx in 0 until controller.mediaItemCount) {
                            val existingArt = controller.getMediaItemAt(idx).mediaMetadata.artworkUri
                            if (existingArt != qItem.artUri) {
                                controller.replaceMediaItem(idx, qItem.toMediaItem())
                            }
                        }
                    }
                }
            }
        }
    }

    fun connect() {
        if (mediaController != null) return
        scope.launch {
            runCatching {
                val token = SessionToken(context, ComponentName(context, LumaMediaService::class.java))
                val controller = MediaController.Builder(context, token).buildAsync().await()
                mediaController = controller
                attachListener(controller)
                restoreLastSessionIfNeeded(controller)
                startProgressLoop()
            }
        }
    }

    private fun attachListener(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncFromPlayer(player)
                persistSessionSnapshot()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncFromPlayer(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                isCrossfadingOut = false
                if (crossfadeSeconds > 0 && player.isPlaying) {
                    runFadeIn(player, (crossfadeSeconds * 500L).coerceAtMost(2500L))
                } else {
                    player.volume = targetVolume
                }
                syncFromPlayer(player)
                val current = _uiState.value
                current.currentMediaId?.let { id ->
                    scope.launch {
                        repository.recordPlay(id, current.currentKind)
                    }
                }
                persistSessionSnapshot()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _uiState.update { it.copy(repeatMode = fromMedia3Repeat(repeatMode)) }
            }
        })
        syncFromPlayer(player)
    }

    private suspend fun restoreLastSessionIfNeeded(player: Player) {
        if (sessionRestored) return
        sessionRestored = true
        if (player.mediaItemCount > 0) return

        val savedQueue = repository.loadSavedQueue()
        val savedSession = preferences.sessionFlow.first()
        targetVolume = savedSession.volume
        player.volume = savedSession.volume
        player.shuffleModeEnabled = savedSession.shuffleEnabled
        player.repeatMode = toMedia3Repeat(savedSession.repeatMode)

        if (savedQueue.isNotEmpty() && resumeOnStart) {
            val idx = savedSession.lastQueueIndex.coerceIn(0, savedQueue.lastIndex)
            val mediaItems = savedQueue.map { it.toMediaItem() }
            player.setMediaItems(mediaItems, idx, savedSession.lastPositionMs.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = false
            _uiState.update {
                it.copy(
                    queue = savedQueue,
                    currentQueueIndex = idx,
                    shuffleEnabled = savedSession.shuffleEnabled,
                    repeatMode = savedSession.repeatMode,
                    volume = savedSession.volume
                )
            }
            syncFromPlayer(player)
        }
    }

    fun playTracks(tracks: List<AudioTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        if (queueBehavior == QueueBehavior.PLAY_NEXT_SINGLE && _uiState.value.queue.isNotEmpty()) {
            val chosen = tracks[safeIdx]
            enqueueNext(chosen)
            val nextIndex = (_uiState.value.currentQueueIndex + 1).coerceIn(0, _uiState.value.queue.lastIndex)
            jumpToQueueIndex(nextIndex)
            return
        }
        val items = tracks.map { it.toQueueItem() }
        playQueueItems(items, safeIdx)
    }

    fun playVideo(video: VideoItem) {
        val item = video.toQueueItem()
        playQueueItems(listOf(item), 0)
        _uiState.update { it.copy(videoMinimizedToAudio = false) }
    }

    fun playQueueItems(items: List<QueueMediaItem>, startIndex: Int = 0) {
        if (items.isEmpty()) return
        val controller = mediaController ?: run {
            connect()
            return
        }
        val safeIdx = startIndex.coerceIn(0, items.lastIndex)
        val mediaItems = items.map { it.toMediaItem() }
        controller.setMediaItems(mediaItems, safeIdx, 0L)
        controller.prepare()
        controller.volume = targetVolume
        controller.play()

        _uiState.update {
            it.copy(
                queue = items,
                currentQueueIndex = safeIdx,
                videoMinimizedToAudio = false
            )
        }
        scope.launch {
            repository.saveQueue(items)
            repository.recordPlay(items[safeIdx].mediaId, items[safeIdx].kind)
        }
        syncFromPlayer(controller)
    }

    fun enqueueNext(track: AudioTrack) {
        val controller = mediaController ?: return
        val item = track.toQueueItem()
        val currentQueue = _uiState.value.queue.toMutableList()
        if (currentQueue.isEmpty()) {
            playQueueItems(listOf(item), 0)
            return
        }
        val insertIdx = (_uiState.value.currentQueueIndex + 1).coerceIn(0, currentQueue.size)
        currentQueue.add(insertIdx, item)
        controller.addMediaItem(insertIdx, item.toMediaItem())
        _uiState.update { it.copy(queue = currentQueue) }
        scope.launch { repository.saveQueue(currentQueue) }
    }

    fun enqueueAtEnd(track: AudioTrack) {
        val controller = mediaController ?: return
        val item = track.toQueueItem()
        val currentQueue = _uiState.value.queue.toMutableList()
        if (currentQueue.isEmpty()) {
            playQueueItems(listOf(item), 0)
            return
        }
        currentQueue.add(item)
        controller.addMediaItem(item.toMediaItem())
        _uiState.update { it.copy(queue = currentQueue) }
        scope.launch { repository.saveQueue(currentQueue) }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        val currentQueue = _uiState.value.queue.toMutableList()
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices || fromIndex == toIndex) return
        val moved = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, moved)
        controller.moveMediaItem(fromIndex, toIndex)
        _uiState.update {
            it.copy(
                queue = currentQueue,
                currentQueueIndex = controller.currentMediaItemIndex
            )
        }
        scope.launch { repository.saveQueue(currentQueue) }
    }

    fun removeQueueItem(index: Int) {
        val controller = mediaController ?: return
        val currentQueue = _uiState.value.queue.toMutableList()
        if (index !in currentQueue.indices) return
        currentQueue.removeAt(index)
        controller.removeMediaItem(index)
        _uiState.update {
            it.copy(
                queue = currentQueue,
                currentQueueIndex = controller.currentMediaItemIndex
            )
        }
        scope.launch { repository.saveQueue(currentQueue) }
    }

    fun clearQueue() {
        val controller = mediaController ?: return
        controller.clearMediaItems()
        _progressState.value = PlaybackProgress()
        _uiState.update {
            it.copy(
                queue = emptyList(),
                currentQueueIndex = -1,
                currentMediaId = null,
                currentTitle = "",
                currentSubtitle = "",
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L
            )
        }
        scope.launch { repository.saveQueue(emptyList()) }
    }

    fun onTrackPermanentlyDeleted(trackId: Long) {
        val controller = mediaController
        val currentState = _uiState.value
        val mutableQueue = currentState.queue.toMutableList()
        val matchingIndices = mutableQueue.indices.filter { idx ->
            val q = mutableQueue[idx]
            q.kind == MediaKind.AUDIO && q.mediaId == trackId
        }
        if (matchingIndices.isEmpty() && currentState.currentMediaId != trackId) return

        val wasPlaying = controller?.isPlaying == true || currentState.isPlaying
        val activeIdx = controller?.currentMediaItemIndex ?: currentState.currentQueueIndex
        val removingCurrent = activeIdx in matchingIndices || currentState.currentMediaId == trackId

        matchingIndices.sortedDescending().forEach { idx ->
            mutableQueue.removeAt(idx)
            if (controller != null && idx in 0 until controller.mediaItemCount) {
                controller.removeMediaItem(idx)
            }
        }

        if (mutableQueue.isEmpty() || (controller != null && controller.mediaItemCount == 0)) {
            controller?.stop()
            controller?.clearMediaItems()
            _progressState.value = PlaybackProgress()
            _uiState.update {
                it.copy(
                    queue = emptyList(),
                    currentQueueIndex = -1,
                    currentMediaId = null,
                    currentTitle = "",
                    currentSubtitle = "",
                    currentArtUri = null,
                    currentContentUri = null,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L
                )
            }
            scope.launch { repository.saveQueue(emptyList()) }
            return
        }

        val targetIdx = if (removingCurrent) {
            activeIdx.coerceIn(0, mutableQueue.lastIndex)
        } else {
            (controller?.currentMediaItemIndex ?: 0).coerceIn(0, mutableQueue.lastIndex)
        }

        if (controller != null && removingCurrent && targetIdx in 0 until controller.mediaItemCount) {
            controller.seekToDefaultPosition(targetIdx)
            controller.prepare()
            if (wasPlaying) {
                controller.volume = targetVolume
                controller.play()
            } else {
                controller.pause()
            }
        }

        val nextActive = mutableQueue.getOrNull(targetIdx)
        _uiState.update {
            it.copy(
                queue = mutableQueue,
                currentQueueIndex = targetIdx,
                currentMediaId = nextActive?.mediaId,
                currentKind = nextActive?.kind ?: MediaKind.AUDIO,
                currentTitle = nextActive?.title.orEmpty(),
                currentSubtitle = nextActive?.subtitle.orEmpty(),
                currentArtUri = nextActive?.artUri,
                currentContentUri = nextActive?.contentUri,
                isPlaying = controller?.isPlaying ?: (wasPlaying && removingCurrent),
                durationMs = nextActive?.durationMs ?: 0L,
                positionMs = if (removingCurrent) 0L else (controller?.currentPosition ?: it.positionMs)
            )
        }
        if (controller != null) {
            syncFromPlayer(controller)
        }
        scope.launch {
            repository.saveQueue(mutableQueue)
            persistSessionSnapshot()
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.seekToDefaultPosition(index)
        controller.volume = targetVolume
        controller.play()
        syncFromPlayer(controller)
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.volume = targetVolume
            controller.play()
        }
    }

    /**
     * Pauses local Media3 playback before external embedded playback (YouTube),
     * keeping queue, current track, playback position, and saved session intact.
     */
    fun pauseForExternalPlayback() {
        val controller = mediaController
        if (controller != null && controller.isPlaying) {
            controller.pause()
        } else {
            LumaMediaService.activePlayer?.let { active ->
                if (active.isPlaying) active.pause()
            }
        }
        persistSessionSnapshot()
    }

    fun seekNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        }
    }

    fun seekPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clampedPos = positionMs.coerceAtLeast(0L)
        controller.seekTo(clampedPos)
        val dur = controller.duration.takeIf { it > 0 } ?: _progressState.value.durationMs
        _progressState.value = PlaybackProgress(positionMs = clampedPos, durationMs = dur.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val controller = mediaController ?: return
        val dur = controller.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (controller.currentPosition + deltaMs).coerceIn(0L, dur)
        seekTo(target)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        targetVolume = clamped
        mediaController?.volume = clamped
        _uiState.update { it.copy(volume = clamped) }
        persistSessionSnapshot()
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        _uiState.update { it.copy(shuffleEnabled = controller.shuffleModeEnabled) }
        persistSessionSnapshot()
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        controller.repeatMode = toMedia3Repeat(next)
        _uiState.update { it.copy(repeatMode = next) }
        persistSessionSnapshot()
    }

    fun setVideoMinimizedToAudio(minimized: Boolean) {
        _uiState.update { it.copy(videoMinimizedToAudio = minimized) }
    }

    fun pauseVideoOnExit() {
        val controller = mediaController
        if (_uiState.value.currentKind == MediaKind.VIDEO) {
            if (controller != null && controller.isPlaying) {
                controller.pause()
            } else {
                LumaMediaService.activePlayer?.let { active ->
                    if (active.isPlaying) active.pause()
                }
            }
            _uiState.update { it.copy(videoMinimizedToAudio = false, isPlaying = false) }
            persistSessionSnapshot()
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
            return
        }
        var remaining = minutes * 60L
        _uiState.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    active = true,
                    totalMinutes = minutes,
                    remainingSeconds = remaining
                )
            )
        }
        sleepTimerJob = scope.launch {
            while (isActive && remaining > 0L) {
                delay(1000L)
                remaining--
                _uiState.update {
                    it.copy(
                        sleepTimer = it.sleepTimer.copy(
                            active = true,
                            remainingSeconds = remaining
                        )
                    )
                }
            }
            if (remaining <= 0L) {
                mediaController?.pause()
                _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
            }
        }
    }

    private fun runFadeIn(player: Player, durationMs: Long) {
        crossfadeJob?.cancel()
        crossfadeJob = scope.launch {
            val steps = 12
            val stepDelay = (durationMs / steps).coerceAtLeast(25L)
            for (i in 1..steps) {
                if (!player.isPlaying) break
                player.volume = targetVolume * (i.toFloat() / steps)
                delay(stepDelay)
            }
            player.volume = targetVolume
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                mediaController?.let { p ->
                    val dur = (p.duration.takeIf { it > 0 } ?: _uiState.value.durationMs).coerceAtLeast(0L)
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val playing = p.isPlaying
                    val queueIdx = p.currentMediaItemIndex

                    // Apply configured crossfade tail near end of audio track
                    if (crossfadeSeconds > 0 && playing && dur > 5000L && p.hasNextMediaItem() &&
                        _uiState.value.currentKind == MediaKind.AUDIO
                    ) {
                        val fadeWindowMs = crossfadeSeconds * 1000L
                        val remainingMs = dur - pos
                        if (remainingMs in 1..fadeWindowMs) {
                            isCrossfadingOut = true
                            val factor = (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.05f, 1f)
                            p.volume = targetVolume * factor
                        } else if (isCrossfadingOut) {
                            isCrossfadingOut = false
                            p.volume = targetVolume
                        }
                    }

                    val prevProgress = _progressState.value
                    if (prevProgress.positionMs != pos || prevProgress.durationMs != dur) {
                        _progressState.value = PlaybackProgress(positionMs = pos, durationMs = dur)
                    }

                    val currentState = _uiState.value
                    if (currentState.isPlaying != playing ||
                        currentState.durationMs != dur ||
                        currentState.currentQueueIndex != queueIdx
                    ) {
                        _uiState.update {
                            it.copy(
                                isPlaying = playing,
                                durationMs = dur,
                                currentQueueIndex = queueIdx
                            )
                        }
                    }

                    tickCount++
                    if (tickCount % 10 == 0 && playing) {
                        persistSessionSnapshot()
                    }
                }
                delay(200L)
            }
        }
    }

    private fun syncFromPlayer(player: Player) {
        val currentItem = player.currentMediaItem
        val extras = currentItem?.mediaMetadata?.extras
        val mediaId = currentItem?.mediaId?.toLongOrNull()
        val kindStr = extras?.getString("kind") ?: MediaKind.AUDIO.name
        val kind = runCatching { MediaKind.valueOf(kindStr) }.getOrDefault(MediaKind.AUDIO)
        val queueItem = _uiState.value.queue.getOrNull(player.currentMediaItemIndex)
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = (player.duration.takeIf { it > 0 } ?: queueItem?.durationMs ?: 0L).coerceAtLeast(0L)

        _progressState.value = PlaybackProgress(positionMs = pos, durationMs = dur)

        _uiState.update { state ->
            state.copy(
                currentMediaId = mediaId ?: queueItem?.mediaId,
                currentKind = kind,
                currentTitle = currentItem?.mediaMetadata?.title?.toString()
                    ?: queueItem?.title ?: "",
                currentSubtitle = currentItem?.mediaMetadata?.artist?.toString()
                    ?: queueItem?.subtitle ?: "",
                currentArtUri = currentItem?.mediaMetadata?.artworkUri ?: queueItem?.artUri,
                currentContentUri = currentItem?.localConfiguration?.uri ?: queueItem?.contentUri,
                isPlaying = player.isPlaying,
                positionMs = pos,
                durationMs = dur,
                currentQueueIndex = player.currentMediaItemIndex,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = fromMedia3Repeat(player.repeatMode),
                volume = targetVolume
            )
        }
    }

    private fun persistSessionSnapshot() {
        val s = _uiState.value
        val id = s.currentMediaId ?: return
        val pos = _progressState.value.positionMs
        scope.launch {
            preferences.saveSession(
                mediaId = id,
                positionMs = pos,
                queueIndex = s.currentQueueIndex.coerceAtLeast(0),
                shuffle = s.shuffleEnabled,
                repeat = s.repeatMode,
                volume = targetVolume
            )
        }
    }

    private fun toMedia3Repeat(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun fromMedia3Repeat(mode: Int): RepeatMode = when (mode) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }

    private fun AudioTrack.toQueueItem(): QueueMediaItem = QueueMediaItem(
        mediaId = id,
        kind = MediaKind.AUDIO,
        title = title,
        subtitle = artist,
        durationMs = durationMs,
        contentUri = contentUri,
        artUri = albumArtUri,
        album = album
    )

    private fun VideoItem.toQueueItem(): QueueMediaItem = QueueMediaItem(
        mediaId = id,
        kind = MediaKind.VIDEO,
        title = title,
        subtitle = "$folderName · Vídeo",
        durationMs = durationMs,
        contentUri = contentUri,
        artUri = contentUri,
        album = folderName
    )

    private fun QueueMediaItem.toMediaItem(): MediaItem {
        val extras = Bundle().apply { putString("kind", kind.name) }
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setDisplayTitle(title)
            .setArtist(subtitle)
            .setSubtitle(subtitle)
            .setAlbumTitle(album.takeIf { it.isNotBlank() })
            .setArtworkUri(artUri)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId.toString())
            .setUri(contentUri)
            .setMediaMetadata(meta)
            .build()
    }
}

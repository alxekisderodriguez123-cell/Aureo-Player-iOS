package com.xanderai.lumaplayer.data.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.xanderai.lumaplayer.data.local.BackupRunStateEntity
import com.xanderai.lumaplayer.data.local.BackupTrackStateEntity
import com.xanderai.lumaplayer.data.local.ExcludedPathEntity
import com.xanderai.lumaplayer.data.local.FavoriteEntity
import com.xanderai.lumaplayer.data.local.LumaDatabase
import com.xanderai.lumaplayer.data.local.PlayHistoryEntity
import com.xanderai.lumaplayer.data.local.PlaylistEntity
import com.xanderai.lumaplayer.data.local.TrackMetadataOverrideEntity
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.MediaKind
import com.xanderai.lumaplayer.data.preferences.LumaPreferences
import com.xanderai.lumaplayer.data.repository.LumaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class LumaBackupManager(
    private val context: Context,
    private val database: LumaDatabase,
    private val repository: LumaRepository,
    private val preferences: LumaPreferences,
    val authManager: GoogleAuthManager = GoogleAuthManager(context),
    private val driveClient: GoogleDriveRestClient = GoogleDriveRestClient()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var activeJob: Job? = null

    @Volatile
    private var pauseRequested: Boolean = false

    private val _liveState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _liveState.asStateFlow()

    init {
        scope.launch {
            combine(
                preferences.settingsFlow,
                database.backupDao().observeRunState(),
                database.backupDao().observeTrackStates()
            ) { settings, runState, trackStates ->
                Triple(settings, runState, trackStates)
            }.collect { (settings, runState, trackStates) ->
                val failedCount = trackStates.count { it.syncStatus == "ERROR" || it.syncStatus == "PAUSED" }
                val syncedCount = trackStates.count { it.syncStatus == "SYNCED" }
                val errors = trackStates.filter { !it.errorMessage.isNullOrBlank() }
                    .take(6)
                    .map { "${it.fileName}: ${it.errorMessage}" }

                _liveState.update { current ->
                    val nextOp = when {
                        current.isBusy -> current.operationType
                        runState?.activeStatus == "PAUSED" -> SyncOperationType.PAUSED_BACKUP
                        else -> SyncOperationType.IDLE
                    }
                    current.copy(
                        account = GoogleAccountProfile(
                            email = settings.googleAccountEmail,
                            displayName = settings.googleAccountName,
                            photoUrl = settings.googleAccountPhotoUrl
                        ),
                        driveAuthorized = settings.driveAuthorized,
                        lastBackupAt = runState?.lastCompletedAt ?: 0L,
                        lastBackupSongs = runState?.lastCompletedSongs ?: 0,
                        lastBackupBytes = runState?.lastCompletedBytes ?: 0L,
                        autoBackupEnabled = settings.autoBackupEnabled,
                        autoBackupWifiOnly = settings.autoBackupWifiOnly,
                        autoBackupFrequency = settings.autoBackupFrequency,
                        operationType = nextOp,
                        syncedTracksCount = syncedCount,
                        pendingOrFailedCount = failedCount,
                        failedTrackMessages = errors
                    )
                }
            }
        }
    }

    fun isNetworkAvailable(requireWifi: Boolean = false): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return false
        return if (requireWifi) {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } else {
            true
        }
    }

    fun pauseBackup() {
        pauseRequested = true
        _liveState.update {
            if (it.operationType == SyncOperationType.BACKING_UP) {
                it.copy(
                    operationType = SyncOperationType.PAUSED_BACKUP,
                    currentPhaseLabel = "Pausando tras el bloque actual…"
                )
            } else it
        }
    }

    fun cancelActiveOperation() {
        pauseRequested = false
        activeJob?.cancel()
        activeJob = null
        scope.launch {
            val existing = database.backupDao().getRunStateSync() ?: BackupRunStateEntity()
            database.backupDao().upsertRunState(
                existing.copy(activeStatus = "IDLE", activeMessage = "Operación cancelada.")
            )
            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.IDLE,
                    currentPhaseLabel = "",
                    currentItemName = "",
                    lastStatusMessage = "Operación cancelada."
                )
            }
        }
    }

    fun clearStatusMessages() {
        _liveState.update { it.copy(lastError = null, lastStatusMessage = null) }
    }

    suspend fun onGoogleAccountSignedIn(profile: GoogleAccountProfile) {
        preferences.setGoogleAccountProfile(profile)
        _liveState.update {
            it.copy(
                account = profile,
                lastError = null,
                lastStatusMessage = "Cuenta vinculada: ${profile.email}"
            )
        }
    }

    suspend fun onDriveAuthorizationGranted() {
        preferences.setDriveAuthorized(true)
        _liveState.update {
            it.copy(
                driveAuthorized = true,
                lastError = null
            )
        }
    }

    suspend fun unlinkGoogleAccount() {
        pauseRequested = false
        activeJob?.cancel()
        activeJob = null
        LumaBackupWorker.cancel(context)
        authManager.signOut()
        preferences.clearGoogleAccount()
        database.backupDao().clearTrackStates()
        database.backupDao().upsertRunState(BackupRunStateEntity())
        _liveState.update {
            BackupUiState(lastStatusMessage = "Cuenta desvinculada. Tu música y playlists locales siguen intactas.")
        }
    }

    suspend fun updateAutoBackupConfig(
        enabled: Boolean,
        wifiOnly: Boolean,
        frequency: BackupFrequency
    ) {
        preferences.setAutoBackupEnabled(enabled)
        preferences.setAutoBackupWifiOnly(wifiOnly)
        preferences.setAutoBackupFrequency(frequency)
        if (enabled && preferences.settingsFlow.first().driveAuthorized) {
            LumaBackupWorker.schedule(context, wifiOnly, frequency)
        } else {
            LumaBackupWorker.cancel(context)
        }
    }

    fun launchBackupAsync(accessToken: String) {
        if (_liveState.value.isBusy) return
        activeJob = scope.launch {
            runBackupSuspend(accessToken)
        }
    }

    fun launchRestoreAsync(accessToken: String, summary: RemoteBackupSummary) {
        if (_liveState.value.isBusy) return
        activeJob = scope.launch {
            runRestoreSuspend(accessToken, summary)
        }
    }

    suspend fun loadAvailableBackups(accessToken: String): Result<List<RemoteBackupSummary>> = withContext(Dispatchers.IO) {
        _liveState.update { it.copy(isLoadingBackups = true, lastError = null) }
        try {
            if (!isNetworkAvailable(false)) {
                throw IllegalStateException("Sin conexión a internet para consultar Google Drive.")
            }
            val rootFolderId = driveClient.findOrCreateFolder(
                accessToken = accessToken,
                folderName = GoogleDriveRestClient.ROOT_BACKUP_FOLDER_NAME
            )
            val snapshotsFolderId = driveClient.findOrCreateFolder(
                accessToken = accessToken,
                folderName = GoogleDriveRestClient.SNAPSHOTS_SUBFOLDER_NAME,
                parentFolderId = rootFolderId
            )
            val files = driveClient.listFolderFiles(accessToken, snapshotsFolderId)
                .filter { it.name.endsWith(".json") }

            val summaries = files.mapNotNull { file ->
                val props = file.appProperties
                val backupId = props["lumaBackupId"]?.takeIf { it.isNotBlank() } ?: file.id
                val createdAt = props["lumaCreatedAt"]?.toLongOrNull() ?: 0L
                val songs = props["lumaSongs"]?.toIntOrNull()
                val totalBytes = props["lumaTotalBytes"]?.toLongOrNull()
                val device = props["lumaDevice"]?.takeIf { it.isNotBlank() } ?: "Dispositivo Android"

                if (songs != null && totalBytes != null && createdAt > 0L) {
                    RemoteBackupSummary(
                        backupId = backupId,
                        manifestFileId = file.id,
                        createdAt = createdAt,
                        deviceName = device,
                        totalSongs = songs,
                        totalBytes = totalBytes
                    )
                } else {
                    runCatching {
                        val raw = driveClient.downloadFileText(accessToken, file.id)
                        val m = BackupManifest.fromJsonString(raw)
                        RemoteBackupSummary(
                            backupId = m.backupId.ifBlank { file.id },
                            manifestFileId = file.id,
                            createdAt = m.createdAt,
                            deviceName = m.deviceName,
                            totalSongs = m.totalSongs,
                            totalBytes = m.totalBytes
                        )
                    }.getOrNull()
                }
            }.sortedByDescending { it.createdAt }

            _liveState.update {
                it.copy(
                    availableBackups = summaries,
                    isLoadingBackups = false
                )
            }
            Result.success(summaries)
        } catch (t: Throwable) {
            if (t is DriveUnauthorizedException) {
                preferences.setDriveAuthorized(false)
            }
            val msg = t.localizedMessage ?: "No se pudieron listar las copias en Google Drive."
            _liveState.update {
                it.copy(isLoadingBackups = false, lastError = msg)
            }
            Result.failure(t)
        }
    }

    suspend fun runBackupSuspend(accessToken: String): Boolean = syncMutex.withLock {
        pauseRequested = false
        val backupDao = database.backupDao()
        val prevRunState = backupDao.getRunStateSync() ?: BackupRunStateEntity()

        try {
            if (!isNetworkAvailable(false)) {
                throw IllegalStateException("Sin conexión a internet. Conéctate a Wi-Fi o datos móviles para realizar la copia.")
            }

            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.BACKING_UP,
                    currentPhaseLabel = "Analizando biblioteca local…",
                    currentItemName = "",
                    processedItems = 0,
                    totalItems = 0,
                    transferredBytes = 0L,
                    totalBytes = 0L,
                    lastError = null,
                    lastStatusMessage = null
                )
            }
            backupDao.upsertRunState(prevRunState.copy(activeStatus = "RUNNING", activeMessage = null))

            if (repository.audioTracks.value.isEmpty()) {
                repository.refreshLibrary()
            }
            val tracks = repository.audioTracks.value
            val totalLibraryBytes = tracks.sumOf { it.sizeBytes.coerceAtLeast(0L) }

            _liveState.update {
                it.copy(
                    currentPhaseLabel = "Conectando con Google Drive…",
                    totalItems = tracks.size,
                    totalBytes = totalLibraryBytes
                )
            }

            val rootFolderId = driveClient.findOrCreateFolder(
                accessToken, GoogleDriveRestClient.ROOT_BACKUP_FOLDER_NAME
            )
            val audioFolderId = driveClient.findOrCreateFolder(
                accessToken, GoogleDriveRestClient.AUDIO_SUBFOLDER_NAME, rootFolderId
            )
            val assetsFolderId = driveClient.findOrCreateFolder(
                accessToken, GoogleDriveRestClient.ASSETS_SUBFOLDER_NAME, rootFolderId
            )
            val snapshotsFolderId = driveClient.findOrCreateFolder(
                accessToken, GoogleDriveRestClient.SNAPSHOTS_SUBFOLDER_NAME, rootFolderId
            )

            // Check storage quota before bulk upload
            val remainingQuota = driveClient.getRemainingQuotaBytes(accessToken)
            val existingStates = backupDao.getAllTrackStatesSync().associateBy { it.localTrackId }
            val estimatedPendingBytes = tracks.sumOf { t ->
                val st = existingStates[t.id]
                if (st != null && st.syncStatus == "SYNCED" && !st.driveFileId.isNullOrBlank() &&
                    st.sizeBytes == t.sizeBytes && st.dateModifiedSec == t.dateModifiedSec
                ) {
                    0L
                } else {
                    (t.sizeBytes - (st?.uploadedBytes ?: 0L)).coerceAtLeast(0L)
                }
            }
            if (remainingQuota != null && estimatedPendingBytes > remainingQuota + 2 * 1024 * 1024) {
                throw DriveQuotaException("Espacio insuficiente en Google Drive para los archivos pendientes.")
            }

            val manifestEntries = mutableListOf<BackupTrackManifestEntry>()
            val hashByTrackId = HashMap<Long, String>(tracks.size)
            val failedMessages = mutableListOf<String>()
            var completedBytes = 0L

            val overridesList = database.libraryConfigDao().getOverridesSync()
            val overridesMap = overridesList.associateBy { it.trackId }

            tracks.forEachIndexed { index, track ->
                if (pauseRequested) {
                    throw BackupPausedException()
                }

                val fileName = resolveTrackFileName(track)
                _liveState.update {
                    it.copy(
                        currentPhaseLabel = "Respaldando archivos de audio (${index + 1}/${tracks.size})",
                        currentItemName = track.title,
                        processedItems = index,
                        transferredBytes = completedBytes
                    )
                }

                val prev = existingStates[track.id]
                val stableHash = if (prev != null &&
                    prev.sizeBytes == track.sizeBytes &&
                    prev.dateModifiedSec == track.dateModifiedSec &&
                    prev.stableHash.isNotBlank()
                ) {
                    prev.stableHash
                } else {
                    driveClient.computeContentSha256(context.contentResolver, track.contentUri)
                }

                if (stableHash.isNullOrBlank()) {
                    val errMsg = "No se pudo leer el archivo de audio local."
                    failedMessages.add("$fileName: $errMsg")
                    backupDao.upsertTrackState(
                        BackupTrackStateEntity(
                            localTrackId = track.id,
                            stableHash = prev?.stableHash.orEmpty(),
                            fileName = fileName,
                            mimeType = track.mimeType,
                            sizeBytes = track.sizeBytes,
                            dateModifiedSec = track.dateModifiedSec,
                            relativePath = extractRelativeFolder(track),
                            driveFileId = prev?.driveFileId,
                            resumableUploadUri = prev?.resumableUploadUri,
                            uploadedBytes = prev?.uploadedBytes ?: 0L,
                            syncStatus = "ERROR",
                            errorMessage = errMsg
                        )
                    )
                    return@forEachIndexed
                }

                hashByTrackId[track.id] = stableHash

                // Fast incremental reuse if unchanged & already backed up
                var driveFileId = if (prev != null &&
                    prev.stableHash == stableHash &&
                    prev.syncStatus == "SYNCED" &&
                    !prev.driveFileId.isNullOrBlank()
                ) {
                    prev.driveFileId
                } else {
                    null
                }

                // Also check Drive by content hash so switching devices / reinstalling skips duplicates
                if (driveFileId.isNullOrBlank()) {
                    val remoteExisting = runCatching {
                        driveClient.findFileByHashInFolder(accessToken, audioFolderId, stableHash)
                    }.getOrNull()
                    if (remoteExisting != null) {
                        driveFileId = remoteExisting.id
                    }
                }

                if (driveFileId.isNullOrBlank()) {
                    var resumableUri = if (prev?.stableHash == stableHash) prev.resumableUploadUri else null
                    val initialUploaded = if (prev?.stableHash == stableHash) prev.uploadedBytes else 0L

                    backupDao.upsertTrackState(
                        BackupTrackStateEntity(
                            localTrackId = track.id,
                            stableHash = stableHash,
                            fileName = fileName,
                            mimeType = track.mimeType,
                            sizeBytes = track.sizeBytes,
                            dateModifiedSec = track.dateModifiedSec,
                            relativePath = extractRelativeFolder(track),
                            driveFileId = null,
                            resumableUploadUri = resumableUri,
                            uploadedBytes = initialUploaded,
                            syncStatus = "UPLOADING",
                            errorMessage = null
                        )
                    )

                    val uploadedMeta = try {
                        uploadTrackWithRetry(
                            accessToken = accessToken,
                            audioFolderId = audioFolderId,
                            track = track,
                            fileName = fileName,
                            stableHash = stableHash,
                            existingSessionUri = resumableUri,
                            onSessionCreated = { newUri ->
                                resumableUri = newUri
                                backupDao.upsertTrackState(
                                    BackupTrackStateEntity(
                                        localTrackId = track.id,
                                        stableHash = stableHash,
                                        fileName = fileName,
                                        mimeType = track.mimeType,
                                        sizeBytes = track.sizeBytes,
                                        dateModifiedSec = track.dateModifiedSec,
                                        relativePath = extractRelativeFolder(track),
                                        driveFileId = null,
                                        resumableUploadUri = newUri,
                                        uploadedBytes = 0L,
                                        syncStatus = "UPLOADING",
                                        errorMessage = null
                                    )
                                )
                            },
                            onChunkProgress = { uploadedBytes ->
                                _liveState.update { st ->
                                    st.copy(transferredBytes = completedBytes + uploadedBytes)
                                }
                                backupDao.upsertTrackState(
                                    BackupTrackStateEntity(
                                        localTrackId = track.id,
                                        stableHash = stableHash,
                                        fileName = fileName,
                                        mimeType = track.mimeType,
                                        sizeBytes = track.sizeBytes,
                                        dateModifiedSec = track.dateModifiedSec,
                                        relativePath = extractRelativeFolder(track),
                                        driveFileId = null,
                                        resumableUploadUri = resumableUri,
                                        uploadedBytes = uploadedBytes,
                                        syncStatus = "UPLOADING",
                                        errorMessage = null
                                    )
                                )
                            }
                        )
                    } catch (p: BackupPausedException) {
                        val currentEntity = backupDao.getTrackState(track.id)
                        if (currentEntity != null) {
                            backupDao.upsertTrackState(
                                currentEntity.copy(syncStatus = "PAUSED", errorMessage = null)
                            )
                        }
                        throw p
                    } catch (fatal: DriveUnauthorizedException) {
                        throw fatal
                    } catch (fatal: DriveQuotaException) {
                        throw fatal
                    } catch (t: Throwable) {
                        val errMsg = t.localizedMessage ?: "Error al subir el archivo."
                        failedMessages.add("$fileName: $errMsg")
                        val currentEntity = backupDao.getTrackState(track.id)
                        backupDao.upsertTrackState(
                            BackupTrackStateEntity(
                                localTrackId = track.id,
                                stableHash = stableHash,
                                fileName = fileName,
                                mimeType = track.mimeType,
                                sizeBytes = track.sizeBytes,
                                dateModifiedSec = track.dateModifiedSec,
                                relativePath = extractRelativeFolder(track),
                                driveFileId = null,
                                resumableUploadUri = currentEntity?.resumableUploadUri ?: resumableUri,
                                uploadedBytes = currentEntity?.uploadedBytes ?: 0L,
                                syncStatus = "ERROR",
                                errorMessage = errMsg
                            )
                        )
                        null
                    }

                    if (uploadedMeta == null) return@forEachIndexed
                    driveFileId = uploadedMeta.id
                }

                backupDao.upsertTrackState(
                    BackupTrackStateEntity(
                        localTrackId = track.id,
                        stableHash = stableHash,
                        fileName = fileName,
                        mimeType = track.mimeType,
                        sizeBytes = track.sizeBytes,
                        dateModifiedSec = track.dateModifiedSec,
                        relativePath = extractRelativeFolder(track),
                        driveFileId = driveFileId,
                        resumableUploadUri = null,
                        uploadedBytes = track.sizeBytes,
                        syncStatus = "SYNCED",
                        errorMessage = null
                    )
                )

                completedBytes += track.sizeBytes.coerceAtLeast(0L)

                // Handle custom cover upload if track has one
                val override = overridesMap[track.id]
                var customCoverDriveId: String? = null
                var customCoverName: String? = null
                val coverFile = override?.customCoverPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                if (coverFile != null) {
                    customCoverName = coverFile.name
                    customCoverDriveId = uploadAssetFileIfNeeded(
                        accessToken = accessToken,
                        assetsFolderId = assetsFolderId,
                        file = coverFile,
                        mimeType = "image/jpeg"
                    )
                }

                manifestEntries.add(
                    BackupTrackManifestEntry(
                        stableHash = stableHash,
                        fileName = fileName,
                        mimeType = track.mimeType,
                        sizeBytes = track.sizeBytes,
                        relativePath = extractRelativeFolder(track),
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs,
                        dateModifiedSec = track.dateModifiedSec,
                        driveFileId = driveFileId,
                        customCoverDriveFileId = customCoverDriveId,
                        customCoverFileName = customCoverName
                    )
                )
            }

            // Strict integrity rule: NEVER mark backup completed if any track failed!
            if (failedMessages.isNotEmpty()) {
                val summaryErr = "Copia incompleta: ${failedMessages.size} pista(s) con error. Corrige la conexión y vuelve a intentarlo."
                backupDao.upsertRunState(
                    prevRunState.copy(
                        rootFolderId = rootFolderId,
                        activeStatus = "ERROR",
                        activeMessage = summaryErr
                    )
                )
                _liveState.update {
                    it.copy(
                        operationType = SyncOperationType.IDLE,
                        currentPhaseLabel = "",
                        currentItemName = "",
                        lastError = summaryErr
                    )
                }
                return@withLock false
            }

            _liveState.update {
                it.copy(
                    currentPhaseLabel = "Subiendo metadatos, playlists y ajustes…",
                    currentItemName = "luma_manifest.json",
                    processedItems = tracks.size,
                    transferredBytes = completedBytes
                )
            }

            // Upload custom background asset if configured
            val settings = preferences.settingsFlow.first()
            var customBgDriveId: String? = null
            var customBgName: String? = null
            val bgFile = settings.customBackgroundPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            if (bgFile != null) {
                customBgName = bgFile.name
                customBgDriveId = uploadAssetFileIfNeeded(
                    accessToken = accessToken,
                    assetsFolderId = assetsFolderId,
                    file = bgFile,
                    mimeType = "image/jpeg"
                )
            }

            // Build metadata sections mapped by stable SHA-256 track identities
            val favoriteIds = database.favoriteDao().observeFavoriteIds().first()
            val favoriteHashes = favoriteIds.mapNotNull { hashByTrackId[it] }.distinct()

            val playlists = repository.playlistsFlow.first()
            val backupPlaylists = playlists.map { pl ->
                val hashes = pl.tracks.mapNotNull { hashByTrackId[it.id] }
                val fallbacks = pl.tracks.map { it.title to it.artist }
                BackupPlaylistEntry(
                    name = pl.name,
                    createdAt = pl.createdAt,
                    trackHashes = hashes,
                    fallbackTitlesAndArtists = fallbacks
                )
            }

            val historyEntities = database.historyDao().observeHistory().first()
            val backupHistory = historyEntities
                .filter { it.kind == MediaKind.AUDIO.name }
                .mapNotNull { h ->
                    val hash = hashByTrackId[h.mediaId] ?: return@mapNotNull null
                    BackupHistoryEntry(
                        stableHash = hash,
                        playedAt = h.playedAt,
                        playCount = h.playCount
                    )
                }

            val entryByHash = manifestEntries.associateBy { it.stableHash }
            val backupOverrides = overridesList.mapNotNull { ov ->
                val hash = hashByTrackId[ov.trackId] ?: return@mapNotNull null
                val trackEntry = entryByHash[hash]
                BackupOverrideEntry(
                    stableHash = hash,
                    customTitle = ov.customTitle,
                    customArtist = ov.customArtist,
                    customAlbum = ov.customAlbum,
                    customCoverDriveFileId = trackEntry?.customCoverDriveFileId,
                    customCoverFileName = trackEntry?.customCoverFileName
                )
            }

            val rawOrders = repository.customOrdersFlow.first()
            val portableOrders = rawOrders.mapValues { (collectionKey, keys) ->
                if (collectionKey == "songs") {
                    keys.mapNotNull { itemKey ->
                        val id = itemKey.removePrefix("song_").toLongOrNull()
                        val hash = id?.let { hashByTrackId[it] }
                        if (hash != null) "hash_$hash" else null
                    }
                } else {
                    keys
                }
            }

            val excludedPaths = database.libraryConfigDao().getExcludedPathsSync().map { it.pathPrefix }

            val now = System.currentTimeMillis()
            val backupId = UUID.randomUUID().toString().take(12)
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
            val manifest = BackupManifest(
                backupId = backupId,
                createdAt = now,
                deviceName = deviceName,
                totalSongs = manifestEntries.size,
                totalBytes = totalLibraryBytes,
                tracks = manifestEntries,
                favoriteHashes = favoriteHashes,
                playlists = backupPlaylists,
                history = backupHistory,
                overrides = backupOverrides,
                customOrders = portableOrders,
                excludedPaths = excludedPaths,
                preferencesJson = preferences.exportSettingsJson(),
                equalizerJson = preferences.exportEqualizerJson(),
                customBackgroundDriveFileId = customBgDriveId,
                customBackgroundFileName = customBgName
            )

            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(now))
            val manifestFileName = "luma_manifest_$stamp.json"
            val manifestMeta = driveClient.uploadSmallJsonFile(
                accessToken = accessToken,
                folderId = snapshotsFolderId,
                fileName = manifestFileName,
                jsonContent = BackupManifest.toJsonString(manifest),
                appProperties = mapOf(
                    "lumaType" to "manifest",
                    "lumaBackupId" to backupId,
                    "lumaCreatedAt" to now.toString(),
                    "lumaSongs" to manifestEntries.size.toString(),
                    "lumaTotalBytes" to totalLibraryBytes.toString(),
                    "lumaDevice" to deviceName.take(64)
                )
            )

            backupDao.upsertRunState(
                BackupRunStateEntity(
                    id = 1,
                    rootFolderId = rootFolderId,
                    latestSnapshotFolderId = snapshotsFolderId,
                    manifestDriveFileId = manifestMeta.id,
                    lastCompletedAt = now,
                    lastCompletedSongs = manifestEntries.size,
                    lastCompletedBytes = totalLibraryBytes,
                    activeStatus = "IDLE",
                    activeMessage = "Copia completada correctamente"
                )
            )

            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.IDLE,
                    currentPhaseLabel = "",
                    currentItemName = "",
                    processedItems = tracks.size,
                    transferredBytes = totalLibraryBytes,
                    lastBackupAt = now,
                    lastBackupSongs = manifestEntries.size,
                    lastBackupBytes = totalLibraryBytes,
                    lastError = null,
                    lastStatusMessage = "Copia completa guardada (${manifestEntries.size} canciones)."
                )
            }
            true
        } catch (_: BackupPausedException) {
            backupDao.upsertRunState(
                prevRunState.copy(activeStatus = "PAUSED", activeMessage = "Copia pausada")
            )
            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.PAUSED_BACKUP,
                    currentPhaseLabel = "Copia en pausa",
                    lastStatusMessage = "Copia pausada. Puedes reanudarla desde donde quedó."
                )
            }
            false
        } catch (_: CancellationException) {
            backupDao.upsertRunState(prevRunState.copy(activeStatus = "IDLE", activeMessage = null))
            _liveState.update {
                it.copy(operationType = SyncOperationType.IDLE, currentPhaseLabel = "", currentItemName = "")
            }
            false
        } catch (t: Throwable) {
            if (t is DriveUnauthorizedException) {
                preferences.setDriveAuthorized(false)
            }
            val msg = t.localizedMessage ?: "No se pudo completar la copia de seguridad."
            backupDao.upsertRunState(prevRunState.copy(activeStatus = "ERROR", activeMessage = msg))
            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.IDLE,
                    currentPhaseLabel = "",
                    currentItemName = "",
                    lastError = msg
                )
            }
            false
        }
    }

    suspend fun runRestoreSuspend(
        accessToken: String,
        summary: RemoteBackupSummary
    ): Boolean = syncMutex.withLock {
        pauseRequested = false
        try {
            if (!isNetworkAvailable(false)) {
                throw IllegalStateException("Sin conexión a internet para restaurar desde Google Drive.")
            }

            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.RESTORING,
                    currentPhaseLabel = "Descargando manifiesto de copia…",
                    currentItemName = "",
                    processedItems = 0,
                    totalItems = summary.totalSongs,
                    transferredBytes = 0L,
                    totalBytes = summary.totalBytes,
                    lastError = null,
                    lastStatusMessage = null
                )
            }

            val rawManifest = driveClient.downloadFileText(accessToken, summary.manifestFileId)
            val manifest = BackupManifest.fromJsonString(rawManifest)

            _liveState.update {
                it.copy(
                    currentPhaseLabel = "Comprobando archivos existentes en el dispositivo…",
                    totalItems = manifest.tracks.size,
                    totalBytes = manifest.totalBytes
                )
            }

            repository.refreshLibrary()
            val localTracks = repository.audioTracks.value
            val localByHash = mutableMapOf<String, AudioTrack>()
            val candidateSizes = manifest.tracks.map { it.sizeBytes }.toSet()

            localTracks.forEach { lt ->
                if (lt.sizeBytes in candidateSizes) {
                    val existingState = database.backupDao().getTrackState(lt.id)
                    val hash = if (existingState != null &&
                        existingState.sizeBytes == lt.sizeBytes &&
                        existingState.dateModifiedSec == lt.dateModifiedSec &&
                        existingState.stableHash.isNotBlank()
                    ) {
                        existingState.stableHash
                    } else {
                        driveClient.computeContentSha256(context.contentResolver, lt.contentUri)
                    }
                    if (!hash.isNullOrBlank()) {
                        localByHash.putIfAbsent(hash, lt)
                    }
                }
            }

            var downloadedCount = 0
            var skippedExistingCount = 0
            var failedDownloads = 0
            var processedBytes = 0L
            val restoredNewPaths = mutableListOf<String>()
            val hashToRestoredUri = mutableMapOf<String, Uri>()

            manifest.tracks.forEachIndexed { idx, entry ->
                val existingLocal = localByHash[entry.stableHash]
                if (existingLocal != null) {
                    skippedExistingCount++
                    processedBytes += entry.sizeBytes.coerceAtLeast(0L)
                    hashToRestoredUri[entry.stableHash] = existingLocal.contentUri
                    _liveState.update {
                        it.copy(
                            currentPhaseLabel = "Verificando biblioteca (${idx + 1}/${manifest.tracks.size})",
                            currentItemName = entry.title,
                            processedItems = idx + 1,
                            transferredBytes = processedBytes
                        )
                    }
                    return@forEachIndexed
                }

                if (entry.driveFileId.isBlank()) {
                    failedDownloads++
                    return@forEachIndexed
                }

                _liveState.update {
                    it.copy(
                        currentPhaseLabel = "Restaurando canciones (${idx + 1}/${manifest.tracks.size})",
                        currentItemName = entry.title,
                        processedItems = idx,
                        transferredBytes = processedBytes
                    )
                }

                val restoredUri = downloadAudioTrackToDevice(
                    accessToken = accessToken,
                    entry = entry,
                    onBytesRead = { bytesNow ->
                        _liveState.update { st ->
                            st.copy(transferredBytes = processedBytes + bytesNow)
                        }
                    },
                    onFilePathWritten = { path -> restoredNewPaths.add(path) }
                )

                if (restoredUri != null) {
                    downloadedCount++
                    processedBytes += entry.sizeBytes.coerceAtLeast(0L)
                    hashToRestoredUri[entry.stableHash] = restoredUri
                } else {
                    failedDownloads++
                }
            }

            if (restoredNewPaths.isNotEmpty() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                MediaScannerConnection.scanFile(
                    context,
                    restoredNewPaths.toTypedArray(),
                    null,
                    null
                )
            }

            _liveState.update {
                it.copy(
                    currentPhaseLabel = "Restaurando playlists, favoritos y ajustes…",
                    currentItemName = ""
                )
            }

            repository.refreshLibrary()
            val refreshedTracks = repository.audioTracks.value
            val finalHashToTrack = mutableMapOf<String, AudioTrack>()

            // Map tracks matched before download + newly restored URIs
            localByHash.forEach { (h, oldTrack) ->
                refreshedTracks.find { it.id == oldTrack.id }?.let { finalHashToTrack[h] = it }
            }
            hashToRestoredUri.forEach { (h, uri) ->
                val uriId = runCatching { ContentUris.parseId(uri) }.getOrNull()
                val match = refreshedTracks.find {
                    it.contentUri == uri || (uriId != null && it.id == uriId)
                }
                if (match != null) {
                    finalHashToTrack[h] = match
                }
            }

            // Fallback match for any remaining entries by exact filename + size or title + artist + size
            manifest.tracks.forEach { entry ->
                if (finalHashToTrack.containsKey(entry.stableHash)) return@forEach
                val fallback = refreshedTracks.find { t ->
                    (t.sizeBytes == entry.sizeBytes && t.title.equals(entry.title, ignoreCase = true)) ||
                        (t.title.equals(entry.title, ignoreCase = true) && t.artist.equals(entry.artist, ignoreCase = true))
                }
                if (fallback != null) {
                    val computed = driveClient.computeContentSha256(context.contentResolver, fallback.contentUri)
                    if (computed == entry.stableHash) {
                        finalHashToTrack[entry.stableHash] = fallback
                    }
                }
            }

            // Record BackupTrackStateEntity for restored tracks so future backups are incremental
            manifest.tracks.forEach { entry ->
                val matched = finalHashToTrack[entry.stableHash] ?: return@forEach
                database.backupDao().upsertTrackState(
                    BackupTrackStateEntity(
                        localTrackId = matched.id,
                        stableHash = entry.stableHash,
                        fileName = resolveTrackFileName(matched),
                        mimeType = matched.mimeType,
                        sizeBytes = matched.sizeBytes,
                        dateModifiedSec = matched.dateModifiedSec,
                        relativePath = entry.relativePath,
                        driveFileId = entry.driveFileId,
                        resumableUploadUri = null,
                        uploadedBytes = matched.sizeBytes,
                        syncStatus = "SYNCED",
                        errorMessage = null
                    )
                )
            }

            // Restore favorites
            manifest.favoriteHashes.forEach { hash ->
                val track = finalHashToTrack[hash] ?: return@forEach
                database.favoriteDao().addFavorite(FavoriteEntity(trackId = track.id))
            }

            // Restore playlists safely (preserve existing playlists unless empty/matching)
            val existingPlaylists = repository.playlistsFlow.first()
            manifest.playlists.forEach { backupPl ->
                val orderedIds = backupPl.trackHashes.mapIndexedNotNull { i, h ->
                    finalHashToTrack[h]?.id ?: run {
                        val fb = backupPl.fallbackTitlesAndArtists.getOrNull(i)
                        if (fb != null) {
                            refreshedTracks.find {
                                it.title.equals(fb.first, ignoreCase = true) &&
                                    it.artist.equals(fb.second, ignoreCase = true)
                            }?.id
                        } else null
                    }
                }.distinct()

                val existingSameName = existingPlaylists.find { it.name.equals(backupPl.name, ignoreCase = true) }
                val targetPlaylistId = existingSameName?.id ?: database.playlistDao().insertPlaylist(
                    PlaylistEntity(name = backupPl.name, createdAt = backupPl.createdAt)
                )
                if (targetPlaylistId > 0L && orderedIds.isNotEmpty()) {
                    val existingIds = existingSameName?.tracks?.map { it.id }.orEmpty()
                    val merged = (existingIds + orderedIds).distinct()
                    database.playlistDao().replacePlaylistOrder(targetPlaylistId, merged)
                }
            }

            // Restore play history
            manifest.history.forEach { h ->
                val track = finalHashToTrack[h.stableHash] ?: return@forEach
                val current = database.historyDao().getById(track.id)
                if (current == null || h.playedAt > current.playedAt) {
                    database.historyDao().upsert(
                        PlayHistoryEntity(
                            mediaId = track.id,
                            kind = MediaKind.AUDIO.name,
                            playedAt = h.playedAt,
                            playCount = maxOf(current?.playCount ?: 0, h.playCount)
                        )
                    )
                }
            }

            // Restore metadata overrides & custom track covers
            val coversDir = File(context.filesDir, "custom_covers").apply { mkdirs() }
            manifest.overrides.forEach { ov ->
                val track = finalHashToTrack[ov.stableHash] ?: return@forEach
                var restoredCoverPath: String? = null
                if (!ov.customCoverDriveFileId.isNullOrBlank()) {
                    val safeCoverName = sanitizeFileName(
                        ov.customCoverFileName ?: "cover_${track.id}.jpg",
                        fallback = "cover_${track.id}.jpg"
                    )
                    val destCover = File(coversDir, "restored_${track.id}_$safeCoverName")
                    runCatching {
                        FileOutputStream(destCover).use { out ->
                            driveClient.downloadFileStreamed(
                                accessToken = accessToken,
                                fileId = ov.customCoverDriveFileId,
                                destination = out,
                                onBytesRead = {}
                            )
                        }
                        if (destCover.length() > 0L) restoredCoverPath = destCover.absolutePath
                    }
                }
                database.libraryConfigDao().upsertOverride(
                    TrackMetadataOverrideEntity(
                        trackId = track.id,
                        customTitle = ov.customTitle,
                        customArtist = ov.customArtist,
                        customAlbum = ov.customAlbum,
                        customCoverPath = restoredCoverPath
                    )
                )
            }

            // Restore custom orders
            manifest.customOrders.forEach { (collectionKey, itemKeys) ->
                val mappedKeys = if (collectionKey == "songs") {
                    itemKeys.mapNotNull { key ->
                        val hash = key.removePrefix("hash_")
                        finalHashToTrack[hash]?.let { "song_${it.id}" }
                    }
                } else {
                    itemKeys
                }
                if (mappedKeys.isNotEmpty()) {
                    database.customOrderDao().replaceOrder(collectionKey, mappedKeys)
                }
            }

            // Restore excluded paths
            manifest.excludedPaths.forEach { prefix ->
                database.libraryConfigDao().addExcludedPath(ExcludedPathEntity(pathPrefix = prefix))
            }

            // Restore custom background image if present
            var restoredBgPath: String? = null
            if (!manifest.customBackgroundDriveFileId.isNullOrBlank()) {
                val bgDir = File(context.filesDir, "custom_backgrounds").apply { mkdirs() }
                val destBg = File(bgDir, "luma_bg_restored_${System.currentTimeMillis()}.jpg")
                runCatching {
                    FileOutputStream(destBg).use { out ->
                        driveClient.downloadFileStreamed(
                            accessToken = accessToken,
                            fileId = manifest.customBackgroundDriveFileId,
                            destination = out,
                            onBytesRead = {}
                        )
                    }
                    if (destBg.length() > 0L) restoredBgPath = destBg.absolutePath
                }
            }

            preferences.importPreferencesFromJson(
                settingsObj = manifest.preferencesJson,
                eqObj = manifest.equalizerJson,
                restoredBackgroundPath = restoredBgPath
            )

            repository.refreshLibrary()

            val msg = buildString {
                append("Restauración completada: $downloadedCount descargadas")
                if (skippedExistingCount > 0) append(", $skippedExistingCount ya existían en el dispositivo")
                if (failedDownloads > 0) append(", $failedDownloads con error")
                append(".")
            }
            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.IDLE,
                    currentPhaseLabel = "",
                    currentItemName = "",
                    processedItems = manifest.tracks.size,
                    transferredBytes = manifest.totalBytes,
                    lastError = if (failedDownloads > 0) "$failedDownloads archivo(s) no se pudieron descargar." else null,
                    lastStatusMessage = msg
                )
            }
            failedDownloads == 0
        } catch (_: CancellationException) {
            _liveState.update {
                it.copy(operationType = SyncOperationType.IDLE, currentPhaseLabel = "", currentItemName = "")
            }
            false
        } catch (t: Throwable) {
            if (t is DriveUnauthorizedException) {
                preferences.setDriveAuthorized(false)
            }
            val msg = t.localizedMessage ?: "Error al restaurar la copia de seguridad."
            _liveState.update {
                it.copy(
                    operationType = SyncOperationType.IDLE,
                    currentPhaseLabel = "",
                    currentItemName = "",
                    lastError = msg
                )
            }
            false
        }
    }

    private suspend fun uploadTrackWithRetry(
        accessToken: String,
        audioFolderId: String,
        track: AudioTrack,
        fileName: String,
        stableHash: String,
        existingSessionUri: String?,
        onSessionCreated: suspend (String) -> Unit,
        onChunkProgress: suspend (Long) -> Unit
    ): DriveFileMetadata {
        return try {
            driveClient.uploadLocalFileResumable(
                accessToken = accessToken,
                folderId = audioFolderId,
                fileName = fileName,
                mimeType = track.mimeType.ifBlank { "audio/mpeg" },
                totalBytes = track.sizeBytes,
                sha256 = stableHash,
                existingSessionUri = existingSessionUri,
                onSessionCreated = onSessionCreated,
                onChunkProgress = onChunkProgress,
                shouldPause = { pauseRequested },
                openStream = { context.contentResolver.openInputStream(track.contentUri) }
            )
        } catch (_: DriveResumableSessionExpiredException) {
            driveClient.uploadLocalFileResumable(
                accessToken = accessToken,
                folderId = audioFolderId,
                fileName = fileName,
                mimeType = track.mimeType.ifBlank { "audio/mpeg" },
                totalBytes = track.sizeBytes,
                sha256 = stableHash,
                existingSessionUri = null,
                onSessionCreated = onSessionCreated,
                onChunkProgress = onChunkProgress,
                shouldPause = { pauseRequested },
                openStream = { context.contentResolver.openInputStream(track.contentUri) }
            )
        }
    }

    private suspend fun uploadAssetFileIfNeeded(
        accessToken: String,
        assetsFolderId: String,
        file: File,
        mimeType: String
    ): String? {
        val hash = computeFileSha256(file) ?: return null
        val existing = runCatching {
            driveClient.findFileByHashInFolder(accessToken, assetsFolderId, hash)
        }.getOrNull()
        if (existing != null) return existing.id

        return runCatching {
            driveClient.uploadLocalFileResumable(
                accessToken = accessToken,
                folderId = assetsFolderId,
                fileName = sanitizeFileName(file.name, "asset.jpg"),
                mimeType = mimeType,
                totalBytes = file.length(),
                sha256 = hash,
                existingSessionUri = null,
                onSessionCreated = {},
                onChunkProgress = {},
                shouldPause = { pauseRequested },
                openStream = { FileInputStream(file) }
            ).id
        }.getOrNull()
    }

    private suspend fun downloadAudioTrackToDevice(
        accessToken: String,
        entry: BackupTrackManifestEntry,
        onBytesRead: suspend (Long) -> Unit,
        onFilePathWritten: (String) -> Unit
    ): Uri? {
        val cleanName = sanitizeFileName(entry.fileName, "track_${entry.stableHash.take(8)}.mp3")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relDir = "${Environment.DIRECTORY_MUSIC}/Aureo Player"
            val finalName = resolveUniqueDisplayNameQ(cleanName, relDir)
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, finalName)
                put(MediaStore.Audio.Media.MIME_TYPE, entry.mimeType.ifBlank { "audio/mpeg" })
                put(MediaStore.Audio.Media.TITLE, entry.title)
                put(MediaStore.Audio.Media.ARTIST, entry.artist)
                put(MediaStore.Audio.Media.ALBUM, entry.album)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relDir)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = context.contentResolver.insert(collection, values) ?: return null

            val downloadedHash = runCatching {
                context.contentResolver.openOutputStream(itemUri)?.use { out ->
                    driveClient.downloadFileStreamed(
                        accessToken = accessToken,
                        fileId = entry.driveFileId,
                        destination = out,
                        onBytesRead = onBytesRead
                    )
                }
            }.getOrNull()

            if (downloadedHash != entry.stableHash) {
                runCatching { context.contentResolver.delete(itemUri, null, null) }
                return null
            }

            val publishValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            context.contentResolver.update(itemUri, publishValues, null, null)
            return itemUri
        } else {
            val musicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "Aureo Player"
            ).apply { mkdirs() }
            val destFile = resolveUniqueLegacyFile(musicDir, cleanName)
            val downloadedHash = runCatching {
                FileOutputStream(destFile).use { out ->
                    driveClient.downloadFileStreamed(
                        accessToken = accessToken,
                        fileId = entry.driveFileId,
                        destination = out,
                        onBytesRead = onBytesRead
                    )
                }
            }.getOrNull()

            if (downloadedHash != entry.stableHash) {
                destFile.delete()
                return null
            }
            onFilePathWritten(destFile.absolutePath)
            return Uri.fromFile(destFile)
        }
    }

    private fun resolveUniqueDisplayNameQ(desiredName: String, relPath: String): String {
        val base = desiredName.substringBeforeLast('.', desiredName)
        val ext = desiredName.substringAfterLast('.', "").let { if (it.isNotBlank()) ".$it" else "" }
        var candidate = desiredName
        var counter = 1
        while (displayNameExistsInMediaStore(candidate, relPath) && counter < 200) {
            candidate = "${base}_$counter$ext"
            counter++
        }
        return candidate
    }

    private fun displayNameExistsInMediaStore(displayName: String, relPath: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val sel = "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND (${MediaStore.Audio.Media.RELATIVE_PATH} = ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} = ?)"
        return runCatching {
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                sel,
                arrayOf(displayName, "$relPath/", relPath),
                null
            )?.use { it.moveToFirst() } ?: false
        }.getOrDefault(false)
    }

    private fun resolveUniqueLegacyFile(dir: File, desiredName: String): File {
        val base = desiredName.substringBeforeLast('.', desiredName)
        val ext = desiredName.substringAfterLast('.', "").let { if (it.isNotBlank()) ".$it" else "" }
        var candidate = File(dir, desiredName)
        var counter = 1
        while (candidate.exists() && counter < 200) {
            candidate = File(dir, "${base}_$counter$ext")
            counter++
        }
        return candidate
    }

    private fun resolveTrackFileName(track: AudioTrack): String {
        val fromPath = track.filePath.substringAfterLast('/').substringAfterLast('\\')
        if (fromPath.isNotBlank()) return sanitizeFileName(fromPath, "track_${track.id}.mp3")
        val ext = when {
            track.mimeType.contains("flac", ignoreCase = true) -> "flac"
            track.mimeType.contains("wav", ignoreCase = true) -> "wav"
            track.mimeType.contains("ogg", ignoreCase = true) -> "ogg"
            track.mimeType.contains("mp4", ignoreCase = true) || track.mimeType.contains("aac", ignoreCase = true) -> "m4a"
            else -> "mp3"
        }
        return sanitizeFileName("${track.title}.$ext", "track_${track.id}.$ext")
    }

    private fun extractRelativeFolder(track: AudioTrack): String {
        if (track.filePath.isBlank()) return "Music"
        val normalized = track.filePath.replace('\\', '/')
        val musicIdx = normalized.indexOf("Music/", ignoreCase = true)
        return if (musicIdx >= 0) {
            normalized.substring(musicIdx).substringBeforeLast('/', "Music")
        } else {
            normalized.substringBeforeLast('/', "Music").substringAfterLast('/', "Music")
        }
    }

    private fun sanitizeFileName(raw: String, fallback: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim()
        return cleaned.ifBlank { fallback }.take(180)
    }

    private fun computeFileSha256(file: File): String? {
        return runCatching {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(32 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n == -1) break
                    digest.update(buf, 0, n)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }
}

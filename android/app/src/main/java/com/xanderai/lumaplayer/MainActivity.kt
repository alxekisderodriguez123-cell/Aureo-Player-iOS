package com.xanderai.lumaplayer

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.xanderai.lumaplayer.data.model.MediaKind
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.model.QueueMediaItem
import com.xanderai.lumaplayer.data.preferences.AppSettings
import com.xanderai.lumaplayer.data.repository.MediaLibraryNotifier
import com.xanderai.lumaplayer.ui.navigation.LumaNavHost
import com.xanderai.lumaplayer.ui.theme.LumaPlayerTheme
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var permissionState by mutableStateOf(MediaPermissionState())
    private var notificationPermissionGranted by mutableStateOf(true)
    private var pendingNotificationTab by mutableStateOf<String?>(null)
    private var mediaObserverJob: Job? = null
    private var notificationsPromptedThisSession = false
    private var isInPipMode by mutableStateOf(false)
    private var canAutoEnterPip by mutableStateOf(false)
    private var pipVideoWidth by mutableStateOf(16)
    private var pipVideoHeight by mutableStateOf(9)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val updated = readPermissionState(promptCompleted = true)
        val blocked = !updated.hasAnyAccess && !canShowAnyMediaRationale()
        permissionState = updated.copy(permanentlyDenied = blocked)
        notificationPermissionGranted = hasNotificationPermission()
        if (updated.hasAnyAccess) {
            refreshLibraryAndObserve()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermissionGranted = granted || hasNotificationPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as LumaApplication
        app.playbackController.connect()
        app.repository.ensureNotificationChannels()
        notificationPermissionGranted = hasNotificationPermission()

        val initial = readPermissionState(promptCompleted = false)
        permissionState = initial
        if (initial.hasAnyAccess) {
            permissionState = initial.copy(promptCompleted = true)
            lifecycleScope.launch {
                val autoScan = app.preferences.settingsFlow.first().autoScanOnStart
                requestNotificationPermissionAtStartupIfNeeded(app)
                startMediaObserverIfNeeded()
                if (autoScan || app.repository.audioTracks.value.isEmpty()) {
                    app.repository.refreshLibrary()
                }
            }
        } else {
            requestRequiredPermissions(includeNotifications = true)
        }

        handleIncomingIntent(intent)

        setContent {
            val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
            LumaPlayerTheme(settings = settings) {
                LumaNavHost(
                    app = app,
                    permissionState = permissionState,
                    isInPipMode = isInPipMode,
                    onEnterPip = { enterVideoPip() },
                    onPipEligibilityChanged = { eligible, width, height ->
                        canAutoEnterPip = eligible
                        if (width > 0 && height > 0) {
                            pipVideoWidth = width
                            pipVideoHeight = height
                        }
                    },
                    onRequestPermission = { requestRequiredPermissions(includeNotifications = true) },
                    onOpenAppSettings = { openAppSettings() },
                    notificationsPermissionGranted = notificationPermissionGranted,
                    onRequestNotificationPermission = { requestNotificationPermissionFromUi() },
                    pendingNotificationTab = pendingNotificationTab,
                    onConsumeNotificationTab = { pendingNotificationTab = null }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (canAutoEnterPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            enterVideoPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun enterVideoPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val w = pipVideoWidth.coerceAtLeast(1)
        val h = pipVideoHeight.coerceAtLeast(1)
        val ratio = w.toFloat() / h.toFloat()
        val safeRational = when {
            ratio < 0.42f -> Rational(42, 100)
            ratio > 2.39f -> Rational(239, 100)
            else -> Rational(w, h)
        }
        runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(safeRational)
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onResume() {
        super.onResume()
        notificationPermissionGranted = hasNotificationPermission()
        val prev = permissionState
        val current = readPermissionState(
            promptCompleted = prev.promptCompleted || checkAnyMediaPermission()
        )
        val blocked = !current.hasAnyAccess && current.promptCompleted && !canShowAnyMediaRationale()
        permissionState = current.copy(permanentlyDenied = blocked)

        if (current.hasAnyAccess && (
                !prev.hasAnyAccess ||
                    prev.audioGranted != current.audioGranted ||
                    prev.videoGranted != current.videoGranted ||
                    mediaObserverJob?.isActive != true
                )
        ) {
            refreshLibraryAndObserve()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val targetTab = intent?.getStringExtra(MediaLibraryNotifier.EXTRA_TARGET_TAB)
        if (!targetTab.isNullOrBlank()) {
            pendingNotificationTab = targetTab
            intent.removeExtra(MediaLibraryNotifier.EXTRA_TARGET_TAB)
        }
        handleExternalViewIntent(intent)
    }

    private fun handleExternalViewIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW) return
        val app = application as LumaApplication

        val mime = intent.type ?: contentResolver.getType(data) ?: ""
        val kind = if (mime.startsWith("video/")) MediaKind.VIDEO else MediaKind.AUDIO
        val title = data.lastPathSegment ?: "Archivo multimedia"
        val item = QueueMediaItem(
            mediaId = data.toString().hashCode().toLong(),
            kind = kind,
            title = title,
            subtitle = "Archivo externo",
            durationMs = 0L,
            contentUri = data,
            artUri = null
        )
        app.playbackController.playQueueItems(listOf(item), 0)
    }

    private fun refreshLibraryAndObserve() {
        val app = application as LumaApplication
        startMediaObserverIfNeeded()
        lifecycleScope.launch {
            app.repository.refreshLibrary()
        }
    }

    @OptIn(FlowPreview::class)
    private fun startMediaObserverIfNeeded() {
        if (mediaObserverJob?.isActive == true) return
        val app = application as LumaApplication
        mediaObserverJob = lifecycleScope.launch {
            app.repository.observeMediaStoreChanges()
                .debounce(1100L)
                .collect {
                    if (checkAnyMediaPermission()) {
                        app.repository.refreshLibrary()
                    }
                }
        }
    }

    private fun checkAnyMediaPermission(): Boolean {
        val st = readPermissionState(promptCompleted = permissionState.promptCompleted)
        return st.hasAnyAccess
    }

    private fun readPermissionState(promptCompleted: Boolean): MediaPermissionState {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val audioGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val videoGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            MediaPermissionState(
                audioGranted = audioGranted,
                videoGranted = videoGranted,
                promptCompleted = promptCompleted || audioGranted || videoGranted
            )
        } else {
            val storageGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            MediaPermissionState(
                audioGranted = storageGranted,
                videoGranted = storageGranted,
                promptCompleted = promptCompleted || storageGranted
            )
        }
    }

    private fun hasNotificationPermission(): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(this).areNotificationsEnabled()
    }

    private suspend fun requestNotificationPermissionAtStartupIfNeeded(app: LumaApplication) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionGranted = hasNotificationPermission()
            return
        }
        val alreadyRequested = app.preferences.wasNotificationPermissionRequested()
        if (!alreadyRequested && !notificationsPromptedThisSession) {
            notificationsPromptedThisSession = true
            app.preferences.setNotificationPermissionRequested(true)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestNotificationPermissionFromUi() {
        val app = application as LumaApplication
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionGranted = hasNotificationPermission()
            if (!notificationPermissionGranted) {
                openAppNotificationSettings()
            }
            return
        }
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionGranted = hasNotificationPermission()
            if (!notificationPermissionGranted) {
                openAppNotificationSettings()
            }
            return
        }
        lifecycleScope.launch {
            val wasRequested = app.preferences.wasNotificationPermissionRequested()
            val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
                this@MainActivity,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (!wasRequested || canShowRationale) {
                notificationsPromptedThisSession = true
                app.preferences.setNotificationPermissionRequested(true)
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings()
            }
        }
    }

    private fun canShowAnyMediaRationale(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.READ_MEDIA_AUDIO) ||
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun requestRequiredPermissions(includeNotifications: Boolean) {
        val app = application as LumaApplication
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
            }
            if (includeNotifications && !notificationsPromptedThisSession &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationsPromptedThisSession = true
                lifecycleScope.launch { app.preferences.setNotificationPermissionRequested(true) }
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (permissions.isEmpty()) {
            permissionState = readPermissionState(promptCompleted = true)
            refreshLibraryAndObserve()
        } else {
            permissionLauncher.launch(permissions.toTypedArray())
        }
    }

    private fun openAppNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { startActivity(intent) }.onFailure { openAppSettings() }
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}

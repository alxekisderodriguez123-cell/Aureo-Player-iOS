package com.xanderai.lumaplayer.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.xanderai.lumaplayer.data.model.YouTubePlayerStatus
import com.xanderai.lumaplayer.data.model.YouTubeVideoItem
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.YouTubeLogoBadge
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette

/**
 * Kept in proguard-rules.pro for R8 release builds.
 */
class YouTubeIFrameJsBridge(
    private val onStatusUpdate: (YouTubePlayerStatus) -> Unit,
    private val currentStatusProvider: () -> YouTubePlayerStatus
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onPlayerReady() {
        mainHandler.post {
            val current = currentStatusProvider()
            onStatusUpdate(
                current.copy(
                    isReady = true,
                    isBuffering = false,
                    errorCode = null,
                    errorMessage = null
                )
            )
        }
    }

    @JavascriptInterface
    fun onStateChange(stateCode: Int) {
        mainHandler.post {
            val current = currentStatusProvider()
            // YouTube IFrame Player states: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued
            onStatusUpdate(
                current.copy(
                    isReady = true,
                    isPlaying = stateCode == 1,
                    isBuffering = stateCode == 3,
                    hasEnded = stateCode == 0
                )
            )
        }
    }

    @JavascriptInterface
    fun onTimeUpdate(currentSec: Float, durationSec: Float) {
        mainHandler.post {
            val current = currentStatusProvider()
            onStatusUpdate(
                current.copy(
                    currentTimeSec = currentSec.coerceAtLeast(0f),
                    durationSec = durationSec.coerceAtLeast(0f)
                )
            )
        }
    }

    @JavascriptInterface
    fun onError(errorCode: Int) {
        mainHandler.post {
            val current = currentStatusProvider()
            onStatusUpdate(
                current.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorCode = errorCode,
                    errorMessage = mapIFrameErrorMessage(errorCode)
                )
            )
        }
    }

    private fun mapIFrameErrorMessage(code: Int): String = when (code) {
        2 -> "El identificador del vídeo no es válido."
        5 -> "El reproductor integrado no pudo cargar este formato HTML5."
        100 -> "El vídeo fue eliminado o está marcado como privado."
        101, 150 -> "El propietario del vídeo no permite la reproducción insertada en aplicaciones externas."
        152, 153 -> "No se pudo validar el origen del reproductor integrado. Intenta recargar."
        else -> "El reproductor de YouTube devolvió un error (código $code)."
    }
}

private val SAFE_YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")

private val ALLOWED_WEBVIEW_HOSTS = setOf(
    "www.youtube.com",
    "youtube.com",
    "m.youtube.com",
    "www.youtube-nocookie.com",
    "youtube-nocookie.com",
    "i.ytimg.com",
    "s.ytimg.com",
    "googlevideo.com"
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerScreen(
    videoId: String,
    videoItem: YouTubeVideoItem?,
    onBack: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val haptics = rememberLumaHaptics()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isCurrentlyLandscapeOrientation = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val cleanVideoId = remember(videoId) { videoId.trim() }
    val isValidId = remember(cleanVideoId) { SAFE_YOUTUBE_ID_REGEX.matches(cleanVideoId) }
    val originUrl = remember(context.packageName) { "https://${context.packageName}" }

    var playerStatus by remember(cleanVideoId) {
        mutableStateOf(YouTubePlayerStatus(videoId = cleanVideoId, isBuffering = true))
    }
    var reloadKey by remember(cleanVideoId) { mutableIntStateOf(0) }
    var isLandscape by remember { mutableStateOf(false) }

    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var fullscreenContainerRef by remember { mutableStateOf<FrameLayout?>(null) }

    val exitFullscreen: () -> Unit = {
        customViewCallback?.onCustomViewHidden()
        fullscreenContainerRef?.removeAllViews()
        customFullscreenView = null
        customViewCallback = null
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(act.window, act.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
        isLandscape = false
    }

    BackHandler(enabled = customFullscreenView != null || isLandscape) {
        if (customFullscreenView != null) {
            exitFullscreen()
        } else {
            isLandscape = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Keep screen on while the embedded YouTube screen is visible; pause cleanly when backgrounded
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.let { act ->
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    wv.evaluateJavascript(
                        "if (window.lumaYtPlayer && typeof window.lumaYtPlayer.pauseVideo === 'function') { window.lumaYtPlayer.pauseVideo(); }",
                        null
                    )
                    wv.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    wv.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isLandscape, customFullscreenView) {
        activity?.let { act ->
            if (isLandscape && customFullscreenView == null) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else if (!isLandscape && customFullscreenView == null) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val openExternalWatchPage: () -> Unit = {
        if (isValidId) {
            runCatching {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/watch?v=$cleanVideoId")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        if (customFullscreenView != null) {
                            exitFullscreen()
                        } else {
                            onBack()
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Volver a resultados",
                        tint = palette.textPrimary
                    )
                }

                YouTubeLogoBadge(width = 28.dp, height = 20.dp)

                Text(
                    text = videoItem?.title ?: "Reproductor de YouTube",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        haptics.tick()
                        isLandscape = !isLandscape
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = "Alternar orientación",
                        tint = palette.textSecondary
                    )
                }

                IconButton(
                    onClick = {
                        haptics.tick()
                        playerStatus = YouTubePlayerStatus(videoId = cleanVideoId, isBuffering = true)
                        reloadKey++
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Recargar reproductor",
                        tint = palette.textSecondary
                    )
                }
            }

            // Visible Embedded Official YouTube IFrame Player (>= 200x200 px guaranteed, zero overlay obstruction)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isCurrentlyLandscapeOrientation) Modifier.weight(1f)
                        else Modifier.aspectRatio(16f / 9f)
                    )
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (!isValidId) {
                    Text(
                        text = "Identificador de vídeo no válido.",
                        color = Color.White,
                        fontSize = 14.sp
                    )
                } else {
                    val iframeHtml = remember(cleanVideoId, originUrl, reloadKey) {
                        buildYouTubeIFrameHtml(
                            videoId = cleanVideoId,
                            originUrl = originUrl
                        )
                    }

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(AndroidColor.BLACK)

                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.loadsImagesAutomatically = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT

                                val jsBridge = YouTubeIFrameJsBridge(
                                    onStatusUpdate = { next -> playerStatus = next },
                                    currentStatusProvider = { playerStatus }
                                )
                                addJavascriptInterface(jsBridge, "LumaYouTubeBridge")

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUri = request?.url ?: return false
                                        val scheme = targetUri.scheme?.lowercase().orEmpty()
                                        if (scheme != "http" && scheme != "https") return true
                                        val host = targetUri.host?.lowercase().orEmpty()
                                        val isAllowedEmbed = host == ctx.packageName.lowercase() ||
                                            ALLOWED_WEBVIEW_HOSTS.any { host == it || host.endsWith(".$it") }
                                        val path = targetUri.path.orEmpty()
                                        if (isAllowedEmbed && (path.startsWith("/embed") || path.startsWith("/iframe_api") || path.startsWith("/s/") || host == ctx.packageName.lowercase())) {
                                            return false
                                        }
                                        // Open "Watch on YouTube" / legal links externally
                                        runCatching {
                                            ctx.startActivity(
                                                Intent(Intent.ACTION_VIEW, targetUri)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                        return true
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) {
                                            callback?.onCustomViewHidden()
                                            return
                                        }
                                        customViewCallback?.onCustomViewHidden()
                                        customFullscreenView = view
                                        customViewCallback = callback
                                        fullscreenContainerRef?.apply {
                                            removeAllViews()
                                            addView(
                                                view,
                                                FrameLayout.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                            )
                                        }
                                        activity?.let { act ->
                                            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                                            controller.systemBarsBehavior =
                                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                            controller.hide(WindowInsetsCompat.Type.systemBars())
                                        }
                                    }

                                    override fun onHideCustomView() {
                                        exitFullscreen()
                                    }
                                }

                                webViewRef = this
                                tag = "$cleanVideoId#$reloadKey"
                                loadDataWithBaseURL(originUrl, iframeHtml, "text/html", "UTF-8", null)
                            }
                        },
                        update = { wv ->
                            val expectedTag = "$cleanVideoId#$reloadKey"
                            if (wv.tag != expectedTag) {
                                wv.tag = expectedTag
                                wv.loadDataWithBaseURL(originUrl, iframeHtml, "text/html", "UTF-8", null)
                            }
                        }
                    )

                    DisposableEffect(cleanVideoId) {
                        onDispose {
                            webViewRef?.let { wv ->
                                wv.onPause()
                                wv.stopLoading()
                                wv.removeJavascriptInterface("LumaYouTubeBridge")
                                wv.loadUrl("about:blank")
                                wv.clearHistory()
                                wv.removeAllViews()
                                wv.destroy()
                            }
                            webViewRef = null
                        }
                    }
                }
            }

            // Below-player Metadata & Controls Scroll Area (shown in portrait so landscape gives full viewport to video)
            if (!isCurrentlyLandscapeOrientation) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                if (playerStatus.errorMessage != null) {
                    LiquidGlassCard(cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = palette.danger,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Error de reproducción",
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = playerStatus.errorMessage.orEmpty(),
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        playerStatus = YouTubePlayerStatus(videoId = cleanVideoId, isBuffering = true)
                                        reloadKey++
                                    }
                                ) {
                                    Text("Reintentar", color = palette.accentSecondary)
                                }
                                TextButton(onClick = openExternalWatchPage) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Abrir en navegador", color = palette.textPrimary)
                                }
                            }
                        }
                    }
                }

                // Metadata Card
                LiquidGlassCard(cornerRadius = 20.dp, tier = LumaGlassTier.CARD) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val stateLabel = when {
                            playerStatus.errorMessage != null -> "Error de carga"
                            playerStatus.isBuffering && !playerStatus.isReady -> "Cargando reproductor oficial…"
                            playerStatus.isPlaying -> "Reproduciendo en vivo / streaming"
                            playerStatus.hasEnded -> "Reproducción finalizada"
                            playerStatus.isReady -> "Listo para reproducir"
                            else -> "Conectando con YouTube…"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (playerStatus.isBuffering && !playerStatus.isReady) {
                                CircularProgressIndicator(
                                    color = palette.accentSecondary,
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                YouTubeLogoBadge(width = 24.dp, height = 16.dp)
                            }
                            Text(
                                text = stateLabel,
                                color = palette.accentSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (videoItem != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val thumb = videoItem.highThumbnailUrl.ifBlank { videoItem.thumbnailUrl }
                                if (thumb.isNotBlank()) {
                                    AsyncImage(
                                        model = thumb,
                                        contentDescription = videoItem.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 96.dp, height = 54.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = 0.35f))
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = videoItem.title,
                                        color = palette.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = videoItem.channelTitle.ifBlank { "Canal oficial de YouTube" },
                                        color = palette.textSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val stats = buildList {
                                if (videoItem.durationLabel.isNotBlank()) add(videoItem.durationLabel)
                                if (videoItem.viewCountLabel.isNotBlank()) add(videoItem.viewCountLabel)
                                if (videoItem.publishedLabel.isNotBlank()) add(videoItem.publishedLabel)
                            }
                            if (stats.isNotEmpty()) {
                                Text(
                                    text = stats.joinToString(" · "),
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )
                            }

                            if (videoItem.description.isNotBlank()) {
                                Text(
                                    text = videoItem.description,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = "Vídeo de YouTube ($cleanVideoId)",
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Local isolation note & quick return
                LiquidGlassCard(cornerRadius = 18.dp, tier = LumaGlassTier.ROW, enableBackdropBlur = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tu música y cola locales permanecen guardadas y pausadas sin cambios.",
                            color = palette.textMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.glassSurfaceStrong)
                                .clickable(onClick = openExternalWatchPage)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "YouTube",
                                color = palette.accentSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                }
            }
        }

        // Fullscreen container for YouTube IFrame WebChromeClient.onShowCustomView
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    visibility = View.GONE
                    fullscreenContainerRef = this
                }
            },
            update = { container ->
                container.visibility = if (customFullscreenView != null) View.VISIBLE else View.GONE
            }
        )
    }
}

private fun buildYouTubeIFrameHtml(
    videoId: String,
    originUrl: String
): String {
    val escapedOrigin = originUrl.replace("'", "")
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
            <meta name="referrer" content="strict-origin-when-cross-origin" />
            <style>
                html, body {
                    margin: 0;
                    padding: 0;
                    width: 100%;
                    height: 100%;
                    background-color: #000000;
                    overflow: hidden;
                }
                #yt-player {
                    width: 100%;
                    height: 100%;
                }
            </style>
        </head>
        <body>
            <div id="yt-player"></div>
            <script src="https://www.youtube.com/iframe_api"></script>
            <script>
                var lumaYtPlayer = null;
                var lumaPollTimer = null;

                function onYouTubeIframeAPIReady() {
                    lumaYtPlayer = new YT.Player('yt-player', {
                        width: '100%',
                        height: '100%',
                        videoId: '$videoId',
                        playerVars: {
                            'enablejsapi': 1,
                            'origin': '$escapedOrigin',
                            'playsinline': 1,
                            'rel': 0,
                            'modestbranding': 1,
                            'fs': 1,
                            'controls': 1
                        },
                        events: {
                            'onReady': function(event) {
                                if (window.LumaYouTubeBridge) {
                                    window.LumaYouTubeBridge.onPlayerReady();
                                }
                                startTimePolling();
                            },
                            'onStateChange': function(event) {
                                if (window.LumaYouTubeBridge) {
                                    window.LumaYouTubeBridge.onStateChange(event.data);
                                }
                            },
                            'onError': function(event) {
                                if (window.LumaYouTubeBridge) {
                                    window.LumaYouTubeBridge.onError(event.data);
                                }
                            }
                        }
                    });
                }

                function startTimePolling() {
                    if (lumaPollTimer) clearInterval(lumaPollTimer);
                    lumaPollTimer = setInterval(function() {
                        if (lumaYtPlayer && typeof lumaYtPlayer.getCurrentTime === 'function' && window.LumaYouTubeBridge) {
                            var cur = lumaYtPlayer.getCurrentTime() || 0;
                            var dur = lumaYtPlayer.getDuration() || 0;
                            window.LumaYouTubeBridge.onTimeUpdate(cur, dur);
                        }
                    }, 1000);
                }
            </script>
        </body>
        </html>
    """.trimIndent()
}

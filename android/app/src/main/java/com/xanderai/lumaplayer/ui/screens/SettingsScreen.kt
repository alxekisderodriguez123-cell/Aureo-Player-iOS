package com.xanderai.lumaplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.xanderai.lumaplayer.data.backup.BackupFrequency
import com.xanderai.lumaplayer.data.backup.BackupUiState
import com.xanderai.lumaplayer.data.backup.RemoteBackupSummary
import com.xanderai.lumaplayer.data.backup.SyncOperationType
import com.xanderai.lumaplayer.data.model.AccentPreset
import com.xanderai.lumaplayer.data.model.DuplicateGroup
import com.xanderai.lumaplayer.data.model.GestureSensitivity
import com.xanderai.lumaplayer.data.model.LibraryViewStyle
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.model.MotionIntensity
import com.xanderai.lumaplayer.data.model.QueueBehavior
import com.xanderai.lumaplayer.data.model.SleepTimerState
import com.xanderai.lumaplayer.data.model.ThemeMode
import com.xanderai.lumaplayer.data.model.VisualizerMode
import com.xanderai.lumaplayer.data.model.YouTubeFallbackSearchMode
import com.xanderai.lumaplayer.data.preferences.AppSettings
import com.xanderai.lumaplayer.data.repository.MediaDeleteHelper
import com.xanderai.lumaplayer.data.repository.ScanSummary
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.YouTubeLogoBadge
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    sleepTimer: SleepTimerState,
    scanSummary: ScanSummary,
    permissionState: MediaPermissionState,
    duplicates: List<DuplicateGroup>,
    excludedPaths: List<String>,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPreset: (AccentPreset) -> Unit,
    onPickCustomBackground: (Uri) -> Unit,
    onRemoveCustomBackground: () -> Unit,
    onSetBackgroundBlur: (Float) -> Unit,
    onSetBackgroundDim: (Float) -> Unit,
    onSetBackgroundBrightness: (Float) -> Unit,
    onSetCardTransparency: (Float) -> Unit,
    onSetGlassBlurLevel: (Float) -> Unit,
    onSetAnimationsEnabled: (Boolean) -> Unit,
    onSetMotionIntensity: (MotionIntensity) -> Unit,
    onSetReducedMotion: (Boolean) -> Unit,
    onSetBatterySaverMode: (Boolean) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetArtworkAnimationEnabled: (Boolean) -> Unit,
    onSetDynamicBackgroundEnabled: (Boolean) -> Unit,
    onSetLightingEffectsEnabled: (Boolean) -> Unit,
    onSetVisualizerEnabled: (Boolean) -> Unit,
    onSetGestureSensitivity: (GestureSensitivity) -> Unit,
    onSetCoverFlowEnabled: (Boolean) -> Unit = {},
    onSetLibraryViewStyle: (LibraryViewStyle) -> Unit = {},
    onSetTransitionSpeed: (Float) -> Unit = {},
    onSetCoverFlowPerspective: (Float) -> Unit = {},
    onSetCardScale: (Float) -> Unit = {},
    onSetVerticalStackEnabled: (Boolean) -> Unit = {},
    onSetVerticalStackPerspective: (Float) -> Unit = {},
    onSetVerticalStackCardScale: (Float) -> Unit = {},
    onSetVerticalStackOverlap: (Float) -> Unit = {},
    onSetVerticalStackSpeed: (Float) -> Unit = {},
    onSetVerticalStackMotionIntensity: (MotionIntensity) -> Unit = {},
    onSetPinchZoomEnabled: (Boolean) -> Unit = {},
    onSetReactiveBackgroundEnabled: (Boolean) -> Unit = {},
    onSetDynamicColorsEnabled: (Boolean) -> Unit = {},
    onSetLyricsAutoScrollEnabled: (Boolean) -> Unit = {},
    onSetLyricsKaraokeEnabled: (Boolean) -> Unit = {},
    onSetLyricsFontScale: (Float) -> Unit = {},
    onSetVideoEffectsEnabled: (Boolean) -> Unit = {},
    onSetGestureHapticsEnabled: (Boolean) -> Unit = {},
    onRestoreDefaultAppearance: () -> Unit,
    onSetBackgroundPlayback: (Boolean) -> Unit,
    onSetGaplessPlayback: (Boolean) -> Unit,
    onSetCrossfadeSeconds: (Int) -> Unit,
    onSetResumePlayback: (Boolean) -> Unit,
    onSetQueueBehavior: (QueueBehavior) -> Unit,
    onSetAutoScan: (Boolean) -> Unit,
    onScanNow: () -> Unit,
    onClearArtworkCache: () -> Unit,
    onRemoveExcludedPath: (String) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onSetVisualizerMode: (VisualizerMode) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onOpenEqualizer: () -> Unit,
    backupState: BackupUiState = BackupUiState(),
    canManageMediaDirectly: Boolean = false,
    onOpenManageMediaSettings: () -> Unit = {},
    onGoogleSignIn: () -> Unit = {},
    onAuthorizeDrive: () -> Unit = {},
    onUnlinkGoogleAccount: () -> Unit = {},
    onStartBackupNow: () -> Unit = {},
    onPauseBackup: () -> Unit = {},
    onCancelBackupOrRestore: () -> Unit = {},
    onLoadBackupsList: () -> Unit = {},
    onRestoreBackup: (RemoteBackupSummary) -> Unit = {},
    onSetAutoBackupEnabled: (Boolean) -> Unit = {},
    onSetAutoBackupWifiOnly: (Boolean) -> Unit = {},
    onSetAutoBackupFrequency: (BackupFrequency) -> Unit = {},
    onSetYouTubeFallbackMode: (YouTubeFallbackSearchMode) -> Unit = {}
) {
    val palette = LocalLumaPalette.current
    val haptics = rememberLumaHaptics()
    var showTimerDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showVisualizerDialog by remember { mutableStateOf(false) }
    var showQueueBehaviorDialog by remember { mutableStateOf(false) }
    var showDuplicatesDialog by remember { mutableStateOf(false) }
    var showExcludedDialog by remember { mutableStateOf(false) }
    var showRestorePickerDialog by remember { mutableStateOf(false) }
    var showUnlinkConfirmDialog by remember { mutableStateOf(false) }
    var selectedBackupForConfirm by remember { mutableStateOf<RemoteBackupSummary?>(null) }
    var showFailedTracksDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickCustomBackground(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .padding(bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Configuración",
            color = palette.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        // 1. APARIENCIA
        SectionLabel("Apariencia")

        LiquidGlassCard(cornerRadius = 22.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Tema", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(settings.themeMode.label, color = palette.textSecondary, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreviewTile(
                            label = "Claro",
                            selected = settings.themeMode == ThemeMode.LIGHT,
                            brush = Brush.linearGradient(listOf(Color(0xFFEAF2FF), Color(0xFF9AC2FF))),
                            onClick = { onSetThemeMode(ThemeMode.LIGHT) }
                        )
                        ThemePreviewTile(
                            label = "Oscuro",
                            selected = settings.themeMode == ThemeMode.DARK,
                            brush = Brush.linearGradient(listOf(Color(0xFF06122B), Color(0xFF193C7A))),
                            onClick = { onSetThemeMode(ThemeMode.DARK) }
                        )
                        ThemePreviewTile(
                            label = "Auto",
                            selected = settings.themeMode == ThemeMode.AUTO,
                            brush = Brush.linearGradient(listOf(Color(0xFFEAF2FF), Color(0xFF0A1D42))),
                            onClick = { onSetThemeMode(ThemeMode.AUTO) }
                        )
                    }
                }

                // Custom Background Selector
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Fondo personalizado", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val bgFile = settings.customBackgroundPath?.let { File(it) }?.takeIf { it.exists() }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.backgroundMid)
                                .border(1.dp, palette.glassHighlightBorder, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (bgFile != null) {
                                AsyncImage(
                                    model = bgFile,
                                    contentDescription = "Fondo actual",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = palette.textMuted)
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (bgFile != null) "Imagen de galería activa" else "Fondo dinámico predeterminado",
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Se conserva al reiniciar la aplicación",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }

                        TextButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Text(if (bgFile != null) "Cambiar" else "Elegir", color = palette.accentSecondary)
                        }
                        if (bgFile != null) {
                            IconButton(onClick = onRemoveCustomBackground) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar fondo", tint = palette.danger)
                            }
                        }
                    }
                }

                // Glass & Background Sliders
                SettingsSliderRow(
                    label = "Desenfoque del fondo",
                    valueLabel = "${(settings.backgroundBlur * 100).toInt()}%",
                    value = settings.backgroundBlur,
                    valueRange = 0f..1f,
                    onValueChange = onSetBackgroundBlur
                )
                SettingsSliderRow(
                    label = "Oscurecimiento",
                    valueLabel = "${(settings.backgroundDim * 100).toInt()}%",
                    value = settings.backgroundDim,
                    valueRange = 0.05f..0.85f,
                    onValueChange = onSetBackgroundDim
                )
                SettingsSliderRow(
                    label = "Brillo del fondo",
                    valueLabel = "${(settings.backgroundBrightness * 100).toInt()}%",
                    value = settings.backgroundBrightness,
                    valueRange = 0.45f..1.3f,
                    onValueChange = onSetBackgroundBrightness
                )
                SettingsSliderRow(
                    label = "Opacidad de tarjetas cristal",
                    valueLabel = "${(settings.cardTransparency * 100).toInt()}%",
                    value = settings.cardTransparency,
                    valueRange = 0.15f..1f,
                    onValueChange = onSetCardTransparency
                )

                SettingsSliderRow(
                    label = "Desenfoque del cristal (Liquid Glass)",
                    valueLabel = "${(settings.glassBlurLevel * 100).toInt()}%",
                    value = settings.glassBlurLevel,
                    valueRange = 0f..1f,
                    onValueChange = onSetGlassBlurLevel
                )

                // Accent colors
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Acento de color", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = settings.accentPreset == preset
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.primaryHex))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        haptics.tick()
                                        onSetAccentPreset(preset)
                                    }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.glassSurfaceStrong)
                        .clickable {
                            haptics.impact()
                            onRestoreDefaultAppearance()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Restaurar apariencia predeterminada",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 2. MOVIMIENTO Y EFECTOS
        SectionLabel("Movimiento, 3D y gestos")

        LiquidGlassCard(cornerRadius = 22.dp, tier = LumaGlassTier.CARD) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                SettingsToggleRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Animaciones globales",
                    subtitle = "Transiciones suaves entre pantallas, barras y controles",
                    checked = settings.animationsEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetAnimationsEnabled(it)
                    }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ViewCarousel, contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Estilo de visualización en bibliotecas",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    SegmentedChoiceRow(
                        options = listOf(
                            LibraryViewStyle.COVER_FLOW to "Cover Flow",
                            LibraryViewStyle.VERTICAL_WHEEL to "Rueda 3D",
                            LibraryViewStyle.TRADITIONAL to "Tradicional"
                        ),
                        selected = settings.libraryViewStyle,
                        onSelect = { style ->
                            haptics.tick()
                            onSetLibraryViewStyle(style)
                        }
                    )
                    Text(
                        text = settings.libraryViewStyle.subtitle,
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }

                if (settings.libraryViewStyle != LibraryViewStyle.TRADITIONAL) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        SettingsSliderRow(
                            label = if (settings.libraryViewStyle == LibraryViewStyle.VERTICAL_WHEEL) {
                                "Profundidad 3D Rueda Vertical"
                            } else {
                                "Profundidad 3D Cover Flow"
                            },
                            valueLabel = "${(settings.coverFlowPerspective * 100).toInt()}%",
                            value = settings.coverFlowPerspective,
                            valueRange = 0.25f..1.4f,
                            onValueChange = onSetCoverFlowPerspective
                        )
                        SettingsSliderRow(
                            label = "Tamaño de tarjetas",
                            valueLabel = "${(settings.cardScale * 100).toInt()}%",
                            value = settings.cardScale,
                            valueRange = 0.85f..1.2f,
                            onValueChange = onSetCardScale
                        )
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    SettingsSliderRow(
                        label = "Velocidad de transiciones",
                        valueLabel = "${String.format("%.1f", settings.transitionSpeed)}×",
                        value = settings.transitionSpeed,
                        valueRange = 0.55f..1.50f,
                        onValueChange = onSetTransitionSpeed
                    )
                }

                // Independent Vertical 3D Stack Carousel controls
                SettingsToggleRow(
                    icon = Icons.Rounded.Layers,
                    title = "Carrusel vertical 3D",
                    subtitle = "Tarjetas apiladas y superpuestas con perspectiva 3D e inercia natural",
                    checked = settings.verticalStackEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetVerticalStackEnabled(it)
                    }
                )

                if (settings.verticalStackEnabled) {
                    LiquidGlassCard(
                        cornerRadius = 16.dp,
                        tier = LumaGlassTier.ROW,
                        enableBackdropBlur = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SettingsSliderRow(
                                label = "Intensidad de profundidad y perspectiva",
                                valueLabel = "${(settings.verticalStackPerspective * 100).toInt()}%",
                                value = settings.verticalStackPerspective,
                                valueRange = 0.25f..1.45f,
                                onValueChange = onSetVerticalStackPerspective
                            )
                            SettingsSliderRow(
                                label = "Escala de las tarjetas",
                                valueLabel = "${(settings.verticalStackCardScale * 100).toInt()}%",
                                value = settings.verticalStackCardScale,
                                valueRange = 0.85f..1.20f,
                                onValueChange = onSetVerticalStackCardScale
                            )
                            SettingsSliderRow(
                                label = "Grado de superposición",
                                valueLabel = "${(settings.verticalStackOverlap * 100).toInt()}%",
                                value = settings.verticalStackOverlap,
                                valueRange = 0f..0.75f,
                                onValueChange = onSetVerticalStackOverlap
                            )
                            SettingsSliderRow(
                                label = "Velocidad de animaciones",
                                valueLabel = "${String.format("%.1f", settings.verticalStackSpeed)}×",
                                value = settings.verticalStackSpeed,
                                valueRange = 0.55f..1.50f,
                                onValueChange = onSetVerticalStackSpeed
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Intensidad del movimiento",
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                SegmentedChoiceRow(
                                    options = MotionIntensity.entries.map { it to it.label },
                                    selected = settings.verticalStackMotionIntensity,
                                    onSelect = {
                                        haptics.tick()
                                        onSetVerticalStackMotionIntensity(it)
                                    }
                                )
                            }
                        }
                    }
                }

                SettingsToggleRow(
                    icon = Icons.Rounded.ZoomIn,
                    title = "Zoom dinámico con dos dedos",
                    subtitle = "Pellizca para ajustar densidad y tamaño con transición progresiva",
                    checked = settings.pinchZoomEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetPinchZoomEnabled(it)
                    }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.ColorLens,
                    title = "Colores dinámicos de carátula",
                    subtitle = "Adapta visualizador, botones y resaltado a los colores del álbum",
                    checked = settings.dynamicColorsEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetDynamicColorsEnabled(it)
                    }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.BlurOn,
                    title = "Fondo reactivo al ritmo",
                    subtitle = "Pulso sutil de graves y luz ambiental en el reproductor",
                    checked = settings.reactiveBackgroundEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetReactiveBackgroundEnabled(it)
                    }
                )

                // Motion intensity selector
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Intensidad de efectos de movimiento",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    SegmentedChoiceRow(
                        options = MotionIntensity.entries.map { it to it.label },
                        selected = settings.motionIntensity,
                        onSelect = {
                            haptics.tick()
                            onSetMotionIntensity(it)
                        }
                    )
                }

                // Gesture sensitivity selector
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Swipe, contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sensibilidad de gestos al deslizar",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    SegmentedChoiceRow(
                        options = GestureSensitivity.entries.map { it to it.label },
                        selected = settings.gestureSensitivity,
                        onSelect = {
                            haptics.tick()
                            onSetGestureSensitivity(it)
                        }
                    )
                }

                SettingsToggleRow(
                    icon = Icons.Rounded.Vibration,
                    title = "Efectos hápticos generales",
                    subtitle = "Respuesta táctil en botones, pestañas, favoritos y cola",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = {
                        onSetHapticsEnabled(it)
                        if (it) haptics.impact()
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "Háptica en gestos y reordenamiento",
                    subtitle = "Vibración sutil al cambiar pista, abrir letra o arrastrar elementos",
                    checked = settings.gestureHapticsEnabled,
                    onCheckedChange = {
                        onSetGestureHapticsEnabled(it)
                        if (it) haptics.tick()
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.VideoSettings,
                    title = "Gestos táctiles en reproductor de vídeo",
                    subtitle = "Doble toque ±10s, brillo izquierdo, volumen derecho y barrido",
                    checked = settings.videoEffectsEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetVideoEffectsEnabled(it)
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.Image,
                    title = "Animación de portadas",
                    subtitle = "Desplazamiento direccional, halo y respiración al reproducir",
                    checked = settings.artworkAnimationEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetArtworkAnimationEnabled(it)
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.Wallpaper,
                    title = "Fondo dinámico ambiental",
                    subtitle = "Adapta la iluminación de fondo según la carátula",
                    checked = settings.dynamicBackgroundEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetDynamicBackgroundEnabled(it)
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.LightMode,
                    title = "Reflejos e iluminación cristal",
                    subtitle = "Bordes especulares y sombras ambientales en tarjetas",
                    checked = settings.lightingEffectsEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetLightingEffectsEnabled(it)
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Modo movimiento reducido",
                    subtitle = "Minimiza desplazamientos y prioriza desvanecimientos rápidos",
                    checked = settings.reducedMotion,
                    onCheckedChange = {
                        haptics.tick()
                        onSetReducedMotion(it)
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.BatterySaver,
                    title = "Modo ahorro de batería",
                    subtitle = "Reduce el desenfoque en vivo, 3D, orbes y visualizador continuo",
                    checked = settings.batterySaverMode,
                    onCheckedChange = {
                        haptics.tick()
                        onSetBatterySaverMode(it)
                    }
                )
            }
        }

        // 3. LETRAS Y REPRODUCCIÓN
        SectionLabel("Reproducción y Letras")

        LiquidGlassCard(cornerRadius = 22.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsToggleRow(
                    icon = Icons.Rounded.Sync,
                    title = "Desplazamiento automático en letras",
                    subtitle = "Sigue automáticamente el verso actual durante toda la canción",
                    checked = settings.lyricsAutoScrollEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetLyricsAutoScrollEnabled(it)
                    }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.Lyrics,
                    title = "Resaltado karaoke por palabra",
                    subtitle = "Anima palabra por palabra cuando el archivo LRC incluye marcas",
                    checked = settings.lyricsKaraokeEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetLyricsKaraokeEnabled(it)
                    }
                )
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingsSliderRow(
                        label = "Tamaño de texto en letras",
                        valueLabel = "${(settings.lyricsFontScale * 100).toInt()}%",
                        value = settings.lyricsFontScale,
                        valueRange = 0.8f..1.4f,
                        onValueChange = onSetLyricsFontScale
                    )
                }
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    SettingsSliderRow(
                        label = "Crossfade entre pistas",
                        valueLabel = if (settings.crossfadeSeconds == 0) "Desactivado" else "${settings.crossfadeSeconds} s",
                        value = settings.crossfadeSeconds.toFloat(),
                        valueRange = 0f..12f,
                        onValueChange = { onSetCrossfadeSeconds(it.toInt()) }
                    )
                }
                SettingsToggleRow(
                    icon = Icons.Rounded.PlayCircle,
                    title = "Reproducción sin pausas (Gapless)",
                    checked = settings.gaplessPlayback,
                    onCheckedChange = onSetGaplessPlayback
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.Refresh,
                    title = "Reanudar última sesión al abrir",
                    checked = settings.resumePlaybackOnStart,
                    onCheckedChange = onSetResumePlayback
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.Headphones,
                    title = "Reproducción en segundo plano",
                    checked = settings.backgroundPlayback,
                    onCheckedChange = onSetBackgroundPlayback
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Timer,
                    title = "Temporizador de apagado",
                    valueText = if (sleepTimer.active) "${(sleepTimer.remainingSeconds / 60) + 1} min" else "Desactivado",
                    onClick = { showTimerDialog = true }
                )
                SettingsNavRow(
                    icon = Icons.Rounded.QueueMusic,
                    title = "Comportamiento de la cola",
                    valueText = if (settings.queueBehavior == QueueBehavior.REPLACE_WITH_LIST) "Lista" else "Individual",
                    onClick = { showQueueBehaviorDialog = true }
                )
            }
        }

        // 4. BIBLIOTECA
        SectionLabel("Biblioteca")

        LiquidGlassCard(cornerRadius = 22.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsToggleRow(
                    icon = Icons.Rounded.Refresh,
                    title = "Escaneo automático al iniciar",
                    checked = settings.autoScanOnStart,
                    onCheckedChange = onSetAutoScan
                )
                SettingsNavRow(
                    icon = Icons.Rounded.LockOpen,
                    title = "Permisos multimedia",
                    valueText = when {
                        permissionState.hasAllAccess -> "Concedidos"
                        permissionState.hasAnyAccess -> "Acceso parcial"
                        else -> "Denegados"
                    },
                    onClick = {
                        if (permissionState.hasAllAccess || permissionState.permanentlyDenied) {
                            onOpenAppSettings()
                        } else {
                            onRequestPermission()
                        }
                    }
                )
                SettingsNavRow(
                    icon = Icons.Rounded.FindInPage,
                    title = "Escanear biblioteca ahora",
                    valueText = "${scanSummary.totalAudio} pistas · ${scanSummary.totalVideos} vídeos",
                    onClick = onScanNow
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Info,
                    title = "Archivos duplicados",
                    valueText = "${duplicates.size} grupos",
                    onClick = { showDuplicatesDialog = true }
                )
                SettingsNavRow(
                    icon = Icons.Rounded.FolderOff,
                    title = "Carpetas excluidas",
                    valueText = "${excludedPaths.size}",
                    onClick = { showExcludedDialog = true }
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Image,
                    title = "Limpiar caché de portadas ID3",
                    valueText = "Recargar",
                    onClick = onClearArtworkCache
                )
                if (MediaDeleteHelper.canOfferManageMediaSetting()) {
                    SettingsNavRow(
                        icon = Icons.Rounded.AdminPanelSettings,
                        title = "Gestión multimedia directa",
                        valueText = if (canManageMediaDirectly) "Concedida" else "Opcional",
                        onClick = onOpenManageMediaSettings
                    )
                }
            }
        }

        // 4B. COPIA DE SEGURIDAD Y CUENTA (GOOGLE DRIVE)
        SectionLabel("Copia de seguridad y cuenta")

        LiquidGlassCard(cornerRadius = 22.dp, tier = LumaGlassTier.CARD) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Linked Google Account header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(palette.accentPrimary.copy(alpha = 0.18f))
                            .border(1.dp, palette.glassHighlightBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!backupState.account.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = backupState.account.photoUrl,
                                contentDescription = "Avatar de Google",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (backupState.account.isLinked) {
                                backupState.account.displayName.ifBlank { backupState.account.email }
                            } else {
                                "Sin cuenta vinculada"
                            },
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (backupState.account.isLinked) {
                                backupState.account.email
                            } else {
                                "Vincula Google para guardar canciones, playlists y ajustes en Google Drive"
                            },
                            color = palette.textMuted,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Drive authorization status pill + Account button
                if (!backupState.account.isLinked) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentPrimary)
                            .clickable {
                                haptics.impact()
                                onGoogleSignIn()
                            }
                            .padding(vertical = 12.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Iniciar sesión con Google",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (backupState.driveAuthorized) {
                                    Color(0xFF34D399).copy(alpha = 0.14f)
                                } else {
                                    palette.glassSurfaceStrong
                                }
                            )
                            .border(
                                1.dp,
                                if (backupState.driveAuthorized) {
                                    Color(0xFF34D399).copy(alpha = 0.42f)
                                } else {
                                    palette.glassSubtleBorder
                                },
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (backupState.driveAuthorized) {
                                Icons.Rounded.CloudDone
                            } else {
                                Icons.Rounded.CloudOff
                            },
                            contentDescription = null,
                            tint = if (backupState.driveAuthorized) Color(0xFF34D399) else palette.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (backupState.driveAuthorized) {
                                    "Google Drive conectado"
                                } else {
                                    "Permiso de Google Drive pendiente"
                                },
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (backupState.driveAuthorized) {
                                    "Acceso limitado a la carpeta «Luma Player Backups»"
                                } else {
                                    "Autoriza acceso solo a la carpeta de copias de Luma Player"
                                },
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                        if (!backupState.driveAuthorized) {
                            TextButton(onClick = {
                                haptics.impact()
                                onAuthorizeDrive()
                            }) {
                                Text("Autorizar", color = palette.accentSecondary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Backup summary metrics
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.glassSurface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BackupInfoRow(
                            label = "Última copia",
                            value = if (backupState.lastBackupAt > 0L) {
                                formatBackupDate(backupState.lastBackupAt)
                            } else {
                                "Sin copias completadas"
                            }
                        )
                        BackupInfoRow(
                            label = "Canciones respaldadas",
                            value = "${maxOf(backupState.lastBackupSongs, backupState.syncedTracksCount)}"
                        )
                        BackupInfoRow(
                            label = "Tamaño total de copia",
                            value = if (backupState.lastBackupBytes > 0L) {
                                formatBackupBytes(backupState.lastBackupBytes)
                            } else {
                                "0 MB"
                            }
                        )
                        if (backupState.pendingOrFailedCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.danger.copy(alpha = 0.14f))
                                    .clickable { showFailedTracksDialog = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = palette.danger,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${backupState.pendingOrFailedCount} archivo(s) pendientes o con error",
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text("Ver", color = palette.accentSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Active upload / restore / paused progress
                    if (backupState.isBusy || backupState.isPaused) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.accentPrimary.copy(alpha = 0.12f))
                                .border(1.dp, palette.accentSecondary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = backupState.currentPhaseLabel.ifBlank { "Procesando copia de seguridad…" },
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (backupState.currentItemName.isNotBlank()) {
                                Text(
                                    text = backupState.currentItemName,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            LinearProgressIndicator(
                                progress = { backupState.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = palette.accentSecondary,
                                trackColor = palette.glassSubtleBorder
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${backupState.processedItems}/${backupState.totalItems} archivos",
                                    color = palette.textMuted,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "${formatBackupBytes(backupState.transferredBytes)} / ${formatBackupBytes(backupState.totalBytes)}",
                                    color = palette.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (backupState.operationType == SyncOperationType.BACKING_UP) {
                                    TextButton(
                                        onClick = {
                                            haptics.tick()
                                            onPauseBackup()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Pausar")
                                    }
                                } else if (backupState.operationType == SyncOperationType.PAUSED_BACKUP) {
                                    TextButton(
                                        onClick = {
                                            haptics.impact()
                                            onStartBackupNow()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reanudar")
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        onCancelBackupOrRestore()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = null, tint = palette.danger, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancelar", color = palette.danger)
                                }
                            }
                        }
                    }

                    // Primary Backup & Restore Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (!backupState.isBusy) palette.accentPrimary else palette.glassSubtleBorder
                                )
                                .clickable(enabled = !backupState.isBusy) {
                                    haptics.impact()
                                    onStartBackupNow()
                                }
                                .padding(vertical = 12.dp, horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                Text(
                                    text = if (backupState.isPaused) "Reanudar copia" else "Hacer copia",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.glassSurfaceStrong)
                                .clickable(enabled = !backupState.isBusy) {
                                    haptics.tick()
                                    showRestorePickerDialog = true
                                    onLoadBackupsList()
                                }
                                .padding(vertical = 12.dp, horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(17.dp))
                                Text(
                                    text = "Restaurar",
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Auto-backup settings
                    SettingsToggleRow(
                        icon = Icons.Rounded.Sync,
                        title = "Copia automática",
                        subtitle = "Respalda canciones nuevas, playlists y ajustes en segundo plano",
                        checked = backupState.autoBackupEnabled,
                        horizontalPadding = 0.dp,
                        onCheckedChange = {
                            haptics.tick()
                            onSetAutoBackupEnabled(it)
                        }
                    )
                    if (backupState.autoBackupEnabled) {
                        SettingsToggleRow(
                            icon = Icons.Rounded.Wifi,
                            title = "Solo mediante Wi-Fi",
                            subtitle = "Evita consumo de datos móviles al subir archivos",
                            checked = backupState.autoBackupWifiOnly,
                            horizontalPadding = 0.dp,
                            onCheckedChange = {
                                haptics.tick()
                                onSetAutoBackupWifiOnly(it)
                            }
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Frecuencia automática", color = palette.textSecondary, fontSize = 12.sp)
                            SegmentedChoiceRow(
                                options = listOf(
                                    BackupFrequency.DAILY to "Diaria",
                                    BackupFrequency.EVERY_3_DAYS to "Cada 3 días",
                                    BackupFrequency.WEEKLY to "Semanal"
                                ),
                                selected = backupState.autoBackupFrequency,
                                onSelect = { freq ->
                                    haptics.tick()
                                    onSetAutoBackupFrequency(freq)
                                }
                            )
                        }
                    }

                    // Unlink Account
                    TextButton(
                        onClick = { showUnlinkConfirmDialog = true },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Desvincular cuenta de Google", color = palette.danger, fontSize = 12.sp)
                    }
                }

                if (!backupState.lastError.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.danger.copy(alpha = 0.14f))
                            .border(1.dp, palette.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = backupState.lastError,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                } else if (!backupState.lastStatusMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentPrimary.copy(alpha = 0.14f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = backupState.lastStatusMessage,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // 4C. BÚSQUEDA ONLINE Y YOUTUBE
        SectionLabel("Búsqueda online y YouTube")

        LiquidGlassCard(cornerRadius = 22.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    YouTubeLogoBadge(width = 30.dp, height = 21.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Búsqueda alternativa en YouTube",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Qué hacer cuando una búsqueda en tu biblioteca local no encuentra coincidencias",
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                SegmentedChoiceRow(
                    options = listOf(
                        YouTubeFallbackSearchMode.CONFIRM_BEFORE_SEARCH to "Confirmar antes",
                        YouTubeFallbackSearchMode.AUTOMATIC to "Automática"
                    ),
                    selected = settings.youtubeFallbackSearchMode,
                    onSelect = { mode ->
                        haptics.tick()
                        onSetYouTubeFallbackMode(mode)
                    }
                )

                Text(
                    text = settings.youtubeFallbackSearchMode.subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // 5. AUDIO
        SectionLabel("Audio")

        LiquidGlassCard(cornerRadius = 22.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsNavRow(
                    icon = Icons.Rounded.Equalizer,
                    title = "Ecualizador y efectos 3D",
                    valueText = "10 bandas",
                    onClick = onOpenEqualizer
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.BlurOn,
                    title = "Visualizador de audio",
                    subtitle = "Desactívalo para ahorrar batería",
                    checked = settings.visualizerEnabled,
                    onCheckedChange = {
                        haptics.tick()
                        onSetVisualizerEnabled(it)
                    }
                )
                SettingsNavRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Estilo de visualizador",
                    valueText = settings.visualizerMode.label,
                    onClick = { showVisualizerDialog = true }
                )
            }
        }

        // 5. GENERAL Y ACERCA DE
        SectionLabel("General y Acerca de")

        LiquidGlassCard(cornerRadius = 22.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsToggleRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Notificaciones multimedia",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = onSetNotifications
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Language,
                    title = "Idioma de la interfaz",
                    valueText = "Español",
                    onClick = {}
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Info,
                    title = "Acerca de Luma Player",
                    valueText = "v1.0.0",
                    onClick = { showAboutDialog = true }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Luma Player v1.0.0", color = palette.textMuted, fontSize = 12.sp)
            Text("Hecho con ❤️ por XanderAI", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }

    if (showTimerDialog) {
        SleepTimerDialog(
            active = sleepTimer.active,
            remainingSeconds = sleepTimer.remainingSeconds,
            onSelectMinutes = { mins ->
                onSetSleepTimer(mins)
                showTimerDialog = false
            },
            onDismiss = { showTimerDialog = false }
        )
    }

    if (showVisualizerDialog) {
        AlertDialog(
            onDismissRequest = { showVisualizerDialog = false },
            title = { Text("Modo de visualizador") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VisualizerMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSetVisualizerMode(mode)
                                    showVisualizerDialog = false
                                }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(mode.label, fontWeight = FontWeight.Medium)
                            if (settings.visualizerMode == mode) Text("Activo")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVisualizerDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showQueueBehaviorDialog) {
        AlertDialog(
            onDismissRequest = { showQueueBehaviorDialog = false },
            title = { Text("Comportamiento de la cola") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QueueBehavior.entries.forEach { behavior ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSetQueueBehavior(behavior)
                                    showQueueBehaviorDialog = false
                                }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(behavior.label, fontSize = 14.sp)
                            if (settings.queueBehavior == behavior) Text("✓")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQueueBehaviorDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showDuplicatesDialog) {
        AlertDialog(
            onDismissRequest = { showDuplicatesDialog = false },
            title = { Text("Posibles archivos duplicados") },
            text = {
                if (duplicates.isEmpty()) {
                    Text("No se detectaron canciones duplicadas en tu biblioteca.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        duplicates.take(8).forEach { group ->
                            val first = group.tracks.first()
                            Column {
                                Text("${first.title} — ${first.artist}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    "${group.tracks.size} copias · ${formatDuration(first.durationMs)}",
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDuplicatesDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showExcludedDialog) {
        AlertDialog(
            onDismissRequest = { showExcludedDialog = false },
            title = { Text("Carpetas excluidas") },
            text = {
                if (excludedPaths.isEmpty()) {
                    Text("No hay carpetas excluidas. Puedes excluir una carpeta desde el menú de cualquier canción.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        excludedPaths.forEach { path ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = path,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onRemoveExcludedPath(path) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Restaurar carpeta")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExcludedDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Luma Player") },
            text = {
                Text(
                    "Reproductor multimedia personal local-first diseñado con estética Liquid Glass.\n\n" +
                        "Versión 1.0.0 · Ecosistema XanderAI.\n" +
                        "Sin publicidad, sin suscripciones y sin servidores externos: tu música y tus vídeos siempre permanecen en tu dispositivo."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Aceptar") }
            }
        )
    }

    if (showRestorePickerDialog) {
        AlertDialog(
            onDismissRequest = { showRestorePickerDialog = false },
            title = { Text("Copias en Google Drive") },
            text = {
                when {
                    backupState.isLoadingBackups -> {
                        Text("Buscando copias disponibles en «Luma Player Backups»…", fontSize = 13.sp)
                    }
                    backupState.availableBackups.isEmpty() -> {
                        Text(
                            "No se encontraron copias de seguridad en la carpeta «Luma Player Backups» de tu Google Drive.",
                            fontSize = 13.sp
                        )
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            backupState.availableBackups.forEach { summary ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.glassSurface)
                                        .clickable {
                                            showRestorePickerDialog = false
                                            selectedBackupForConfirm = summary
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = formatBackupDate(summary.createdAt),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${summary.totalSongs} canciones · ${formatBackupBytes(summary.totalBytes)} · ${summary.deviceName}",
                                            fontSize = 11.sp,
                                            color = palette.textMuted
                                        )
                                    }
                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = palette.accentSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onLoadBackupsList() }) { Text("Actualizar") }
            },
            dismissButton = {
                TextButton(onClick = { showRestorePickerDialog = false }) { Text("Cerrar") }
            }
        )
    }

    selectedBackupForConfirm?.let { targetSummary ->
        AlertDialog(
            onDismissRequest = { selectedBackupForConfirm = null },
            title = { Text("Restaurar copia de seguridad") },
            text = {
                Text(
                    "Se restaurará la copia del ${formatBackupDate(targetSummary.createdAt)} " +
                        "(${targetSummary.totalSongs} canciones, ${formatBackupBytes(targetSummary.totalBytes)}).\n\n" +
                        "Los archivos que ya existan de forma idéntica en este dispositivo se conservarán sin duplicar, y se recuperarán playlists, favoritos, historial y configuración."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = targetSummary
                    selectedBackupForConfirm = null
                    onRestoreBackup(chosen)
                }) {
                    Text("Restaurar ahora", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedBackupForConfirm = null }) { Text("Cancelar") }
            }
        )
    }

    if (showUnlinkConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirmDialog = false },
            title = { Text("Desvincular cuenta de Google") },
            text = {
                Text("Se cerrará la sesión de Google y se pausará la sincronización automática. Toda tu música, playlists, favoritos y ajustes locales permanecerán en tu dispositivo.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showUnlinkConfirmDialog = false
                    onUnlinkGoogleAccount()
                }) {
                    Text("Desvincular", color = palette.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkConfirmDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showFailedTracksDialog) {
        AlertDialog(
            onDismissRequest = { showFailedTracksDialog = false },
            title = { Text("Archivos pendientes o con error") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (backupState.failedTrackMessages.isEmpty()) {
                        Text("Hay ${backupState.pendingOrFailedCount} archivo(s) pausados pendientes de reanudar.", fontSize = 13.sp)
                    } else {
                        backupState.failedTrackMessages.forEach { msg ->
                            Text("• $msg", fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFailedTracksDialog = false }) { Text("Cerrar") }
            }
        )
    }
}

@Composable
private fun BackupInfoRow(label: String, value: String) {
    val palette = LocalLumaPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textSecondary, fontSize = 12.sp)
        Text(value, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatBackupDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Sin fecha"
    return SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault()).format(Date(timestampMs))
}

private fun formatBackupBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        else -> String.format(Locale.getDefault(), "%.0f KB", kb.coerceAtLeast(1.0))
    }
}

@Composable
private fun SectionLabel(text: String) {
    val palette = LocalLumaPalette.current
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun SettingsSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalLumaPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(valueLabel, color = palette.accentSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = palette.accentPrimary,
                inactiveTrackColor = palette.glassSubtleBorder
            )
        )
    }
}

@Composable
private fun ThemePreviewTile(
    label: String,
    selected: Boolean,
    brush: Brush,
    onClick: () -> Unit
) {
    val palette = LocalLumaPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(brush)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) palette.accentSecondary else palette.glassSubtleBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(onClick = onClick)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = if (selected) palette.textPrimary else palette.textMuted, fontSize = 10.sp)
    }
}

@Composable
private fun <T> SegmentedChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val palette = LocalLumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.glassSubtleBorder.copy(alpha = 0.45f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (isSelected) palette.accentPrimary else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isSelected) Color.White else palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp
) {
    val palette = LocalLumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = horizontalPadding, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, fontSize = 14.sp)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.accentPrimary
            )
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    valueText: String,
    onClick: () -> Unit
) {
    val palette = LocalLumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.accentSecondary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(title, color = palette.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(valueText, color = palette.textMuted, fontSize = 12.sp)
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
    }
}

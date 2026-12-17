package com.xanderai.lumaplayer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.model.AccentPreset
import com.xanderai.lumaplayer.data.model.DynamicArtworkPalette
import com.xanderai.lumaplayer.data.model.GestureSensitivity
import com.xanderai.lumaplayer.data.model.LibraryViewStyle
import com.xanderai.lumaplayer.data.model.MotionIntensity
import com.xanderai.lumaplayer.data.model.ThemeMode
import com.xanderai.lumaplayer.data.preferences.AppSettings

@Immutable
data class LumaGlassPalette(
    val isDark: Boolean,
    val hasCustomBackground: Boolean,
    val cardOpacity: Float,
    val glassBlurLevel: Float,
    val animationsEnabled: Boolean,
    val lightingEffectsEnabled: Boolean,
    val backgroundTop: Color,
    val backgroundMid: Color,
    val backgroundBottom: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassHighlightBorder: Color,
    val glassSubtleBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentGlow: Color,
    val orbOne: Color,
    val orbTwo: Color,
    val navSurface: Color,
    val danger: Color
)

@Immutable
data class LumaEffectsConfig(
    val animationsEnabled: Boolean = true,
    val motionIntensity: MotionIntensity = MotionIntensity.FULL,
    val reducedMotion: Boolean = false,
    val batterySaverMode: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val artworkAnimationEnabled: Boolean = true,
    val dynamicBackgroundEnabled: Boolean = true,
    val lightingEffectsEnabled: Boolean = true,
    val visualizerEnabled: Boolean = true,
    val glassBlurLevel: Float = 0.72f,
    val gestureSensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    val coverFlowEnabled: Boolean = true,
    val libraryViewStyle: LibraryViewStyle = LibraryViewStyle.COVER_FLOW,
    val transitionSpeed: Float = 1.0f,
    val coverFlowPerspective: Float = 0.78f,
    val cardScale: Float = 1.0f,
    val verticalStackEnabled: Boolean = false,
    val verticalStackPerspective: Float = 0.85f,
    val verticalStackCardScale: Float = 1.0f,
    val verticalStackOverlap: Float = 0.34f,
    val verticalStackSpeed: Float = 1.0f,
    val verticalStackMotionIntensity: MotionIntensity = MotionIntensity.FULL,
    val pinchZoomEnabled: Boolean = true,
    val reactiveBackgroundEnabled: Boolean = true,
    val dynamicColorsEnabled: Boolean = true,
    val lyricsAutoScrollEnabled: Boolean = true,
    val lyricsKaraokeEnabled: Boolean = true,
    val lyricsFontScale: Float = 1.0f,
    val videoEffectsEnabled: Boolean = true,
    val gestureHapticsEnabled: Boolean = true
) {
    val effectiveAnimations: Boolean
        get() = animationsEnabled && !reducedMotion && !batterySaverMode

    val effectiveBlurLevel: Float
        get() = if (batterySaverMode) 0f else glassBlurLevel

    val effectiveLighting: Boolean
        get() = lightingEffectsEnabled && !batterySaverMode

    val effectiveDynamicBg: Boolean
        get() = dynamicBackgroundEnabled && !batterySaverMode

    val effectiveVisualizer: Boolean
        get() = visualizerEnabled && !batterySaverMode

    val effectiveArtworkMotion: Boolean
        get() = artworkAnimationEnabled && !reducedMotion && !batterySaverMode

    val effectiveViewStyle: LibraryViewStyle
        get() = if (batterySaverMode) LibraryViewStyle.TRADITIONAL else libraryViewStyle

    val effectiveCoverFlow: Boolean
        get() = effectiveViewStyle == LibraryViewStyle.COVER_FLOW && !batterySaverMode

    val effectiveVerticalWheel: Boolean
        get() = effectiveViewStyle == LibraryViewStyle.VERTICAL_WHEEL && !batterySaverMode

    val effectiveVerticalStack: Boolean
        get() = verticalStackEnabled && !batterySaverMode

    val effectiveVerticalStackPerspective: Float
        get() = if (reducedMotion || batterySaverMode) 0.25f else verticalStackPerspective

    val effectivePerspective: Float
        get() = if (reducedMotion || batterySaverMode) 0.25f else coverFlowPerspective

    val effectiveDynamicColors: Boolean
        get() = dynamicColorsEnabled && !batterySaverMode

    val effectiveReactiveBg: Boolean
        get() = reactiveBackgroundEnabled && !batterySaverMode

    val effectiveGestureHaptics: Boolean
        get() = hapticsEnabled && gestureHapticsEnabled

    fun duration(baseMs: Int): Int {
        if (!animationsEnabled || batterySaverMode) return 1
        val speedFactor = transitionSpeed.coerceIn(0.55f, 1.5f)
        if (reducedMotion) return ((baseMs * 0.35f) / speedFactor).toInt().coerceAtLeast(50)
        return ((baseMs * motionIntensity.speedMultiplier) / speedFactor).toInt().coerceAtLeast(60)
    }

    fun verticalStackDuration(baseMs: Int): Int {
        if (!animationsEnabled || batterySaverMode) return 1
        val speedFactor = verticalStackSpeed.coerceIn(0.55f, 1.5f)
        if (reducedMotion) return ((baseMs * 0.35f) / speedFactor).toInt().coerceAtLeast(50)
        return ((baseMs * verticalStackMotionIntensity.speedMultiplier) / speedFactor).toInt().coerceAtLeast(55)
    }
}

fun defaultDynamicPaletteFor(palette: LumaGlassPalette): DynamicArtworkPalette = DynamicArtworkPalette(
    primary = palette.accentPrimary,
    secondary = palette.accentSecondary,
    accent = palette.accentSecondary,
    complementary = Color(0xFF9C6BFF),
    contrast = palette.textPrimary,
    hasArtwork = false
)

val LocalLumaPalette = staticCompositionLocalOf {
    buildLumaPalette(
        isDark = true,
        accent = AccentPreset.SKY_BLUE,
        cardTransparency = 0.65f,
        glassBlurLevel = 0.72f,
        hasCustomBackground = false,
        animationsEnabled = true,
        lightingEffectsEnabled = true
    )
}

val LocalLumaEffects = staticCompositionLocalOf { LumaEffectsConfig() }
val LocalLumaBackdropLayer = staticCompositionLocalOf<GraphicsLayer?> { null }
val LocalLumaContentLayer = staticCompositionLocalOf<GraphicsLayer?> { null }

fun buildLumaPalette(
    isDark: Boolean,
    accent: AccentPreset,
    cardTransparency: Float = 0.65f,
    glassBlurLevel: Float = 0.72f,
    hasCustomBackground: Boolean = false,
    animationsEnabled: Boolean = true,
    lightingEffectsEnabled: Boolean = true
): LumaGlassPalette {
    val accentPrimary = Color(accent.primaryHex)
    val accentSecondary = Color(accent.secondaryHex)
    val opacityScale = cardTransparency.coerceIn(0.15f, 1.0f)

    return if (isDark) {
        val baseAlpha = (0.14f + opacityScale * 0.34f).coerceIn(0.14f, 0.56f)
        val strongAlpha = (0.24f + opacityScale * 0.40f).coerceIn(0.24f, 0.72f)
        LumaGlassPalette(
            isDark = true,
            hasCustomBackground = hasCustomBackground,
            cardOpacity = opacityScale,
            glassBlurLevel = glassBlurLevel,
            animationsEnabled = animationsEnabled,
            lightingEffectsEnabled = lightingEffectsEnabled,
            backgroundTop = Color(0xFF040A18),
            backgroundMid = Color(0xFF091632),
            backgroundBottom = Color(0xFF030712),
            glassSurface = Color(0xFF152544).copy(alpha = baseAlpha),
            glassSurfaceStrong = Color(0xFF1B2F56).copy(alpha = strongAlpha),
            glassHighlightBorder = Color(0x78E0F2FF),
            glassSubtleBorder = Color(0x2EFFFFFF),
            textPrimary = Color(0xFFF6F9FF),
            textSecondary = Color(0xFFC2D2EC),
            textMuted = Color(0xFF8AA0C4),
            accentPrimary = accentPrimary,
            accentSecondary = accentSecondary,
            accentGlow = accentPrimary.copy(alpha = 0.38f),
            orbOne = accentPrimary.copy(alpha = 0.34f),
            orbTwo = Color(0xFF6A4CFF).copy(alpha = 0.28f),
            navSurface = Color(0xFF0A152C).copy(alpha = (0.58f + opacityScale * 0.24f).coerceIn(0.55f, 0.88f)),
            danger = Color(0xFFFF6B8A)
        )
    } else {
        val baseAlpha = (0.44f + opacityScale * 0.40f).coerceIn(0.42f, 0.90f)
        val strongAlpha = (0.60f + opacityScale * 0.30f).coerceIn(0.58f, 0.94f)
        LumaGlassPalette(
            isDark = false,
            hasCustomBackground = hasCustomBackground,
            cardOpacity = opacityScale,
            glassBlurLevel = glassBlurLevel,
            animationsEnabled = animationsEnabled,
            lightingEffectsEnabled = lightingEffectsEnabled,
            backgroundTop = Color(0xFFEAF2FF),
            backgroundMid = Color(0xFFF4F8FF),
            backgroundBottom = Color(0xFFDCE9FC),
            glassSurface = Color.White.copy(alpha = baseAlpha),
            glassSurfaceStrong = Color.White.copy(alpha = strongAlpha),
            glassHighlightBorder = Color(0xFFFFFFFF),
            glassSubtleBorder = Color(0x364D70A6),
            textPrimary = Color(0xFF0B1730),
            textSecondary = Color(0xFF334768),
            textMuted = Color(0xFF5D7294),
            accentPrimary = accentPrimary,
            accentSecondary = accentSecondary,
            accentGlow = accentPrimary.copy(alpha = 0.26f),
            orbOne = accentPrimary.copy(alpha = 0.22f),
            orbTwo = Color(0xFF7FA8FF).copy(alpha = 0.24f),
            navSurface = Color(0xFFF5F9FF).copy(alpha = (0.62f + opacityScale * 0.22f).coerceIn(0.60f, 0.90f)),
            danger = Color(0xFFE11D48)
        )
    }
}

private val LumaTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun LumaPlayerTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (settings.themeMode) {
        ThemeMode.AUTO -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val effects = LumaEffectsConfig(
        animationsEnabled = settings.animationsEnabled,
        motionIntensity = settings.motionIntensity,
        reducedMotion = settings.reducedMotion,
        batterySaverMode = settings.batterySaverMode,
        hapticsEnabled = settings.hapticsEnabled,
        artworkAnimationEnabled = settings.artworkAnimationEnabled,
        dynamicBackgroundEnabled = settings.dynamicBackgroundEnabled,
        lightingEffectsEnabled = settings.lightingEffectsEnabled,
        visualizerEnabled = settings.visualizerEnabled,
        glassBlurLevel = settings.glassBlurLevel,
        gestureSensitivity = settings.gestureSensitivity,
        coverFlowEnabled = settings.coverFlowEnabled,
        libraryViewStyle = settings.libraryViewStyle,
        transitionSpeed = settings.transitionSpeed,
        coverFlowPerspective = settings.coverFlowPerspective,
        cardScale = settings.cardScale,
        verticalStackEnabled = settings.verticalStackEnabled,
        verticalStackPerspective = settings.verticalStackPerspective,
        verticalStackCardScale = settings.verticalStackCardScale,
        verticalStackOverlap = settings.verticalStackOverlap,
        verticalStackSpeed = settings.verticalStackSpeed,
        verticalStackMotionIntensity = settings.verticalStackMotionIntensity,
        pinchZoomEnabled = settings.pinchZoomEnabled,
        reactiveBackgroundEnabled = settings.reactiveBackgroundEnabled,
        dynamicColorsEnabled = settings.dynamicColorsEnabled,
        lyricsAutoScrollEnabled = settings.lyricsAutoScrollEnabled,
        lyricsKaraokeEnabled = settings.lyricsKaraokeEnabled,
        lyricsFontScale = settings.lyricsFontScale,
        videoEffectsEnabled = settings.videoEffectsEnabled,
        gestureHapticsEnabled = settings.gestureHapticsEnabled
    )

    val palette = buildLumaPalette(
        isDark = isDark,
        accent = settings.accentPreset,
        cardTransparency = settings.cardTransparency,
        glassBlurLevel = effects.effectiveBlurLevel,
        hasCustomBackground = !settings.customBackgroundPath.isNullOrBlank(),
        animationsEnabled = effects.effectiveAnimations,
        lightingEffectsEnabled = effects.effectiveLighting
    )

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.accentPrimary,
            secondary = palette.accentSecondary,
            background = palette.backgroundBottom,
            surface = palette.glassSurfaceStrong,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    } else {
        lightColorScheme(
            primary = palette.accentPrimary,
            secondary = palette.accentSecondary,
            background = palette.backgroundBottom,
            surface = palette.glassSurfaceStrong,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    }

    CompositionLocalProvider(
        LocalLumaPalette provides palette,
        LocalLumaEffects provides effects
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LumaTypography,
            content = content
        )
    }
}

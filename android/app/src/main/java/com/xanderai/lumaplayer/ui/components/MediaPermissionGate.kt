package com.xanderai.lumaplayer.ui.components

import android.os.Build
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
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette

@Composable
fun MediaPermissionExplanatoryView(
    permissionState: MediaPermissionState,
    focusLabel: String = "tu música y tus vídeos",
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val haptics = rememberLumaHaptics()

    val androidRuleText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        "En Android 13 o superior, Aureo Player solo solicita acceso de lectura a Música y audio y a Fotos y vídeos, sin acceso general al almacenamiento."
    } else {
        "En esta versión de Android, Aureo Player solo solicita lectura del almacenamiento multimedia para detectar automáticamente tu música y vídeos."
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .padding(bottom = 136.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            cornerRadius = 28.dp,
            tier = LumaGlassTier.CARD,
            strong = true,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    palette.accentPrimary.copy(alpha = 0.28f),
                                    palette.accentSecondary.copy(alpha = 0.22f)
                                )
                            )
                        )
                        .border(1.dp, palette.glassHighlightBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = palette.accentSecondary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Text(
                    text = "Acceso necesario a tu biblioteca",
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Concede acceso local para detectar automáticamente $focusLabel guardados en el dispositivo mediante MediaStore, sin servidores ni conexión a Internet.",
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PermissionCategoryCard(
                        icon = Icons.Rounded.MusicNote,
                        title = "Audio",
                        detail = "MP3, FLAC, AAC, WAV, OGG",
                        granted = permissionState.audioGranted,
                        modifier = Modifier.weight(1f)
                    )
                    PermissionCategoryCard(
                        icon = Icons.Rounded.Videocam,
                        title = "Vídeo",
                        detail = "MP4, MKV, WebM, MOV",
                        granted = permissionState.videoGranted,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = androidRuleText,
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    textAlign = TextAlign.Center
                )

                if (permissionState.permanentlyDenied) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.accentPrimary.copy(alpha = 0.14f))
                            .border(1.dp, palette.accentSecondary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "El diálogo de permisos fue desactivado anteriormente. Abre los ajustes de Aureo Player, entra en Permisos y activa Música y audio / Vídeos; el escaneo comenzará automáticamente al volver.",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.accentPrimary, palette.accentSecondary)
                            )
                        )
                        .clickable {
                            haptics.impact()
                            onRequestPermission()
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Solicitar permisos",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.glassSurface)
                        .border(1.dp, palette.glassSubtleBorder, RoundedCornerShape(18.dp))
                        .clickable {
                            haptics.tick()
                            onOpenAppSettings()
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Abrir ajustes de la aplicación",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCategoryCard(
    icon: ImageVector,
    title: String,
    detail: String,
    granted: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (granted) palette.accentPrimary.copy(alpha = 0.16f)
                else palette.glassSurface
            )
            .border(
                width = 1.dp,
                color = if (granted) palette.accentSecondary.copy(alpha = 0.45f) else palette.glassSubtleBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) palette.accentSecondary else palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = detail,
            color = palette.textSecondary,
            fontSize = 11.sp,
            lineHeight = 14.sp
        )
        Text(
            text = if (granted) "Concedido" else "Pendiente",
            color = if (granted) palette.accentSecondary else palette.textMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun MissingMediaCategoryBanner(
    title: String,
    subtitle: String,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val haptics = rememberLumaHaptics()
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        strong = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accentPrimary)
                        .clickable {
                            haptics.impact()
                            onRequestPermission()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Solicitar permisos", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.glassSurface)
                        .border(1.dp, palette.glassSubtleBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            haptics.tick()
                            onOpenAppSettings()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Abrir ajustes", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

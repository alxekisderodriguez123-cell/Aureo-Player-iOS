package com.xanderai.lumaplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette

@Composable
fun YouTubeLogoBadge(
    modifier: Modifier = Modifier,
    width: Dp = 32.dp,
    height: Dp = 22.dp
) {
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val corner = size.height * 0.28f
        drawRoundRect(
            color = Color(0xFFFF0033),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(corner, corner)
        )
        val triLeft = size.width * 0.40f
        val triRight = size.width * 0.66f
        val triTop = size.height * 0.28f
        val triBottom = size.height * 0.72f
        val path = Path().apply {
            moveTo(triLeft, triTop)
            lineTo(triRight, size.height * 0.50f)
            lineTo(triLeft, triBottom)
            close()
        }
        drawPath(path = path, color = Color.White)
    }
}

@Composable
fun YouTubeFallbackConfirmDialog(
    query: String,
    isVideoSearch: Boolean = false,
    onConfirmSearchYouTube: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val cleanQuery = query.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                YouTubeLogoBadge(width = 34.dp, height = 24.dp)
                Text(
                    text = "Buscar en YouTube",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isVideoSearch) {
                        "No se encontró este vídeo en el almacenamiento interno. ¿Quieres buscarlo en YouTube?"
                    } else {
                        "No se encontró esta canción en el almacenamiento interno. ¿Quieres buscarla en YouTube?"
                    },
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                if (cleanQuery.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Consulta: «$cleanQuery»",
                        color = palette.accentSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirmSearchYouTube) {
                Text(
                    text = "Buscar en YouTube",
                    color = palette.accentSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

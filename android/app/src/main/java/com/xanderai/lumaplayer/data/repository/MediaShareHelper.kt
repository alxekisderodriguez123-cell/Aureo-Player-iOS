package com.xanderai.lumaplayer.data.repository

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.VideoItem
import java.io.File

object MediaShareHelper {

    fun shareAudioTrack(context: Context, track: AudioTrack) {
        val shareUri = resolveShareableUri(context, track.contentUri, track.filePath)
        val mime = track.mimeType.takeIf { it.startsWith("audio/") } ?: "audio/*"
        val extraText = buildString {
            append(track.title)
            if (track.artist.isNotBlank()) {
                append(" — ")
                append(track.artist)
            }
        }
        launchShareSheet(
            context = context,
            uri = shareUri,
            mimeType = mime,
            chooserTitle = "Compartir canción",
            subject = track.title,
            text = extraText
        )
    }

    fun shareAudioUri(
        context: Context,
        contentUri: Uri?,
        title: String,
        subtitle: String,
        mimeType: String = "audio/*"
    ) {
        if (contentUri == null) {
            Toast.makeText(context, "No hay un archivo disponible para compartir.", Toast.LENGTH_SHORT).show()
            return
        }
        val shareUri = resolveShareableUri(context, contentUri, contentUri.path.orEmpty())
        val text = if (subtitle.isNotBlank()) "$title — $subtitle" else title
        launchShareSheet(
            context = context,
            uri = shareUri,
            mimeType = mimeType,
            chooserTitle = "Compartir canción",
            subject = title,
            text = text
        )
    }

    fun shareVideo(context: Context, video: VideoItem) {
        val shareUri = resolveShareableUri(context, video.contentUri, video.filePath)
        val mime = video.mimeType.takeIf { it.startsWith("video/") } ?: "video/*"
        launchShareSheet(
            context = context,
            uri = shareUri,
            mimeType = mime,
            chooserTitle = "Compartir vídeo",
            subject = video.title,
            text = video.title
        )
    }

    private fun resolveShareableUri(context: Context, contentUri: Uri, filePath: String): Uri {
        if (contentUri.scheme == "content") return contentUri
        val candidateFile = when {
            filePath.isNotBlank() && File(filePath).exists() -> File(filePath)
            contentUri.scheme == "file" && !contentUri.path.isNullOrBlank() && File(contentUri.path!!).exists() -> File(contentUri.path!!)
            else -> null
        }
        if (candidateFile != null) {
            runCatching {
                return FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    candidateFile
                )
            }
        }
        return contentUri
    }

    private fun launchShareSheet(
        context: Context,
        uri: Uri,
        mimeType: String,
        chooserTitle: String,
        subject: String,
        text: String
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, "No se encontró ninguna aplicación para compartir este archivo.", Toast.LENGTH_SHORT).show()
        }
    }
}

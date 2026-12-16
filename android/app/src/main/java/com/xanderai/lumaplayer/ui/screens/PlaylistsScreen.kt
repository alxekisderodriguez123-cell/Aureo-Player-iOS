package com.xanderai.lumaplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.Playlist
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette

@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    allTracks: List<AudioTrack>,
    selectedPlaylistId: Long?,
    onSelectPlaylist: (Long?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayPlaylist: (Playlist, Int) -> Unit,
    onAddTrackToPlaylist: (Long, Long) -> Unit,
    onRemoveTrackFromPlaylist: (Long, Long) -> Unit,
    onReorderPlaylist: (Long, List<Long>) -> Unit,
    onExportPlaylist: (Playlist, Uri) -> Unit,
    onImportPlaylist: (String, String) -> Unit
) {
    val palette = LocalLumaPalette.current
    val haptics = rememberLumaHaptics()
    val context = LocalContext.current
    val playlistsScrollState = rememberLazyListState()
    val tracksScrollState = rememberLazyListState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var addTrackTargetPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var exportTargetPlaylist by remember { mutableStateOf<Playlist?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val pl = exportTargetPlaylist
        exportTargetPlaylist = null
        if (uri != null && pl != null) {
            onExportPlaylist(pl, uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { raw ->
                val fallback = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Playlist importada"
                onImportPlaylist(raw, fallback)
            }
        }
    }

    val selectedPlaylist = playlists.find { it.id == selectedPlaylistId }

    if (selectedPlaylist != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = { onSelectPlaylist(null) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = palette.textPrimary)
                    }
                    Text(
                        text = selectedPlaylist.name,
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    IconButton(onClick = {
                        exportTargetPlaylist = selectedPlaylist
                        exportLauncher.launch("${selectedPlaylist.name}.json")
                    }) {
                        Icon(Icons.Rounded.Download, contentDescription = "Exportar playlist", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { addTrackTargetPlaylist = selectedPlaylist }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Añadir canciones", tint = palette.textPrimary)
                    }
                    if (selectedPlaylist.tracks.isNotEmpty()) {
                        IconButton(onClick = { onPlayPlaylist(selectedPlaylist, 0) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir playlist", tint = palette.accentSecondary)
                        }
                    }
                }
            }

            if (selectedPlaylist.tracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Esta playlist está vacía. Toca + para añadir canciones.",
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = tracksScrollState,
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = selectedPlaylist.tracks,
                        key = { _, t -> t.id },
                        contentType = { _, _ -> "playlist_track_row" }
                    ) { idx, track ->
                        LiquidGlassCard(
                            tier = LumaGlassTier.ROW,
                            onClick = {
                                haptics.tick()
                                onPlayPlaylist(selectedPlaylist, idx)
                            },
                            modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkThumbnail(
                                    artUri = track.albumArtUri,
                                    title = track.title,
                                    modifier = Modifier.size(44.dp),
                                    cornerRadius = 10.dp,
                                    targetSizeDp = 44.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                if (idx > 0) {
                                    IconButton(onClick = {
                                        val ids = selectedPlaylist.tracks.map { it.id }.toMutableList()
                                        val item = ids.removeAt(idx)
                                        ids.add(idx - 1, item)
                                        onReorderPlaylist(selectedPlaylist.id, ids)
                                    }) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < selectedPlaylist.tracks.lastIndex) {
                                    IconButton(onClick = {
                                        val ids = selectedPlaylist.tracks.map { it.id }.toMutableList()
                                        val item = ids.removeAt(idx)
                                        ids.add(idx + 1, item)
                                        onReorderPlaylist(selectedPlaylist.id, ids)
                                    }) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { onRemoveTrackFromPlaylist(selectedPlaylist.id, track.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Quitar", tint = palette.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Playlists",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = {
                        importLauncher.launch(arrayOf("application/json", "audio/x-mpegurl", "text/plain", "*/*"))
                    }) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Importar playlist", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Crear playlist", tint = palette.textPrimary)
                    }
                }
            }

            if (playlists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(cornerRadius = 24.dp) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = "Aún no tienes playlists",
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Crea una lista nueva con el botón + o importa un archivo .json / .m3u.",
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = playlistsScrollState,
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = playlists,
                        key = { it.id },
                        contentType = { "playlist_card" }
                    ) { playlist ->
                        var menuOpen by remember { mutableStateOf(false) }
                        LiquidGlassCard(
                            tier = LumaGlassTier.ROW,
                            onClick = {
                                haptics.tick()
                                onSelectPlaylist(playlist.id)
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.accentPrimary.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (playlist.tracks.isNotEmpty()) {
                                        ArtworkThumbnail(
                                            artUri = playlist.tracks.first().albumArtUri,
                                            title = playlist.name,
                                            modifier = Modifier.fillMaxSize(),
                                            cornerRadius = 14.dp,
                                            targetSizeDp = 52.dp
                                        )
                                    } else {
                                        Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = palette.accentSecondary)
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        color = palette.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${playlist.tracks.size} canciones",
                                        color = palette.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                IconButton(onClick = { onPlayPlaylist(playlist, 0) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = palette.accentSecondary)
                                }
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones", tint = palette.textSecondary)
                                    }
                                    if (menuOpen) {
                                        DropdownMenu(expanded = true, onDismissRequest = { menuOpen = false }) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                                text = { Text("Renombrar") },
                                                onClick = {
                                                    menuOpen = false
                                                    renameTarget = playlist
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                                text = { Text("Exportar (.json)") },
                                                onClick = {
                                                    menuOpen = false
                                                    exportTargetPlaylist = playlist
                                                    exportLauncher.launch("${playlist.name}.json")
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                                text = { Text("Eliminar") },
                                                onClick = {
                                                    menuOpen = false
                                                    onDeletePlaylist(playlist.id)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "Nueva playlist",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "Renombrar playlist",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                onRenamePlaylist(target.id, newName)
                renameTarget = null
            }
        )
    }

    addTrackTargetPlaylist?.let { target ->
        val available = remember(allTracks, target.tracks) {
            val existingIds = target.tracks.map { it.id }.toSet()
            allTracks.filter { it.id !in existingIds }
        }
        AlertDialog(
            onDismissRequest = { addTrackTargetPlaylist = null },
            title = { Text("Añadir a ${target.name}") },
            text = {
                if (available.isEmpty()) {
                    Text("Todas las canciones de tu biblioteca ya están en esta playlist.")
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(
                            items = available,
                            key = { it.id },
                            contentType = { "available_track_row" }
                        ) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAddTrackToPlaylist(target.id, track.id) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, fontSize = 12.sp, color = Color.Gray, maxLines = 1)
                                }
                                Icon(Icons.Rounded.Add, contentDescription = "Añadir")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addTrackTargetPlaylist = null }) { Text("Listo") }
            }
        )
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Nombre de la playlist") }
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

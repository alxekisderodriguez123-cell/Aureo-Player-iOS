package com.xanderai.lumaplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.ai.LumaAiRepository
import com.xanderai.lumaplayer.data.ai.LumaDiscoveredTool
import com.xanderai.lumaplayer.data.ai.LumaPluginAuthMode
import com.xanderai.lumaplayer.data.ai.LumaPluginCatalog
import com.xanderai.lumaplayer.data.ai.LumaPluginConnectionStatus
import com.xanderai.lumaplayer.data.ai.LumaPluginRuntimeState
import com.xanderai.lumaplayer.data.ai.LumaPluginTransport
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LumaPluginsScreen(
    repository: LumaAiRepository,
    onBack: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val haptics = rememberLumaHaptics()
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val uiState by repository.uiState.collectAsState()
    val oauthFeedback by repository.oauthStatusMessage.collectAsState()
    val pluginManager = repository.pluginManager

    var selectedPluginId by remember { mutableStateOf<String?>(null) }
    var busyPluginId by remember { mutableStateOf<String?>(null) }
    var localBannerMessage by remember { mutableStateOf<String?>(null) }

    var authConsentPlugin by remember { mutableStateOf<LumaPluginRuntimeState?>(null) }
    var manualClientIdInput by remember { mutableStateOf("") }
    var bearerDialogPlugin by remember { mutableStateOf<LumaPluginRuntimeState?>(null) }
    var bearerTokenInput by remember { mutableStateOf("") }
    var bearerAccountLabelInput by remember { mutableStateOf("") }
    var confirmRevokePlugin by remember { mutableStateOf<LumaPluginRuntimeState?>(null) }
    var confirmDeletePlugin by remember { mutableStateOf<LumaPluginRuntimeState?>(null) }
    var showAddPluginDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        pluginManager.ensureCatalogSeeded()
    }

    val selectedPlugin = remember(uiState.plugins, selectedPluginId) {
        selectedPluginId?.let { id -> uiState.plugins.find { it.pluginId == id } }
    }

    BackHandler(enabled = selectedPlugin != null) {
        selectedPluginId = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = {
                    haptics.tick()
                    if (selectedPlugin != null) {
                        selectedPluginId = null
                    } else {
                        onBack()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = palette.textPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedPlugin?.displayName ?: "Plugins de Luma AI",
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = selectedPlugin?.subtitle ?: "Conectores MCP oficiales y adaptadores",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (selectedPlugin == null) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        showAddPluginDialog = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Añadir plugin MCP o REST",
                        tint = palette.accentSecondary
                    )
                }
            }
        }

        val bannerText = oauthFeedback ?: localBannerMessage
        AnimatedVisibility(visible = !bannerText.isNullOrBlank()) {
            LiquidGlassCard(
                tier = LumaGlassTier.ROW,
                cornerRadius = 16.dp,
                enableBackdropBlur = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = palette.accentSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = bannerText.orEmpty(),
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            repository.clearOAuthStatusMessage()
                            localBannerMessage = null
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar aviso",
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (selectedPlugin == null) {
            // Catalog List View
            val activeCount = uiState.plugins.count { it.isConnected && it.isEnabled }
            val activeToolsCount = uiState.plugins.filter { it.isConnected && it.isEnabled }.sumOf { it.discoveredTools.size }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "plugins_overview") {
                    LiquidGlassCard(
                        tier = LumaGlassTier.ROW,
                        cornerRadius = 18.dp,
                        enableBackdropBlur = false,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$activeCount conectado(s) y activo(s) · $activeToolsCount herramienta(s) disponibles",
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Luma AI solo puede acceder a las herramientas de los plugins que hayas autorizado explícitamente y mantenido activos.",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                items(
                    items = uiState.plugins,
                    key = { it.pluginId }
                ) { plugin ->
                    PluginCatalogCard(
                        plugin = plugin,
                        isBusy = busyPluginId == plugin.pluginId,
                        onOpenDetails = {
                            haptics.tick()
                            selectedPluginId = plugin.pluginId
                        },
                        onToggleEnabled = { enabled ->
                            haptics.tick()
                            scope.launch { pluginManager.setPluginEnabled(plugin.pluginId, enabled) }
                        }
                    )
                }

                item(key = "plugins_footer_hint") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        } else {
            // Plugin Detail View
            val isBusy = busyPluginId == selectedPlugin.pluginId
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Status & Overview Card
                LiquidGlassCard(
                    tier = LumaGlassTier.CARD,
                    cornerRadius = 22.dp,
                    strong = true,
                    enableBackdropBlur = false,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PluginIconBadge(plugin = selectedPlugin)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedPlugin.displayName,
                                    color = palette.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${selectedPlugin.transport.label} · ${selectedPlugin.authMode.label}",
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )
                            }
                            PluginStatusChip(status = selectedPlugin.status)
                        }

                        Text(
                            text = selectedPlugin.description,
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )

                        Text(
                            text = "Endpoint: ${selectedPlugin.endpointUrl}",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )

                        selectedPlugin.accountLabel?.let { account ->
                            Text(
                                text = "Sesión: $account",
                                color = Color(0xFF34D399),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (!selectedPlugin.lastError.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.danger.copy(alpha = 0.14f))
                                    .border(
                                        BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = palette.danger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = selectedPlugin.lastError,
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }

                        if (selectedPlugin.isConnected) {
                            HorizontalDivider(color = palette.glassSubtleBorder)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Activo en Luma AI",
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Permite a Gemini invocar las herramientas de este plugin",
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = selectedPlugin.isEnabled,
                                    onCheckedChange = { enabled ->
                                        haptics.tick()
                                        scope.launch {
                                            pluginManager.setPluginEnabled(selectedPlugin.pluginId, enabled)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = palette.accentPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                // Connection & Authorization Actions Card
                LiquidGlassCard(
                    tier = LumaGlassTier.ROW,
                    cornerRadius = 20.dp,
                    enableBackdropBlur = false,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Conexión y autorización",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        if (selectedPlugin.planAndCreditNotes.isNotBlank()) {
                            Text(
                                text = selectedPlugin.planAndCreditNotes,
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }

                        if (isBusy) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 6.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.accentSecondary
                                )
                                Text(
                                    text = "Conectando con ${selectedPlugin.displayName}…",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        if (!selectedPlugin.isConnected) {
                            when (selectedPlugin.authMode) {
                                LumaPluginAuthMode.OAUTH_PKCE -> {
                                    Button(
                                        onClick = {
                                            haptics.tick()
                                            manualClientIdInput = ""
                                            authConsentPlugin = selectedPlugin
                                        },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accentPrimary,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Autorizar y conectar cuenta oficial")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            haptics.tick()
                                            bearerTokenInput = ""
                                            bearerAccountLabelInput = ""
                                            bearerDialogPlugin = selectedPlugin
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Usar token Bearer alternativo")
                                    }
                                }
                                LumaPluginAuthMode.BEARER_TOKEN -> {
                                    Button(
                                        onClick = {
                                            haptics.tick()
                                            bearerTokenInput = ""
                                            bearerAccountLabelInput = ""
                                            bearerDialogPlugin = selectedPlugin
                                        },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accentPrimary,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.VpnKey, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Introducir token y conectar")
                                    }
                                }
                                LumaPluginAuthMode.NONE -> {
                                    Button(
                                        onClick = {
                                            haptics.tick()
                                            busyPluginId = selectedPlugin.pluginId
                                            scope.launch {
                                                val res = pluginManager.connectNoAuthPlugin(selectedPlugin.pluginId)
                                                busyPluginId = null
                                                localBannerMessage = res.fold(
                                                    onSuccess = { "${selectedPlugin.displayName} conectado (${it.size} herramientas)." },
                                                    onFailure = { it.message ?: "Error al conectar." }
                                                )
                                            }
                                        },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accentPrimary,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Conectar y descubrir herramientas")
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.tick()
                                        busyPluginId = selectedPlugin.pluginId
                                        scope.launch {
                                            val res = pluginManager.refreshPluginTools(selectedPlugin.pluginId)
                                            busyPluginId = null
                                            localBannerMessage = res.fold(
                                                onSuccess = { "Herramientas actualizadas (${it.size})." },
                                                onFailure = { it.message ?: "No se pudieron actualizar las herramientas." }
                                            )
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Actualizar", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = {
                                        haptics.tick()
                                        scope.launch {
                                            pluginManager.disconnectPlugin(selectedPlugin.pluginId)
                                            localBannerMessage = "${selectedPlugin.displayName} desconectado."
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Desconectar", maxLines = 1)
                                }
                            }
                        }

                        if (selectedPlugin.hasStoredCredentials || selectedPlugin.isConnected) {
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    confirmRevokePlugin = selectedPlugin
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = palette.danger),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Revocar acceso y borrar credenciales guardadas")
                            }
                        }

                        selectedPlugin.documentationUrl?.let { docUrl ->
                            TextButton(
                                onClick = {
                                    runCatching { uriHandler.openUri(docUrl) }
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Ayuda y documentación", fontSize = 12.sp, color = palette.accentSecondary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = palette.accentSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        if (!selectedPlugin.isBuiltIn) {
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    confirmDeletePlugin = selectedPlugin
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = palette.danger),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Eliminar este plugin personalizado")
                            }
                        }
                    }
                }

                // Requested Permissions Section
                if (selectedPlugin.requestedPermissions.isNotEmpty()) {
                    LiquidGlassCard(
                        tier = LumaGlassTier.ROW,
                        cornerRadius = 20.dp,
                        enableBackdropBlur = false,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Permisos solicitados (${selectedPlugin.requestedPermissions.size})",
                                color = palette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            selectedPlugin.requestedPermissions.forEach { perm ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = perm.title,
                                            color = palette.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (perm.consumesCreditsOrWrites) {
                                                        palette.accentPrimary.copy(alpha = 0.22f)
                                                    } else {
                                                        palette.glassSurfaceStrong
                                                    }
                                                )
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = perm.scope,
                                                color = if (perm.consumesCreditsOrWrites) palette.accentSecondary else palette.textMuted,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                    Text(
                                        text = perm.description,
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Discovered Tools Section
                LiquidGlassCard(
                    tier = LumaGlassTier.ROW,
                    cornerRadius = 20.dp,
                    enableBackdropBlur = false,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Herramientas descubiertas (${selectedPlugin.discoveredTools.size})",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (selectedPlugin.discoveredTools.isEmpty()) {
                            Text(
                                text = if (selectedPlugin.isConnected) {
                                    "El servidor no expuso herramientas en este momento."
                                } else {
                                    "Conecta este plugin para descubrir y listar sus herramientas disponibles en tiempo real."
                                },
                                color = palette.textMuted,
                                fontSize = 12.sp
                            )
                        } else {
                            selectedPlugin.discoveredTools.forEach { tool ->
                                DiscoveredToolItem(tool = tool)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Explicit User Authorization Dialog before launching OAuth browser flow
    authConsentPlugin?.let { plugin ->
        AlertDialog(
            onDismissRequest = { authConsentPlugin = null },
            title = { Text("Autorizar ${plugin.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Vas a conectar tu cuenta oficial de ${plugin.displayName} mediante OAuth 2.1 + PKCE con el servidor:\n${plugin.endpointUrl}",
                        fontSize = 13.sp
                    )
                    if (plugin.requestedPermissions.isNotEmpty()) {
                        Text(
                            text = "Permisos solicitados:",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        plugin.requestedPermissions.forEach { perm ->
                            Text("• ${perm.title} (${perm.scope}): ${perm.description}", fontSize = 12.sp)
                        }
                    }
                    if (plugin.planAndCreditNotes.isNotBlank()) {
                        Text(
                            text = plugin.planAndCreditNotes,
                            fontSize = 12.sp,
                            color = palette.accentSecondary
                        )
                    }
                    if (!plugin.isBuiltIn) {
                        OutlinedTextField(
                            value = manualClientIdInput,
                            onValueChange = { manualClientIdInput = it },
                            label = { Text("Client ID OAuth (opcional si soporta DCR)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = plugin
                        val manualId = manualClientIdInput.trim().takeIf { it.isNotBlank() }
                        authConsentPlugin = null
                        busyPluginId = target.pluginId
                        scope.launch {
                            val res = pluginManager.startOAuthConnection(target.pluginId, manualId)
                            busyPluginId = null
                            localBannerMessage = res.fold(
                                onSuccess = { it },
                                onFailure = { it.message ?: "No se pudo iniciar la autorización OAuth." }
                            )
                        }
                    }
                ) {
                    Text("Autorizar en navegador")
                }
            },
            dismissButton = {
                TextButton(onClick = { authConsentPlugin = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Manual Bearer Token Dialog (when user chooses Bearer auth or custom token)
    bearerDialogPlugin?.let { plugin ->
        AlertDialog(
            onDismissRequest = { bearerDialogPlugin = null },
            title = { Text("Conectar ${plugin.displayName} con token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "El token se cifra localmente mediante AndroidKeyStore AES-256-GCM y solo se envía por HTTPS a ${plugin.endpointUrl}.",
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = bearerAccountLabelInput,
                        onValueChange = { bearerAccountLabelInput = it },
                        label = { Text("Etiqueta de cuenta (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bearerTokenInput,
                        onValueChange = { bearerTokenInput = it },
                        label = { Text("Token Bearer / API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = bearerTokenInput.isNotBlank(),
                    onClick = {
                        val target = plugin
                        val tok = bearerTokenInput
                        val label = bearerAccountLabelInput.ifBlank { null }
                        bearerDialogPlugin = null
                        busyPluginId = target.pluginId
                        scope.launch {
                            val res = pluginManager.connectWithBearerToken(target.pluginId, tok, label)
                            busyPluginId = null
                            localBannerMessage = res.fold(
                                onSuccess = { "${target.displayName} conectado (${it.size} herramientas)." },
                                onFailure = { it.message ?: "No se pudo validar el token." }
                            )
                        }
                    }
                ) {
                    Text("Conectar")
                }
            },
            dismissButton = {
                TextButton(onClick = { bearerDialogPlugin = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Revoke Credentials Confirmation
    confirmRevokePlugin?.let { plugin ->
        AlertDialog(
            onDismissRequest = { confirmRevokePlugin = null },
            title = { Text("¿Revocar credenciales?") },
            text = {
                Text(
                    "Se cerrará la sesión en ${plugin.displayName}, se revocarán los tokens si el servidor lo soporta y se borrarán las credenciales cifradas del dispositivo."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = plugin
                        confirmRevokePlugin = null
                        scope.launch {
                            pluginManager.revokePluginCredentials(target.pluginId)
                            localBannerMessage = "Credenciales de ${target.displayName} revocadas."
                        }
                    }
                ) {
                    Text("Revocar", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRevokePlugin = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Delete Custom Plugin Confirmation
    confirmDeletePlugin?.let { plugin ->
        AlertDialog(
            onDismissRequest = { confirmDeletePlugin = null },
            title = { Text("¿Eliminar plugin?") },
            text = { Text("Se eliminará «${plugin.displayName}» y sus credenciales guardadas.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = plugin
                        confirmDeletePlugin = null
                        selectedPluginId = null
                        scope.launch {
                            pluginManager.removeCustomPlugin(target.pluginId)
                            localBannerMessage = "Plugin ${target.displayName} eliminado."
                        }
                    }
                ) {
                    Text("Eliminar", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePlugin = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Add Custom Plugin Dialog (MCP Streamable HTTP or REST Adapter)
    if (showAddPluginDialog) {
        AddCustomPluginDialog(
            onDismiss = { showAddPluginDialog = false },
            onSave = { name, desc, url, transport, auth, restToolName ->
                scope.launch {
                    val res = pluginManager.addCustomPlugin(
                        displayName = name,
                        description = desc,
                        endpointUrl = url,
                        transport = transport,
                        authMode = auth,
                        restToolName = restToolName
                    )
                    res.fold(
                        onSuccess = { created ->
                            showAddPluginDialog = false
                            selectedPluginId = created.pluginId
                            localBannerMessage = "Plugin «${created.displayName}» añadido. Configura su conexión para activarlo."
                        },
                        onFailure = { err ->
                            localBannerMessage = err.message ?: "No se pudo añadir el plugin."
                        }
                    )
                }
            }
        )
    }
}

@Composable
private fun PluginCatalogCard(
    plugin: LumaPluginRuntimeState,
    isBusy: Boolean,
    onOpenDetails: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    val palette = LocalLumaPalette.current
    LiquidGlassCard(
        tier = LumaGlassTier.CARD,
        cornerRadius = 20.dp,
        strong = plugin.isConnected,
        enableBackdropBlur = false,
        onClick = onOpenDetails,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PluginIconBadge(plugin = plugin)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = plugin.displayName,
                            color = palette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (plugin.isBuiltIn) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.accentPrimary.copy(alpha = 0.22f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Oficial",
                                    color = palette.accentSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Text(
                        text = plugin.subtitle,
                        color = palette.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.accentSecondary
                    )
                } else if (plugin.isConnected) {
                    Switch(
                        checked = plugin.isEnabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accentPrimary
                        )
                    )
                } else {
                    PluginStatusChip(status = plugin.status)
                }
            }

            Text(
                text = plugin.description,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (plugin.discoveredTools.isNotEmpty()) {
                        "${plugin.discoveredTools.size} herramienta(s) · ${plugin.transport.label}"
                    } else {
                        plugin.transport.label
                    },
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = if (plugin.isConnected) "Detalles →" else "Configurar →",
                    color = palette.accentSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PluginIconBadge(plugin: LumaPluginRuntimeState) {
    val palette = LocalLumaPalette.current
    val isAce = plugin.pluginId == LumaPluginCatalog.ACE_MUSIC_PLUGIN_ID
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    if (isAce) listOf(Color(0xFFFF5E9E), Color(0xFF9E6BFF))
                    else listOf(palette.accentPrimary, palette.accentSecondary)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isAce) Icons.Rounded.MusicNote else Icons.Rounded.Extension,
            contentDescription = plugin.displayName,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun PluginStatusChip(status: LumaPluginConnectionStatus) {
    val palette = LocalLumaPalette.current
    val (bg, fg) = when (status) {
        LumaPluginConnectionStatus.CONNECTED -> Color(0xFF34D399).copy(alpha = 0.18f) to Color(0xFF34D399)
        LumaPluginConnectionStatus.ERROR -> palette.danger.copy(alpha = 0.18f) to palette.danger
        LumaPluginConnectionStatus.AUTHORIZING,
        LumaPluginConnectionStatus.CONNECTING -> palette.accentPrimary.copy(alpha = 0.22f) to palette.accentSecondary
        LumaPluginConnectionStatus.DISCONNECTED -> palette.glassSurfaceStrong to palette.textMuted
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (status == LumaPluginConnectionStatus.CONNECTED) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
        }
        Text(
            text = status.label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun DiscoveredToolItem(tool: LumaDiscoveredTool) {
    val palette = LocalLumaPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.glassSurface)
            .border(1.dp, palette.glassSubtleBorder, RoundedCornerShape(14.dp))
            .padding(11.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = tool.title ?: tool.name,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (tool.destructiveOrCostHint) {
                                palette.accentPrimary.copy(alpha = 0.20f)
                            } else {
                                palette.glassSurfaceStrong
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = when {
                            tool.readOnlyHint -> "Solo lectura"
                            tool.destructiveOrCostHint -> "Requiere confirmación"
                            else -> "Acción"
                        },
                        color = if (tool.destructiveOrCostHint) palette.accentSecondary else palette.textMuted,
                        fontSize = 10.sp
                    )
                }
            }
            if (!tool.title.isNullOrBlank() && tool.title != tool.name) {
                Text(
                    text = tool.name,
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
            }
            Text(
                text = tool.description,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomPluginDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, LumaPluginTransport, LumaPluginAuthMode, String) -> Unit
) {
    val palette = LocalLumaPalette.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var transport by remember { mutableStateOf(LumaPluginTransport.MCP_STREAMABLE_HTTP) }
    var authMode by remember { mutableStateOf(LumaPluginAuthMode.OAUTH_PKCE) }
    var restToolName by remember { mutableStateOf("query_service") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir plugin MCP o REST") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del plugin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL HTTPS del endpoint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción (opcional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Protocolo", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LumaPluginTransport.entries.forEach { t ->
                        val selected = transport == t
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accentPrimary else palette.glassSurfaceStrong)
                                .clickable { transport = t }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = t.label,
                                color = if (selected) Color.White else palette.textPrimary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
                Text("Autenticación", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LumaPluginAuthMode.entries.forEach { mode ->
                        val selected = authMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accentPrimary else palette.glassSurfaceStrong)
                                .clickable { authMode = mode }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) Color.White else palette.textPrimary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
                if (transport == LumaPluginTransport.REST_ADAPTER) {
                    OutlinedTextField(
                        value = restToolName,
                        onValueChange = { restToolName = it },
                        label = { Text("Nombre de herramienta REST") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && url.isNotBlank(),
                onClick = { onSave(name, description, url, transport, authMode, restToolName) }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

package com.xanderai.lumaplayer.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.model.EqualizerState
import com.xanderai.lumaplayer.playback.EqualizerPresets
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.RotaryKnobControl
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette

@Composable
fun EqualizerScreen(
    state: EqualizerState,
    onBack: () -> Unit,
    onUpdateState: (EqualizerState) -> Unit
) {
    val palette = LocalLumaPalette.current
    var presetDropdownOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 120.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(onBack) {
                    var totalDragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDragY = 0f },
                        onDragCancel = { totalDragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            totalDragY += dragAmount
                            if (totalDragY > 110f) {
                                totalDragY = 0f
                                onBack()
                            }
                        }
                    )
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = palette.textPrimary)
                }
                Text(
                    text = "Ecualizador",
                    color = palette.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Switch(
                checked = state.enabled,
                onCheckedChange = { onUpdateState(state.copy(enabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = palette.accentPrimary
                )
            )
        }

        // Preset selector + Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                LiquidGlassCard(
                    cornerRadius = 18.dp,
                    onClick = { presetDropdownOpen = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = state.presetName,
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Seleccionar preajuste",
                            tint = palette.textSecondary
                        )
                    }
                }
                DropdownMenu(
                    expanded = presetDropdownOpen,
                    onDismissRequest = { presetDropdownOpen = false }
                ) {
                    EqualizerPresets.presets.forEach { (name, bands) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                presetDropdownOpen = false
                                onUpdateState(state.copy(presetName = name, bandLevelsMb = bands))
                            }
                        )
                    }
                }
            }

            LiquidGlassCard(
                cornerRadius = 18.dp,
                onClick = {
                    onUpdateState(
                        state.copy(
                            presetName = "Normal",
                            bandLevelsMb = List(10) { 0 },
                            bassBoostStrength = 0,
                            virtualizerStrength = 0
                        )
                    )
                },
                modifier = Modifier.size(46.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Restablecer", tint = palette.textPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 10-Band Vertical Sliders
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            cornerRadius = 24.dp,
            strong = true
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EqualizerPresets.bandFrequencies.forEachIndexed { idx, freqLabel ->
                    val mb = state.bandLevelsMb.getOrElse(idx) { 0 }
                    val norm = ((mb + 1500f) / 3000f).coerceIn(0f, 1f)
                    VerticalBandFader(
                        label = freqLabel,
                        normalizedValue = norm,
                        enabled = state.enabled,
                        onValueChange = { newNorm ->
                            val newMb = ((newNorm * 3000f) - 1500f).toInt().coerceIn(-1500, 1500)
                            val updated = state.bandLevelsMb.toMutableList()
                            updated[idx] = newMb
                            onUpdateState(
                                state.copy(
                                    presetName = "Personalizado",
                                    bandLevelsMb = updated
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Rotary Knobs: Bass Boost & 3D Effect
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RotaryKnobControl(
                label = "Refuerzo de graves",
                value = (state.bassBoostStrength / 1000f).coerceIn(0f, 1f),
                onValueChange = { v ->
                    onUpdateState(state.copy(bassBoostStrength = (v * 1000).toInt()))
                }
            )
            RotaryKnobControl(
                label = "Efecto 3D",
                value = (state.virtualizerStrength / 1000f).coerceIn(0f, 1f),
                onValueChange = { v ->
                    onUpdateState(state.copy(virtualizerStrength = (v * 1000).toInt()))
                }
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Quick Preset Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(EqualizerPresets.presets.keys.toList()) { presetName ->
                val selected = state.presetName == presetName
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) palette.accentPrimary.copy(alpha = 0.28f) else palette.glassSurface
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) palette.accentSecondary else palette.glassSubtleBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            val bands = EqualizerPresets.presets[presetName] ?: return@clickable
                            onUpdateState(state.copy(presetName = presetName, bandLevelsMb = bands))
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = presetName,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalBandFader(
    label: String,
    normalizedValue: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .height(180.dp)
                .width(28.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val next = (1f - (offset.y / size.height)).coerceIn(0f, 1f)
                        onValueChange(next)
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val next = (1f - (change.position.y / size.height)).coerceIn(0f, 1f)
                        onValueChange(next)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackW = 5.dp.toPx()
                val cx = size.width / 2f
                val pad = 10.dp.toPx()
                val trackH = size.height - pad * 2f

                // Background Track
                drawRoundRect(
                    color = palette.glassSubtleBorder,
                    topLeft = Offset(cx - trackW / 2f, pad),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                val thumbY = pad + trackH * (1f - normalizedValue)
                val fillH = (pad + trackH) - thumbY

                // Active Fill
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (enabled) {
                            listOf(palette.accentSecondary, palette.accentPrimary)
                        } else {
                            listOf(palette.textMuted, palette.textMuted)
                        }
                    ),
                    topLeft = Offset(cx - trackW / 2f, thumbY),
                    size = Size(trackW, fillH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                // Thumb
                drawCircle(
                    color = if (enabled) Color.White else palette.textMuted,
                    radius = 7.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            color = palette.textMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

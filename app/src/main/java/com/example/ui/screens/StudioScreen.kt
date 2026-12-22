package com.example.ui.screens

import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackState
import com.example.data.EnhancementPreset
import com.example.data.EnhancementSettings
import com.example.data.RecordingEntity
import com.example.data.formatDuration
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudioNoticeBanner
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.StudioUiState

@Composable
fun StudioScreen(
    state: StudioUiState,
    recordings: List<RecordingEntity>,
    playbackState: PlaybackState,
    onSelectRecording: (RecordingEntity) -> Unit,
    onApplyPreset: (EnhancementPreset) -> Unit,
    onUpdateSettings: ((EnhancementSettings) -> EnhancementSettings) -> Unit,
    onRenderPreview: () -> Unit,
    onSetCompareMode: (enhanced: Boolean) -> Unit,
    onTogglePlayCompare: () -> Unit,
    onSaveEnhancedCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    val selected = state.selectedRecording ?: recordings.firstOrNull()

    androidx.compose.runtime.LaunchedEffect(recordings, state.selectedRecording?.id) {
        if (state.selectedRecording == null && recordings.isNotEmpty()) {
            onSelectRecording(recordings.first())
        }
    }

    val activeComparePath = if (state.isListeningEnhanced && state.previewEnhancedPath != null) {
        state.previewEnhancedPath
    } else selected?.filePath
    val isPlaying = activeComparePath != null &&
        playbackState.activePath == activeComparePath &&
        playbackState.isPlaying

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text("Enhancement Studio", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Real chunked PCM DSP • Always preserves your original recording",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (recordings.isEmpty() || selected == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Tune,
                        title = "No recordings to enhance",
                        subtitle = "Record an audio clip first, then apply EQ, soft noise-floor reduction, compression, and peak limiting here."
                    )
                }
            } else {
                // Source recording picker
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                            .clickable { showPicker = true }
                            .testTag("studio_select_recording"),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = StudioViolet.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = StudioViolet)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selected.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    "${formatDuration(selected.durationMs)} • ${selected.audioFormat.displayName} • ${selected.sampleRate / 1000} kHz",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "Change",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Honest disclaimer
                item {
                    StudioNoticeBanner(
                        text = "Noise reduction uses soft downward expansion tuned to preserve quiet speech rather than aggressive AI removal."
                    )
                }

                val feedback = state.errorMessage ?: state.statusMessage
                if (!feedback.isNullOrBlank()) {
                    item {
                        StudioNoticeBanner(text = feedback, isWarning = state.errorMessage != null)
                    }
                }

                // Presets
                item {
                    SectionHeader(title = "Presets")
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(EnhancementPreset.entries) { preset ->
                            val active = state.selectedPreset == preset
                            Surface(
                                modifier = Modifier
                                    .width(168.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(
                                        1.dp,
                                        if (active) StudioViolet else MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable { onApplyPreset(preset) }
                                    .testTag("studio_preset_${preset.name.lowercase()}"),
                                color = if (active) StudioViolet.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(preset.displayName, style = MaterialTheme.typography.titleSmall)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        preset.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }

                // A/B Compare Card
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.CompareArrows, contentDescription = null, tint = ElectricBlue)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "A/B Compare",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onTogglePlayCompare,
                                    enabled = !state.isProcessing,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        if (isPlaying) "Pause" else "Play",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompareChip(
                                    label = "Original",
                                    selected = !state.isListeningEnhanced,
                                    onClick = { onSetCompareMode(false) },
                                    modifier = Modifier.weight(1f)
                                )
                                CompareChip(
                                    label = if (state.previewEnhancedPath != null) "Enhanced ✓" else "Enhanced",
                                    selected = state.isListeningEnhanced && state.previewEnhancedPath != null,
                                    onClick = { onSetCompareMode(true) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (state.isProcessing) {
                                Spacer(modifier = Modifier.height(12.dp))
                                LinearProgressIndicator(
                                    progress = { state.progress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp)
                                )
                            }
                        }
                    }
                }

                // Voice & Noise Controls
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Voice & Noise Control", style = MaterialTheme.typography.titleSmall)
                            DspSlider(
                                label = "Noise Floor Reduction",
                                value = state.settings.noiseReductionAmount,
                                valueText = "${(state.settings.noiseReductionAmount * 100).toInt()}%",
                                range = 0f..1f,
                                onValueChange = { v -> onUpdateSettings { it.copy(noiseReductionAmount = v) } }
                            )
                            DspSlider(
                                label = "Voice Presence Boost",
                                value = state.settings.voiceEnhancement,
                                valueText = "${(state.settings.voiceEnhancement * 100).toInt()}%",
                                range = 0f..1f,
                                onValueChange = { v -> onUpdateSettings { it.copy(voiceEnhancement = v) } }
                            )
                            DspToggleRow(
                                label = "High-Pass Rumble Cut (${state.settings.highPassHz.toInt()} Hz)",
                                checked = state.settings.highPassEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(highPassEnabled = c) } }
                            )
                        }
                    }
                }

                // EQ & Tone
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Equalizer & Tone", style = MaterialTheme.typography.titleSmall)
                            DspSlider(
                                label = "Bass (120 Hz shelf)",
                                value = state.settings.bassGainDb,
                                valueText = String.format("%+.1f dB", state.settings.bassGainDb),
                                range = -8f..8f,
                                onValueChange = { v -> onUpdateSettings { it.copy(bassGainDb = v) } }
                            )
                            DspSlider(
                                label = "Low-Mid (400 Hz)",
                                value = state.settings.eqLowMidDb,
                                valueText = String.format("%+.1f dB", state.settings.eqLowMidDb),
                                range = -6f..6f,
                                onValueChange = { v -> onUpdateSettings { it.copy(eqLowMidDb = v) } }
                            )
                            DspSlider(
                                label = "Mid (1.2 kHz)",
                                value = state.settings.eqMidDb,
                                valueText = String.format("%+.1f dB", state.settings.eqMidDb),
                                range = -6f..6f,
                                onValueChange = { v -> onUpdateSettings { it.copy(eqMidDb = v) } }
                            )
                            DspSlider(
                                label = "Presence (2.8 kHz)",
                                value = state.settings.eqPresenceDb,
                                valueText = String.format("%+.1f dB", state.settings.eqPresenceDb),
                                range = -6f..6f,
                                onValueChange = { v -> onUpdateSettings { it.copy(eqPresenceDb = v) } }
                            )
                            DspSlider(
                                label = "Treble (7 kHz shelf)",
                                value = state.settings.trebleGainDb,
                                valueText = String.format("%+.1f dB", state.settings.trebleGainDb),
                                range = -8f..8f,
                                onValueChange = { v -> onUpdateSettings { it.copy(trebleGainDb = v) } }
                            )
                        }
                    }
                }

                // Dynamics & Fades
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Dynamics & Fades", style = MaterialTheme.typography.titleSmall)
                            DspToggleRow(
                                label = "Dynamic Compressor",
                                checked = state.settings.compressorEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(compressorEnabled = c) } }
                            )
                            if (state.settings.compressorEnabled) {
                                DspSlider(
                                    label = "Compression Amount",
                                    value = state.settings.compressorAmount,
                                    valueText = "${(state.settings.compressorAmount * 100).toInt()}%",
                                    range = 0f..1f,
                                    onValueChange = { v -> onUpdateSettings { it.copy(compressorAmount = v) } }
                                )
                            }
                            DspToggleRow(
                                label = "Loudness / Peak Normalization",
                                checked = state.settings.normalizeEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(normalizeEnabled = c) } }
                            )
                            DspToggleRow(
                                label = "Soft Peak Limiter (-0.5 dBFS)",
                                checked = state.settings.limiterEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(limiterEnabled = c) } }
                            )
                            DspSlider(
                                label = "Fade In",
                                value = state.settings.fadeInMs.toFloat(),
                                valueText = "${state.settings.fadeInMs} ms",
                                range = 0f..1500f,
                                onValueChange = { v -> onUpdateSettings { it.copy(fadeInMs = v.toInt()) } }
                            )
                            DspSlider(
                                label = "Fade Out",
                                value = state.settings.fadeOutMs.toFloat(),
                                valueText = "${state.settings.fadeOutMs} ms",
                                range = 0f..2000f,
                                onValueChange = { v -> onUpdateSettings { it.copy(fadeOutMs = v.toInt()) } }
                            )
                        }
                    }
                }

                // Action buttons
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRenderPreview,
                            enabled = !state.isProcessing,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).height(52.dp).testTag("studio_render_preview")
                        ) {
                            Text(
                                "Render Preview",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onSaveEnhancedCopy,
                            enabled = !state.isProcessing,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioViolet, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).height(52.dp).testTag("studio_save_enhanced")
                        ) {
                            Icon(Icons.Rounded.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Save Copy",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Choose Recording") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(recordings) { rec ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectRecording(rec)
                                    showPicker = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(rec.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(
                                "${formatDuration(rec.durationMs)} • ${rec.audioFormat.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun CompareChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                1.dp,
                if (selected) ElectricBlue else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick),
        color = if (selected) ElectricBlue.copy(alpha = 0.2f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DspSlider(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                valueText,
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun DspToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

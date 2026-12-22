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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackState
import com.example.data.RecordingEntity
import com.example.data.formatDurationPrecise
import com.example.ui.components.StudioNoticeBanner
import com.example.ui.components.WaveformScrubber
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.EditorUiState

@Composable
fun EditorScreen(
    state: EditorUiState,
    allRecordings: List<RecordingEntity>,
    playbackState: PlaybackState,
    onRangeChange: (Float, Float) -> Unit,
    onSplitPointChange: (Float) -> Unit,
    onTrim: () -> Unit,
    onCutSelection: () -> Unit,
    onSplitAndSave: () -> Unit,
    onMergeWith: (RecordingEntity) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePreviewPlay: (String) -> Unit,
    onSaveCopy: (String) -> Unit,
    onConfirmOverwrite: () -> Unit,
    onBack: () -> Unit
) {
    var mode by remember { mutableStateOf(0) } // 0=Range (Trim/Cut), 1=Split
    var showSaveDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }

    val workingPath = state.workingPath
    val isPlaying = workingPath != null && playbackState.activePath == workingPath && playbackState.isPlaying
    val progress = if (workingPath != null && playbackState.activePath == workingPath && playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 700.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Navigate back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio Editor", style = MaterialTheme.typography.titleLarge)
                        Text(
                            state.recording?.title ?: "Loading…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onUndo, enabled = state.canUndo && !state.isProcessing) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = onRedo, enabled = state.canRedo && !state.isProcessing) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                }
            }

            item {
                StudioNoticeBanner(
                    text = "Non-destructive editing: your original file stays untouched unless you explicitly choose to overwrite it."
                )
            }

            val feedback = state.errorMessage ?: state.statusMessage
            if (!feedback.isNullOrBlank()) {
                item {
                    StudioNoticeBanner(
                        text = feedback,
                        isWarning = state.errorMessage != null
                    )
                }
            }

            // Mode switch tabs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Trim / Cut" to 0, "Split" to 1).forEach { (label, idx) ->
                        val active = mode == idx
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (active) ElectricBlue else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { mode = idx },
                            color = if (active) ElectricBlue.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Waveform Editor Canvas
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (state.isProcessing) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Processing audio chunk…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        WaveformScrubber(
                            peaks = state.peaks,
                            progressFraction = progress,
                            selectionStart = if (mode == 0) state.startFraction else null,
                            selectionEnd = if (mode == 0) state.endFraction else null,
                            splitMarker = if (mode == 1) state.splitFraction else null,
                            onSeek = { frac ->
                                if (mode == 1) onSplitPointChange(frac)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (mode == 0) {
                            RangeSlider(
                                value = state.startFraction..state.endFraction,
                                onValueChange = { onRangeChange(it.start, it.endInclusive) },
                                valueRange = 0f..1f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "IN ${formatDurationPrecise((state.durationMs * state.startFraction).toLong())}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlue
                                )
                                Text(
                                    "OUT ${formatDurationPrecise((state.durationMs * state.endFraction).toLong())}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioViolet
                                )
                            }
                        } else {
                            Slider(
                                value = state.splitFraction,
                                onValueChange = onSplitPointChange,
                                valueRange = 0.05f..0.95f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "SPLIT AT ${formatDurationPrecise((state.durationMs * state.splitFraction).toLong())}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RecordCrimson
                                )
                                Text(
                                    "TOTAL ${formatDurationPrecise(state.durationMs)}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Preview Working Audio
            item {
                OutlinedButton(
                    onClick = { if (workingPath != null) onTogglePreviewPlay(workingPath) },
                    enabled = workingPath != null && !state.isProcessing,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isPlaying) "Pause Preview" else "Preview Working Audio")
                }
            }

            // Edit Actions
            item {
                if (mode == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onTrim,
                            enabled = !state.isProcessing,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("editor_trim_button")
                        ) {
                            Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Keep Trim", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onCutSelection,
                            enabled = !state.isProcessing,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("editor_cut_button")
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cut Out", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    Button(
                        onClick = onSplitAndSave,
                        enabled = !state.isProcessing,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("editor_split_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Split & Save Both Parts")
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showMergeDialog = true },
                    enabled = !state.isProcessing && allRecordings.size > 1,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("editor_merge_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.CallMerge, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Merge With Another Recording")
                }
            }

            // Save Copy / Overwrite
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showSaveDialog = true },
                        enabled = !state.isProcessing && workingPath != null,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("editor_save_copy_button")
                    ) {
                        Icon(Icons.Rounded.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Copy", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { showOverwriteConfirm = true },
                        enabled = !state.isProcessing && state.canUndo,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Text("Overwrite", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    if (showSaveDialog) {
        var title by remember(state.recording?.title) {
            mutableStateOf("${state.recording?.title ?: "Recording"} (Edited)")
        }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Edited Copy") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("New file title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSaveDialog = false
                    onSaveCopy(title)
                }) { Text("Save WAV Copy") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMergeDialog) {
        val candidates = allRecordings.filter { it.id != state.recording?.id }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = { Text("Append Recording") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp)) {
                    items(candidates) { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showMergeDialog = false
                                    onMergeWith(rec)
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    "${formatDurationPrecise(rec.durationMs)} • ${rec.audioFormat.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMergeDialog = false }) { Text("Close") }
            }
        )
    }

    if (showOverwriteConfirm) {
        AlertDialog(
            onDismissRequest = { showOverwriteConfirm = false },
            title = { Text("Overwrite original recording?") },
            text = { Text("This permanently replaces the original audio file with your edited version. Consider saving a copy instead.") },
            confirmButton = {
                Button(
                    onClick = {
                        showOverwriteConfirm = false
                        onConfirmOverwrite()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RecordCrimson)
                ) { Text("Overwrite") }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

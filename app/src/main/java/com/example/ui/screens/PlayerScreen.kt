package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackState
import com.example.data.BookmarkEntity
import com.example.data.RecordingEntity
import com.example.data.TranscriptEntity
import com.example.data.decodePeaks
import com.example.data.formatDuration
import com.example.data.formatFileSize
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.TimestampedTranscriptView
import com.example.ui.components.WaveformScrubber
import com.example.ui.theme.AmberMeter
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun PlayerScreen(
    recording: RecordingEntity?,
    bookmarks: List<BookmarkEntity>,
    transcript: TranscriptEntity?,
    playbackState: PlaybackState,
    onLoadAndPlay: (String, Long, Boolean) -> Unit,
    onTogglePlayPause: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onAddBookmark: (Long, String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onToggleFavorite: (RecordingEntity) -> Unit,
    onRename: (Long, String) -> Unit,
    onExportUri: (RecordingEntity, android.net.Uri) -> Unit,
    onBuildShareIntent: (RecordingEntity) -> Intent?,
    onOpenEditor: (Long) -> Unit,
    onOpenStudio: (Long) -> Unit,
    onOpenAi: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showRename by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(recording?.audioFormat?.mimeType ?: "audio/*")
    ) { uri ->
        if (uri != null && recording != null) {
            onExportUri(recording, uri)
        }
    }

    LaunchedEffect(recording?.filePath) {
        if (recording != null && playbackState.activePath != recording.filePath) {
            onLoadAndPlay(recording.filePath, 0L, false)
        }
    }

    if (recording == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Rounded.Info,
                title = "Recording unavailable",
                subtitle = "This recording may have been moved or removed.",
                actionLabel = "Go Back",
                onAction = onBack
            )
        }
        return
    }

    val isCurrent = playbackState.activePath == recording.filePath
    val positionMs = if (isCurrent) playbackState.positionMs else 0L
    val totalMs = if (isCurrent && playbackState.durationMs > 0L) playbackState.durationMs else recording.durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    val isPlaying = isCurrent && playbackState.isPlaying
    val peaks = remember(recording.waveformPeaksCsv) { decodePeaks(recording.waveformPeaksCsv) }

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
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top App Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("player_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Navigate back")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Audio Player",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onToggleFavorite(recording) }) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = "Toggle favorite",
                            tint = if (recording.isFavorite) AmberMeter else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showInfo = true }) {
                        Icon(Icons.Rounded.Info, contentDescription = "File information")
                    }
                }
            }

            // Title & metadata
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = recording.title,
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showRename = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Rename recording", modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = "${recording.recordingMode.displayName} • ${recording.audioFormat.displayName} • ${recording.sampleRate / 1000} kHz • ${formatFileSize(recording.fileSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Interactive Waveform Timeline Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        WaveformScrubber(
                            peaks = peaks,
                            progressFraction = progress,
                            bookmarks = bookmarks,
                            durationMs = totalMs,
                            onSeek = { frac ->
                                val target = (frac * totalMs).toLong()
                                if (!isCurrent) onLoadAndPlay(recording.filePath, target, false)
                                else onSeekTo(target)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(116.dp)
                                .testTag("player_waveform_scrubber")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatDuration(positionMs),
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = formatDuration(totalMs),
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!playbackState.error.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = playbackState.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Transport Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onSkipBy(-10_000L) }, modifier = Modifier.testTag("player_skip_back")) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "Skip back 10 seconds", modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(ElectricBlue, StudioViolet)))
                            .clickable { onTogglePlayPause(recording.filePath) }
                            .testTag("player_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    IconButton(onClick = { onSkipBy(10_000L) }, modifier = Modifier.testTag("player_skip_forward")) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "Skip forward 10 seconds", modifier = Modifier.size(30.dp))
                    }
                }
            }

            // Speed selector
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(PLAYBACK_SPEEDS) { spd ->
                        val active = kotlin.math.abs(playbackState.speed - spd) < 0.01f
                        val label = if (spd == spd.toInt().toFloat()) "${spd.toInt()}x" else "${spd}x"
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (active) ElectricBlue else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSetSpeed(spd) },
                            color = if (active) ElectricBlue.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = label,
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }

            // Studio Quick Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlayerToolCard(
                        icon = Icons.Rounded.ContentCut,
                        label = "Edit",
                        accent = ElectricBlue,
                        onClick = { onOpenEditor(recording.id) },
                        modifier = Modifier.weight(1f).testTag("player_open_editor")
                    )
                    PlayerToolCard(
                        icon = Icons.Rounded.Tune,
                        label = "Enhance",
                        accent = StudioViolet,
                        onClick = { onOpenStudio(recording.id) },
                        modifier = Modifier.weight(1f).testTag("player_open_studio")
                    )
                    PlayerToolCard(
                        icon = Icons.Rounded.AutoAwesome,
                        label = "AI Notes",
                        accent = AmberMeter,
                        onClick = { onOpenAi(recording.id) },
                        modifier = Modifier.weight(1f).testTag("player_open_ai")
                    )
                }
            }

            // Share & Export Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            exportLauncher.launch("${recording.title}.${recording.audioFormat.extension}")
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("player_export_button")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            val intent = onBuildShareIntent(recording)
                            if (intent != null) {
                                context.startActivity(Intent.createChooser(intent, "Share ${recording.title}"))
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("player_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Bookmarks Section
            item {
                SectionHeader(
                    title = "Bookmarks (${bookmarks.size})",
                    actionLabel = "+ Add",
                    onAction = { showBookmarkDialog = true }
                )
            }

            if (bookmarks.isEmpty()) {
                item {
                    Text(
                        text = "Tap + Add to pin important moments along the timeline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(bookmarks, key = { it.id }) { bm ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (!isCurrent) onLoadAndPlay(recording.filePath, bm.positionMs, true)
                                else onSeekTo(bm.positionMs)
                            }
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = AmberMeter, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    formatDuration(bm.positionMs),
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberMeter
                                )
                            }
                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete bookmark", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Interactive Timestamped Transcript Section
            if (transcript != null && transcript.fullText.isNotBlank()) {
                item {
                    SectionHeader(
                        title = "Transcript",
                        actionLabel = "AI Notes",
                        onAction = { onOpenAi(recording.id) }
                    )
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (transcript.isPlaceholder) {
                                Text(
                                    text = "SAMPLE OUTPUT • Configure Groq or OpenRouter for live timestamps",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberMeter
                                )
                            }
                            TimestampedTranscriptView(
                                rawText = transcript.fullText,
                                currentPositionMs = if (isCurrent) positionMs else null,
                                isPlaying = isPlaying,
                                onJumpToTimestamp = { tsMs ->
                                    if (!isCurrent) onLoadAndPlay(recording.filePath, tsMs, true)
                                    else {
                                        onSeekTo(tsMs)
                                        if (!isPlaying) onTogglePlayPause(recording.filePath)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    if (showRename) {
        var newName by remember(recording.title) { mutableStateOf(recording.title) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename Recording") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRename(recording.id, newName)
                    showRename = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Cancel") }
            }
        )
    }

    if (showBookmarkDialog) {
        var label by remember { mutableStateOf("Key moment ${bookmarks.size + 1}") }
        AlertDialog(
            onDismissRequest = { showBookmarkDialog = false },
            title = { Text("Add Bookmark at ${formatDuration(positionMs)}") },
            text = {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onAddBookmark(positionMs, label)
                    showBookmarkDialog = false
                }) { Text("Pin") }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarkDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showInfo) {
        val dateStr = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()).format(Date(recording.createdAt))
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("File Information") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoLine("Title", recording.title)
                    InfoLine("Created", dateStr)
                    InfoLine("Duration", formatDuration(recording.durationMs))
                    InfoLine("Size", formatFileSize(recording.fileSizeBytes))
                    InfoLine("Format", recording.audioFormat.displayName)
                    InfoLine("Sample Rate", "${recording.sampleRate} Hz")
                    InfoLine("Channels", if (recording.channels == 2) "Stereo (2)" else "Mono (1)")
                    InfoLine("Bitrate / Depth", recording.bitrateOrBitDepth)
                    InfoLine("Mode", recording.recordingMode.displayName)
                    InfoLine("Enhanced Copy", if (recording.isEnhancedCopy) "Yes" else "Original")
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PlayerToolCard(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.audio.LiveRecordingState
import com.example.audio.RecordingPhase
import com.example.data.AppSettings
import com.example.data.RecordingMode
import com.example.data.formatDuration
import com.example.data.formatDurationPrecise
import com.example.ui.components.LevelMeterBar
import com.example.ui.components.LiveWaveformCanvas
import com.example.ui.components.PulsingRecordDot
import com.example.ui.components.StudioNoticeBanner
import com.example.ui.theme.AmberMeter
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioViolet

@Composable
fun RecordingScreen(
    state: LiveRecordingState,
    selectedMode: RecordingMode,
    settings: AppSettings,
    onStartRecording: (title: String, mode: RecordingMode?) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStopAndSave: () -> Unit,
    onDiscard: () -> Unit,
    onAddBookmark: () -> Unit,
    onRenameLive: (String) -> Unit,
    onOpenModes: () -> Unit,
    onBack: () -> Unit,
    onSavedNavigateToPlayer: (Long) -> Unit,
    onConsumeSavedId: () -> Unit,
    onClearNotice: () -> Unit
) {
    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedExplicitly by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var pendingAutoStart by remember { mutableStateOf(false) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        hasMicPermission = micGranted
        permissionDeniedExplicitly = !micGranted
        if (micGranted && pendingAutoStart) {
            pendingAutoStart = false
            onStartRecording(draftTitle, selectedMode)
        }
    }

    fun requestPermissionsAndStart() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val needsMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        if (!needsMic) {
            hasMicPermission = true
            onStartRecording(draftTitle, selectedMode)
        } else {
            pendingAutoStart = true
            permissionsLauncher.launch(perms.toTypedArray())
        }
    }

    LaunchedEffect(state.lastSavedRecordingId) {
        val savedId = state.lastSavedRecordingId
        if (savedId != null) {
            onConsumeSavedId()
            onSavedNavigateToPlayer(savedId)
        }
    }

    val isActive = state.phase == RecordingPhase.RECORDING || state.phase == RecordingPhase.PAUSED
    val isRecording = state.phase == RecordingPhase.RECORDING
    val isPaused = state.phase == RecordingPhase.PAUSED
    val displayTitle = if (isActive) state.title else draftTitle.ifBlank { "${selectedMode.shortName} Recording" }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        if (isRecording) RecordCrimson.copy(alpha = 0.08f)
                        else ElectricBlue.copy(alpha = 0.07f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("recorder_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Navigate back")
                }

                // Status badge
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = when {
                        isRecording -> RecordCrimson.copy(alpha = 0.16f)
                        isPaused -> AmberMeter.copy(alpha = 0.16f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.border(
                        1.dp,
                        when {
                            isRecording -> RecordCrimson.copy(alpha = 0.55f)
                            isPaused -> AmberMeter.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                        RoundedCornerShape(20.dp)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isActive) {
                            PulsingRecordDot(isActive = isRecording)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = when (state.phase) {
                                RecordingPhase.RECORDING -> "RECORDING"
                                RecordingPhase.PAUSED -> "PAUSED"
                                RecordingPhase.SAVING -> "SAVING…"
                                RecordingPhase.ERROR -> "ERROR"
                                RecordingPhase.IDLE -> "READY"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isRecording -> RecordCrimson
                                isPaused -> AmberMeter
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                IconButton(onClick = onOpenModes, enabled = !isActive) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Select recording mode")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Editable Title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showRenameDialog = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit recording title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Format / Sample Rate / Mic badge row
            val activeFormat = if (isActive) state.format else selectedMode.recommendedFormat
            val activeRate = if (isActive) state.sampleRate else selectedMode.recommendedSampleRate
            val activeChannels = if (isActive) state.channels else selectedMode.recommendedChannels
            val activeMic = if (isActive) state.activeMicLabel else settings.preferredMicName

            Text(
                text = "${activeFormat.displayName} • ${activeRate / 1000} kHz • ${if (activeChannels == 2) "Stereo" else "Mono"} • $activeMic",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Main Timer
            Text(
                text = formatDurationPrecise(state.elapsedMs),
                fontFamily = JetBrainsMono,
                fontSize = 48.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-1).sp,
                color = when {
                    isRecording -> MaterialTheme.colorScheme.onBackground
                    isPaused -> AmberMeter
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("recorder_timer_text")
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Permission Denied Inline Rationale
            if (!hasMicPermission && permissionDeniedExplicitly) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = RecordCrimson.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, RecordCrimson.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MicOff,
                            contentDescription = null,
                            tint = RecordCrimson,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Microphone Access Needed",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "VoxPro records audio strictly when you press Record and shows a persistent notification. Grant microphone permission to begin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { requestPermissionsAndStart() },
                            colors = ButtonDefaults.buttonColors(containerColor = RecordCrimson)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Allow Microphone")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Status / Error Notices
            val notice = state.errorMessage ?: state.statusNotice
            if (!notice.isNullOrBlank()) {
                StudioNoticeBanner(
                    text = notice,
                    isWarning = state.errorMessage != null || state.lowStorageWarning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClearNotice() }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Large Live Audio Waveform Card (actual mic levels)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isActive) "LIVE INPUT WAVEFORM" else "MIC MONITOR READY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (state.bookmarks.isNotEmpty()) "${state.bookmarks.size} markers" else "0 markers",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberMeter
                        )
                    }

                    LiveWaveformCanvas(
                        amplitudes = state.liveWaveform,
                        isRecording = isRecording,
                        isPaused = isPaused,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 12.dp)
                            .testTag("live_waveform_canvas")
                    )

                    LevelMeterBar(
                        db = state.currentDb,
                        peakDb = state.peakDb,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Bookmarks strip
            if (state.bookmarks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.bookmarks) { bm ->
                        Surface(
                            color = AmberMeter.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.border(1.dp, AmberMeter.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = "${bm.label} • ${formatDuration(bm.positionMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberMeter,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Primary Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Bookmark or Discard button
                if (isActive) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable(onClick = onAddBookmark)
                                .testTag("recorder_bookmark_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Add bookmark",
                                tint = AmberMeter,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Bookmark", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Spacer(modifier = Modifier.width(68.dp))
                }

                // Giant Circular Record / Pause / Resume Button
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(
                            if (isRecording) {
                                Brush.linearGradient(listOf(AmberMeter, Color(0xFFF59E0B)))
                            } else {
                                Brush.linearGradient(listOf(RecordCrimson, Color(0xFFD92338)))
                            }
                        )
                        .border(4.dp, MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                        .clickable {
                            when (state.phase) {
                                RecordingPhase.IDLE, RecordingPhase.ERROR -> requestPermissionsAndStart()
                                RecordingPhase.RECORDING -> onPause()
                                RecordingPhase.PAUSED -> onResume()
                                RecordingPhase.SAVING -> Unit
                            }
                        }
                        .testTag("recorder_primary_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isRecording -> Icons.Rounded.Pause
                            isPaused -> Icons.Rounded.PlayArrow
                            else -> Icons.Rounded.FiberManualRecord
                        },
                        contentDescription = when {
                            isRecording -> "Pause recording"
                            isPaused -> "Resume recording"
                            else -> "Start recording"
                        },
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }

                // Stop & Save button
                if (isActive) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(ElectricBlue, StudioViolet))
                                )
                                .clickable(onClick = onStopAndSave)
                                .testTag("recorder_stop_save_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop and save recording",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Save", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Spacer(modifier = Modifier.width(68.dp))
                }
            }

            if (isActive) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { showDiscardDialog = true },
                    modifier = Modifier.testTag("recorder_discard_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Discard session", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showRenameDialog) {
        var text by remember(displayTitle) { mutableStateOf(if (isActive) state.title else draftTitle) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Recording Title") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text("e.g. Product Sync") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (isActive) onRenameLive(text.trim()) else draftTitle = text.trim()
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard this recording?") },
            text = { Text("All captured audio from the current session will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        onDiscard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RecordCrimson)
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("Keep Recording") }
            }
        )
    }
}

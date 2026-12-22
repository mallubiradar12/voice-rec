package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ai.NoteTemplate
import com.example.audio.PlaybackState
import com.example.data.RecordingEntity
import com.example.data.formatDuration
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NoteTemplatesPanel
import com.example.ui.components.StudioNoticeBanner
import com.example.ui.components.TimestampedTranscriptView
import com.example.ui.theme.AmberMeter
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.AiUiState

@Composable
fun AiAssistantScreen(
    state: AiUiState,
    recordings: List<RecordingEntity>,
    onSelectRecording: (RecordingEntity) -> Unit,
    onRunPreviewAnalysis: () -> Unit,
    onStartDictation: () -> Unit,
    onStopDictation: () -> Unit,
    onSearchChange: (String) -> Unit,
    onUpdateManualText: (String) -> Unit,
    onExportTxtUri: (android.net.Uri) -> Unit,
    onExportPdfUri: (android.net.Uri) -> Unit,
    onShareTranscript: (asPdf: Boolean, onReady: (Intent) -> Unit) -> Unit,
    onSelectTemplate: (NoteTemplate) -> Unit,
    onGenerateTemplate: (NoteTemplate) -> Unit,
    onExportTemplateTxtUri: (android.net.Uri) -> Unit,
    onExportTemplatePdfUri: (android.net.Uri) -> Unit,
    onShareTemplatePdf: (onReady: (Intent) -> Unit) -> Unit,
    playbackState: PlaybackState,
    onJumpToTimestamp: (RecordingEntity, Long) -> Unit,
    onOpenConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showPicker by remember { mutableStateOf(false) }
    var pendingUploadAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var activeTab by remember { mutableStateOf(1) } // 0=Transcript, 1=Templates, 2=Summary, 3=Points, 4=Actions

    val selected = state.selectedRecording ?: recordings.firstOrNull()
    LaunchedEffect(recordings, state.selectedRecording?.id) {
        if (state.selectedRecording == null && recordings.isNotEmpty()) {
            onSelectRecording(recordings.first())
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartDictation()
    }

    val txtExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> if (uri != null) onExportTxtUri(uri) }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> if (uri != null) onExportPdfUri(uri) }

    val templateTxtExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> if (uri != null) onExportTemplateTxtUri(uri) }

    val templatePdfExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> if (uri != null) onExportTemplatePdfUri(uri) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header banner with generated AI wave art
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 148.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, ElectricBlue.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ai_wave),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xE0090B12), Color(0x99090B12))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badgeTint = if (state.isAnyConnected) com.example.ui.theme.EmeraldMeter else AmberMeter
                            Surface(
                                color = badgeTint.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = state.providerName.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onOpenConfig)
                                    .testTag("ai_open_config_button")
                            ) {
                                Text(
                                    text = "Configure AI",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                "AI Assistant",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Groq Whisper transcription, OpenRouter summaries & exports",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD0DAF5),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Connection / Setup Notice
            item {
                StudioNoticeBanner(
                    text = state.setupNotice,
                    isWarning = !state.isAnyConnected,
                    modifier = Modifier
                        .clickable(onClick = onOpenConfig)
                        .testTag("ai_firebase_notice")
                )
            }

            if (recordings.isEmpty() || selected == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "No recordings available",
                        subtitle = "Create a recording first to attach a transcript, preview AI notes, or export TXT and PDF reports."
                    )
                }
            } else {
                // Recording Selector
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                            .clickable { showPicker = true },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selected.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    "${formatDuration(selected.durationMs)} • ${selected.audioFormat.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                // Actions: Preview AI Analysis + Real On-Device SpeechRecognizer Dictation
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if ((state.isGroqConnected || state.hasGroqKey) && state.askBeforeAudioUpload) {
                                    pendingUploadAction = onRunPreviewAnalysis
                                } else {
                                    onRunPreviewAnalysis()
                                }
                            },
                            enabled = !state.isAnalyzing && !state.isGeneratingTemplate,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("ai_preview_button")
                        ) {
                            if (state.isAnalyzing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    state.isGroqConnected || state.hasGroqKey -> "Transcribe"
                                    state.isAnyConnected || state.hasAnyKey -> "Analyze"
                                    else -> "Preview"
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (state.isDictating) {
                                    onStopDictation()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) onStartDictation()
                                    else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("ai_dictate_button")
                        ) {
                            Icon(
                                if (state.isDictating) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (state.isDictating) RecordCrimson else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isDictating) "Stop" else "Dictate",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val feedback = state.errorMessage ?: state.statusMessage
                if (!feedback.isNullOrBlank()) {
                    item {
                        val isError = state.errorMessage != null
                        StudioNoticeBanner(
                            text = if (isError) "$feedback (Tap to check AI Settings)" else feedback,
                            isWarning = isError,
                            modifier = if (isError) Modifier.clickable(onClick = onOpenConfig) else Modifier
                        )
                    }
                }

                val tr = state.transcript
                val hasRealTranscript = tr != null && !tr.isPlaceholder && tr.fullText.isNotBlank()

                // Section Tabs (always visible so Custom Note Templates are 1-tap accessible)
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val tabs = listOf("Transcript", "Templates", "Summary", "Points", "Actions")
                        items(tabs.size) { idx ->
                            val label = tabs[idx]
                            val active = activeTab == idx
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        if (active) ElectricBlue else MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { activeTab = idx }
                                    .testTag("ai_tab_${label.lowercase()}"),
                                color = if (active) ElectricBlue.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTab == 1) {
                    item {
                        NoteTemplatesPanel(
                            selectedTemplate = state.selectedTemplate,
                            savedNotes = state.savedTemplateNotes,
                            isGenerating = state.isGeneratingTemplate,
                            isAnyConnected = state.isAnyConnected,
                            hasAnyKey = state.hasAnyKey,
                            onSelectTemplate = onSelectTemplate,
                            onGenerateTemplate = { template ->
                                val needsAudioUpload = !hasRealTranscript &&
                                    state.liveDictationText.isBlank() &&
                                    (state.isGroqConnected || state.hasGroqKey) &&
                                    state.askBeforeAudioUpload
                                if (needsAudioUpload) {
                                    pendingUploadAction = { onGenerateTemplate(template) }
                                } else {
                                    onGenerateTemplate(template)
                                }
                            },
                            onCopyContent = { text ->
                                clipboard.setText(AnnotatedString(text))
                                Toast.makeText(
                                    context,
                                    "Copied ${state.selectedTemplate.displayName} to clipboard",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onExportTxt = {
                                val slug = state.selectedTemplate.id.lowercase()
                                templateTxtExportLauncher.launch("${selected.title}_$slug.txt")
                            },
                            onExportPdf = {
                                val slug = state.selectedTemplate.id.lowercase()
                                templatePdfExportLauncher.launch("${selected.title}_$slug.pdf")
                            },
                            onSharePdf = {
                                onShareTemplatePdf { intent ->
                                    context.startActivity(
                                        Intent.createChooser(intent, "Share ${state.selectedTemplate.displayName} PDF")
                                    )
                                }
                            }
                        )
                    }
                } else if (tr != null) {
                    // Search inside transcript
                    if (activeTab == 0) {
                        item {
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = onSearchChange,
                                placeholder = { Text("Search transcript…") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (tr.isPlaceholder) {
                                    Text(
                                        "SAMPLE OUTPUT • Configure a free Groq or OpenRouter key for live AI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberMeter
                                    )
                                }
                                Text(
                                    "Speakers: ${tr.speakerLabels}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                when (activeTab) {
                                    0 -> {
                                        val isThisAudioActive = playbackState.activePath == selected.filePath
                                        TimestampedTranscriptView(
                                            rawText = tr.fullText,
                                            searchQuery = state.searchQuery,
                                            currentPositionMs = if (isThisAudioActive) playbackState.positionMs else null,
                                            isPlaying = isThisAudioActive && playbackState.isPlaying,
                                            onJumpToTimestamp = { tsMs ->
                                                onJumpToTimestamp(selected, tsMs)
                                            }
                                        )
                                    }
                                    2 -> Text(
                                        tr.summary.ifBlank { "No summary available yet." },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    3 -> {
                                        if (tr.keyPoints.isEmpty()) {
                                            Text("No key points extracted yet.", style = MaterialTheme.typography.bodySmall)
                                        } else {
                                            tr.keyPoints.forEach { pt ->
                                                Text("• $pt", style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                    4 -> {
                                        if (tr.actionItems.isEmpty()) {
                                            Text("No action items extracted yet.", style = MaterialTheme.typography.bodySmall)
                                        } else {
                                            tr.actionItems.forEach { item ->
                                                Text("☐ $item", style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Export TXT / PDF + Share
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { txtExportLauncher.launch("${selected.title}_transcript.txt") },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ai_export_txt")
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("TXT", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = { pdfExportLauncher.launch("${selected.title}_transcript.pdf") },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ai_export_pdf")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PDF", maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = {
                                    onShareTranscript(true) { intent ->
                                        context.startActivity(Intent.createChooser(intent, "Share PDF Transcript"))
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                } else {
                    // Quick manual note entry
                    item {
                        OutlinedTextField(
                            value = state.liveDictationText,
                            onValueChange = onUpdateManualText,
                            label = { Text("Manual notes / dictation transcript") },
                            minLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Select Recording") },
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

    pendingUploadAction?.let { proceed ->
        AlertDialog(
            onDismissRequest = { pendingUploadAction = null },
            title = { Text("Upload Audio to Groq Whisper?") },
            text = {
                Text(
                    "To transcribe \"${selected?.title ?: "this recording"}\", VoxPro will securely upload the audio file directly to Groq's Whisper API using your configured key. Your original local recording remains untouched."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingUploadAction = null
                        proceed()
                    },
                    modifier = Modifier.testTag("ai_upload_confirm_button")
                ) {
                    Text("Upload & Transcribe")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUploadAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

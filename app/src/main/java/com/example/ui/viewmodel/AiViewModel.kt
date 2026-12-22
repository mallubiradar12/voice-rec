package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VoxProApplication
import com.example.ai.NoteTemplate
import com.example.ai.TranscriptExporter
import com.example.data.NoteTemplateEntity
import com.example.data.RecordingEntity
import com.example.data.TranscriptEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiUiState(
    val selectedRecording: RecordingEntity? = null,
    val transcript: TranscriptEntity? = null,
    val isCloudConfigured: Boolean = false,
    val isGroqConnected: Boolean = false,
    val isAnyConnected: Boolean = false,
    val hasGroqKey: Boolean = false,
    val hasAnyKey: Boolean = false,
    val askBeforeAudioUpload: Boolean = true,
    val providerName: String = "",
    val setupNotice: String = "",
    val isAnalyzing: Boolean = false,
    val isDictating: Boolean = false,
    val liveDictationText: String = "",
    val searchQuery: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val selectedTemplate: NoteTemplate = NoteTemplate.MEETING_MINUTES,
    val savedTemplateNotes: Map<NoteTemplate, NoteTemplateEntity> = emptyMap(),
    val isGeneratingTemplate: Boolean = false
)

class AiViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoxProApplication
    private val repository = app.container.recordingRepository
    private val aiRepository = app.container.aiRepository
    private val aiConfigStore = app.container.aiConfigStore

    private var speechRecognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(
        AiUiState(
            isCloudConfigured = aiRepository.isCloudConfigured,
            isGroqConnected = aiConfigStore.config.value.isGroqConnected,
            isAnyConnected = aiConfigStore.config.value.isAnyConnected,
            hasGroqKey = aiConfigStore.config.value.hasGroqKey,
            hasAnyKey = aiConfigStore.config.value.hasAnyKey,
            askBeforeAudioUpload = aiConfigStore.config.value.askBeforeAudioUpload,
            providerName = aiRepository.providerName,
            setupNotice = aiRepository.setupNotice
        )
    )
    val state: StateFlow<AiUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            aiConfigStore.config.collect { cfg ->
                _state.update {
                    it.copy(
                        isCloudConfigured = aiRepository.isCloudConfigured,
                        isGroqConnected = cfg.isGroqConnected,
                        isAnyConnected = cfg.isAnyConnected,
                        hasGroqKey = cfg.hasGroqKey,
                        hasAnyKey = cfg.hasAnyKey,
                        askBeforeAudioUpload = cfg.askBeforeAudioUpload,
                        providerName = aiRepository.providerName,
                        setupNotice = aiRepository.setupNotice
                    )
                }
            }
        }
    }

    fun selectRecording(recording: RecordingEntity) {
        _state.update {
            it.copy(
                selectedRecording = recording,
                statusMessage = null,
                errorMessage = null,
                transcript = null,
                liveDictationText = "",
                savedTemplateNotes = emptyMap()
            )
        }
        viewModelScope.launch {
            val existing = repository.getTranscript(recording.id)
            val templates = repository.getTemplateNotes(recording.id)
                .associateBy { NoteTemplate.fromId(it.templateId) }
            _state.update {
                if (it.selectedRecording?.id == recording.id) {
                    it.copy(transcript = existing, savedTemplateNotes = templates)
                } else it
            }
        }
    }

    fun selectTemplate(template: NoteTemplate) {
        _state.update { it.copy(selectedTemplate = template, errorMessage = null) }
    }

    fun generateSelectedTemplate(template: NoteTemplate = _state.value.selectedTemplate) {
        val current = _state.value
        val rec = current.selectedRecording ?: run {
            _state.update { it.copy(errorMessage = "Select a recording first.") }
            return
        }
        _state.update {
            it.copy(
                selectedTemplate = template,
                isGeneratingTemplate = true,
                errorMessage = null,
                statusMessage = when {
                    current.isAnyConnected || current.hasAnyKey -> "Generating ${template.displayName}…"
                    else -> "Generating ${template.displayName} preview…"
                }
            )
        }
        viewModelScope.launch {
            var cfg = aiConfigStore.ensureLoaded()
            // Pull existing real transcript text if available
            var transcriptText = current.transcript
                ?.takeUnless { it.isPlaceholder }
                ?.fullText
                ?.takeIf { it.isNotBlank() }
                ?: current.liveDictationText.takeIf { it.isNotBlank() }

            // Auto-connect & auto-transcribe if Groq key exists and no transcript yet
            if (transcriptText.isNullOrBlank() && (cfg.isGroqConnected || cfg.hasGroqKey)) {
                _state.update { it.copy(statusMessage = "Connecting & transcribing audio with Groq Whisper…") }
                val analysisRes = aiRepository.analyzeRecording(rec, existingTranscriptText = null)
                if (analysisRes.isFailure) {
                    _state.update {
                        it.copy(
                            isGeneratingTemplate = false,
                            errorMessage = analysisRes.exceptionOrNull()?.localizedMessage ?: "Transcription failed."
                        )
                    }
                    return@launch
                }
                val result = analysisRes.getOrThrow()
                if (!result.isPlaceholder) {
                    val entity = TranscriptEntity(
                        recordingId = rec.id,
                        fullText = result.fullText,
                        summary = result.summary,
                        keyPointsCsv = result.keyPoints.joinToString("\n"),
                        actionItemsCsv = result.actionItems.joinToString("\n"),
                        speakerLabels = result.speakerLabels,
                        providerLabel = result.providerLabel,
                        isPlaceholder = false
                    )
                    val savedId = repository.saveTranscript(entity)
                    _state.update {
                        it.copy(
                            transcript = entity.copy(id = savedId),
                            statusMessage = "Formatting ${template.displayName}…"
                        )
                    }
                    transcriptText = result.fullText
                }
            }

            aiRepository.generateTemplateNote(
                recording = rec,
                transcriptText = transcriptText,
                template = template
            ).onSuccess { res ->
                val existingNote = _state.value.savedTemplateNotes[template]
                val noteEntity = NoteTemplateEntity(
                    id = existingNote?.id ?: 0L,
                    recordingId = rec.id,
                    templateId = template.id,
                    content = res.content,
                    providerLabel = res.providerLabel,
                    isPlaceholder = res.isPlaceholder,
                    updatedAt = System.currentTimeMillis()
                )
                val savedId = repository.saveTemplateNote(noteEntity)
                val updatedNote = noteEntity.copy(id = savedId)
                _state.update {
                    it.copy(
                        isGeneratingTemplate = false,
                        savedTemplateNotes = it.savedTemplateNotes + (template to updatedNote),
                        statusMessage = if (res.isPlaceholder) {
                            "${template.displayName} sample preview ready — connect Groq or OpenRouter for live output."
                        } else {
                            "${template.displayName} generated via ${res.providerLabel}"
                        }
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isGeneratingTemplate = false,
                        errorMessage = err.localizedMessage ?: "Could not generate ${template.displayName}."
                    )
                }
            }
        }
    }

    fun exportTemplateTxtToUri(uri: Uri) {
        val current = _state.value
        val rec = current.selectedRecording ?: return
        val template = current.selectedTemplate
        val note = current.savedTemplateNotes[template] ?: return
        viewModelScope.launch {
            TranscriptExporter.exportTemplateTxtToUri(
                context = app,
                uri = uri,
                recording = rec,
                templateName = template.displayName,
                content = note.content,
                providerLabel = note.providerLabel,
                isPlaceholder = note.isPlaceholder
            )
                .onSuccess { _state.update { it.copy(statusMessage = "Exported ${template.displayName} TXT") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun exportTemplatePdfToUri(uri: Uri) {
        val current = _state.value
        val rec = current.selectedRecording ?: return
        val template = current.selectedTemplate
        val note = current.savedTemplateNotes[template] ?: return
        viewModelScope.launch {
            TranscriptExporter.exportTemplatePdfToUri(
                context = app,
                uri = uri,
                recording = rec,
                templateName = template.displayName,
                content = note.content,
                providerLabel = note.providerLabel,
                isPlaceholder = note.isPlaceholder
            )
                .onSuccess { _state.update { it.copy(statusMessage = "Exported ${template.displayName} PDF") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun buildShareTemplateIntent(onReady: (Intent) -> Unit) {
        val current = _state.value
        val rec = current.selectedRecording ?: return
        val template = current.selectedTemplate
        val note = current.savedTemplateNotes[template] ?: return
        viewModelScope.launch {
            TranscriptExporter.exportTemplatePdfToFile(
                dir = repository.exportsDir(),
                recording = rec,
                templateName = template.displayName,
                content = note.content,
                providerLabel = note.providerLabel,
                isPlaceholder = note.isPlaceholder
            ).onSuccess { file ->
                repository.buildFileShareIntent(
                    file = file,
                    mimeType = "application/pdf",
                    title = "${rec.title} - ${template.displayName}"
                )?.let(onReady)
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    fun selectRecordingById(id: Long) {
        viewModelScope.launch {
            val rec = repository.getRecording(id) ?: return@launch
            selectRecording(rec)
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun runPreviewAnalysis() {
        val current = _state.value
        val rec = current.selectedRecording ?: run {
            _state.update { it.copy(errorMessage = "Select a recording first.") }
            return
        }
        val existingText = current.transcript
            ?.takeUnless { it.isPlaceholder }
            ?.fullText
            ?.ifBlank { current.liveDictationText }
            ?: current.liveDictationText.ifBlank { null }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isAnalyzing = true,
                    errorMessage = null,
                    statusMessage = when {
                        current.isGroqConnected || current.hasGroqKey -> "Transcribing via Groq Whisper & creating notes…"
                        current.isAnyConnected || current.hasAnyKey -> "Analyzing transcript with OpenRouter…"
                        else -> "Generating sample preview…"
                    }
                )
            }
            aiRepository.analyzeRecording(rec, existingTranscriptText = existingText)
                .onSuccess { result ->
                    val entity = TranscriptEntity(
                        recordingId = rec.id,
                        fullText = result.fullText,
                        summary = result.summary,
                        keyPointsCsv = result.keyPoints.joinToString("\n"),
                        actionItemsCsv = result.actionItems.joinToString("\n"),
                        speakerLabels = result.speakerLabels,
                        providerLabel = result.providerLabel,
                        isPlaceholder = result.isPlaceholder
                    )
                    val id = repository.saveTranscript(entity)
                    _state.update {
                        it.copy(
                            isAnalyzing = false,
                            transcript = entity.copy(id = id),
                            statusMessage = if (result.isPlaceholder) {
                                "Sample preview generated — configure Groq or OpenRouter for live AI."
                            } else {
                                "Completed via ${result.providerLabel}"
                            }
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(isAnalyzing = false, errorMessage = err.localizedMessage ?: "Analysis failed.")
                    }
                }
        }
    }

    fun startOnDeviceDictation() {
        val rec = _state.value.selectedRecording
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            _state.update { it.copy(errorMessage = "On-device SpeechRecognizer is not available on this device.") }
            return
        }
        stopOnDeviceDictation()
        val sr = SpeechRecognizer.createSpeechRecognizer(app)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.update { it.copy(isDictating = true, errorMessage = null, statusMessage = "Listening… speak clearly.") }
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                _state.update { it.copy(isDictating = false) }
            }
            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Try speaking closer to the mic."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Device speech engine requires a network pack or offline language download."
                    else -> "Speech recognition error ($error)."
                }
                _state.update { it.copy(isDictating = false, errorMessage = msg) }
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val text = matches.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    val combined = listOf(_state.value.liveDictationText, text)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                    _state.update {
                        it.copy(isDictating = false, liveDictationText = combined, statusMessage = "Captured on-device dictation.")
                    }
                    if (rec != null) saveDictationAsTranscript(rec, combined)
                } else {
                    _state.update { it.copy(isDictating = false) }
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    _state.update { it.copy(statusMessage = "Hearing: \"$partial\"") }
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        speechRecognizer = sr
        sr.startListening(intent)
    }

    fun stopOnDeviceDictation() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _state.update { it.copy(isDictating = false) }
    }

    fun saveDictationAsTranscript(recording: RecordingEntity, text: String) {
        viewModelScope.launch {
            val clean = text.trim()
            if (clean.isEmpty()) return@launch
            val existing = repository.getTranscript(recording.id)
            val entity = TranscriptEntity(
                id = existing?.id ?: 0L,
                recordingId = recording.id,
                fullText = clean,
                summary = existing?.summary.orEmpty(),
                keyPointsCsv = existing?.keyPointsCsv.orEmpty(),
                actionItemsCsv = existing?.actionItemsCsv.orEmpty(),
                speakerLabels = "On-Device Dictation",
                providerLabel = "Android On-Device SpeechRecognizer",
                isPlaceholder = false
            )
            val id = repository.saveTranscript(entity)
            _state.update { it.copy(transcript = entity.copy(id = id), statusMessage = "Transcript saved locally.") }
        }
    }

    fun updateManualTranscriptText(text: String) {
        val current = _state.value
        val rec = current.selectedRecording ?: return
        _state.update { it.copy(liveDictationText = text) }
        viewModelScope.launch {
            val existing = current.transcript
            val entity = (existing ?: TranscriptEntity(
                recordingId = rec.id,
                fullText = text,
                summary = "",
                keyPointsCsv = "",
                actionItemsCsv = "",
                speakerLabels = "Manual / Edited",
                providerLabel = "Edited locally",
                isPlaceholder = false
            )).copy(fullText = text)
            val id = repository.saveTranscript(entity)
            _state.update { it.copy(transcript = entity.copy(id = id)) }
        }
    }

    fun exportTxtToUri(uri: Uri) {
        val rec = _state.value.selectedRecording ?: return
        val tr = _state.value.transcript ?: return
        viewModelScope.launch {
            TranscriptExporter.exportTxtToUri(app, uri, rec, tr)
                .onSuccess { _state.update { it.copy(statusMessage = "Exported TXT transcript") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun exportPdfToUri(uri: Uri) {
        val rec = _state.value.selectedRecording ?: return
        val tr = _state.value.transcript ?: return
        viewModelScope.launch {
            TranscriptExporter.exportPdfToUri(app, uri, rec, tr)
                .onSuccess { _state.update { it.copy(statusMessage = "Exported PDF transcript") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun buildShareTranscriptIntent(asPdf: Boolean, onReady: (Intent) -> Unit) {
        val rec = _state.value.selectedRecording ?: return
        val tr = _state.value.transcript ?: return
        viewModelScope.launch {
            val res = if (asPdf) {
                TranscriptExporter.exportPdfToFile(repository.exportsDir(), rec, tr)
            } else {
                TranscriptExporter.exportTxtToFile(repository.exportsDir(), rec, tr)
            }
            res.onSuccess { file ->
                val mime = if (asPdf) "application/pdf" else "text/plain"
                repository.buildFileShareIntent(file, mime, rec.title)?.let(onReady)
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        stopOnDeviceDictation()
        super.onCleared()
    }
}

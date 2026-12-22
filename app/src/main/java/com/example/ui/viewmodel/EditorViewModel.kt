package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VoxProApplication
import com.example.audio.AudioDecoder
import com.example.audio.AudioEditorEngine
import com.example.audio.WavUtils
import com.example.data.AudioFormat
import com.example.data.RecordingEntity
import com.example.data.decodePeaks
import com.example.data.encodePeaks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class EditorSnapshot(
    val filePath: String,
    val durationMs: Long,
    val peaks: List<Float>,
    val description: String
)

data class EditorUiState(
    val recording: RecordingEntity? = null,
    val workingPath: String? = null,
    val durationMs: Long = 0L,
    val peaks: List<Float> = emptyList(),
    val startFraction: Float = 0f,
    val endFraction: Float = 1f,
    val splitFraction: Float = 0.5f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val savedCopyId: Long? = null,
    val lastActionLabel: String = "Original"
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoxProApplication
    private val repository = app.container.recordingRepository
    private val tempDir = File(app.cacheDir, "editor_tmp").apply { mkdirs() }

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()

    fun loadRecording(recordingId: Long) {
        viewModelScope.launch {
            val rec = repository.getRecording(recordingId) ?: run {
                _state.update { it.copy(errorMessage = "Recording not found.") }
                return@launch
            }
            val savedPeaks = decodePeaks(rec.waveformPeaksCsv)
            undoStack.clear()
            redoStack.clear()
            _state.value = EditorUiState(
                recording = rec,
                workingPath = rec.filePath,
                durationMs = rec.durationMs,
                peaks = if (savedPeaks.isNotEmpty()) savedPeaks else List(80) { 0.12f },
                isProcessing = savedPeaks.isEmpty()
            )
            // Extract sharper waveform from actual PCM/decoded audio if needed
            val file = File(rec.filePath)
            if (file.exists()) {
                val wav = AudioDecoder.ensurePcmWav(file, tempDir).getOrNull()
                if (wav != null) {
                    val freshPeaks = AudioDecoder.extractWavPeaks(wav, 96)
                    if (freshPeaks.isNotEmpty()) {
                        _state.update { it.copy(peaks = freshPeaks, isProcessing = false) }
                    } else {
                        _state.update { it.copy(isProcessing = false) }
                    }
                } else {
                    _state.update { it.copy(isProcessing = false) }
                }
            }
        }
    }

    fun updateRange(start: Float, end: Float) {
        val safeStart = start.coerceIn(0f, 0.96f)
        val safeEnd = end.coerceIn((safeStart + 0.04f).coerceAtMost(1f), 1f)
        _state.update { it.copy(startFraction = safeStart, endFraction = safeEnd) }
    }

    fun updateSplitPoint(fraction: Float) {
        _state.update { it.copy(splitFraction = fraction.coerceIn(0.05f, 0.95f)) }
    }

    fun applyTrim() {
        val current = _state.value
        val working = current.workingPath ?: return
        val startMs = (current.durationMs * current.startFraction).toLong()
        val endMs = (current.durationMs * current.endFraction).toLong()
        if (endMs - startMs < 300L) {
            _state.update { it.copy(errorMessage = "Keep at least 0.3 seconds of audio.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = "Trimming audio…") }
            val dest = File(tempDir, "edit_trim_${System.nanoTime()}.wav")
            AudioEditorEngine.trim(File(working), dest, tempDir, startMs, endMs)
                .onSuccess { (file, newDuration) ->
                    pushUndoSnapshot()
                    val peaks = AudioDecoder.extractWavPeaks(file, 96)
                    _state.update {
                        it.copy(
                            workingPath = file.absolutePath,
                            durationMs = newDuration,
                            peaks = peaks,
                            startFraction = 0f,
                            endFraction = 1f,
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            isProcessing = false,
                            lastActionLabel = "Trimmed",
                            statusMessage = "Trimmed to ${com.example.data.formatDuration(newDuration)}"
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Trim failed.")
                    }
                }
        }
    }

    fun applyCutSelection() {
        val current = _state.value
        val working = current.workingPath ?: return
        val cutStartMs = (current.durationMs * current.startFraction).toLong()
        val cutEndMs = (current.durationMs * current.endFraction).toLong()
        if (cutEndMs - cutStartMs < 250L) {
            _state.update { it.copy(errorMessage = "Select a larger section to cut.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = "Cutting selected section…") }
            val dest = File(tempDir, "edit_cut_${System.nanoTime()}.wav")
            AudioEditorEngine.cutSection(File(working), dest, tempDir, cutStartMs, cutEndMs)
                .onSuccess { (file, newDuration) ->
                    pushUndoSnapshot()
                    val peaks = AudioDecoder.extractWavPeaks(file, 96)
                    _state.update {
                        it.copy(
                            workingPath = file.absolutePath,
                            durationMs = newDuration,
                            peaks = peaks,
                            startFraction = 0f,
                            endFraction = 1f,
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            isProcessing = false,
                            lastActionLabel = "Section cut",
                            statusMessage = "Cut applied — ${com.example.data.formatDuration(newDuration)} remaining"
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Cut failed.")
                    }
                }
        }
    }

    fun applySplitAndSaveBoth() {
        val current = _state.value
        val rec = current.recording ?: return
        val working = current.workingPath ?: return
        val splitMs = (current.durationMs * current.splitFraction).toLong()
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = "Splitting recording…") }
            val p1 = repository.createOutputFile("${rec.title}_part1", AudioFormat.WAV)
            val p2 = repository.createOutputFile("${rec.title}_part2", AudioFormat.WAV)
            AudioEditorEngine.split(File(working), p1, p2, tempDir, splitMs)
                .onSuccess { (first, second) ->
                    val h1 = WavUtils.parseHeader(first.first)
                    val peaks1 = AudioDecoder.extractWavPeaks(first.first, 96)
                    val peaks2 = AudioDecoder.extractWavPeaks(second.first, 96)
                    repository.saveNewRecording(
                        rec.copy(
                            id = 0L,
                            title = "${rec.title} (Part 1)",
                            filePath = first.first.absolutePath,
                            durationMs = first.second,
                            fileSizeBytes = first.first.length(),
                            createdAt = System.currentTimeMillis(),
                            format = AudioFormat.WAV.name,
                            sampleRate = h1?.sampleRate ?: rec.sampleRate,
                            channels = h1?.channels ?: rec.channels,
                            bitrateOrBitDepth = "16-bit PCM",
                            waveformPeaksCsv = encodePeaks(peaks1),
                            parentRecordingId = rec.id
                        )
                    )
                    val id2 = repository.saveNewRecording(
                        rec.copy(
                            id = 0L,
                            title = "${rec.title} (Part 2)",
                            filePath = second.first.absolutePath,
                            durationMs = second.second,
                            fileSizeBytes = second.first.length(),
                            createdAt = System.currentTimeMillis() + 1L,
                            format = AudioFormat.WAV.name,
                            sampleRate = h1?.sampleRate ?: rec.sampleRate,
                            channels = h1?.channels ?: rec.channels,
                            bitrateOrBitDepth = "16-bit PCM",
                            waveformPeaksCsv = encodePeaks(peaks2),
                            parentRecordingId = rec.id
                        )
                    )
                    _state.update {
                        it.copy(
                            isProcessing = false,
                            savedCopyId = id2,
                            statusMessage = "Saved two split copies to Recordings"
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Split failed.")
                    }
                }
        }
    }

    fun applyMergeWith(other: RecordingEntity) {
        val current = _state.value
        val working = current.workingPath ?: return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = "Merging with \"${other.title}\"…") }
            val dest = File(tempDir, "edit_merge_${System.nanoTime()}.wav")
            AudioEditorEngine.merge(File(working), File(other.filePath), dest, tempDir)
                .onSuccess { (file, newDuration, _) ->
                    pushUndoSnapshot()
                    val peaks = AudioDecoder.extractWavPeaks(file, 96)
                    _state.update {
                        it.copy(
                            workingPath = file.absolutePath,
                            durationMs = newDuration,
                            peaks = peaks,
                            startFraction = 0f,
                            endFraction = 1f,
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            isProcessing = false,
                            lastActionLabel = "Merged",
                            statusMessage = "Merged! New length: ${com.example.data.formatDuration(newDuration)}"
                        )
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Merge failed.")
                    }
                }
        }
    }

    fun undo() {
        val current = _state.value
        if (undoStack.isEmpty()) return
        val currentSnap = EditorSnapshot(
            filePath = current.workingPath ?: return,
            durationMs = current.durationMs,
            peaks = current.peaks,
            description = current.lastActionLabel
        )
        val prev = undoStack.removeLast()
        redoStack.addLast(currentSnap)
        _state.update {
            it.copy(
                workingPath = prev.filePath,
                durationMs = prev.durationMs,
                peaks = prev.peaks,
                startFraction = 0f,
                endFraction = 1f,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                lastActionLabel = prev.description,
                statusMessage = "Undid last edit"
            )
        }
    }

    fun redo() {
        val current = _state.value
        if (redoStack.isEmpty()) return
        val currentSnap = EditorSnapshot(
            filePath = current.workingPath ?: return,
            durationMs = current.durationMs,
            peaks = current.peaks,
            description = current.lastActionLabel
        )
        val next = redoStack.removeLast()
        undoStack.addLast(currentSnap)
        _state.update {
            it.copy(
                workingPath = next.filePath,
                durationMs = next.durationMs,
                peaks = next.peaks,
                startFraction = 0f,
                endFraction = 1f,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                lastActionLabel = next.description,
                statusMessage = "Redid edit"
            )
        }
    }

    fun saveAsCopy(customTitle: String) {
        val current = _state.value
        val rec = current.recording ?: return
        val working = current.workingPath ?: return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null) }
            runCatching {
                val wav = AudioDecoder.ensurePcmWav(File(working), tempDir).getOrThrow()
                val dest = repository.createOutputFile(customTitle.ifBlank { "${rec.title}_edited" }, AudioFormat.WAV)
                wav.copyTo(dest, overwrite = true)
                val header = WavUtils.parseHeader(dest)
                val newId = repository.saveNewRecording(
                    rec.copy(
                        id = 0L,
                        title = customTitle.trim().ifBlank { "${rec.title} (Edited)" },
                        filePath = dest.absolutePath,
                        durationMs = header?.durationMs ?: current.durationMs,
                        fileSizeBytes = dest.length(),
                        createdAt = System.currentTimeMillis(),
                        format = AudioFormat.WAV.name,
                        sampleRate = header?.sampleRate ?: rec.sampleRate,
                        channels = header?.channels ?: rec.channels,
                        bitrateOrBitDepth = "16-bit PCM",
                        waveformPeaksCsv = encodePeaks(current.peaks),
                        parentRecordingId = rec.id
                    )
                )
                newId
            }.onSuccess { newId ->
                _state.update {
                    it.copy(
                        isProcessing = false,
                        savedCopyId = newId,
                        statusMessage = "Saved edited copy (original untouched)"
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Save failed.")
                }
            }
        }
    }

    fun overwriteOriginalConfirmed() {
        val current = _state.value
        val rec = current.recording ?: return
        val working = current.workingPath ?: return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null) }
            runCatching {
                val wav = AudioDecoder.ensurePcmWav(File(working), tempDir).getOrThrow()
                val dest = repository.createOutputFile(rec.title, AudioFormat.WAV)
                wav.copyTo(dest, overwrite = true)
                val oldFile = File(rec.filePath)
                if (oldFile.exists() && oldFile.absolutePath != dest.absolutePath) oldFile.delete()
                val header = WavUtils.parseHeader(dest)
                val updated = rec.copy(
                    filePath = dest.absolutePath,
                    durationMs = header?.durationMs ?: current.durationMs,
                    fileSizeBytes = dest.length(),
                    format = AudioFormat.WAV.name,
                    sampleRate = header?.sampleRate ?: rec.sampleRate,
                    channels = header?.channels ?: rec.channels,
                    bitrateOrBitDepth = "16-bit PCM",
                    waveformPeaksCsv = encodePeaks(current.peaks)
                )
                repository.saveNewRecording(updated)
                updated
            }.onSuccess { updated ->
                _state.update {
                    it.copy(
                        recording = updated,
                        workingPath = updated.filePath,
                        isProcessing = false,
                        savedCopyId = updated.id,
                        statusMessage = "Original recording updated"
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Overwrite failed.")
                }
            }
        }
    }

    private fun pushUndoSnapshot() {
        val current = _state.value
        val wp = current.workingPath ?: return
        undoStack.addLast(
            EditorSnapshot(
                filePath = wp,
                durationMs = current.durationMs,
                peaks = current.peaks,
                description = current.lastActionLabel
            )
        )
        redoStack.clear()
    }

    fun clearMessages() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}

package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VoxProApplication
import com.example.audio.AudioDecoder
import com.example.audio.AudioDspProcessor
import com.example.audio.WavUtils
import com.example.data.AudioFormat
import com.example.data.EnhancementPreset
import com.example.data.EnhancementSettings
import com.example.data.RecordingEntity
import com.example.data.encodePeaks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class StudioUiState(
    val selectedRecording: RecordingEntity? = null,
    val selectedPreset: EnhancementPreset? = EnhancementPreset.CLEAR_SPEECH,
    val settings: EnhancementSettings = EnhancementPreset.CLEAR_SPEECH.settings,
    val previewEnhancedPath: String? = null,
    val isListeningEnhanced: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val savedEnhancedId: Long? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoxProApplication
    private val repository = app.container.recordingRepository
    val player = app.container.playerController
    private val tempDir = File(app.cacheDir, "studio_tmp").apply { mkdirs() }

    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    fun selectRecording(recording: RecordingEntity) {
        if (_state.value.selectedRecording?.id == recording.id) return
        _state.update {
            it.copy(
                selectedRecording = recording,
                previewEnhancedPath = null,
                isListeningEnhanced = false,
                statusMessage = null,
                errorMessage = null,
                savedEnhancedId = null
            )
        }
    }

    fun selectRecordingById(id: Long) {
        viewModelScope.launch {
            val rec = repository.getRecording(id) ?: return@launch
            selectRecording(rec)
        }
    }

    fun applyPreset(preset: EnhancementPreset) {
        _state.update {
            it.copy(
                selectedPreset = preset,
                settings = preset.settings,
                previewEnhancedPath = null,
                statusMessage = "Applied ${preset.displayName} preset — tap Render Preview to hear it."
            )
        }
    }

    fun updateSettings(transform: (EnhancementSettings) -> EnhancementSettings) {
        _state.update {
            it.copy(
                selectedPreset = null,
                settings = transform(it.settings),
                previewEnhancedPath = null
            )
        }
    }

    fun renderPreview() {
        val current = _state.value
        val rec = current.selectedRecording ?: run {
            _state.update { it.copy(errorMessage = "Select a recording first.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(isProcessing = true, progress = 0f, errorMessage = null, statusMessage = "Processing DSP chain…")
            }
            val previewFile = File(tempDir, "preview_${rec.id}_${System.nanoTime()}.wav")
            AudioDspProcessor.processWav(
                inputFile = File(rec.filePath),
                outputFile = previewFile,
                tempCacheDir = tempDir,
                settings = current.settings,
                onProgress = { p -> _state.update { it.copy(progress = p) } }
            ).onSuccess { rendered ->
                _state.update {
                    it.copy(
                        isProcessing = false,
                        progress = 1f,
                        previewEnhancedPath = rendered.absolutePath,
                        isListeningEnhanced = true,
                        statusMessage = "Preview ready — switch A/B below to compare Original vs Enhanced."
                    )
                }
                player.loadAndPlay(rendered.absolutePath, startPositionMs = 0L, autoPlay = true)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.localizedMessage ?: "Audio processing failed."
                    )
                }
            }
        }
    }

    fun setCompareMode(enhanced: Boolean) {
        val current = _state.value
        val rec = current.selectedRecording ?: return
        val targetPath = if (enhanced) {
            current.previewEnhancedPath ?: run {
                renderPreview()
                return
            }
        } else {
            rec.filePath
        }
        _state.update { it.copy(isListeningEnhanced = enhanced) }
        player.switchSourcePreservePosition(targetPath, autoPlayIfWasPlaying = true)
    }

    fun togglePlayCompare() {
        val current = _state.value
        val rec = current.selectedRecording ?: return
        val path = if (current.isListeningEnhanced && current.previewEnhancedPath != null) {
            current.previewEnhancedPath
        } else {
            rec.filePath
        }
        player.togglePlayPause(path)
    }

    fun saveEnhancedCopy() {
        val current = _state.value
        val rec = current.selectedRecording ?: return
        val previewPath = current.previewEnhancedPath
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = "Saving enhanced copy…") }
            val sourceFile = if (previewPath != null && File(previewPath).exists()) {
                File(previewPath)
            } else {
                val tmp = File(tempDir, "save_${rec.id}_${System.nanoTime()}.wav")
                val res = AudioDspProcessor.processWav(
                    inputFile = File(rec.filePath),
                    outputFile = tmp,
                    tempCacheDir = tempDir,
                    settings = current.settings,
                    onProgress = { p -> _state.update { it.copy(progress = p) } }
                )
                if (res.isFailure) {
                    _state.update {
                        it.copy(isProcessing = false, errorMessage = res.exceptionOrNull()?.localizedMessage ?: "DSP failed.")
                    }
                    return@launch
                }
                res.getOrThrow()
            }

            runCatching {
                val presetSuffix = current.selectedPreset?.displayName ?: "Enhanced"
                val outFile = repository.createOutputFile("${rec.title}_$presetSuffix", AudioFormat.WAV)
                sourceFile.copyTo(outFile, overwrite = true)
                val header = WavUtils.parseHeader(outFile)
                val peaks = AudioDecoder.extractWavPeaks(outFile, 96)
                repository.saveNewRecording(
                    rec.copy(
                        id = 0L,
                        title = "${rec.title} ($presetSuffix)",
                        filePath = outFile.absolutePath,
                        durationMs = header?.durationMs ?: rec.durationMs,
                        fileSizeBytes = outFile.length(),
                        createdAt = System.currentTimeMillis(),
                        format = AudioFormat.WAV.name,
                        sampleRate = header?.sampleRate ?: rec.sampleRate,
                        channels = header?.channels ?: rec.channels,
                        bitrateOrBitDepth = "16-bit PCM",
                        waveformPeaksCsv = encodePeaks(peaks),
                        parentRecordingId = rec.id,
                        isEnhancedCopy = true
                    )
                )
            }.onSuccess { newId ->
                _state.update {
                    it.copy(
                        isProcessing = false,
                        savedEnhancedId = newId,
                        statusMessage = "Saved enhanced copy — original recording preserved."
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Could not save copy.")
                }
            }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}

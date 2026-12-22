package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat as AndroidAudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import com.example.data.AudioFormat
import com.example.data.AudioQuality
import com.example.data.RecordingEntity
import com.example.data.RecordingMode
import com.example.data.RecordingRepository
import com.example.data.encodePeaks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

enum class RecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    SAVING,
    ERROR
}

data class PendingBookmark(
    val label: String,
    val positionMs: Long
)

data class LiveRecordingState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val title: String = "",
    val mode: RecordingMode = RecordingMode.STANDARD,
    val format: AudioFormat = AudioFormat.M4A,
    val sampleRate: Int = 44100,
    val channels: Int = 1,
    val quality: AudioQuality = AudioQuality.HIGH,
    val elapsedMs: Long = 0L,
    val currentAmplitude: Float = 0f,
    val currentDb: Float = -60f,
    val peakDb: Float = -60f,
    val liveWaveform: List<Float> = List(56) { 0.04f },
    val bookmarks: List<PendingBookmark> = emptyList(),
    val activeMicLabel: String = "System Default",
    val statusNotice: String? = null,
    val errorMessage: String? = null,
    val lowStorageWarning: Boolean = false,
    val lastSavedRecordingId: Long? = null
)

class AudioRecordingEngine(
    private val context: Context,
    private val repository: RecordingRepository
) {
    private val tag = "AudioRecordingEngine"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(LiveRecordingState())
    val state: StateFlow<LiveRecordingState> = _state.asStateFlow()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null

    private var audioRecord: AudioRecord? = null
    private var mediaRecorder: MediaRecorder? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null

    private var outputFile: File? = null
    private var pcmOutputStream: BufferedOutputStream? = null
    private var totalPcmBytesWritten: Long = 0L

    private var captureJob: Job? = null
    private var timerJob: Job? = null

    @Volatile
    private var isPausedInternal = false

    @Volatile
    private var isRecordingInternal = false

    private var sessionStartEpochMs = 0L
    private var accumulatedElapsedMs = 0L
    private var peakDbSession = -60f
    private val allPeaksBuffer = ArrayList<Float>(512)
    private var activePreferredDeviceId: Int = -1
    private var usingBluetoothSco = false
    private var deviceCallbackRegistered = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isRecordingInternal && !isPausedInternal) {
                    pauseRecording("Paused automatically due to call or audio interruption.")
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (!isRecordingInternal) return
            val removedTarget = removedDevices.any { it.id == activePreferredDeviceId }
            val removedBt = usingBluetoothSco && removedDevices.any { AudioDeviceHelper.isBluetoothMic(it) }
            if (removedTarget || removedBt) {
                if (removedBt) stopBluetoothScoIfNeeded()
                _state.update {
                    it.copy(
                        activeMicLabel = "Built-in Mic (fallback)",
                        statusNotice = "External microphone disconnected — switched to phone microphone."
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        title: String,
        mode: RecordingMode,
        format: AudioFormat,
        sampleRate: Int,
        channels: Int,
        quality: AudioQuality,
        preferredMicId: Int,
        preferredMicLabel: String
    ): Result<Unit> {
        if (isRecordingInternal) {
            return Result.failure(IllegalStateException("A recording is already active."))
        }

        val freeBytes = AudioDeviceHelper.getAvailableStorageBytes(repository.recordingsDir())
        if (freeBytes < 10L * 1024L * 1024L) {
            val msg = "Low storage (${freeBytes / (1024 * 1024)} MB free). Free space before recording."
            _state.update { it.copy(phase = RecordingPhase.ERROR, errorMessage = msg) }
            return Result.failure(IllegalStateException(msg))
        }

        val safeTitle = title.trim().ifBlank { defaultTitle(mode) }
        val file = repository.createOutputFile(safeTitle, format)
        outputFile = file
        totalPcmBytesWritten = 0L
        accumulatedElapsedMs = 0L
        peakDbSession = -60f
        allPeaksBuffer.clear()
        isPausedInternal = false
        activePreferredDeviceId = preferredMicId

        val targetDevice = AudioDeviceHelper.findDeviceById(context, preferredMicId)
        val effectiveMicLabel = if (targetDevice != null) preferredMicLabel else "Built-in Mic"
        if (AudioDeviceHelper.isBluetoothMic(targetDevice)) {
            startBluetoothScoIfNeeded()
        }

        requestAudioFocus()
        registerDeviceCallback()

        return try {
            val actualSampleRate: Int
            val actualChannels: Int
            if (format == AudioFormat.WAV) {
                val (sr, ch) = startWavCapture(file, sampleRate, channels, mode, targetDevice)
                actualSampleRate = sr
                actualChannels = ch
            } else {
                val (sr, ch) = startCompressedCapture(file, format, sampleRate, channels, quality, mode, targetDevice)
                actualSampleRate = sr
                actualChannels = ch
            }

            isRecordingInternal = true
            sessionStartEpochMs = System.currentTimeMillis()
            _state.value = LiveRecordingState(
                phase = RecordingPhase.RECORDING,
                title = safeTitle,
                mode = mode,
                format = format,
                sampleRate = actualSampleRate,
                channels = actualChannels,
                quality = quality,
                elapsedMs = 0L,
                activeMicLabel = effectiveMicLabel,
                liveWaveform = List(56) { 0.04f },
                lowStorageWarning = freeBytes < 50L * 1024L * 1024L
            )
            startTimerLoop()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(tag, "Failed to start recording", e)
            cleanupHardware()
            runCatching { if (file.exists() && file.length() <= WavUtils.HEADER_SIZE) file.delete() }
            val friendly = e.localizedMessage ?: "Unable to initialize microphone recorder."
            _state.update {
                it.copy(phase = RecordingPhase.ERROR, errorMessage = friendly, statusNotice = null)
            }
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startWavCapture(
        file: File,
        requestedSampleRate: Int,
        requestedChannels: Int,
        mode: RecordingMode,
        preferredDevice: AudioDeviceInfo?
    ): Pair<Int, Int> {
        val candidateRates = listOf(requestedSampleRate, 44100, 48000, 16000).distinct()
        val candidateChannels = if (requestedChannels == 2) listOf(2, 1) else listOf(1)

        var chosenRate = 44100
        var chosenChannels = 1
        var chosenBufferSize = 4096
        var recorder: AudioRecord? = null

        outer@ for (ch in candidateChannels) {
            val chConfig = if (ch == 2) AndroidAudioFormat.CHANNEL_IN_STEREO else AndroidAudioFormat.CHANNEL_IN_MONO
            for (rate in candidateRates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    chConfig,
                    AndroidAudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                val bufSize = (minBuf * 2).coerceAtLeast(4096)
                val attempt = try {
                    AudioRecord(
                        mode.audioSource(),
                        rate,
                        chConfig,
                        AndroidAudioFormat.ENCODING_PCM_16BIT,
                        bufSize
                    )
                } catch (_: Exception) {
                    null
                }
                if (attempt != null && attempt.state == AudioRecord.STATE_INITIALIZED) {
                    recorder = attempt
                    chosenRate = rate
                    chosenChannels = ch
                    chosenBufferSize = bufSize
                    break@outer
                } else {
                    attempt?.release()
                }
            }
        }

        val activeRecord = recorder ?: error("Microphone could not be initialized for PCM WAV capture.")
        if (preferredDevice != null) {
            runCatching { activeRecord.setPreferredDevice(preferredDevice) }
        }

        if (mode.enableNoiseSuppressionHint && NoiseSuppressor.isAvailable()) {
            runCatching {
                noiseSuppressor = NoiseSuppressor.create(activeRecord.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }
        if (mode.enableAgcHint && AutomaticGainControl.isAvailable()) {
            runCatching {
                agc = AutomaticGainControl.create(activeRecord.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }

        WavUtils.writePlaceholderHeader(file, chosenRate, chosenChannels)
        pcmOutputStream = BufferedOutputStream(FileOutputStream(file, true), 16 * 1024)
        audioRecord = activeRecord
        activeRecord.startRecording()

        captureJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(chosenBufferSize)
            while (isActive && isRecordingInternal) {
                if (isPausedInternal) {
                    delay(40L)
                    continue
                }
                val read = activeRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    if (!isPausedInternal) {
                        pcmOutputStream?.write(buffer, 0, read)
                        totalPcmBytesWritten += read
                        val (rmsNorm, db) = computePcmLevel(buffer, read)
                        publishAmplitude(rmsNorm, db)
                    }
                } else if (read < 0) {
                    delay(20L)
                }
            }
        }
        return chosenRate to chosenChannels
    }

    private fun startCompressedCapture(
        file: File,
        format: AudioFormat,
        requestedSampleRate: Int,
        requestedChannels: Int,
        quality: AudioQuality,
        mode: RecordingMode,
        preferredDevice: AudioDeviceInfo?
    ): Pair<Int, Int> {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        val outFormat = when (format) {
            AudioFormat.AAC -> MediaRecorder.OutputFormat.AAC_ADTS
            else -> MediaRecorder.OutputFormat.MPEG_4
        }

        val safeRate = requestedSampleRate.coerceIn(16000, 48000)
        val safeChannels = requestedChannels.coerceIn(1, 2)

        recorder.apply {
            setAudioSource(mode.audioSource())
            setOutputFormat(outFormat)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(safeRate)
            setAudioChannels(safeChannels)
            setAudioEncodingBitRate(quality.bitrateBps)
            setOutputFile(file.absolutePath)
            prepare()
            if (preferredDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { setPreferredDevice(preferredDevice) }
            }
            start()
        }

        mediaRecorder = recorder
        captureJob = scope.launch(Dispatchers.Default) {
            while (isActive && isRecordingInternal) {
                if (isPausedInternal) {
                    delay(60L)
                    continue
                }
                val maxAmp = runCatching { recorder.maxAmplitude }.getOrDefault(0)
                val normalized = (maxAmp / 32767f).coerceIn(0f, 1f)
                val boosted = sqrt(normalized.toDouble()).toFloat().coerceIn(0f, 1f)
                val db = if (maxAmp > 1) (20.0 * log10(maxAmp / 32767.0)).toFloat().coerceIn(-60f, 0f) else -60f
                publishAmplitude(boosted, db)
                delay(55L)
            }
        }
        return safeRate to safeChannels
    }

    fun pauseRecording(notice: String? = null) {
        if (!isRecordingInternal || isPausedInternal) return
        isPausedInternal = true
        accumulatedElapsedMs += (System.currentTimeMillis() - sessionStartEpochMs).coerceAtLeast(0L)
        runCatching { mediaRecorder?.pause() }
        _state.update {
            it.copy(
                phase = RecordingPhase.PAUSED,
                elapsedMs = accumulatedElapsedMs,
                currentAmplitude = 0f,
                currentDb = -60f,
                statusNotice = notice
            )
        }
    }

    fun resumeRecording() {
        if (!isRecordingInternal || !isPausedInternal) return
        requestAudioFocus()
        runCatching { mediaRecorder?.resume() }
        sessionStartEpochMs = System.currentTimeMillis()
        isPausedInternal = false
        _state.update { it.copy(phase = RecordingPhase.RECORDING, statusNotice = null) }
    }

    fun updateTitle(newTitle: String) {
        _state.update { it.copy(title = newTitle) }
    }

    fun addBookmark(label: String? = null) {
        if (!isRecordingInternal) return
        val currentMs = currentElapsedMs()
        val index = _state.value.bookmarks.size + 1
        val finalLabel = label?.trim()?.takeIf { it.isNotEmpty() } ?: "Marker $index"
        _state.update {
            it.copy(
                bookmarks = it.bookmarks + PendingBookmark(finalLabel, currentMs),
                statusNotice = "Bookmark saved at ${com.example.data.formatDuration(currentMs)}"
            )
        }
    }

    fun clearNotice() {
        _state.update { it.copy(statusNotice = null, errorMessage = null) }
    }

    fun resetLastSavedId() {
        _state.update { it.copy(lastSavedRecordingId = null) }
    }

    suspend fun stopAndSave(): Result<Long> = withContext(Dispatchers.IO) {
        if (!isRecordingInternal) {
            return@withContext Result.failure(IllegalStateException("No active recording."))
        }
        val snapshot = _state.value
        val finalDuration = currentElapsedMs().coerceAtLeast(250L)
        val file = outputFile
        val pcmBytes = totalPcmBytesWritten
        val capturedPeaks = downsamplePeaks(allPeaksBuffer, 96)

        isRecordingInternal = false
        isPausedInternal = false
        _state.update { it.copy(phase = RecordingPhase.SAVING) }

        captureJob?.cancel()
        timerJob?.cancel()
        captureJob = null
        timerJob = null

        cleanupHardware(finalizeWavFile = file, pcmBytes = pcmBytes, sampleRate = snapshot.sampleRate, channels = snapshot.channels)

        if (file == null || !file.exists() || file.length() == 0L) {
            _state.value = LiveRecordingState(
                phase = RecordingPhase.ERROR,
                errorMessage = "Recording file was empty or missing."
            )
            return@withContext Result.failure(IllegalStateException("Recording file was empty."))
        }

        val bitInfo = if (snapshot.format == AudioFormat.WAV) {
            "16-bit PCM"
        } else {
            "${snapshot.quality.bitrateBps / 1000} kbps"
        }

        val entity = RecordingEntity(
            title = snapshot.title.trim().ifBlank { defaultTitle(snapshot.mode) },
            filePath = file.absolutePath,
            durationMs = finalDuration,
            fileSizeBytes = file.length(),
            createdAt = System.currentTimeMillis(),
            format = snapshot.format.name,
            sampleRate = snapshot.sampleRate,
            channels = snapshot.channels,
            bitrateOrBitDepth = bitInfo,
            mode = snapshot.mode.name,
            waveformPeaksCsv = encodePeaks(capturedPeaks)
        )

        val id = repository.saveNewRecording(
            recording = entity,
            bookmarks = snapshot.bookmarks.map { it.label to it.positionMs }
        )

        _state.value = LiveRecordingState(
            phase = RecordingPhase.IDLE,
            lastSavedRecordingId = id,
            statusNotice = "Saved \"${entity.title}\""
        )
        Result.success(id)
    }

    suspend fun discardRecording() = withContext(Dispatchers.IO) {
        if (!isRecordingInternal) return@withContext
        val file = outputFile
        isRecordingInternal = false
        isPausedInternal = false
        captureJob?.cancel()
        timerJob?.cancel()
        captureJob = null
        timerJob = null
        cleanupHardware()
        runCatching { if (file != null && file.exists()) file.delete() }
        outputFile = null
        _state.value = LiveRecordingState(phase = RecordingPhase.IDLE)
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            var storageTick = 0
            while (isActive && isRecordingInternal) {
                if (!isPausedInternal) {
                    val elapsed = currentElapsedMs()
                    _state.update { it.copy(elapsedMs = elapsed) }
                    storageTick++
                    if (storageTick >= 20) {
                        storageTick = 0
                        val free = AudioDeviceHelper.getAvailableStorageBytes(repository.recordingsDir())
                        if (free < 5L * 1024L * 1024L) {
                            scope.launch { stopAndSave() }
                            break
                        } else if (free < 50L * 1024L * 1024L) {
                            _state.update {
                                it.copy(
                                    lowStorageWarning = true,
                                    statusNotice = "Storage running low (${free / (1024 * 1024)} MB left)."
                                )
                            }
                        }
                    }
                }
                delay(100L)
            }
        }
    }

    private fun currentElapsedMs(): Long {
        return if (!isRecordingInternal) 0L
        else if (isPausedInternal) accumulatedElapsedMs
        else accumulatedElapsedMs + (System.currentTimeMillis() - sessionStartEpochMs).coerceAtLeast(0L)
    }

    private fun computePcmLevel(buffer: ByteArray, bytesRead: Int): Pair<Float, Float> {
        var sumSq = 0.0
        var peak = 0
        var samples = 0
        var i = 0
        while (i + 1 < bytesRead) {
            val lo = buffer[i].toInt() and 0xFF
            val hi = buffer[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toInt()
            val absVal = abs(sample)
            if (absVal > peak) peak = absVal
            sumSq += sample.toDouble() * sample.toDouble()
            samples++
            i += 2
        }
        if (samples == 0) return 0f to -60f
        val rms = sqrt(sumSq / samples)
        val norm = ((rms / 16000.0).coerceIn(0.0, 1.0)).let { sqrt(it) }.toFloat()
        val db = if (rms > 1.0) (20.0 * log10(rms / 32768.0)).toFloat().coerceIn(-60f, 0f) else -60f
        return norm to db
    }

    private fun publishAmplitude(level: Float, db: Float) {
        if (db > peakDbSession) peakDbSession = db
        val clamped = level.coerceIn(0.03f, 1f)
        synchronized(allPeaksBuffer) {
            allPeaksBuffer.add(clamped)
            // Keep memory bounded even for multi-hour recordings
            if (allPeaksBuffer.size > 4096) {
                val compressed = ArrayList<Float>(2048)
                var i = 0
                while (i + 1 < allPeaksBuffer.size) {
                    compressed.add(maxOf(allPeaksBuffer[i], allPeaksBuffer[i + 1]))
                    i += 2
                }
                allPeaksBuffer.clear()
                allPeaksBuffer.addAll(compressed)
            }
        }
        _state.update { current ->
            val updatedWave = if (current.liveWaveform.size >= 56) {
                current.liveWaveform.drop(1) + clamped
            } else {
                current.liveWaveform + clamped
            }
            current.copy(
                currentAmplitude = clamped,
                currentDb = db,
                peakDb = peakDbSession,
                liveWaveform = updatedWave
            )
        }
    }

    private fun downsamplePeaks(source: List<Float>, targetCount: Int): List<Float> {
        val snapshot = synchronized(allPeaksBuffer) { source.toList() }
        if (snapshot.isEmpty()) return List(targetCount) { 0.08f }
        if (snapshot.size <= targetCount) return snapshot
        val out = ArrayList<Float>(targetCount)
        val step = snapshot.size.toFloat() / targetCount
        for (i in 0 until targetCount) {
            val start = (i * step).toInt().coerceIn(0, snapshot.lastIndex)
            val end = ((i + 1) * step).toInt().coerceIn(start + 1, snapshot.size)
            var maxVal = 0f
            for (j in start until end) {
                if (snapshot[j] > maxVal) maxVal = snapshot[j]
            }
            out.add(maxVal.coerceIn(0.04f, 1f))
        }
        return out
    }

    private fun cleanupHardware(
        finalizeWavFile: File? = null,
        pcmBytes: Long = 0L,
        sampleRate: Int = 44100,
        channels: Int = 1
    ) {
        runCatching { pcmOutputStream?.flush() }
        runCatching { pcmOutputStream?.close() }
        pcmOutputStream = null

        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null

        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { agc?.release() }
        agc = null

        runCatching {
            mediaRecorder?.stop()
        }
        runCatching {
            mediaRecorder?.release()
        }
        mediaRecorder = null

        if (finalizeWavFile != null && finalizeWavFile.extension.equals("wav", ignoreCase = true)) {
            runCatching { WavUtils.finalizeHeader(finalizeWavFile, pcmBytes, sampleRate, channels) }
        }

        stopBluetoothScoIfNeeded()
        abandonAudioFocus()
        unregisterDeviceCallback()
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
    }

    @Suppress("DEPRECATION")
    private fun startBluetoothScoIfNeeded() {
        runCatching {
            audioManager.startBluetoothSco()
            audioManager.isBluetoothScoOn = true
            usingBluetoothSco = true
        }
    }

    @Suppress("DEPRECATION")
    private fun stopBluetoothScoIfNeeded() {
        if (!usingBluetoothSco) return
        runCatching {
            audioManager.isBluetoothScoOn = false
            audioManager.stopBluetoothSco()
        }
        usingBluetoothSco = false
    }

    private fun registerDeviceCallback() {
        if (!deviceCallbackRegistered) {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)
            deviceCallbackRegistered = true
        }
    }

    private fun unregisterDeviceCallback() {
        if (deviceCallbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
            deviceCallbackRegistered = false
        }
    }

    private fun defaultTitle(mode: RecordingMode): String {
        val stamp = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
        return "${mode.shortName} • $stamp"
    }
}

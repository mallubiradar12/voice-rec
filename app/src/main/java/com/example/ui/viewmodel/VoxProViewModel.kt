package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VoxProApplication
import com.example.audio.AudioDeviceHelper
import com.example.audio.LiveRecordingState
import com.example.audio.MicInputOption
import com.example.audio.PlaybackState
import com.example.audio.RecordingService
import com.example.data.AppSettings
import com.example.data.AudioFormat
import com.example.data.AudioQuality
import com.example.data.BookmarkEntity
import com.example.data.RecordingEntity
import com.example.data.RecordingFilter
import com.example.data.RecordingMode
import com.example.data.SortOption
import com.example.data.ThemeOption
import com.example.data.TranscriptEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VoxProViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoxProApplication
    private val container = app.container
    val repository = container.recordingRepository
    private val prefs = container.preferencesRepository
    val engine = container.recordingEngine
    val player = container.playerController

    val settings: StateFlow<AppSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val recordingState: StateFlow<LiveRecordingState> = engine.state
    val playbackState: StateFlow<PlaybackState> = player.state

    val totalDurationMs: StateFlow<Long> = repository.totalDurationMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalStorageBytes: StateFlow<Long> = repository.totalStorageBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val activeCount: StateFlow<Int> = repository.activeCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(RecordingFilter.ALL)
    val selectedFilter: StateFlow<RecordingFilter> = _selectedFilter.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.NEWEST)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _availableMics = MutableStateFlow<List<MicInputOption>>(emptyList())
    val availableMics: StateFlow<List<MicInputOption>> = _availableMics.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isAppUnlocked = MutableStateFlow(false)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

    private val _selectedMode = MutableStateFlow(RecordingMode.STANDARD)
    val selectedMode: StateFlow<RecordingMode> = _selectedMode.asStateFlow()

    val activeRecordings: StateFlow<List<RecordingEntity>> = repository.activeRecordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deletedRecordings: StateFlow<List<RecordingEntity>> = repository.deletedRecordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredRecordings: StateFlow<List<RecordingEntity>> = combine(
        repository.activeRecordings,
        repository.deletedRecordings,
        _searchQuery,
        _selectedFilter,
        _sortOption
    ) { active, deleted, query, filter, sort ->
        val base = when (filter) {
            RecordingFilter.ALL -> active
            RecordingFilter.RECENT -> active.take(15)
            RecordingFilter.FAVORITES -> active.filter { it.isFavorite }
            RecordingFilter.MEETINGS -> active.filter { it.recordingMode == RecordingMode.MEETING }
            RecordingFilter.LECTURES -> active.filter { it.recordingMode == RecordingMode.LECTURE }
            RecordingFilter.MUSIC -> active.filter { it.recordingMode == RecordingMode.MUSIC }
            RecordingFilter.NOTES -> active.filter { it.recordingMode == RecordingMode.VOICE_NOTE }
            RecordingFilter.TRASH -> deleted
        }
        val searched = if (query.isBlank()) base else {
            val q = query.trim().lowercase()
            base.filter {
                it.title.lowercase().contains(q) ||
                    it.recordingMode.displayName.lowercase().contains(q) ||
                    it.audioFormat.displayName.lowercase().contains(q)
            }
        }
        when (sort) {
            SortOption.NEWEST -> searched.sortedByDescending { it.createdAt }
            SortOption.OLDEST -> searched.sortedBy { it.createdAt }
            SortOption.LONGEST -> searched.sortedByDescending { it.durationMs }
            SortOption.LARGEST -> searched.sortedByDescending { it.fileSizeBytes }
            SortOption.NAME -> searched.sortedBy { it.title.lowercase() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshMicrophones()
    }

    fun refreshMicrophones() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _availableMics.value = AudioDeviceHelper.listInputMicrophones(app)
        }
    }

    fun freeStorageBytes(): Long =
        AudioDeviceHelper.getAvailableStorageBytes(repository.recordingsDir())

    fun totalDeviceStorageBytes(): Long =
        AudioDeviceHelper.getTotalStorageBytes(repository.recordingsDir())

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilter(filter: RecordingFilter) {
        _selectedFilter.value = filter
    }

    fun selectSort(sort: SortOption) {
        _sortOption.value = sort
    }

    fun selectRecordingMode(mode: RecordingMode) {
        _selectedMode.value = mode
    }

    fun observeRecording(id: Long): Flow<RecordingEntity?> = repository.observeRecording(id)

    fun observeBookmarks(recordingId: Long): Flow<List<BookmarkEntity>> =
        repository.observeBookmarks(recordingId)

    fun observeTranscript(recordingId: Long): Flow<TranscriptEntity?> =
        repository.observeTranscript(recordingId)

    fun importAudioFile(uri: Uri, onImported: ((Long) -> Unit)? = null) {
        viewModelScope.launch {
            _toastMessage.value = "Importing audio file…"
            repository.importAudioFromUri(uri)
                .onSuccess { imported ->
                    _toastMessage.value = "Imported \"${imported.title}\""
                    onImported?.invoke(imported.id)
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Could not import audio file."
                }
        }
    }

    fun startRecordingSession(title: String = "", modeOverride: RecordingMode? = null) {
        val cfg = settings.value
        val mode = modeOverride ?: _selectedMode.value
        val format = if (modeOverride != null) mode.recommendedFormat else cfg.audioFormat
        val sampleRate = if (modeOverride != null) mode.recommendedSampleRate else cfg.sampleRate
        val channels = if (modeOverride != null) mode.recommendedChannels
        else if (cfg.stereoEnabled) 2 else 1
        val quality = if (modeOverride != null) mode.recommendedQuality else cfg.audioQuality

        val intent = RecordingService.startIntent(
            context = app,
            title = title,
            mode = mode,
            format = format,
            sampleRate = sampleRate,
            channels = channels,
            quality = quality,
            micId = cfg.preferredMicDeviceId,
            micLabel = cfg.preferredMicName
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.startForegroundService(intent)
        } else {
            app.startService(intent)
        }
    }

    fun pauseRecording() {
        app.startService(RecordingService.controlIntent(app, RecordingService.ACTION_PAUSE))
    }

    fun resumeRecording() {
        app.startService(RecordingService.controlIntent(app, RecordingService.ACTION_RESUME))
    }

    fun stopAndSaveRecording() {
        app.startService(RecordingService.controlIntent(app, RecordingService.ACTION_STOP))
    }

    fun discardRecording() {
        app.startService(RecordingService.controlIntent(app, RecordingService.ACTION_DISCARD))
    }

    fun addLiveBookmark(label: String? = null) {
        engine.addBookmark(label)
    }

    fun renameLiveRecording(newTitle: String) {
        engine.updateTitle(newTitle)
    }

    fun clearRecordingNotice() {
        engine.clearNotice()
    }

    fun consumeLastSavedId() {
        engine.resetLastSavedId()
    }

    fun addPlaybackBookmark(recordingId: Long, positionMs: Long, label: String) {
        viewModelScope.launch {
            repository.addBookmark(recordingId, label, positionMs)
            postToast("Bookmark added")
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch { repository.deleteBookmark(bookmarkId) }
    }

    fun renameRecording(id: Long, newTitle: String) {
        viewModelScope.launch {
            repository.rename(id, newTitle)
            postToast("Renamed")
        }
    }

    fun toggleFavorite(recording: RecordingEntity) {
        viewModelScope.launch {
            repository.setFavorite(recording.id, !recording.isFavorite)
        }
    }

    fun moveToTrash(recording: RecordingEntity) {
        viewModelScope.launch {
            if (player.state.value.activePath == recording.filePath) {
                player.stopAndRelease()
            }
            repository.softDelete(recording.id)
            postToast("Moved to Trash")
        }
    }

    fun restoreFromTrash(recording: RecordingEntity) {
        viewModelScope.launch {
            repository.restore(recording.id)
            postToast("Recording restored")
        }
    }

    fun deletePermanently(recording: RecordingEntity) {
        viewModelScope.launch {
            if (player.state.value.activePath == recording.filePath) {
                player.stopAndRelease()
            }
            repository.permanentlyDelete(recording)
            postToast("Deleted permanently")
        }
    }

    fun exportRecording(recording: RecordingEntity, uri: Uri) {
        viewModelScope.launch {
            repository.exportToUri(recording, uri)
                .onSuccess { postToast("Exported successfully") }
                .onFailure { postToast(it.localizedMessage ?: "Export failed") }
        }
    }

    fun createShareIntent(recording: RecordingEntity): Intent? =
        repository.buildShareIntent(recording)

    // Settings updates
    fun setAudioFormat(format: AudioFormat) = viewModelScope.launch { prefs.setAudioFormat(format) }
    fun setSampleRate(rate: Int) = viewModelScope.launch { prefs.setSampleRate(rate) }
    fun setAudioQuality(quality: AudioQuality) = viewModelScope.launch { prefs.setAudioQuality(quality) }
    fun setStereoEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setStereoEnabled(enabled) }
    fun setPreferredMic(option: MicInputOption) = viewModelScope.launch {
        prefs.setPreferredMic(option.id, option.label)
    }
    fun setThemeOption(theme: ThemeOption) = viewModelScope.launch { prefs.setThemeOption(theme) }
    fun setDefaultMode(mode: RecordingMode) = viewModelScope.launch {
        prefs.setDefaultMode(mode)
        _selectedMode.value = mode
    }
    fun setBackgroundRecording(enabled: Boolean) = viewModelScope.launch {
        prefs.setBackgroundRecording(enabled)
    }

    fun enablePinLock(pin: String) = viewModelScope.launch {
        prefs.enableAppLock(pin)
        _isAppUnlocked.value = true
        postToast("App lock enabled")
    }

    fun disablePinLock() = viewModelScope.launch {
        prefs.disableAppLock()
        _isAppUnlocked.value = true
        postToast("App lock disabled")
    }

    fun tryUnlock(pin: String): Boolean {
        val ok = prefs.verifyPin(pin, settings.value.appLockPinHash)
        if (ok) _isAppUnlocked.value = true
        return ok
    }

    fun postToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}

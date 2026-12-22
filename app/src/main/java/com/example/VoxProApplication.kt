package com.example

import android.app.Application
import android.content.Context
import com.example.ai.AiRepository
import com.example.ai.ConfigurableAiRepository
import com.example.ai.SecureAiConfigStore
import com.example.audio.AudioPlayerController
import com.example.audio.AudioRecordingEngine
import com.example.data.PreferencesRepository
import com.example.data.RecordingRepository
import com.example.data.VoxProDatabase

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: VoxProDatabase by lazy { VoxProDatabase.getInstance(appContext) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(appContext) }
    val recordingRepository: RecordingRepository by lazy {
        RecordingRepository(
            context = appContext,
            recordingDao = database.recordingDao(),
            bookmarkDao = database.bookmarkDao(),
            transcriptDao = database.transcriptDao(),
            noteTemplateDao = database.noteTemplateDao()
        )
    }
    val recordingEngine: AudioRecordingEngine by lazy {
        AudioRecordingEngine(
            context = appContext,
            repository = recordingRepository
        )
    }
    val playerController: AudioPlayerController by lazy { AudioPlayerController(appContext) }
    val aiConfigStore: SecureAiConfigStore by lazy { SecureAiConfigStore(appContext) }
    val aiRepository: AiRepository by lazy { ConfigurableAiRepository(aiConfigStore) }
}

class VoxProApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VoxProApplication
import com.example.ai.AiConfigSnapshot
import com.example.ai.AiProviderClient
import com.example.ai.AiProviderType
import com.example.ai.ConnectionStatus
import com.example.ai.ProviderDiagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AiConfigViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoxProApplication
    private val store = app.container.aiConfigStore
    private val aiRepository = app.container.aiRepository

    val config: StateFlow<AiConfigSnapshot> = store.config

    private val _isTestingAll = MutableStateFlow(false)
    val isTestingAll: StateFlow<Boolean> = _isTestingAll.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val current = store.ensureLoaded()
            if (current.autoConnectOnLaunch && current.hasAnyKey && !current.isAnyConnected) {
                autoConnectAll(silentIfNoKey = true)
            }
        }
    }

    fun saveAndTestGroq(apiKey: String) {
        val clean = apiKey.trim()
        store.saveGroqKey(clean)
        if (clean.isEmpty()) {
            _bannerMessage.value = "Groq API key cleared."
            return
        }
        viewModelScope.launch {
            store.updateGroqDiagnostics(
                ProviderDiagnostics(ConnectionStatus.TESTING, "Testing Groq API key…")
            )
            val res = AiProviderClient.testGroqConnectionWithModels(clean)
            if (res.chatModels.isNotEmpty() || res.whisperModels.isNotEmpty()) {
                store.updateDiscoveredGroqModels(res.chatModels, res.whisperModels)
            }
            store.updateGroqDiagnostics(res.diagnostics)
            _bannerMessage.value = if (res.diagnostics.status == ConnectionStatus.CONNECTED) {
                val activeChat = store.config.value.groqChatModel
                "Groq connected (${res.diagnostics.latencyMs ?: 0} ms) • Using $activeChat"
            } else {
                res.diagnostics.message
            }
        }
    }

    fun saveAndTestOpenRouter(apiKey: String) {
        val clean = apiKey.trim()
        store.saveOpenRouterKey(clean)
        if (clean.isEmpty()) {
            _bannerMessage.value = "OpenRouter API key cleared."
            return
        }
        viewModelScope.launch {
            store.updateOpenRouterDiagnostics(
                ProviderDiagnostics(ConnectionStatus.TESTING, "Testing OpenRouter API key…")
            )
            val diag = AiProviderClient.testOpenRouterConnection(clean)
            store.updateOpenRouterDiagnostics(diag)
            _bannerMessage.value = if (diag.status == ConnectionStatus.CONNECTED) {
                "OpenRouter connected (${diag.latencyMs ?: 0} ms)!"
            } else {
                diag.message
            }
        }
    }

    fun autoConnectAll(silentIfNoKey: Boolean = false) {
        if (!store.config.value.hasAnyKey) {
            if (!silentIfNoKey) {
                _bannerMessage.value = "Paste a free Groq or OpenRouter API key first."
            }
            return
        }
        viewModelScope.launch {
            _isTestingAll.value = true
            val result = aiRepository.autoTestAndConnectAll()
            _isTestingAll.value = false
            _bannerMessage.value = when {
                result.isGroqConnected && result.isOpenRouterConnected ->
                    "Auto-connected to both Groq & OpenRouter!"
                result.isGroqConnected ->
                    "Auto-connected to Groq (Whisper + LLM)!"
                result.isOpenRouterConnected ->
                    "Auto-connected to OpenRouter (Free LLMs)!"
                else -> "Could not connect. Check API key or network."
            }
        }
    }

    fun saveAllAndAutoConnect(groqKey: String, openRouterKey: String) {
        val cleanGroq = groqKey.trim()
        val cleanOr = openRouterKey.trim()
        if (cleanGroq != store.config.value.groqApiKey) {
            store.saveGroqKey(cleanGroq)
        }
        if (cleanOr != store.config.value.openRouterApiKey) {
            store.saveOpenRouterKey(cleanOr)
        }
        autoConnectAll(silentIfNoKey = false)
    }

    fun clearGroqKey() {
        store.saveGroqKey("")
        _bannerMessage.value = "Groq key removed."
    }

    fun clearOpenRouterKey() {
        store.saveOpenRouterKey("")
        _bannerMessage.value = "OpenRouter key removed."
    }

    fun setPreferredProvider(provider: AiProviderType) = store.setPreferredProvider(provider)
    fun setGroqWhisperModel(model: String) = store.setGroqWhisperModel(model)
    fun setGroqChatModel(model: String) = store.setGroqChatModel(model)
    fun setOpenRouterModel(model: String) = store.setOpenRouterModel(model)
    fun setAutoConnectOnLaunch(enabled: Boolean) = store.setAutoConnectOnLaunch(enabled)
    fun setAskBeforeAudioUpload(enabled: Boolean) = store.setAskBeforeAudioUpload(enabled)

    fun clearBanner() {
        _bannerMessage.value = null
    }
}

package com.example.ai

enum class AiProviderType(val displayName: String, val subtitle: String) {
    AUTO("Auto (Smart Connect)", "Uses Groq first for Whisper + fast LLM, falls back to OpenRouter."),
    GROQ("Groq (Free Tier)", "Ultra-fast Whisper transcription + latest open-weight models."),
    OPENROUTER("OpenRouter (Free Models)", "Multi-model gateway with free LLM summarization & notes.")
}

enum class ConnectionStatus {
    UNCONFIGURED,
    TESTING,
    CONNECTED,
    FAILED
}

data class ProviderDiagnostics(
    val status: ConnectionStatus = ConnectionStatus.UNCONFIGURED,
    val message: String = "No API key added",
    val latencyMs: Long? = null,
    val modelCount: Int? = null,
    val lastCheckedAt: Long? = null
)

object FreeAiModels {
    val groqWhisperModels = listOf(
        "whisper-large-v3-turbo",
        "whisper-large-v3"
    )
    val groqChatModels = listOf(
        "openai/gpt-oss-120b",
        "openai/gpt-oss-20b",
        "llama-3.1-8b-instant",
        "llama-3.3-70b-versatile"
    )
    val deprecatedGroqModels = setOf(
        "mixtral-8x7b-32768",
        "gemma2-9b-it",
        "gemma-7b-it",
        "llama3-70b-8192",
        "llama3-8b-8192"
    )
    val openRouterFreeModels = listOf(
        "openrouter/free",
        "nvidia/nemotron-3-ultra-550b-a55b:free",
        "google/gemma-3-27b-it:free",
        "qwen/qwen-2.5-72b-instruct:free",
        "meta-llama/llama-3.3-70b-instruct:free"
    )
}

data class AiConfigSnapshot(
    val groqApiKey: String = "",
    val openRouterApiKey: String = "",
    val preferredProvider: AiProviderType = AiProviderType.AUTO,
    val groqWhisperModel: String = FreeAiModels.groqWhisperModels.first(),
    val groqChatModel: String = FreeAiModels.groqChatModels.first(),
    val openRouterModel: String = FreeAiModels.openRouterFreeModels.first(),
    val autoConnectOnLaunch: Boolean = true,
    val askBeforeAudioUpload: Boolean = true,
    val groqDiagnostics: ProviderDiagnostics = ProviderDiagnostics(),
    val openRouterDiagnostics: ProviderDiagnostics = ProviderDiagnostics(),
    val activeProviderLabel: String = "Not connected",
    val discoveredGroqChatModels: List<String> = emptyList(),
    val discoveredGroqWhisperModels: List<String> = emptyList()
) {
    val hasGroqKey: Boolean
        get() = groqApiKey.isNotBlank()

    val hasOpenRouterKey: Boolean
        get() = openRouterApiKey.isNotBlank()

    val hasAnyKey: Boolean
        get() = hasGroqKey || hasOpenRouterKey

    val isGroqConnected: Boolean
        get() = groqDiagnostics.status == ConnectionStatus.CONNECTED && groqApiKey.isNotBlank()

    val isOpenRouterConnected: Boolean
        get() = openRouterDiagnostics.status == ConnectionStatus.CONNECTED && openRouterApiKey.isNotBlank()

    val isAnyConnected: Boolean
        get() = isGroqConnected || isOpenRouterConnected

    val availableGroqChatModels: List<String>
        get() = if (discoveredGroqChatModels.isNotEmpty()) discoveredGroqChatModels else FreeAiModels.groqChatModels

    val availableGroqWhisperModels: List<String>
        get() = if (discoveredGroqWhisperModels.isNotEmpty()) discoveredGroqWhisperModels else FreeAiModels.groqWhisperModels

    fun activeSummaryLabel(): String = when {
        preferredProvider == AiProviderType.GROQ && isGroqConnected -> "Connected • Groq"
        preferredProvider == AiProviderType.OPENROUTER && isOpenRouterConnected -> "Connected • OpenRouter"
        isGroqConnected && isOpenRouterConnected -> "Auto • Groq + OpenRouter"
        isGroqConnected -> "Connected • Groq"
        isOpenRouterConnected -> "Connected • OpenRouter"
        hasAnyKey -> "Saved • Ready"
        else -> "Not Configured"
    }
}

package com.example.ai

import com.example.data.RecordingEntity
import com.example.data.formatDuration
import kotlinx.coroutines.delay
import java.io.File

data class AiAnalysisResult(
    val fullText: String,
    val summary: String,
    val keyPoints: List<String>,
    val actionItems: List<String>,
    val speakerLabels: String,
    val providerLabel: String,
    val isPlaceholder: Boolean
)

data class TemplateNoteResult(
    val template: NoteTemplate,
    val content: String,
    val providerLabel: String,
    val isPlaceholder: Boolean
)

interface AiRepository {
    val isCloudConfigured: Boolean
    val providerName: String
    val setupNotice: String

    suspend fun analyzeRecording(
        recording: RecordingEntity,
        existingTranscriptText: String? = null
    ): Result<AiAnalysisResult>

    suspend fun generateTemplateNote(
        recording: RecordingEntity,
        transcriptText: String?,
        template: NoteTemplate
    ): Result<TemplateNoteResult>

    suspend fun autoTestAndConnectAll(): AiConfigSnapshot
}

/**
 * Smart multi-provider AI repository supporting Groq (free Whisper + live auto-discovered LLMs)
 * and OpenRouter (free LLMs via openrouter/free). Auto-tests saved keys, auto-selects working
 * models, and falls back gracefully across models when any single model is retired or busy.
 */
class ConfigurableAiRepository(
    val configStore: SecureAiConfigStore
) : AiRepository {

    override val isCloudConfigured: Boolean
        get() = configStore.config.value.isAnyConnected || configStore.config.value.hasAnyKey

    override val providerName: String
        get() = configStore.config.value.activeSummaryLabel()

    override val setupNotice: String
        get() {
            val cfg = configStore.config.value
            return when {
                cfg.isGroqConnected && cfg.isOpenRouterConnected ->
                    "Connected to Groq (${cfg.groqWhisperModel}) & OpenRouter (${cfg.openRouterModel}). Ready to create AI notes."
                cfg.isGroqConnected ->
                    "Connected to Groq (${cfg.groqWhisperModel} + ${cfg.groqChatModel}). Ready to transcribe and create notes."
                cfg.isOpenRouterConnected ->
                    "Connected to OpenRouter (${cfg.openRouterModel}). Handles text summaries; add a Groq key or Dictate for speech-to-text."
                cfg.hasAnyKey ->
                    "API key saved. Tap Transcribe or Generate to auto-connect, or open AI Configuration to verify."
                else ->
                    "No AI API key configured yet. Add a free Groq or OpenRouter key in AI Configuration for real transcription and AI notes."
            }
        }

    override suspend fun autoTestAndConnectAll(): AiConfigSnapshot {
        val current = configStore.ensureLoaded()
        if (current.groqApiKey.isNotBlank()) {
            configStore.updateGroqDiagnostics(
                ProviderDiagnostics(ConnectionStatus.TESTING, "Testing Groq API…")
            )
            val groqRes = AiProviderClient.testGroqConnectionWithModels(current.groqApiKey)
            if (groqRes.chatModels.isNotEmpty() || groqRes.whisperModels.isNotEmpty()) {
                configStore.updateDiscoveredGroqModels(groqRes.chatModels, groqRes.whisperModels)
            }
            configStore.updateGroqDiagnostics(groqRes.diagnostics)
        }
        if (current.openRouterApiKey.isNotBlank()) {
            configStore.updateOpenRouterDiagnostics(
                ProviderDiagnostics(ConnectionStatus.TESTING, "Testing OpenRouter API…")
            )
            val orRes = AiProviderClient.testOpenRouterConnection(current.openRouterApiKey)
            configStore.updateOpenRouterDiagnostics(orRes)
        }
        return configStore.config.value
    }

    override suspend fun analyzeRecording(
        recording: RecordingEntity,
        existingTranscriptText: String?
    ): Result<AiAnalysisResult> {
        var cfg = configStore.ensureLoaded()

        // Automatically test saved keys if none are verified yet (or Groq models haven't been discovered)
        if ((!cfg.isAnyConnected && cfg.hasAnyKey) || (cfg.hasGroqKey && cfg.discoveredGroqChatModels.isEmpty())) {
            cfg = autoTestAndConnectAll()
        }

        // 1. If Groq is connected (handles both Whisper audio transcription & fast notes)
        if (cfg.isGroqConnected) {
            val transcriptResult = if (cfg.preferredProvider != AiProviderType.OPENROUTER || existingTranscriptText.isNullOrBlank()) {
                val whisperRes = AiProviderClient.transcribeWithGroqWhisper(
                    audioFile = File(recording.filePath),
                    apiKey = cfg.groqApiKey,
                    model = cfg.groqWhisperModel,
                    fallbackModels = cfg.availableGroqWhisperModels
                )
                if (whisperRes.isFailure) return Result.failure(whisperRes.exceptionOrNull()!!)
                whisperRes.getOrThrow()
            } else {
                existingTranscriptText
            }

            if (transcriptResult.isBlank()) {
                return Result.failure(IllegalStateException("Transcription returned empty text (recording may be silent)."))
            }

            val useOpenRouterForChat = cfg.preferredProvider == AiProviderType.OPENROUTER && cfg.isOpenRouterConnected
            val notesResult = if (useOpenRouterForChat) {
                AiProviderClient.analyzeTranscriptWithLlm(
                    isGroq = false,
                    apiKey = cfg.openRouterApiKey,
                    model = cfg.openRouterModel,
                    title = recording.title,
                    transcriptText = transcriptResult,
                    fallbackModels = FreeAiModels.openRouterFreeModels
                )
            } else {
                val groqLlm = AiProviderClient.analyzeTranscriptWithLlm(
                    isGroq = true,
                    apiKey = cfg.groqApiKey,
                    model = cfg.groqChatModel,
                    title = recording.title,
                    transcriptText = transcriptResult,
                    fallbackModels = cfg.availableGroqChatModels
                )
                if (groqLlm.isSuccess) {
                    val used = groqLlm.getOrThrow().usedModel
                    if (used.isNotBlank() && used != cfg.groqChatModel) {
                        configStore.setGroqChatModel(used)
                    }
                    groqLlm
                } else if (cfg.isOpenRouterConnected) {
                    AiProviderClient.analyzeTranscriptWithLlm(
                        isGroq = false,
                        apiKey = cfg.openRouterApiKey,
                        model = cfg.openRouterModel,
                        title = recording.title,
                        transcriptText = transcriptResult,
                        fallbackModels = FreeAiModels.openRouterFreeModels
                    )
                } else groqLlm
            }

            val notes = notesResult.getOrNull()
            val usedChatModel = notes?.usedModel?.ifBlank {
                if (useOpenRouterForChat) cfg.openRouterModel else cfg.groqChatModel
            }.orEmpty()

            val providerUsed = when {
                useOpenRouterForChat && notesResult.isSuccess -> "Groq Whisper + OpenRouter ($usedChatModel)"
                notesResult.isSuccess -> "Groq (${cfg.groqWhisperModel} + $usedChatModel)"
                else -> "Groq Whisper (${cfg.groqWhisperModel})"
            }

            val summaryText = if (notes != null) {
                notes.summary
            } else {
                val err = notesResult.exceptionOrNull()?.localizedMessage ?: "AI summary model returned an error."
                "Transcript saved! Summary note failed: $err"
            }

            return Result.success(
                AiAnalysisResult(
                    fullText = transcriptResult,
                    summary = summaryText,
                    keyPoints = notes?.keyPoints.orEmpty(),
                    actionItems = notes?.actionItems.orEmpty(),
                    speakerLabels = notes?.speakerLabels ?: "Detected via Groq Whisper",
                    providerLabel = providerUsed,
                    isPlaceholder = false
                )
            )
        }

        // 2. OpenRouter connected only (text-based analysis of existing dictation/manual notes)
        if (cfg.isOpenRouterConnected) {
            val textToAnalyze = existingTranscriptText?.trim().orEmpty()
            if (textToAnalyze.isBlank()) {
                return Result.failure(
                    IllegalStateException("OpenRouter handles text analysis only. Tap 'Dictate' first or add a free Groq key for Whisper audio transcription.")
                )
            }
            val notesRes = AiProviderClient.analyzeTranscriptWithLlm(
                isGroq = false,
                apiKey = cfg.openRouterApiKey,
                model = cfg.openRouterModel,
                title = recording.title,
                transcriptText = textToAnalyze,
                fallbackModels = FreeAiModels.openRouterFreeModels
            )
            if (notesRes.isFailure) return Result.failure(notesRes.exceptionOrNull()!!)
            val notes = notesRes.getOrThrow()
            val used = notes.usedModel.ifBlank { cfg.openRouterModel }
            return Result.success(
                AiAnalysisResult(
                    fullText = textToAnalyze,
                    summary = notes.summary,
                    keyPoints = notes.keyPoints,
                    actionItems = notes.actionItems,
                    speakerLabels = notes.speakerLabels,
                    providerLabel = "OpenRouter ($used)",
                    isPlaceholder = false
                )
            )
        }

        // 3. User HAS a key saved, but connection failed -> return the REAL failure reason!
        if (cfg.hasAnyKey) {
            val diagMsg = listOf(cfg.groqDiagnostics, cfg.openRouterDiagnostics)
                .firstOrNull { it.status == ConnectionStatus.FAILED }
                ?.message
                ?: "Could not connect to AI provider. Check your API key and internet connection."
            return Result.failure(IllegalStateException(diagMsg))
        }

        // 4. No key configured -> clearly flagged preview sample
        delay(250L)
        val duration = formatDuration(recording.durationMs)
        return Result.success(
            AiAnalysisResult(
                fullText = buildString {
                    appendLine("[SAMPLE PREVIEW — No Groq or OpenRouter API key connected]")
                    appendLine()
                    appendLine("Recording: \"${recording.title}\" ($duration, ${recording.audioFormat.displayName})")
                    appendLine("Tap 'Configure AI' to add your free Groq key (Whisper + AI notes) or OpenRouter key.")
                }.trim(),
                summary = "[SAMPLE PREVIEW] Add a free Groq or OpenRouter key in AI Configuration to generate real summaries for \"${recording.title}\".",
                keyPoints = listOf(
                    "[Sample] Groq free tier supports fast Whisper audio transcription + AI notes.",
                    "[Sample] OpenRouter free tier supports text summaries and action items.",
                    "[Sample] Keys are encrypted locally using Android Keystore."
                ),
                actionItems = listOf(
                    "Open AI Configuration and paste your free Groq or OpenRouter API key.",
                    "Tap Test & Auto-Connect to verify connectivity.",
                    "Re-run Transcribe on this recording."
                ),
                speakerLabels = "Preview mode",
                providerLabel = "Not Connected (Sample Preview)",
                isPlaceholder = true
            )
        )
    }

    override suspend fun generateTemplateNote(
        recording: RecordingEntity,
        transcriptText: String?,
        template: NoteTemplate
    ): Result<TemplateNoteResult> {
        var cfg = configStore.ensureLoaded()

        if ((!cfg.isAnyConnected && cfg.hasAnyKey) || (cfg.hasGroqKey && cfg.discoveredGroqChatModels.isEmpty())) {
            cfg = autoTestAndConnectAll()
        }

        if (!cfg.isAnyConnected) {
            if (cfg.hasAnyKey) {
                val diagMsg = listOf(cfg.groqDiagnostics, cfg.openRouterDiagnostics)
                    .firstOrNull { it.status == ConnectionStatus.FAILED }
                    ?.message
                    ?: "Could not connect to AI provider. Check your API key and internet connection."
                return Result.failure(IllegalStateException(diagMsg))
            }
            delay(200L)
            return Result.success(
                TemplateNoteResult(
                    template = template,
                    content = template.samplePreview(recording.title),
                    providerLabel = "Not Connected (Sample Preview)",
                    isPlaceholder = true
                )
            )
        }

        val cleanText = transcriptText?.trim().orEmpty()
        if (cleanText.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "No transcript found yet. Tap 'Transcribe' or 'Dictate' first to generate ${template.displayName}."
                )
            )
        }

        val preferOpenRouter = cfg.preferredProvider == AiProviderType.OPENROUTER && cfg.isOpenRouterConnected
        val primaryIsGroq = if (preferOpenRouter) false else cfg.isGroqConnected

        val primaryRes = AiProviderClient.generateTemplateNoteWithLlm(
            isGroq = primaryIsGroq,
            apiKey = if (primaryIsGroq) cfg.groqApiKey else cfg.openRouterApiKey,
            model = if (primaryIsGroq) cfg.groqChatModel else cfg.openRouterModel,
            title = recording.title,
            transcriptText = cleanText,
            template = template,
            fallbackModels = if (primaryIsGroq) cfg.availableGroqChatModels else FreeAiModels.openRouterFreeModels
        )

        val finalRes: Result<Pair<String, String>> = if (primaryRes.isSuccess) {
            val llmRes = primaryRes.getOrThrow()
            if (primaryIsGroq && llmRes.usedModel.isNotBlank() && llmRes.usedModel != cfg.groqChatModel) {
                configStore.setGroqChatModel(llmRes.usedModel)
            }
            val label = if (primaryIsGroq) "Groq (${llmRes.usedModel})" else "OpenRouter (${llmRes.usedModel})"
            Result.success(llmRes.text to label)
        } else {
            val hasFallback = if (primaryIsGroq) cfg.isOpenRouterConnected else cfg.isGroqConnected
            if (hasFallback) {
                val fallbackIsGroq = !primaryIsGroq
                val fallbackRes = AiProviderClient.generateTemplateNoteWithLlm(
                    isGroq = fallbackIsGroq,
                    apiKey = if (fallbackIsGroq) cfg.groqApiKey else cfg.openRouterApiKey,
                    model = if (fallbackIsGroq) cfg.groqChatModel else cfg.openRouterModel,
                    title = recording.title,
                    transcriptText = cleanText,
                    template = template,
                    fallbackModels = if (fallbackIsGroq) cfg.availableGroqChatModels else FreeAiModels.openRouterFreeModels
                )
                if (fallbackRes.isSuccess) {
                    val llmRes = fallbackRes.getOrThrow()
                    val label = if (fallbackIsGroq) "Groq (${llmRes.usedModel})" else "OpenRouter (${llmRes.usedModel})"
                    Result.success(llmRes.text to label)
                } else {
                    Result.failure(fallbackRes.exceptionOrNull()!!)
                }
            } else {
                Result.failure(primaryRes.exceptionOrNull()!!)
            }
        }

        return finalRes.map { (content, label) ->
            TemplateNoteResult(
                template = template,
                content = content,
                providerLabel = label,
                isPlaceholder = false
            )
        }
    }
}

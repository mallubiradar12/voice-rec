package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class StructuredNotes(
    val summary: String,
    val keyPoints: List<String>,
    val actionItems: List<String>,
    val speakerLabels: String,
    val usedModel: String = ""
)

data class LlmTextResult(
    val text: String,
    val usedModel: String
)

data class GroqConnectionResult(
    val diagnostics: ProviderDiagnostics,
    val chatModels: List<String> = emptyList(),
    val whisperModels: List<String> = emptyList()
)

object AiProviderClient {
    private const val GROQ_BASE = "https://api.groq.com/openai/v1"
    private const val OPENROUTER_BASE = "https://openrouter.ai/api/v1"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun testGroqConnection(apiKey: String): ProviderDiagnostics =
        testGroqConnectionWithModels(apiKey).diagnostics

    suspend fun testGroqConnectionWithModels(apiKey: String): GroqConnectionResult =
        withContext(Dispatchers.IO) {
            val clean = apiKey.trim()
            if (clean.isEmpty()) {
                return@withContext GroqConnectionResult(
                    ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "No Groq key added")
                )
            }
            val startMs = System.currentTimeMillis()
            try {
                val req = Request.Builder()
                    .url("$GROQ_BASE/models")
                    .addHeader("Authorization", "Bearer $clean")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val latency = System.currentTimeMillis() - startMs
                    val body = res.body?.string().orEmpty()
                    if (res.isSuccessful) {
                        val (chatModels, whisperModels, total) = parseGroqModels(body)
                        val summary = if (chatModels.isNotEmpty()) {
                            "Connected • ${chatModels.size} chat & ${whisperModels.size} audio models ready"
                        } else {
                            "Connected • $total models ready"
                        }
                        GroqConnectionResult(
                            diagnostics = ProviderDiagnostics(
                                status = ConnectionStatus.CONNECTED,
                                message = summary,
                                latencyMs = latency,
                                modelCount = total,
                                lastCheckedAt = System.currentTimeMillis()
                            ),
                            chatModels = chatModels,
                            whisperModels = whisperModels
                        )
                    } else {
                        GroqConnectionResult(
                            ProviderDiagnostics(
                                status = ConnectionStatus.FAILED,
                                message = friendlyHttpError("Groq", res.code, body, clean),
                                latencyMs = latency,
                                lastCheckedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                GroqConnectionResult(
                    ProviderDiagnostics(
                        status = ConnectionStatus.FAILED,
                        message = "Network error: ${sanitizeError(e.localizedMessage, clean)}",
                        lastCheckedAt = System.currentTimeMillis()
                    )
                )
            }
        }

    private fun parseGroqModels(body: String): Triple<List<String>, List<String>, Int> {
        val data = runCatching { JSONObject(body).optJSONArray("data") }.getOrNull()
            ?: return Triple(emptyList(), emptyList(), 0)
        val chat = mutableListOf<String>()
        val whisper = mutableListOf<String>()
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isEmpty()) continue
            val active = if (obj.has("active")) obj.optBoolean("active", true) else true
            if (!active) continue
            val lower = id.lowercase()
            when {
                lower.contains("whisper") -> whisper.add(id)
                lower.contains("tts") ||
                    lower.contains("playai") ||
                    lower.contains("orpheus") ||
                    lower.contains("guard") ||
                    lower.contains("embed") ||
                    lower.contains("safeguard") ||
                    lower.contains("moderation") ||
                    lower.contains("vision") ||
                    lower.contains("compound") ||
                    lower in FreeAiModels.deprecatedGroqModels -> Unit
                else -> chat.add(id)
            }
        }

        val sortedChat = chat.distinct().sortedBy { modelRank(it) }
        val sortedWhisper = whisper.distinct().sortedBy { id ->
            when {
                id.contains("turbo", ignoreCase = true) -> 0
                id.contains("large-v3", ignoreCase = true) -> 1
                else -> 2
            }
        }
        return Triple(sortedChat, sortedWhisper, data.length())
    }

    private fun modelRank(id: String): Int {
        val l = id.lowercase()
        return when {
            l == "openai/gpt-oss-120b" -> 0
            l == "openai/gpt-oss-20b" -> 1
            l == "llama-3.3-70b-versatile" -> 2
            l == "llama-3.1-8b-instant" -> 3
            l.contains("gpt-oss") -> 4
            l.contains("llama-4") -> 5
            l.contains("llama-3.3") -> 6
            l.contains("qwen") -> 7
            l.contains("llama-3.1") -> 8
            l.contains("llama") -> 9
            l.contains("gemma") -> 10
            else -> 20
        }
    }

    suspend fun testOpenRouterConnection(apiKey: String): ProviderDiagnostics = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            return@withContext ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "No OpenRouter key added")
        }
        val startMs = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("$OPENROUTER_BASE/auth/key")
                .addHeader("Authorization", "Bearer $clean")
                .addHeader("HTTP-Referer", "https://voxpro.local")
                .addHeader("X-Title", "VoxPro Voice Recorder")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                val latency = System.currentTimeMillis() - startMs
                val body = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    val label = runCatching {
                        JSONObject(body).optJSONObject("data")?.optString("label").orEmpty()
                    }.getOrDefault("")
                    val detail = if (label.isNotBlank()) "Connected ($label)" else "Connected • Key verified"
                    ProviderDiagnostics(
                        status = ConnectionStatus.CONNECTED,
                        message = detail,
                        latencyMs = latency,
                        lastCheckedAt = System.currentTimeMillis()
                    )
                } else {
                    ProviderDiagnostics(
                        status = ConnectionStatus.FAILED,
                        message = friendlyHttpError("OpenRouter", res.code, body, clean),
                        latencyMs = latency,
                        lastCheckedAt = System.currentTimeMillis()
                    )
                }
            }
        } catch (e: Exception) {
            ProviderDiagnostics(
                status = ConnectionStatus.FAILED,
                message = "Network error: ${sanitizeError(e.localizedMessage, clean)}",
                lastCheckedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun transcribeWithGroqWhisper(
        audioFile: File,
        apiKey: String,
        model: String,
        fallbackModels: List<String> = FreeAiModels.groqWhisperModels
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(audioFile.exists()) { "Audio file not found on device." }
            require(audioFile.length() > 0L) { "Audio file is empty (0 bytes)." }
            require(audioFile.length() <= 24L * 1024L * 1024L) {
                "File exceeds Groq's 24 MB free upload limit. Trim or compress to M4A first."
            }
            val mime = when (audioFile.extension.lowercase()) {
                "wav" -> "audio/wav"
                "m4a", "mp4" -> "audio/mp4"
                "aac" -> "audio/aac"
                "mp3", "mpga", "mpeg" -> "audio/mpeg"
                "ogg", "opus" -> "audio/ogg"
                "flac" -> "audio/flac"
                "webm" -> "audio/webm"
                else -> "application/octet-stream"
            }.toMediaType()

            val candidateModels = (listOf(model) + fallbackModels + FreeAiModels.groqWhisperModels)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            var lastError: Exception? = null
            for (candidate in candidateModels) {
                for (format in listOf("verbose_json", "json")) {
                    val multipart = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("file", audioFile.name, audioFile.asRequestBody(mime))
                        .addFormDataPart("model", candidate)
                        .addFormDataPart("response_format", format)
                        .build()

                    val req = Request.Builder()
                        .url("$GROQ_BASE/audio/transcriptions")
                        .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                        .post(multipart)
                        .build()

                    val outcome = try {
                        httpClient.newCall(req).execute().use { res ->
                            val body = res.body?.string().orEmpty()
                            if (!res.isSuccessful) {
                                val msg = friendlyHttpError("Groq Whisper", res.code, body, apiKey)
                                lastError = IllegalStateException(msg)
                                if (res.code == 401 || res.code == 403 || res.code == 413) {
                                    throw lastError!!
                                }
                                if (res.code == 404 || body.contains("decommissioned", ignoreCase = true) || body.contains("model_not_found", ignoreCase = true)) {
                                    return@use "NEXT_MODEL"
                                }
                                // Retry with json format if verbose_json isn't accepted
                                return@use "NEXT_FORMAT"
                            }
                            val text = parseWhisperResponse(body)
                            if (text.isNotBlank()) return@runCatching text
                            if (format == "verbose_json") "NEXT_FORMAT" else {
                                lastError = IllegalStateException("Transcription returned empty text (recording may be silent).")
                                "NEXT_MODEL"
                            }
                        }
                    } catch (e: IllegalStateException) {
                        if (e.message?.contains("401") == true || e.message?.contains("403") == true || e.message?.contains("413") == true) {
                            throw e
                        }
                        lastError = e
                        "NEXT_MODEL"
                    } catch (e: Exception) {
                        lastError = e
                        "NEXT_MODEL"
                    }

                    if (outcome == "NEXT_MODEL") break
                }
            }
            throw (lastError ?: IllegalStateException("Groq Whisper transcription failed."))
        }
    }

    private fun parseWhisperResponse(body: String): String {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return body.trim()
        val segments = json.optJSONArray("segments")
        if (segments != null && segments.length() > 0) {
            val formatted = buildString {
                for (i in 0 until segments.length()) {
                    val seg = segments.getJSONObject(i)
                    val sec = seg.optDouble("start", 0.0).toLong()
                    val mm = sec / 60L
                    val ss = sec % 60L
                    val text = seg.optString("text").trim()
                    if (text.isNotEmpty()) {
                        appendLine(String.format("[%02d:%02d] %s", mm, ss, text))
                    }
                }
            }.trim()
            if (formatted.isNotEmpty()) return formatted
        }
        return json.optString("text").trim()
    }

    suspend fun analyzeTranscriptWithLlm(
        isGroq: Boolean,
        apiKey: String,
        model: String,
        title: String,
        transcriptText: String,
        fallbackModels: List<String> = emptyList()
    ): Result<StructuredNotes> = withContext(Dispatchers.IO) {
        val prompt = """
            Analyze this audio recording transcript titled "$title".
            Return ONLY valid JSON with these exact keys:
            {
              "summary": "2-4 sentence concise summary",
              "keyPoints": ["point 1", "point 2", "point 3"],
              "actionItems": ["action 1", "action 2"],
              "speakerLabels": "e.g. Single speaker or Speaker 1, Speaker 2"
            }

            Transcript:
            ${transcriptText.take(14000)}
        """.trimIndent()

        executeChatCompletionWithFallback(
            isGroq = isGroq,
            apiKey = apiKey,
            primaryModel = model,
            fallbackModels = fallbackModels,
            systemPrompt = "You are a precise voice-note assistant. Output valid raw JSON only without extra commentary.",
            userPrompt = prompt,
            temperature = 0.2
        ).map { res ->
            parseStructuredNotes(res.text, res.usedModel)
        }
    }

    suspend fun generateTemplateNoteWithLlm(
        isGroq: Boolean,
        apiKey: String,
        model: String,
        title: String,
        transcriptText: String,
        template: NoteTemplate,
        fallbackModels: List<String> = emptyList()
    ): Result<LlmTextResult> = withContext(Dispatchers.IO) {
        val prompt = """
            You are transforming the audio recording transcript titled "$title" into "${template.displayName}".

            Instructions:
            ${template.promptInstruction}

            Stay strictly faithful to facts stated in the transcript. Do not invent names, dates, or numbers not present in the transcript. Use clean plain text with blank lines between sections (no markdown symbols like # or **).

            Transcript:
            ${transcriptText.take(14000)}
        """.trimIndent()

        executeChatCompletionWithFallback(
            isGroq = isGroq,
            apiKey = apiKey,
            primaryModel = model,
            fallbackModels = fallbackModels,
            systemPrompt = "You are an expert voice-note editor. Follow the requested template structure strictly using clean plain text.",
            userPrompt = prompt,
            temperature = 0.3
        )
    }

    private fun executeChatCompletionWithFallback(
        isGroq: Boolean,
        apiKey: String,
        primaryModel: String,
        fallbackModels: List<String>,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double
    ): Result<LlmTextResult> = runCatching {
        val url = if (isGroq) "$GROQ_BASE/chat/completions" else "$OPENROUTER_BASE/chat/completions"
        val providerLabel = if (isGroq) "Groq" else "OpenRouter"
        val defaults = if (isGroq) FreeAiModels.groqChatModels else FreeAiModels.openRouterFreeModels
        val candidates = (listOf(primaryModel) + fallbackModels + defaults)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .filterNot { isGroq && it in FreeAiModels.deprecatedGroqModels }
            .distinct()

        var lastError: Exception? = null
        for (candidate in candidates) {
            val payload = JSONObject().apply {
                put("model", candidate)
                put("temperature", temperature)
                put("max_tokens", 2048)
                put(
                    "messages",
                    JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "system")
                            put("content", systemPrompt)
                        })
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", userPrompt)
                        })
                    }
                )
            }

            val builder = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA))

            if (!isGroq) {
                builder.addHeader("HTTP-Referer", "https://voxpro.local")
                builder.addHeader("X-Title", "VoxPro Voice Recorder")
            }

            try {
                httpClient.newCall(builder.build()).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        val msg = friendlyHttpError(providerLabel, res.code, body, apiKey)
                        val err = IllegalStateException(msg)
                        lastError = err
                        // Immediately fail on auth issues — trying another model won't fix a bad API key
                        if (res.code == 401 || res.code == 403) throw err
                        // Otherwise (404 decommissioned/not found, 400 unsupported, 429/503), try next model
                        return@use
                    }
                    val text = extractChatContent(body)
                    if (text.isNotBlank()) {
                        return@runCatching LlmTextResult(text = text, usedModel = candidate)
                    } else {
                        lastError = IllegalStateException("$providerLabel model $candidate returned an empty response.")
                    }
                }
            } catch (e: IllegalStateException) {
                if (e.message?.contains("401") == true || e.message?.contains("403") == true) throw e
                lastError = e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw (lastError ?: IllegalStateException("$providerLabel failed to generate notes."))
    }

    private fun extractChatContent(body: String): String {
        val message = runCatching {
            JSONObject(body)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
        }.getOrNull() ?: return ""

        val rawContent = if (message.isNull("content")) "" else message.optString("content")
        val cleaned = stripThinkingTags(rawContent).trim()
        if (cleaned.isNotEmpty()) return cleaned

        // Fallback if a reasoning model placed output in reasoning/reasoning_content
        val reasoning = message.optString("reasoning_content")
            .ifBlank { message.optString("reasoning") }
            .trim()
        return stripThinkingTags(reasoning).trim()
    }

    private fun stripThinkingTags(input: String): String {
        return input.replace(Regex("(?is)<think>.*?</think>"), "").trim()
    }

    private fun parseStructuredNotes(raw: String, usedModel: String): StructuredNotes {
        val cleaned = stripThinkingTags(raw)
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val jsonStr = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned

        return runCatching {
            val obj = JSONObject(jsonStr)
            val kp = obj.optJSONArray("keyPoints")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
            }.orEmpty()
            val ai = obj.optJSONArray("actionItems")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
            }.orEmpty()
            StructuredNotes(
                summary = obj.optString("summary", cleaned.take(400)),
                keyPoints = kp,
                actionItems = ai,
                speakerLabels = obj.optString("speakerLabels", "Detected from transcript"),
                usedModel = usedModel
            )
        }.getOrElse {
            StructuredNotes(
                summary = cleaned.take(600),
                keyPoints = emptyList(),
                actionItems = emptyList(),
                speakerLabels = "Auto",
                usedModel = usedModel
            )
        }
    }

    private fun friendlyHttpError(provider: String, code: Int, body: String, secret: String): String {
        val serverMsg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val safeMsg = sanitizeError(serverMsg, secret)
        return when (code) {
            401, 403 -> "$provider rejected this API key (HTTP $code)."
            404 -> if (safeMsg.isNotBlank()) "$provider model unavailable: $safeMsg" else "$provider model not found (HTTP 404)."
            429 -> "$provider rate limit reached (HTTP 429). Wait a moment and retry."
            else -> if (safeMsg.isNotBlank()) "$provider HTTP $code: $safeMsg" else "$provider error (HTTP $code)."
        }
    }

    private fun sanitizeError(message: String?, secret: String): String {
        val base = message.orEmpty().trim()
        if (base.isEmpty()) return "Check connection and try again."
        val redacted = if (secret.isNotBlank()) base.replace(secret, "[REDACTED]") else base
        return redacted.take(180)
    }
}

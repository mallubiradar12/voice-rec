package com.example.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM storage for user-entered third-party API keys.
 * Loads asynchronously on Dispatchers.IO so app cold launch is never blocked by Keystore IPC.
 */
class SecureAiConfigStore(context: Context) {
    private val tag = "SecureAiConfigStore"
    private val prefs = context.applicationContext.getSharedPreferences("voxpro_ai_config_enc", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedSecretKey: SecretKey? = null

    private val _config = MutableStateFlow(AiConfigSnapshot())
    val config: StateFlow<AiConfigSnapshot> = _config.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    init {
        scope.launch {
            val loaded = loadFromDisk()
            _config.update { current ->
                // Preserve any changes made by the user while disk load was racing
                if (current.groqApiKey.isNotBlank() || current.openRouterApiKey.isNotBlank()) current
                else loaded
            }
            _isLoaded.value = true
        }
    }

    suspend fun ensureLoaded(): AiConfigSnapshot {
        if (!_isLoaded.value) {
            isLoaded.first { it }
        }
        return _config.value
    }

    private fun loadFromDisk(): AiConfigSnapshot {
        val groqKey = decrypt(prefs.getString(KEY_GROQ_ENC, null))
        val orKey = decrypt(prefs.getString(KEY_OPENROUTER_ENC, null))
        val preferred = prefs.getString(KEY_PREFERRED, AiProviderType.AUTO.name)
            ?.let { runCatching { AiProviderType.valueOf(it) }.getOrNull() }
            ?: AiProviderType.AUTO
        val groqWhisper = prefs.getString(KEY_GROQ_WHISPER, FreeAiModels.groqWhisperModels.first())
            ?.takeIf { it.isNotBlank() }
            ?: FreeAiModels.groqWhisperModels.first()
        val rawGroqChat = prefs.getString(KEY_GROQ_CHAT, FreeAiModels.groqChatModels.first())
            ?.takeIf { it.isNotBlank() }
            ?: FreeAiModels.groqChatModels.first()
        val groqChat = if (rawGroqChat in FreeAiModels.deprecatedGroqModels) {
            FreeAiModels.groqChatModels.first().also {
                prefs.edit().putString(KEY_GROQ_CHAT, it).apply()
            }
        } else rawGroqChat

        val orModel = prefs.getString(KEY_OR_MODEL, FreeAiModels.openRouterFreeModels.first())
            ?.takeIf { it.isNotBlank() }
            ?: FreeAiModels.openRouterFreeModels.first()
        val autoConnect = prefs.getBoolean(KEY_AUTO_CONNECT, true)
        val askUpload = prefs.getBoolean(KEY_ASK_UPLOAD, true)

        return AiConfigSnapshot(
            groqApiKey = groqKey,
            openRouterApiKey = orKey,
            preferredProvider = preferred,
            groqWhisperModel = groqWhisper,
            groqChatModel = groqChat,
            openRouterModel = orModel,
            autoConnectOnLaunch = autoConnect,
            askBeforeAudioUpload = askUpload,
            groqDiagnostics = if (groqKey.isBlank()) {
                ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "No Groq key added")
            } else {
                ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "Key saved • Ready to connect")
            },
            openRouterDiagnostics = if (orKey.isBlank()) {
                ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "No OpenRouter key added")
            } else {
                ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "Key saved • Ready to connect")
            }
        )
    }

    fun saveGroqKey(rawKey: String) {
        val clean = rawKey.trim()
        _config.update {
            it.copy(
                groqApiKey = clean,
                groqDiagnostics = if (clean.isEmpty()) {
                    ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "No Groq key added")
                } else {
                    ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "Key saved • Ready to test")
                }
            )
        }
        scope.launch {
            if (clean.isEmpty()) {
                prefs.edit().remove(KEY_GROQ_ENC).apply()
            } else {
                val enc = encrypt(clean)
                if (enc != null) {
                    prefs.edit().putString(KEY_GROQ_ENC, enc).apply()
                } else {
                    Log.w(tag, "Skipped persisting Groq key because Keystore encryption failed.")
                }
            }
        }
    }

    fun saveOpenRouterKey(rawKey: String) {
        val clean = rawKey.trim()
        _config.update {
            it.copy(
                openRouterApiKey = clean,
                openRouterDiagnostics = if (clean.isEmpty()) {
                    ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "No OpenRouter key added")
                } else {
                    ProviderDiagnostics(ConnectionStatus.UNCONFIGURED, "Key saved • Ready to test")
                }
            )
        }
        scope.launch {
            if (clean.isEmpty()) {
                prefs.edit().remove(KEY_OPENROUTER_ENC).apply()
            } else {
                val enc = encrypt(clean)
                if (enc != null) {
                    prefs.edit().putString(KEY_OPENROUTER_ENC, enc).apply()
                } else {
                    Log.w(tag, "Skipped persisting OpenRouter key because Keystore encryption failed.")
                }
            }
        }
    }

    fun setPreferredProvider(provider: AiProviderType) {
        prefs.edit().putString(KEY_PREFERRED, provider.name).apply()
        _config.update { it.copy(preferredProvider = provider) }
    }

    fun setGroqWhisperModel(model: String) {
        prefs.edit().putString(KEY_GROQ_WHISPER, model).apply()
        _config.update { it.copy(groqWhisperModel = model) }
    }

    fun setGroqChatModel(model: String) {
        prefs.edit().putString(KEY_GROQ_CHAT, model).apply()
        _config.update { it.copy(groqChatModel = model) }
    }

    fun setOpenRouterModel(model: String) {
        prefs.edit().putString(KEY_OR_MODEL, model).apply()
        _config.update { it.copy(openRouterModel = model) }
    }

    fun setAutoConnectOnLaunch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CONNECT, enabled).apply()
        _config.update { it.copy(autoConnectOnLaunch = enabled) }
    }

    fun setAskBeforeAudioUpload(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ASK_UPLOAD, enabled).apply()
        _config.update { it.copy(askBeforeAudioUpload = enabled) }
    }

    fun updateDiscoveredGroqModels(chatModels: List<String>, whisperModels: List<String>) {
        _config.update { current ->
            val nextChat = if (chatModels.isNotEmpty() && current.groqChatModel !in chatModels) {
                chatModels.first().also { prefs.edit().putString(KEY_GROQ_CHAT, it).apply() }
            } else current.groqChatModel
            val nextWhisper = if (whisperModels.isNotEmpty() && current.groqWhisperModel !in whisperModels) {
                whisperModels.first().also { prefs.edit().putString(KEY_GROQ_WHISPER, it).apply() }
            } else current.groqWhisperModel
            current.copy(
                discoveredGroqChatModels = chatModels,
                discoveredGroqWhisperModels = whisperModels,
                groqChatModel = nextChat,
                groqWhisperModel = nextWhisper
            )
        }
    }

    fun updateGroqDiagnostics(diag: ProviderDiagnostics) {
        _config.update {
            val next = it.copy(groqDiagnostics = diag)
            next.copy(activeProviderLabel = next.activeSummaryLabel())
        }
    }

    fun updateOpenRouterDiagnostics(diag: ProviderDiagnostics) {
        _config.update {
            val next = it.copy(openRouterDiagnostics = diag)
            next.copy(activeProviderLabel = next.activeSummaryLabel())
        }
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        cachedSecretKey?.let { return it }
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) {
            cachedSecretKey = existing.secretKey
            return existing.secretKey
        }

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey().also { cachedSecretKey = it }
    }

    private fun encrypt(plainText: String): String? {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(tag, "Keystore encryption failed", e)
            null
        }
    }

    private fun decrypt(encoded: String?): String {
        if (encoded.isNullOrBlank()) return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return ""
            val iv = combined.copyOfRange(0, 12)
            val cipherBytes = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(tag, "Keystore decryption failed", e)
            ""
        }
    }

    companion object {
        private const val KEYSTORE_ALIAS = "voxpro_ai_api_keys_aes"
        private const val KEY_GROQ_ENC = "groq_key_enc"
        private const val KEY_OPENROUTER_ENC = "openrouter_key_enc"
        private const val KEY_PREFERRED = "preferred_provider"
        private const val KEY_GROQ_WHISPER = "groq_whisper_model"
        private const val KEY_GROQ_CHAT = "groq_chat_model"
        private const val KEY_OR_MODEL = "openrouter_model"
        private const val KEY_AUTO_CONNECT = "auto_connect"
        private const val KEY_ASK_UPLOAD = "ask_upload"
    }
}

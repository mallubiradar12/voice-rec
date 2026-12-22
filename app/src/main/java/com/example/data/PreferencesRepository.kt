package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.voxProDataStore: DataStore<Preferences> by preferencesDataStore(name = "voxpro_settings")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val AUDIO_FORMAT = stringPreferencesKey("audio_format")
        val SAMPLE_RATE = intPreferencesKey("sample_rate")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val STEREO_ENABLED = booleanPreferencesKey("stereo_enabled")
        val PREFERRED_MIC_ID = intPreferencesKey("preferred_mic_id")
        val PREFERRED_MIC_NAME = stringPreferencesKey("preferred_mic_name")
        val THEME_OPTION = stringPreferencesKey("theme_option")
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val BACKGROUND_RECORDING = booleanPreferencesKey("background_recording")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
    }

    val settingsFlow: Flow<AppSettings> = context.voxProDataStore.data.map { prefs ->
        AppSettings(
            audioFormat = prefs[Keys.AUDIO_FORMAT]?.let { runCatching { AudioFormat.valueOf(it) }.getOrNull() }
                ?: AudioFormat.M4A,
            sampleRate = prefs[Keys.SAMPLE_RATE] ?: 44100,
            audioQuality = prefs[Keys.AUDIO_QUALITY]?.let { runCatching { AudioQuality.valueOf(it) }.getOrNull() }
                ?: AudioQuality.HIGH,
            stereoEnabled = prefs[Keys.STEREO_ENABLED] ?: false,
            preferredMicDeviceId = prefs[Keys.PREFERRED_MIC_ID] ?: -1,
            preferredMicName = prefs[Keys.PREFERRED_MIC_NAME] ?: "System Default",
            themeOption = prefs[Keys.THEME_OPTION]?.let { runCatching { ThemeOption.valueOf(it) }.getOrNull() }
                ?: ThemeOption.DARK,
            defaultMode = prefs[Keys.DEFAULT_MODE]?.let { runCatching { RecordingMode.valueOf(it) }.getOrNull() }
                ?: RecordingMode.STANDARD,
            backgroundRecordingEnabled = prefs[Keys.BACKGROUND_RECORDING] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            appLockPinHash = prefs[Keys.APP_LOCK_PIN_HASH] ?: ""
        )
    }

    suspend fun setAudioFormat(format: AudioFormat) {
        context.voxProDataStore.edit { it[Keys.AUDIO_FORMAT] = format.name }
    }

    suspend fun setSampleRate(rate: Int) {
        context.voxProDataStore.edit { it[Keys.SAMPLE_RATE] = rate }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.voxProDataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setStereoEnabled(enabled: Boolean) {
        context.voxProDataStore.edit { it[Keys.STEREO_ENABLED] = enabled }
    }

    suspend fun setPreferredMic(deviceId: Int, deviceName: String) {
        context.voxProDataStore.edit {
            it[Keys.PREFERRED_MIC_ID] = deviceId
            it[Keys.PREFERRED_MIC_NAME] = deviceName
        }
    }

    suspend fun setThemeOption(theme: ThemeOption) {
        context.voxProDataStore.edit { it[Keys.THEME_OPTION] = theme.name }
    }

    suspend fun setDefaultMode(mode: RecordingMode) {
        context.voxProDataStore.edit { it[Keys.DEFAULT_MODE] = mode.name }
    }

    suspend fun setBackgroundRecording(enabled: Boolean) {
        context.voxProDataStore.edit { it[Keys.BACKGROUND_RECORDING] = enabled }
    }

    suspend fun enableAppLock(pin: String) {
        val hash = hashPin(pin)
        context.voxProDataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = true
            it[Keys.APP_LOCK_PIN_HASH] = hash
        }
    }

    suspend fun disableAppLock() {
        context.voxProDataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = false
            it[Keys.APP_LOCK_PIN_HASH] = ""
        }
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        return storedHash.isNotEmpty() && hashPin(pin) == storedHash
    }

    private fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val salted = "voxpro_local_salt_v1:$pin".toByteArray(Charsets.UTF_8)
        return digest.digest(salted).joinToString("") { "%02x".format(it) }
    }
}

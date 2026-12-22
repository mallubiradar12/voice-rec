package com.example.data

import android.media.MediaRecorder

enum class AudioFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val isLossless: Boolean,
    val description: String,
    val canRecord: Boolean = true
) {
    WAV(
        displayName = "WAV (PCM)",
        extension = "wav",
        mimeType = "audio/wav",
        isLossless = true,
        description = "Uncompressed 16-bit PCM. Best for editing and studio DSP."
    ),
    M4A(
        displayName = "M4A (AAC)",
        extension = "m4a",
        mimeType = "audio/mp4",
        isLossless = false,
        description = "Compact MPEG-4 AAC container with wide device compatibility."
    ),
    AAC(
        displayName = "AAC (ADTS)",
        extension = "aac",
        mimeType = "audio/aac",
        isLossless = false,
        description = "Lightweight raw AAC stream for long recordings and low storage."
    ),
    MP3(
        displayName = "MP3",
        extension = "mp3",
        mimeType = "audio/mpeg",
        isLossless = false,
        description = "Imported MPEG audio file.",
        canRecord = false
    ),
    OGG(
        displayName = "OGG",
        extension = "ogg",
        mimeType = "audio/ogg",
        isLossless = false,
        description = "Imported Ogg audio file.",
        canRecord = false
    ),
    FLAC(
        displayName = "FLAC",
        extension = "flac",
        mimeType = "audio/flac",
        isLossless = true,
        description = "Imported lossless FLAC audio file.",
        canRecord = false
    );

    companion object {
        fun recordableEntries(): List<AudioFormat> = entries.filter { it.canRecord }

        fun fromExtensionOrMime(extension: String, mimeType: String?): AudioFormat = when {
            extension.equals("wav", true) || mimeType?.contains("wav", true) == true -> WAV
            extension.equals("mp3", true) || mimeType?.contains("mpeg", true) == true -> MP3
            extension.equals("ogg", true) || mimeType?.contains("ogg", true) == true -> OGG
            extension.equals("flac", true) || mimeType?.contains("flac", true) == true -> FLAC
            extension.equals("aac", true) || mimeType?.contains("aac", true) == true -> AAC
            else -> M4A
        }
    }
}

enum class AudioQuality(
    val displayName: String,
    val bitrateBps: Int,
    val subtitle: String
) {
    STANDARD("Standard", 96_000, "96 kbps • Small files"),
    HIGH("High", 128_000, "128 kbps • Crisp voice"),
    STUDIO("Studio", 192_000, "192 kbps • Full detail"),
    MASTER("Master", 256_000, "256 kbps • Music & lossless")
}

enum class RecordingMode(
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val recommendedFormat: AudioFormat,
    val recommendedSampleRate: Int,
    val recommendedChannels: Int,
    val recommendedQuality: AudioQuality,
    val preferUnprocessedSource: Boolean,
    val enableNoiseSuppressionHint: Boolean,
    val enableAgcHint: Boolean
) {
    STANDARD(
        displayName = "Standard Voice",
        shortName = "Standard",
        subtitle = "Balanced everyday clarity for memos, calls & quick ideas.",
        recommendedFormat = AudioFormat.M4A,
        recommendedSampleRate = 44100,
        recommendedChannels = 1,
        recommendedQuality = AudioQuality.HIGH,
        preferUnprocessedSource = false,
        enableNoiseSuppressionHint = true,
        enableAgcHint = true
    ),
    MEETING(
        displayName = "Meeting",
        shortName = "Meetings",
        subtitle = "Wide pickup tuned for multi-speaker conference rooms.",
        recommendedFormat = AudioFormat.M4A,
        recommendedSampleRate = 16000,
        recommendedChannels = 1,
        recommendedQuality = AudioQuality.STANDARD,
        preferUnprocessedSource = false,
        enableNoiseSuppressionHint = true,
        enableAgcHint = true
    ),
    INTERVIEW(
        displayName = "Interview",
        shortName = "Interviews",
        subtitle = "Lossless 44.1 kHz capture ideal for two-person dialogue & editing.",
        recommendedFormat = AudioFormat.WAV,
        recommendedSampleRate = 44100,
        recommendedChannels = 2,
        recommendedQuality = AudioQuality.STUDIO,
        preferUnprocessedSource = false,
        enableNoiseSuppressionHint = false,
        enableAgcHint = true
    ),
    LECTURE(
        displayName = "Lecture",
        shortName = "Lectures",
        subtitle = "Long-duration storage-friendly profile with speech focus.",
        recommendedFormat = AudioFormat.AAC,
        recommendedSampleRate = 16000,
        recommendedChannels = 1,
        recommendedQuality = AudioQuality.STANDARD,
        preferUnprocessedSource = false,
        enableNoiseSuppressionHint = true,
        enableAgcHint = true
    ),
    MUSIC(
        displayName = "Music",
        shortName = "Music",
        subtitle = "Unprocessed 48 kHz lossless PCM stereo with zero aggressive DSP.",
        recommendedFormat = AudioFormat.WAV,
        recommendedSampleRate = 48000,
        recommendedChannels = 2,
        recommendedQuality = AudioQuality.MASTER,
        preferUnprocessedSource = true,
        enableNoiseSuppressionHint = false,
        enableAgcHint = false
    ),
    VOICE_NOTE(
        displayName = "Voice Note",
        shortName = "Notes",
        subtitle = "Fast-start personal note capture ready for quick playback.",
        recommendedFormat = AudioFormat.M4A,
        recommendedSampleRate = 44100,
        recommendedChannels = 1,
        recommendedQuality = AudioQuality.HIGH,
        preferUnprocessedSource = false,
        enableNoiseSuppressionHint = true,
        enableAgcHint = false
    );

    fun audioSource(): Int =
        if (preferUnprocessedSource) MediaRecorder.AudioSource.MIC
        else MediaRecorder.AudioSource.MIC
}

enum class ThemeOption(val displayName: String) {
    DARK("Obsidian Dark"),
    LIGHT("Daylight Light"),
    SYSTEM("System Default")
}

enum class SortOption(val displayName: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    LONGEST("Longest duration"),
    LARGEST("Largest file"),
    NAME("Title A–Z")
}

enum class RecordingFilter(val displayName: String) {
    ALL("All"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    MEETINGS("Meetings"),
    LECTURES("Lectures"),
    MUSIC("Music"),
    NOTES("Voice Notes"),
    TRASH("Trash")
}

enum class EnhancementPreset(
    val displayName: String,
    val subtitle: String,
    val settings: EnhancementSettings
) {
    NATURAL_VOICE(
        displayName = "Natural Voice",
        subtitle = "Gentle low-cut & soft leveling preserving original warmth.",
        settings = EnhancementSettings(
            highPassEnabled = true,
            highPassHz = 70f,
            noiseReductionAmount = 0.2f,
            voiceEnhancement = 0.2f,
            bassGainDb = 1.0f,
            trebleGainDb = 0.5f,
            compressorEnabled = true,
            compressorAmount = 0.25f,
            normalizeEnabled = true,
            limiterEnabled = true,
            fadeInMs = 0,
            fadeOutMs = 0
        )
    ),
    CLEAR_SPEECH(
        displayName = "Clear Speech",
        subtitle = "Crisp intelligibility with moderate noise floor attenuation.",
        settings = EnhancementSettings(
            highPassEnabled = true,
            highPassHz = 100f,
            noiseReductionAmount = 0.45f,
            voiceEnhancement = 0.55f,
            bassGainDb = -1.5f,
            trebleGainDb = 2.5f,
            compressorEnabled = true,
            compressorAmount = 0.5f,
            normalizeEnabled = true,
            limiterEnabled = true,
            fadeInMs = 80,
            fadeOutMs = 150
        )
    ),
    STUDIO_VOICE(
        displayName = "Studio Voice",
        subtitle = "Punchy broadcast EQ, controlled dynamics & true peak ceiling.",
        settings = EnhancementSettings(
            highPassEnabled = true,
            highPassHz = 85f,
            noiseReductionAmount = 0.55f,
            voiceEnhancement = 0.7f,
            bassGainDb = 2.5f,
            trebleGainDb = 3.0f,
            compressorEnabled = true,
            compressorAmount = 0.68f,
            normalizeEnabled = true,
            limiterEnabled = true,
            fadeInMs = 120,
            fadeOutMs = 250
        )
    )
}

data class EnhancementSettings(
    val highPassEnabled: Boolean = true,
    val highPassHz: Float = 80f,
    val noiseReductionAmount: Float = 0.35f,
    val voiceEnhancement: Float = 0.4f,
    val bassGainDb: Float = 0f,
    val trebleGainDb: Float = 0f,
    val eqLowMidDb: Float = 0f,
    val eqMidDb: Float = 0f,
    val eqPresenceDb: Float = 0f,
    val compressorEnabled: Boolean = true,
    val compressorAmount: Float = 0.4f,
    val normalizeEnabled: Boolean = true,
    val limiterEnabled: Boolean = true,
    val fadeInMs: Int = 0,
    val fadeOutMs: Int = 0
)

data class AppSettings(
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val sampleRate: Int = 44100,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val stereoEnabled: Boolean = false,
    val preferredMicDeviceId: Int = -1,
    val preferredMicName: String = "System Default",
    val themeOption: ThemeOption = ThemeOption.DARK,
    val defaultMode: RecordingMode = RecordingMode.STANDARD,
    val backgroundRecordingEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val appLockPinHash: String = "",
    val autoDeleteTrashDays: Int = 30
)

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

fun formatDurationPrecise(durationMs: Long): String {
    val clamped = durationMs.coerceAtLeast(0L)
    val hours = clamped / 3_600_000L
    val minutes = (clamped % 3_600_000L) / 60_000L
    val seconds = (clamped % 60_000L) / 1000L
    val tenths = (clamped % 1000L) / 100L
    return if (hours > 0) {
        String.format("%02d:%02d:%02d.%d", hours, minutes, seconds, tenths)
    } else {
        String.format("%02d:%02d.%d", minutes, seconds, tenths)
    }
}

fun formatFileSize(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.2f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        kb >= 1.0 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun decodePeaks(csv: String): List<Float> {
    if (csv.isBlank()) return emptyList()
    return csv.split(',').mapNotNull { it.toFloatOrNull()?.coerceIn(0.02f, 1f) }
}

fun encodePeaks(peaks: List<Float>): String =
    peaks.joinToString(",") { String.format(java.util.Locale.US, "%.3f", it.coerceIn(0f, 1f)) }

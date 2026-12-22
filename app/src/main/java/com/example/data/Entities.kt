package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val filePath: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val format: String = AudioFormat.M4A.name,
    val sampleRate: Int = 44100,
    val channels: Int = 1,
    val bitrateOrBitDepth: String = "128 kbps",
    val mode: String = RecordingMode.STANDARD.name,
    val isFavorite: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val waveformPeaksCsv: String = "",
    val parentRecordingId: Long? = null,
    val isEnhancedCopy: Boolean = false,
    val transcriptId: Long? = null
) {
    val audioFormat: AudioFormat
        get() = runCatching { AudioFormat.valueOf(format) }.getOrDefault(AudioFormat.M4A)

    val recordingMode: RecordingMode
        get() = runCatching { RecordingMode.valueOf(mode) }.getOrDefault(RecordingMode.STANDARD)
}

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = RecordingEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("recordingId")]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val recordingId: Long,
    val label: String,
    val positionMs: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "transcripts",
    foreignKeys = [
        ForeignKey(
            entity = RecordingEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["recordingId"], unique = true)]
)
data class TranscriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val recordingId: Long,
    val fullText: String,
    val summary: String,
    val keyPointsCsv: String,
    val actionItemsCsv: String,
    val speakerLabels: String,
    val providerLabel: String,
    val isPlaceholder: Boolean,
    val createdAt: Long = System.currentTimeMillis()
) {
    val keyPoints: List<String>
        get() = keyPointsCsv.split("\n").map { it.trim() }.filter { it.isNotBlank() }

    val actionItems: List<String>
        get() = actionItemsCsv.split("\n").map { it.trim() }.filter { it.isNotBlank() }
}

@Entity(
    tableName = "note_templates",
    foreignKeys = [
        ForeignKey(
            entity = RecordingEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["recordingId", "templateId"], unique = true)]
)
data class NoteTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val recordingId: Long,
    val templateId: String,
    val content: String,
    val providerLabel: String,
    val isPlaceholder: Boolean,
    val updatedAt: Long = System.currentTimeMillis()
)


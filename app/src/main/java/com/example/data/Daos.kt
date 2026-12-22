package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeActiveRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun observeDeletedRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    fun observeRecordingById(id: Long): Flow<RecordingEntity?>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    suspend fun getRecordingById(id: Long): RecordingEntity?

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM recordings WHERE isDeleted = 0")
    fun observeTotalDurationMs(): Flow<Long>

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM recordings")
    fun observeTotalStorageBytes(): Flow<Long>

    @Query("SELECT COUNT(*) FROM recordings WHERE isDeleted = 0")
    fun observeActiveCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recording: RecordingEntity): Long

    @Update
    suspend fun update(recording: RecordingEntity)

    @Query("UPDATE recordings SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("UPDATE recordings SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE recordings SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE recordings SET isDeleted = 0, deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: Long)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun hardDelete(id: Long)

    @Query("UPDATE recordings SET transcriptId = :transcriptId WHERE id = :recordingId")
    suspend fun linkTranscript(recordingId: Long, transcriptId: Long)

    @Query("UPDATE recordings SET waveformPeaksCsv = :peaksCsv WHERE id = :recordingId")
    suspend fun updateWaveformPeaks(recordingId: Long, peaksCsv: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE recordingId = :recordingId ORDER BY positionMs ASC")
    fun observeForRecording(recordingId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(bookmarks: List<BookmarkEntity>)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TranscriptDao {
    @Query("SELECT * FROM transcripts WHERE recordingId = :recordingId LIMIT 1")
    fun observeForRecording(recordingId: Long): Flow<TranscriptEntity?>

    @Query("SELECT * FROM transcripts WHERE recordingId = :recordingId LIMIT 1")
    suspend fun getForRecording(recordingId: Long): TranscriptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transcript: TranscriptEntity): Long

    @Query("DELETE FROM transcripts WHERE recordingId = :recordingId")
    suspend fun deleteForRecording(recordingId: Long)
}

@Dao
interface NoteTemplateDao {
    @Query("SELECT * FROM note_templates WHERE recordingId = :recordingId ORDER BY updatedAt DESC")
    fun observeForRecording(recordingId: Long): Flow<List<NoteTemplateEntity>>

    @Query("SELECT * FROM note_templates WHERE recordingId = :recordingId ORDER BY updatedAt DESC")
    suspend fun getAllForRecording(recordingId: Long): List<NoteTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteTemplateEntity): Long

    @Query("DELETE FROM note_templates WHERE recordingId = :recordingId AND templateId = :templateId")
    suspend fun deleteForTemplate(recordingId: Long, templateId: String)
}


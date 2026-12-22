package com.example.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.audio.AudioDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordingRepository(
    private val context: Context,
    private val recordingDao: RecordingDao,
    private val bookmarkDao: BookmarkDao,
    private val transcriptDao: TranscriptDao,
    private val noteTemplateDao: NoteTemplateDao
) {
    val activeRecordings: Flow<List<RecordingEntity>> = recordingDao.observeActiveRecordings()
    val deletedRecordings: Flow<List<RecordingEntity>> = recordingDao.observeDeletedRecordings()
    val totalDurationMs: Flow<Long> = recordingDao.observeTotalDurationMs()
    val totalStorageBytes: Flow<Long> = recordingDao.observeTotalStorageBytes()
    val activeCount: Flow<Int> = recordingDao.observeActiveCount()

    fun recordingsDir(): File {
        val dir = File(context.filesDir, "recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportsDir(): File {
        val dir = File(context.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createOutputFile(prefix: String, format: AudioFormat): File {
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "VoxPro" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(recordingsDir(), "${safePrefix}_${stamp}.${format.extension}")
    }

    fun observeRecording(id: Long): Flow<RecordingEntity?> = recordingDao.observeRecordingById(id)

    suspend fun getRecording(id: Long): RecordingEntity? = recordingDao.getRecordingById(id)

    fun observeBookmarks(recordingId: Long): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeForRecording(recordingId)

    fun observeTranscript(recordingId: Long): Flow<TranscriptEntity?> =
        transcriptDao.observeForRecording(recordingId)

    suspend fun getTranscript(recordingId: Long): TranscriptEntity? =
        transcriptDao.getForRecording(recordingId)

    suspend fun saveNewRecording(
        recording: RecordingEntity,
        bookmarks: List<Pair<String, Long>> = emptyList()
    ): Long {
        val id = recordingDao.insert(recording)
        if (bookmarks.isNotEmpty()) {
            bookmarkDao.insertAll(
                bookmarks.map { (label, pos) ->
                    BookmarkEntity(recordingId = id, label = label, positionMs = pos)
                }
            )
        }
        return id
    }

    suspend fun addBookmark(recordingId: Long, label: String, positionMs: Long): Long {
        return bookmarkDao.insert(
            BookmarkEntity(
                recordingId = recordingId,
                label = label.ifBlank { "Marker ${formatDuration(positionMs)}" },
                positionMs = positionMs
            )
        )
    }

    suspend fun deleteBookmark(bookmarkId: Long) = bookmarkDao.deleteById(bookmarkId)

    suspend fun saveTranscript(transcript: TranscriptEntity): Long {
        val id = transcriptDao.upsert(transcript)
        recordingDao.linkTranscript(transcript.recordingId, id)
        return id
    }

    fun observeTemplateNotes(recordingId: Long): Flow<List<NoteTemplateEntity>> =
        noteTemplateDao.observeForRecording(recordingId)

    suspend fun getTemplateNotes(recordingId: Long): List<NoteTemplateEntity> =
        noteTemplateDao.getAllForRecording(recordingId)

    suspend fun saveTemplateNote(note: NoteTemplateEntity): Long =
        noteTemplateDao.upsert(note)

    suspend fun deleteTemplateNote(recordingId: Long, templateId: String) =
        noteTemplateDao.deleteForTemplate(recordingId, templateId)

    suspend fun rename(id: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotEmpty()) recordingDao.rename(id, clean)
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = recordingDao.setFavorite(id, favorite)

    suspend fun softDelete(id: Long) = recordingDao.softDelete(id)

    suspend fun restore(id: Long) = recordingDao.restore(id)

    suspend fun permanentlyDelete(recording: RecordingEntity) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(recording.filePath)
            if (file.exists()) file.delete()
        }
        recordingDao.hardDelete(recording.id)
    }

    suspend fun updateWaveformPeaks(recordingId: Long, peaks: List<Float>) {
        recordingDao.updateWaveformPeaks(recordingId, encodePeaks(peaks))
    }

    suspend fun importAudioFromUri(sourceUri: Uri): Result<RecordingEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(sourceUri)
                var rawName = "Imported Audio"
                resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) rawName = name
                        }
                    }
                }
                val ext = rawName.substringAfterLast('.', "").lowercase(Locale.US)
                val format = AudioFormat.fromExtensionOrMime(ext, mimeType)
                val baseTitle = rawName.substringBeforeLast('.').trim().ifBlank { "Imported Audio" }
                val destFile = createOutputFile(baseTitle, format)

                val input = resolver.openInputStream(sourceUri)
                    ?: error("Could not read selected audio file.")
                input.use { src ->
                    FileOutputStream(destFile).use { dst ->
                        src.copyTo(dst, bufferSize = 16 * 1024)
                    }
                }
                require(destFile.exists() && destFile.length() > 0L) {
                    "Selected audio file is empty."
                }

                var durationMs = 0L
                var sampleRate = 44100
                var bitrateLabel = "Imported"
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(destFile.absolutePath)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    sampleRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.toIntOrNull() ?: 44100
                    val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                        ?.toIntOrNull()
                    if (bitrateBps != null && bitrateBps > 0) {
                        bitrateLabel = "${bitrateBps / 1000} kbps"
                    }
                } catch (_: Exception) {
                    // Leave safe defaults if container omits metadata
                } finally {
                    runCatching { retriever.release() }
                }

                val peaks = if (format == AudioFormat.WAV) {
                    runCatching { AudioDecoder.extractWavPeaks(destFile, 72) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }

                val entity = RecordingEntity(
                    title = baseTitle.take(64),
                    filePath = destFile.absolutePath,
                    durationMs = durationMs.coerceAtLeast(0L),
                    fileSizeBytes = destFile.length(),
                    format = format.name,
                    sampleRate = sampleRate,
                    channels = 1,
                    bitrateOrBitDepth = bitrateLabel,
                    mode = RecordingMode.STANDARD.name,
                    waveformPeaksCsv = encodePeaks(peaks)
                )
                val newId = recordingDao.insert(entity)
                entity.copy(id = newId)
            }
        }

    suspend fun exportToUri(recording: RecordingEntity, destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = File(recording.filePath)
                require(source.exists()) { "Audio file not found on device." }
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    FileInputStream(source).use { input ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                } ?: error("Could not open export destination.")
                Unit
            }
        }

    fun buildShareIntent(recording: RecordingEntity): Intent? {
        val file = File(recording.filePath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = recording.audioFormat.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, recording.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildFileShareIntent(file: File, mimeType: String, title: String): Intent? {
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

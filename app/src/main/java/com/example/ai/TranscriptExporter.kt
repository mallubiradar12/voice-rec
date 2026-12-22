package com.example.ai

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.RecordingEntity
import com.example.data.TranscriptEntity
import com.example.data.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TranscriptExporter {

    fun formatAsText(recording: RecordingEntity, transcript: TranscriptEntity): String {
        val dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            .format(Date(recording.createdAt))
        val lines = mutableListOf(
            "VoxPro Export: ${recording.title}",
            "Recorded: $dateText | Duration: ${formatDuration(recording.durationMs)}",
            "Audio: ${recording.audioFormat.displayName}, ${recording.sampleRate / 1000} kHz, ${recording.channels} ch",
            "Source: ${transcript.providerLabel}"
        )
        if (transcript.isPlaceholder) {
            lines.add("Note: Sample output (No Groq or OpenRouter API key configured).")
        }
        lines.add("")
        if (transcript.summary.isNotBlank()) {
            lines.add("Summary:")
            lines.add(transcript.summary)
            lines.add("")
        }
        if (transcript.keyPoints.isNotEmpty()) {
            lines.add("Key Points:")
            transcript.keyPoints.forEach { lines.add("- $it") }
            lines.add("")
        }
        if (transcript.actionItems.isNotEmpty()) {
            lines.add("Action Items:")
            transcript.actionItems.forEach { lines.add("[ ] $it") }
            lines.add("")
        }
        lines.add("Transcript:")
        lines.add(transcript.fullText)
        return lines.joinToString("\n")
    }

    suspend fun exportTxtToFile(
        dir: File,
        recording: RecordingEntity,
        transcript: TranscriptEntity
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "${safeSlug(recording.title)}.txt")
            file.writeText(formatAsText(recording, transcript))
            file
        }
    }

    suspend fun exportTxtToUri(
        context: Context,
        uri: Uri,
        recording: RecordingEntity,
        transcript: TranscriptEntity
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("Destination unavailable.")
            stream.use { it.write(formatAsText(recording, transcript).toByteArray(Charsets.UTF_8)) }
        }
    }

    suspend fun exportPdfToFile(
        dir: File,
        recording: RecordingEntity,
        transcript: TranscriptEntity
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "${safeSlug(recording.title)}.pdf")
            FileOutputStream(file).use { writePdf(it, recording, transcript) }
            file
        }
    }

    suspend fun exportPdfToUri(
        context: Context,
        uri: Uri,
        recording: RecordingEntity,
        transcript: TranscriptEntity
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("Destination unavailable.")
            stream.use { writePdf(it, recording, transcript) }
        }
    }

    fun formatTemplateNoteAsText(
        recording: RecordingEntity,
        templateName: String,
        content: String,
        providerLabel: String,
        isPlaceholder: Boolean
    ): String {
        val dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            .format(Date(recording.createdAt))
        return buildString {
            appendLine("VoxPro $templateName: ${recording.title}")
            appendLine("Recorded: $dateText | Duration: ${formatDuration(recording.durationMs)}")
            appendLine("Source: $providerLabel")
            if (isPlaceholder) {
                appendLine("Note: Sample output (No Groq or OpenRouter API key configured).")
            }
            appendLine()
            append(content.trim())
        }
    }

    suspend fun exportTemplateTxtToUri(
        context: Context,
        uri: Uri,
        recording: RecordingEntity,
        templateName: String,
        content: String,
        providerLabel: String,
        isPlaceholder: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = formatTemplateNoteAsText(recording, templateName, content, providerLabel, isPlaceholder)
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("Destination unavailable.")
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }

    suspend fun exportTemplatePdfToUri(
        context: Context,
        uri: Uri,
        recording: RecordingEntity,
        templateName: String,
        content: String,
        providerLabel: String,
        isPlaceholder: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = formatTemplateNoteAsText(recording, templateName, content, providerLabel, isPlaceholder)
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("Destination unavailable.")
            stream.use { writeTextPdf(it, text) }
        }
    }

    suspend fun exportTemplatePdfToFile(
        dir: File,
        recording: RecordingEntity,
        templateName: String,
        content: String,
        providerLabel: String,
        isPlaceholder: Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val text = formatTemplateNoteAsText(recording, templateName, content, providerLabel, isPlaceholder)
            val file = File(dir, "${safeSlug(recording.title)}_${safeSlug(templateName)}.pdf")
            FileOutputStream(file).use { writeTextPdf(it, text) }
            file
        }
    }

    private fun writePdf(
        output: OutputStream,
        recording: RecordingEntity,
        transcript: TranscriptEntity
    ) {
        writeTextPdf(output, formatAsText(recording, transcript))
    }

    private fun writeTextPdf(output: OutputStream, rawText: String) {
        val doc = PdfDocument()
        val width = 595
        val height = 842
        val margin = 44f
        val maxLineChars = 76
        var pageIndex = 1
        var currentPage = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageIndex).create())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 11f
        }
        var y = margin + 12f
        val allLines = wrapText(rawText, maxLineChars)
        for (line in allLines) {
            if (y > height - margin) {
                doc.finishPage(currentPage)
                pageIndex++
                currentPage = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageIndex).create())
                y = margin + 12f
            }
            currentPage.canvas.drawText(line, margin, y, paint)
            y += 16f
        }
        doc.finishPage(currentPage)
        doc.writeTo(output)
        doc.close()
    }

    private fun wrapText(raw: String, maxChars: Int): List<String> {
        val result = mutableListOf<String>()
        raw.split("\n").forEach { paragraph ->
            if (paragraph.length <= maxChars) {
                result.add(paragraph)
            } else {
                var remaining = paragraph
                while (remaining.length > maxChars) {
                    val splitAt = remaining.lastIndexOf(' ', maxChars).takeIf { it > 0 } ?: maxChars
                    result.add(remaining.substring(0, splitAt).trimEnd())
                    remaining = remaining.substring(splitAt).trimStart()
                }
                if (remaining.isNotEmpty()) result.add(remaining)
            }
        }
        return result
    }

    private fun safeSlug(title: String): String =
        title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(32)
            .ifBlank { "voxpro_transcript" }
}

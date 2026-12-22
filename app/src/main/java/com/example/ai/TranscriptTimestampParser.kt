package com.example.ai

import java.util.Locale

data class TranscriptSegment(
    val index: Int,
    val timestampMs: Long?,
    val timestampLabel: String?,
    val text: String,
    val rawLine: String
) {
    val hasTimestamp: Boolean get() = timestampMs != null && timestampLabel != null
}

object TranscriptTimestampParser {
    // Matches "[02:15] text", "[1:02:15] text", "[02:15.4] text", "02:15 - text", or "02:15 text"
    private val TIMESTAMP_REGEX = Regex(
        pattern = """^\s*\[?(\d{1,2}):([0-5]\d)(?::([0-5]\d))?(?:[.,]\d{1,3})?\]?\s*(?:[-–—:]\s*)?(.*)$"""
    )

    fun parse(rawTranscript: String): List<TranscriptSegment> {
        if (rawTranscript.isBlank()) return emptyList()
        return rawTranscript
            .lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                val match = TIMESTAMP_REGEX.matchEntire(trimmed)
                if (match != null) {
                    val g1 = match.groupValues[1].toLongOrNull() ?: 0L
                    val g2 = match.groupValues[2].toLongOrNull() ?: 0L
                    val g3 = match.groupValues[3].takeIf { it.isNotEmpty() }?.toLongOrNull()
                    val body = match.groupValues[4].trim()
                    val totalSeconds = if (g3 != null) {
                        g1 * 3600L + g2 * 60L + g3
                    } else {
                        g1 * 60L + g2
                    }
                    val label = formatTimestamp(totalSeconds * 1000L)
                    TranscriptSegment(
                        index = 0,
                        timestampMs = totalSeconds * 1000L,
                        timestampLabel = label,
                        text = body.ifBlank { trimmed },
                        rawLine = trimmed
                    )
                } else {
                    TranscriptSegment(
                        index = 0,
                        timestampMs = null,
                        timestampLabel = null,
                        text = trimmed,
                        rawLine = trimmed
                    )
                }
            }
            .mapIndexed { idx, seg -> seg.copy(index = idx) }
    }

    fun hasAnyTimestamp(segments: List<TranscriptSegment>): Boolean =
        segments.any { it.hasTimestamp }

    /**
     * Returns the index of the timestamped segment active at [positionMs], or -1 if none apply.
     */
    fun activeSegmentIndex(segments: List<TranscriptSegment>, positionMs: Long): Int {
        var activeIdx = -1
        val adjusted = positionMs + 150L
        for (seg in segments) {
            val ts = seg.timestampMs ?: continue
            if (ts <= adjusted) {
                activeIdx = seg.index
            } else {
                break
            }
        }
        return activeIdx
    }

    fun formatTimestamp(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

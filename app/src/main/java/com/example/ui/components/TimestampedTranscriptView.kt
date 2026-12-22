package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ai.TranscriptSegment
import com.example.ai.TranscriptTimestampParser
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldMeter
import com.example.ui.theme.JetBrainsMono

@Composable
fun TimestampedTranscriptView(
    rawText: String,
    searchQuery: String = "",
    currentPositionMs: Long? = null,
    isPlaying: Boolean = false,
    onJumpToTimestamp: (Long) -> Unit,
    modifier: Modifier = Modifier,
    showHint: Boolean = true
) {
    val allSegments = remember(rawText) { TranscriptTimestampParser.parse(rawText) }
    val filteredSegments = remember(allSegments, searchQuery) {
        if (searchQuery.isBlank()) {
            allSegments
        } else {
            val q = searchQuery.trim()
            allSegments.filter { it.rawLine.contains(q, ignoreCase = true) }
        }
    }
    val hasTimestamps = remember(allSegments) { TranscriptTimestampParser.hasAnyTimestamp(allSegments) }
    val activeIndex = remember(allSegments, currentPositionMs) {
        if (currentPositionMs != null && currentPositionMs >= 0L) {
            TranscriptTimestampParser.activeSegmentIndex(allSegments, currentPositionMs)
        } else -1
    }

    if (filteredSegments.isEmpty()) {
        Text(
            text = if (searchQuery.isNotBlank()) {
                "No transcript lines match \"$searchQuery\"."
            } else {
                "No transcript text available."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showHint && hasTimestamps) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = ElectricBlue,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Tap any timestamp line to jump playback straight to that moment",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlue
                )
            }
        }

        filteredSegments.forEach { seg ->
            val isActive = seg.hasTimestamp && seg.index == activeIndex
            if (seg.hasTimestamp) {
                TimestampSegmentRow(
                    segment = seg,
                    isActive = isActive,
                    isPlaying = isPlaying && isActive,
                    onClick = { seg.timestampMs?.let(onJumpToTimestamp) }
                )
            } else {
                Text(
                    text = seg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun TimestampSegmentRow(
    segment: TranscriptSegment,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val label = segment.timestampLabel ?: return
    val bgColor = if (isActive) {
        ElectricBlue.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    }
    val borderColor = if (isActive) {
        ElectricBlue.copy(alpha = 0.55f)
    } else {
        Color.Transparent
    }
    val badgeColor = if (isActive) EmeraldMeter else ElectricBlue

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "Jump to $label: ${segment.text}"
            }
            .testTag("transcript_ts_${label.replace(":", "_")}")
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = badgeColor.copy(alpha = 0.18f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = label,
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
            }
        }
        Text(
            text = segment.text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isActive) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp)
        )
    }
}

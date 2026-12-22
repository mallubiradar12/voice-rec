package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.LiveRecordingState
import com.example.audio.RecordingPhase
import com.example.data.BookmarkEntity
import com.example.data.RecordingEntity
import com.example.data.RecordingMode
import com.example.data.decodePeaks
import com.example.data.formatDuration
import com.example.data.formatFileSize
import com.example.ui.theme.AmberMeter
import com.example.ui.theme.CyanWave
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldMeter
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioViolet
import kotlin.math.max

fun RecordingMode.icon(): ImageVector = when (this) {
    RecordingMode.STANDARD -> Icons.Rounded.Mic
    RecordingMode.MEETING -> Icons.Rounded.Groups
    RecordingMode.INTERVIEW -> Icons.Rounded.RecordVoiceOver
    RecordingMode.LECTURE -> Icons.Rounded.School
    RecordingMode.MUSIC -> Icons.Rounded.MusicNote
    RecordingMode.VOICE_NOTE -> Icons.Rounded.EditNote
}

@Composable
fun VoxProLogoMark(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(
                Brush.linearGradient(
                    colors = listOf(ElectricBlue, StudioViolet)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = "VoxPro logo",
            tint = Color.White,
            modifier = Modifier.size(size * 0.58f)
        )
    }
}

/**
 * Renders actual live microphone amplitude samples. No fake sinusoidal motion.
 */
@Composable
fun LiveWaveformCanvas(
    amplitudes: List<Float>,
    isRecording: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = when {
        isPaused -> AmberMeter
        isRecording -> ElectricBlue
        else -> MaterialTheme.colorScheme.outline
    }
    val peakColor = when {
        isPaused -> AmberMeter.copy(alpha = 0.7f)
        isRecording -> StudioViolet
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    }

    Canvas(modifier = modifier) {
        val count = amplitudes.size.coerceAtLeast(1)
        val totalW = size.width
        val totalH = size.height
        val slotW = totalW / count
        val barW = (slotW * 0.58f).coerceIn(2.dp.toPx(), 7.dp.toPx())
        val centerY = totalH / 2f

        // Subtle center baseline
        drawLine(
            color = activeColor.copy(alpha = 0.22f),
            start = Offset(0f, centerY),
            end = Offset(totalW, centerY),
            strokeWidth = 1.dp.toPx()
        )

        val brush = Brush.verticalGradient(
            colors = listOf(CyanWave, activeColor, peakColor)
        )

        amplitudes.forEachIndexed { index, raw ->
            val amp = raw.coerceIn(0.03f, 1f)
            val barH = (amp * totalH * 0.90f).coerceAtLeast(4.dp.toPx())
            val x = index * slotW + (slotW - barW) / 2f
            val y = centerY - barH / 2f
            val alpha = 0.42f + 0.58f * (index.toFloat() / count.toFloat())
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                alpha = if (isRecording) alpha else 0.55f
            )
        }
    }
}

@Composable
fun MiniWaveformSparkline(
    peaksCsv: String,
    accentColor: Color = ElectricBlue,
    modifier: Modifier = Modifier
) {
    val peaks = decodePeaks(peaksCsv).ifEmpty { List(28) { 0.14f } }
    val sample = if (peaks.size > 32) {
        val step = peaks.size.toFloat() / 32f
        List(32) { i -> peaks[(i * step).toInt().coerceIn(0, peaks.lastIndex)] }
    } else peaks

    Canvas(modifier = modifier) {
        val slotW = size.width / sample.size
        val barW = (slotW * 0.55f).coerceAtLeast(1.5.dp.toPx())
        val centerY = size.height / 2f
        sample.forEachIndexed { idx, p ->
            val h = (p.coerceIn(0.08f, 1f) * size.height * 0.92f).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color = accentColor.copy(alpha = 0.35f + p * 0.65f),
                topLeft = Offset(idx * slotW + (slotW - barW) / 2f, centerY - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

/**
 * Interactive waveform timeline scrubber for playback and editor selection.
 */
@Composable
fun WaveformScrubber(
    peaks: List<Float>,
    progressFraction: Float,
    bookmarks: List<BookmarkEntity> = emptyList(),
    durationMs: Long = 1L,
    selectionStart: Float? = null,
    selectionEnd: Float? = null,
    splitMarker: Float? = null,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val bars = peaks.ifEmpty { List(64) { 0.15f } }
    val primary = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val playheadColor = MaterialTheme.colorScheme.onSurface

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(frac)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val centerY = h / 2f

        // Highlight selection range (for Editor trim/cut)
        if (selectionStart != null && selectionEnd != null) {
            val sx = w * selectionStart.coerceIn(0f, 1f)
            val ex = w * selectionEnd.coerceIn(0f, 1f)
            drawRect(
                color = ElectricBlue.copy(alpha = 0.16f),
                topLeft = Offset(sx, 0f),
                size = Size(max(0f, ex - sx), h)
            )
            drawLine(ElectricBlue, Offset(sx, 0f), Offset(sx, h), strokeWidth = 2.dp.toPx())
            drawLine(StudioViolet, Offset(ex, 0f), Offset(ex, h), strokeWidth = 2.dp.toPx())
        }

        val slotW = w / bars.size
        val barW = (slotW * 0.56f).coerceIn(2.dp.toPx(), 5.dp.toPx())
        val progressX = w * progressFraction.coerceIn(0f, 1f)

        bars.forEachIndexed { idx, p ->
            val x = idx * slotW + (slotW - barW) / 2f
            val inSelection = if (selectionStart != null && selectionEnd != null) {
                val frac = idx.toFloat() / bars.size.toFloat()
                frac in selectionStart..selectionEnd
            } else {
                x <= progressX
            }
            val barH = (p.coerceIn(0.05f, 1f) * h * 0.78f).coerceAtLeast(4.dp.toPx())
            drawRoundRect(
                color = if (inSelection) primary else inactive,
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }

        // Bookmark pins
        if (durationMs > 0L) {
            bookmarks.forEach { bm ->
                val bx = w * (bm.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                drawLine(
                    color = AmberMeter,
                    start = Offset(bx, 6.dp.toPx()),
                    end = Offset(bx, h - 6.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawCircle(
                    color = AmberMeter,
                    radius = 4.dp.toPx(),
                    center = Offset(bx, 6.dp.toPx())
                )
            }
        }

        // Split marker line
        if (splitMarker != null) {
            val spx = w * splitMarker.coerceIn(0f, 1f)
            drawLine(
                color = RecordCrimson,
                start = Offset(spx, 0f),
                end = Offset(spx, h),
                strokeWidth = 2.5.dp.toPx()
            )
            drawCircle(
                color = RecordCrimson,
                radius = 5.dp.toPx(),
                center = Offset(spx, 8.dp.toPx())
            )
        }

        // Playhead
        if (selectionStart == null && splitMarker == null) {
            drawLine(
                color = playheadColor,
                start = Offset(progressX, 2.dp.toPx()),
                end = Offset(progressX, h - 2.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
            drawCircle(
                color = primary,
                radius = 5.dp.toPx(),
                center = Offset(progressX, centerY)
            )
        }
    }
}

@Composable
fun LevelMeterBar(
    db: Float,
    peakDb: Float,
    modifier: Modifier = Modifier
) {
    val norm = ((db + 60f) / 60f).coerceIn(0f, 1f)
    val peakNorm = ((peakDb + 60f) / 60f).coerceIn(0f, 1f)
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "INPUT LEVEL",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format("%.1f dB  •  PEAK %.1f dB", db, peakDb),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMono,
                color = when {
                    db > -6f -> RecordCrimson
                    db > -18f -> AmberMeter
                    else -> EmeraldMeter
                }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(bgColor)
        ) {
            val segments = 28
            val gap = 2.5.dp.toPx()
            val segW = (size.width - gap * (segments - 1)) / segments
            for (i in 0 until segments) {
                val frac = (i + 1).toFloat() / segments.toFloat()
                val lit = frac <= norm
                val isPeak = kotlin.math.abs(frac - peakNorm) < (1f / segments)
                val segColor = when {
                    frac > 0.85f -> RecordCrimson
                    frac > 0.65f -> AmberMeter
                    else -> EmeraldMeter
                }
                drawRoundRect(
                    color = when {
                        lit -> segColor
                        isPeak && peakNorm > 0.05f -> segColor.copy(alpha = 0.8f)
                        else -> Color.White.copy(alpha = 0.08f)
                    },
                    topLeft = Offset(i * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun PulsingRecordDot(isActive: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "rec_dot")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "rec_dot_alpha"
    )
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(
                if (isActive) RecordCrimson.copy(alpha = alpha) else AmberMeter
            )
    )
}

@Composable
fun RecordingStatusBanner(
    state: LiveRecordingState,
    onOpenRecorder: () -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.phase != RecordingPhase.RECORDING && state.phase != RecordingPhase.PAUSED) return
    val isPaused = state.phase == RecordingPhase.PAUSED
    val borderColor by animateColorAsState(
        targetValue = if (isPaused) AmberMeter.copy(alpha = 0.5f) else RecordCrimson.copy(alpha = 0.6f),
        label = "banner_border"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenRecorder)
            .testTag("mini_recording_banner"),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PulsingRecordDot(isActive = !isPaused)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPaused) "Paused" else "Recording live",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isPaused) AmberMeter else RecordCrimson,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${state.title} • ${formatDuration(state.elapsedMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onTogglePause) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.FiberManualRecord else Icons.Rounded.Pause,
                    contentDescription = if (isPaused) "Resume recording" else "Pause recording",
                    tint = if (isPaused) RecordCrimson else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onStop) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = "Stop and save recording",
                    tint = RecordCrimson
                )
            }
        }
    }
}

@Composable
fun RecordingListCard(
    recording: RecordingEntity,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onOpenDetail: () -> Unit,
    onToggleFavorite: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenDetail)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .testTag("recording_card_${recording.id}"),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Play button keeping 48dp minimum touch target
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isPlaying) {
                            Brush.linearGradient(listOf(ElectricBlue, StudioViolet))
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        }
                    )
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = if (isPlaying) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = recording.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (recording.isEnhancedCopy) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = StudioViolet.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "DSP",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioViolet,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                MiniWaveformSparkline(
                    peaksCsv = recording.waveformPeaksCsv,
                    accentColor = if (isPlaying) StudioViolet else ElectricBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${formatDuration(recording.durationMs)} • ${recording.audioFormat.extension.uppercase()} • ${recording.sampleRate / 1000} kHz • ${formatFileSize(recording.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Toggle favorite",
                    tint = if (recording.isFavorite) AmberMeter
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = onAction) {
                Text(actionLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun MetricBadge(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMono,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StudioNoticeBanner(
    text: String,
    isWarning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = if (isWarning) AmberMeter else ElectricBlue
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isWarning) Icons.Rounded.Bookmark else Icons.Rounded.Headphones,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

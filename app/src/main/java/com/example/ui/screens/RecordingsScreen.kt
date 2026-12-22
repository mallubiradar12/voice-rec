package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackState
import com.example.data.RecordingEntity
import com.example.data.RecordingFilter
import com.example.data.SortOption
import com.example.data.formatDuration
import com.example.data.formatFileSize
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.RecordingListCard
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.RecordCrimson

@Composable
fun RecordingsScreen(
    recordings: List<RecordingEntity>,
    searchQuery: String,
    selectedFilter: RecordingFilter,
    sortOption: SortOption,
    playbackState: PlaybackState,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (RecordingFilter) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onPlayPause: (RecordingEntity) -> Unit,
    onOpenPlayer: (Long) -> Unit,
    onOpenEditor: (Long) -> Unit,
    onOpenStudio: (Long) -> Unit,
    onToggleFavorite: (RecordingEntity) -> Unit,
    onRename: (Long, String) -> Unit,
    onMoveToTrash: (RecordingEntity) -> Unit,
    onRestore: (RecordingEntity) -> Unit,
    onDeletePermanently: (RecordingEntity) -> Unit,
    onBuildShareIntent: (RecordingEntity) -> Intent?,
    onImportAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var infoTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var permanentDeleteTarget by remember { mutableStateOf<RecordingEntity?>(null) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "My Recordings",
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${recordings.size} item${if (recordings.size == 1) "" else "s"} • ${selectedFilter.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = ElectricBlue.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onImportAudio)
                            .testTag("recordings_import_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.FileOpen,
                                contentDescription = "Import audio file",
                                tint = ElectricBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Import",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricBlue,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort recordings")
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (option == sortOption) "✓ ${option.displayName}" else option.displayName
                                        )
                                    },
                                    onClick = {
                                        onSelectSort(option)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search by title, mode, or format…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recordings_search_input")
                )
            }

            // Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RecordingFilter.entries) { filter ->
                        val active = filter == selectedFilter
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (active) ElectricBlue else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectFilter(filter) }
                                .testTag("filter_${filter.name.lowercase()}"),
                            color = if (active) ElectricBlue.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = filter.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }

            if (recordings.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = if (selectedFilter == RecordingFilter.TRASH) Icons.Rounded.RestoreFromTrash
                        else Icons.Rounded.DeleteOutline,
                        title = when (selectedFilter) {
                            RecordingFilter.TRASH -> "Trash is empty"
                            RecordingFilter.FAVORITES -> "No favorites yet"
                            else -> "No recordings found"
                        },
                        subtitle = when (selectedFilter) {
                            RecordingFilter.TRASH -> "Deleted clips stay here safely so you can restore them anytime."
                            else -> "Capture a new recording or import an existing audio file from your phone."
                        },
                        actionLabel = if (selectedFilter != RecordingFilter.TRASH) "Import Audio" else null,
                        onAction = if (selectedFilter != RecordingFilter.TRASH) onImportAudio else null
                    )
                }
            } else {
                items(recordings, key = { it.id }) { rec ->
                    val isPlaying = playbackState.activePath == rec.filePath && playbackState.isPlaying
                    var menuOpen by remember { mutableStateOf(false) }

                    RecordingListCard(
                        recording = rec,
                        isPlaying = isPlaying,
                        onPlayPause = { onPlayPause(rec) },
                        onOpenDetail = { if (!rec.isDeleted) onOpenPlayer(rec.id) },
                        onToggleFavorite = { onToggleFavorite(rec) },
                        trailing = {
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false }
                                ) {
                                    if (rec.isDeleted) {
                                        DropdownMenuItem(
                                            text = { Text("Restore") },
                                            onClick = {
                                                menuOpen = false
                                                onRestore(rec)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete Permanently", color = RecordCrimson) },
                                            onClick = {
                                                menuOpen = false
                                                permanentDeleteTarget = rec
                                            }
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text("Play & Bookmarks") },
                                            onClick = {
                                                menuOpen = false
                                                onOpenPlayer(rec.id)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Edit Audio") },
                                            onClick = {
                                                menuOpen = false
                                                onOpenEditor(rec.id)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Enhance in Studio") },
                                            onClick = {
                                                menuOpen = false
                                                onOpenStudio(rec.id)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Rename") },
                                            onClick = {
                                                menuOpen = false
                                                renameTarget = rec
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share") },
                                            onClick = {
                                                menuOpen = false
                                                onBuildShareIntent(rec)?.let { intent ->
                                                    context.startActivity(Intent.createChooser(intent, "Share ${rec.title}"))
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("File Info") },
                                            onClick = {
                                                menuOpen = false
                                                infoTarget = rec
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move to Trash", color = RecordCrimson) },
                                            onClick = {
                                                menuOpen = false
                                                onMoveToTrash(rec)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    renameTarget?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Recording") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRename(target.id, draft)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    infoTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text(target.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Format: ${target.audioFormat.displayName}")
                    Text("Sample rate: ${target.sampleRate} Hz")
                    Text("Channels: ${if (target.channels == 2) "Stereo" else "Mono"}")
                    Text("Duration: ${formatDuration(target.durationMs)}")
                    Text("Size: ${formatFileSize(target.fileSizeBytes)}")
                    Text("Mode: ${target.recordingMode.displayName}")
                    Text("Location: Internal app storage")
                }
            },
            confirmButton = {
                TextButton(onClick = { infoTarget = null }) { Text("Close") }
            }
        )
    }

    permanentDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { permanentDeleteTarget = null },
            title = { Text("Delete permanently?") },
            text = { Text("\"${target.title}\" and its audio file will be erased forever.") },
            confirmButton = {
                Button(onClick = {
                    onDeletePermanently(target)
                    permanentDeleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { permanentDeleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

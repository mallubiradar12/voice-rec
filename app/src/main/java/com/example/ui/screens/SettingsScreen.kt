package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.audio.MicInputOption
import com.example.data.AppSettings
import com.example.data.AudioFormat
import com.example.data.AudioQuality
import com.example.data.RecordingMode
import com.example.data.ThemeOption
import com.example.data.formatFileSize
import com.example.ui.theme.ElectricBlue

@Composable
fun SettingsScreen(
    settings: AppSettings,
    availableMics: List<MicInputOption>,
    appStorageUsedBytes: Long,
    deviceFreeBytes: Long,
    deviceTotalBytes: Long,
    onRefreshMics: () -> Unit,
    onSetFormat: (AudioFormat) -> Unit,
    onSetSampleRate: (Int) -> Unit,
    onSetQuality: (AudioQuality) -> Unit,
    onSetStereo: (Boolean) -> Unit,
    onSetMic: (MicInputOption) -> Unit,
    onSetTheme: (ThemeOption) -> Unit,
    onSetDefaultMode: (RecordingMode) -> Unit,
    onSetBackgroundRecording: (Boolean) -> Unit,
    onEnablePin: (String) -> Unit,
    onDisablePin: () -> Unit,
    aiStatusLabel: String,
    onOpenAiConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFormatDialog by remember { mutableStateOf(false) }
    var showRateDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showMicDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val usedRatio = if (deviceTotalBytes > 0L) {
        ((deviceTotalBytes - deviceFreeBytes).toFloat() / deviceTotalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Audio engine, storage, privacy & appearance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Audio Recording Engine Section
            item {
                SettingsGroupCard(title = "Audio Capture") {
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Recording Format",
                        subtitle = settings.audioFormat.displayName,
                        onClick = { showFormatDialog = true }
                    )
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Sample Rate",
                        subtitle = "${settings.sampleRate / 1000.0} kHz".replace(".0 kHz", " kHz"),
                        onClick = { showRateDialog = true }
                    )
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Audio Quality (AAC/M4A)",
                        subtitle = settings.audioQuality.subtitle,
                        onClick = { showQualityDialog = true }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Mic,
                        title = "Stereo Recording",
                        subtitle = "Dual-channel capture where hardware supports it",
                        checked = settings.stereoEnabled,
                        onCheckedChange = onSetStereo
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Mic,
                        title = "Microphone Input",
                        subtitle = settings.preferredMicName,
                        onClick = {
                            onRefreshMics()
                            showMicDialog = true
                        }
                    )
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Default Recording Mode",
                        subtitle = settings.defaultMode.displayName,
                        onClick = { showModeDialog = true }
                    )
                }
            }

            // Storage & Experience
            item {
                SettingsGroupCard(title = "Storage & App") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("VoxPro storage used", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                formatFileSize(appStorageUsedBytes),
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricBlue
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { usedRatio }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${formatFileSize(deviceFreeBytes)} free • Local private storage (export via SAF anytime)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SettingsRow(
                        icon = Icons.Rounded.Palette,
                        title = "Theme",
                        subtitle = settings.themeOption.displayName,
                        onClick = { showThemeDialog = true }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Storage,
                        title = "Background & Screen-Off Recording",
                        subtitle = "Uses a visible foreground notification with Stop control",
                        checked = settings.backgroundRecordingEnabled,
                        onCheckedChange = onSetBackgroundRecording
                    )
                }
            }

            // Privacy, Security & AI
            item {
                SettingsGroupCard(title = "Privacy, Security & AI") {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = "App Lock (PIN)",
                        subtitle = if (settings.appLockEnabled) "Protected with 4-digit PIN" else "Disabled",
                        checked = settings.appLockEnabled,
                        onCheckedChange = { enable ->
                            if (enable) showPinDialog = true else onDisablePin()
                        }
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Security,
                        title = "Privacy & Permissions",
                        subtitle = "Local-first • Zero covert recording",
                        onClick = { showPrivacyDialog = true }
                    )
                    SettingsRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "AI Configuration",
                        subtitle = "$aiStatusLabel • Groq & OpenRouter",
                        onClick = onOpenAiConfig
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Info,
                        title = "About VoxPro",
                        subtitle = "Version 1.0 • Native Android & Compose",
                        onClick = { showAboutDialog = true }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showFormatDialog) {
        val recordable = AudioFormat.recordableEntries()
        OptionPickerDialog(
            title = "Recording Format",
            options = recordable.map { it.displayName to it.description },
            selectedIndex = recordable.indexOf(settings.audioFormat).coerceAtLeast(0),
            onPick = { onSetFormat(recordable[it]); showFormatDialog = false },
            onDismiss = { showFormatDialog = false }
        )
    }

    if (showRateDialog) {
        val rates = listOf(16000, 44100, 48000)
        OptionPickerDialog(
            title = "Sample Rate",
            options = listOf(
                "16 kHz" to "Speech optimized • smallest WAV files",
                "44.1 kHz" to "CD standard quality",
                "48 kHz" to "Pro audio & video standard"
            ),
            selectedIndex = rates.indexOf(settings.sampleRate).coerceAtLeast(1),
            onPick = { onSetSampleRate(rates[it]); showRateDialog = false },
            onDismiss = { showRateDialog = false }
        )
    }

    if (showQualityDialog) {
        OptionPickerDialog(
            title = "AAC / M4A Quality",
            options = AudioQuality.entries.map { it.displayName to it.subtitle },
            selectedIndex = AudioQuality.entries.indexOf(settings.audioQuality),
            onPick = { onSetQuality(AudioQuality.entries[it]); showQualityDialog = false },
            onDismiss = { showQualityDialog = false }
        )
    }

    if (showMicDialog) {
        OptionPickerDialog(
            title = "Preferred Microphone",
            options = availableMics.map { it.label to it.typeLabel },
            selectedIndex = availableMics.indexOfFirst { it.id == settings.preferredMicDeviceId }.coerceAtLeast(0),
            onPick = { onSetMic(availableMics[it]); showMicDialog = false },
            onDismiss = { showMicDialog = false }
        )
    }

    if (showThemeDialog) {
        OptionPickerDialog(
            title = "Appearance Theme",
            options = ThemeOption.entries.map { it.displayName to "" },
            selectedIndex = ThemeOption.entries.indexOf(settings.themeOption),
            onPick = { onSetTheme(ThemeOption.entries[it]); showThemeDialog = false },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showModeDialog) {
        OptionPickerDialog(
            title = "Default Recording Mode",
            options = RecordingMode.entries.map { it.displayName to "${it.recommendedFormat.displayName} • ${it.recommendedSampleRate / 1000} kHz" },
            selectedIndex = RecordingMode.entries.indexOf(settings.defaultMode),
            onPick = { onSetDefaultMode(RecordingMode.entries[it]); showModeDialog = false },
            onDismiss = { showModeDialog = false }
        )
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set 4-Digit App Lock PIN") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                    label = { Text("4-digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEnablePin(pin)
                        showPinDialog = false
                    },
                    enabled = pin.length == 4
                ) { Text("Enable Lock") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & Security") },
            text = {
                Text(
                    "• All recordings stay strictly local inside app storage unless you export or share them.\n" +
                        "• Microphone permission is requested only when you tap Record or Dictate.\n" +
                        "• Active recording always displays a persistent foreground notification with Stop control.\n" +
                        "• No hidden or covert recording, no ads, and no bundled cloud API keys."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About VoxPro") },
            text = {
                Text(
                    "VoxPro v1.0\n\nNative Android voice recorder built with Kotlin, Jetpack Compose, Material 3, Room Database, DataStore, AudioRecord/MediaRecorder, and a chunked PCM DSP studio."
                )
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun OptionPickerDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedIndex: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEachIndexed { idx, (label, desc) ->
                    val selected = idx == selectedIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPick(idx) }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (selected) "●  $label" else label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) ElectricBlue else MaterialTheme.colorScheme.onSurface
                        )
                        if (desc.isNotBlank()) {
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

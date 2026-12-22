package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiConfigSnapshot
import com.example.ai.AiProviderType
import com.example.ai.ConnectionStatus
import com.example.ai.FreeAiModels
import com.example.ai.ProviderDiagnostics
import com.example.ui.components.StudioNoticeBanner
import com.example.ui.theme.AmberMeter
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldMeter
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioViolet

@Composable
fun AiConfigScreen(
    config: AiConfigSnapshot,
    isTestingAll: Boolean,
    bannerMessage: String?,
    onSaveAndTestGroq: (String) -> Unit,
    onSaveAndTestOpenRouter: (String) -> Unit,
    onSaveAndAutoConnectAll: (String, String) -> Unit,
    onClearGroq: () -> Unit,
    onClearOpenRouter: () -> Unit,
    onSetPreferredProvider: (AiProviderType) -> Unit,
    onSetGroqWhisperModel: (String) -> Unit,
    onSetGroqChatModel: (String) -> Unit,
    onSetOpenRouterModel: (String) -> Unit,
    onSetAutoConnectOnLaunch: (Boolean) -> Unit,
    onSetAskBeforeAudioUpload: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    var groqDraft by remember(config.groqApiKey) { mutableStateOf(config.groqApiKey) }
    var orDraft by remember(config.openRouterApiKey) { mutableStateOf(config.openRouterApiKey) }
    var showGroqKey by remember { mutableStateOf(false) }
    var showOrKey by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ai_config_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Navigate back")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AI Configuration", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Free Groq & OpenRouter API setup with auto-test",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Hero live status card
            item {
                val activeColor = when {
                    config.isAnyConnected -> EmeraldMeter
                    isTestingAll -> ElectricBlue
                    config.hasAnyKey -> AmberMeter
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, activeColor.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(ElectricBlue.copy(alpha = 0.28f), StudioViolet.copy(alpha = 0.28f))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = activeColor)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = config.activeSummaryLabel(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = activeColor
                                )
                                Text(
                                    text = "Smart Auto-Connect prioritizes Groq for Whisper transcription & fast summaries, then OpenRouter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                onSaveAndAutoConnectAll(groqDraft, orDraft)
                            },
                            enabled = !isTestingAll && (groqDraft.isNotBlank() || orDraft.isNotBlank()),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("ai_config_auto_connect")
                        ) {
                            if (isTestingAll) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Testing Connections…", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Test & Auto-Connect All", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (!bannerMessage.isNullOrBlank()) {
                item {
                    StudioNoticeBanner(
                        text = bannerMessage,
                        isWarning = bannerMessage.contains("error", ignoreCase = true) ||
                            bannerMessage.contains("reject", ignoreCase = true) ||
                            bannerMessage.contains("could not", ignoreCase = true)
                    )
                }
            }

            // Preferred Routing Mode
            item {
                Text(
                    "ROUTING MODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AiProviderType.entries) { provider ->
                        val active = config.preferredProvider == provider
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    1.dp,
                                    if (active) ElectricBlue else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { onSetPreferredProvider(provider) },
                            color = if (active) ElectricBlue.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    provider.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) ElectricBlue else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // GROQ Card
            item {
                ProviderConfigCard(
                    title = "Groq API (Free Tier)",
                    subtitle = "console.groq.com • Supports Whisper Audio + Llama Chat",
                    apiKeyValue = groqDraft,
                    onApiKeyChange = { groqDraft = it },
                    placeholder = "gsk_...",
                    showKey = showGroqKey,
                    onToggleShowKey = { showGroqKey = !showGroqKey },
                    diagnostics = config.groqDiagnostics,
                    onTestConnect = { onSaveAndTestGroq(groqDraft) },
                    onClear = {
                        groqDraft = ""
                        onClearGroq()
                    },
                    testTagPrefix = "groq"
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Whisper Transcription Model", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    ModelChipRow(
                        models = config.availableGroqWhisperModels,
                        selected = config.groqWhisperModel,
                        onSelect = onSetGroqWhisperModel
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Groq Summary Model", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    ModelChipRow(
                        models = config.availableGroqChatModels,
                        selected = config.groqChatModel,
                        onSelect = onSetGroqChatModel
                    )
                }
            }

            // OPENROUTER Card
            item {
                ProviderConfigCard(
                    title = "OpenRouter API (Free Models)",
                    subtitle = "openrouter.ai/keys • Free LLM summaries & action items",
                    apiKeyValue = orDraft,
                    onApiKeyChange = { orDraft = it },
                    placeholder = "sk-or-v1-...",
                    showKey = showOrKey,
                    onToggleShowKey = { showOrKey = !showOrKey },
                    diagnostics = config.openRouterDiagnostics,
                    onTestConnect = { onSaveAndTestOpenRouter(orDraft) },
                    onClear = {
                        orDraft = ""
                        onClearOpenRouter()
                    },
                    testTagPrefix = "openrouter"
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Free OpenRouter Model", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    ModelChipRow(
                        models = FreeAiModels.openRouterFreeModels,
                        selected = config.openRouterModel,
                        onSelect = onSetOpenRouterModel
                    )
                }
            }

            // Automation & Privacy Toggles
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Connect on Launch", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Automatically tests saved keys when VoxPro opens",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = config.autoConnectOnLaunch,
                                onCheckedChange = onSetAutoConnectOnLaunch
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Ask Before Audio Upload", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Confirm before sending local audio to Groq Whisper",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = config.askBeforeAudioUpload,
                                onCheckedChange = onSetAskBeforeAudioUpload
                            )
                        }
                    }
                }
            }

            // Security footnote
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = EmeraldMeter,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "API keys are encrypted on-device with Android Keystore (AES-256-GCM) and never shared with any third party except the provider you test.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ProviderConfigCard(
    title: String,
    subtitle: String,
    apiKeyValue: String,
    onApiKeyChange: (String) -> Unit,
    placeholder: String,
    showKey: Boolean,
    onToggleShowKey: () -> Unit,
    diagnostics: ProviderDiagnostics,
    onTestConnect: () -> Unit,
    onClear: () -> Unit,
    testTagPrefix: String,
    extraContent: @Composable () -> Unit
) {
    val badgeColor = when (diagnostics.status) {
        ConnectionStatus.CONNECTED -> EmeraldMeter
        ConnectionStatus.TESTING -> ElectricBlue
        ConnectionStatus.FAILED -> RecordCrimson
        ConnectionStatus.UNCONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (diagnostics.status == ConnectionStatus.CONNECTED) EmeraldMeter.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (diagnostics.status) {
                            ConnectionStatus.CONNECTED -> Icon(Icons.Rounded.CheckCircle, null, tint = badgeColor, modifier = Modifier.size(14.dp))
                            ConnectionStatus.TESTING -> CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = badgeColor)
                            ConnectionStatus.FAILED -> Icon(Icons.Rounded.ErrorOutline, null, tint = badgeColor, modifier = Modifier.size(14.dp))
                            ConnectionStatus.UNCONFIGURED -> Unit
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when (diagnostics.status) {
                                ConnectionStatus.CONNECTED -> if (diagnostics.latencyMs != null) "${diagnostics.latencyMs}ms" else "OK"
                                ConnectionStatus.TESTING -> "Testing"
                                ConnectionStatus.FAILED -> "Error"
                                ConnectionStatus.UNCONFIGURED -> "Idle"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = badgeColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = diagnostics.message,
                style = MaterialTheme.typography.bodySmall,
                color = badgeColor
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = apiKeyValue,
                onValueChange = onApiKeyChange,
                label = { Text("API Key") },
                placeholder = { Text(placeholder) },
                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = onToggleShowKey) {
                        Icon(
                            if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showKey) "Hide API key" else "Show API key"
                        )
                    }
                },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_api_key_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTestConnect,
                    enabled = diagnostics.status != ConnectionStatus.TESTING && apiKeyValue.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_test_button")
                ) {
                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test & Connect", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                if (apiKeyValue.isNotBlank()) {
                    TextButton(
                        onClick = onClear,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = RecordCrimson, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear", color = RecordCrimson, maxLines = 1, softWrap = false)
                    }
                }
            }

            extraContent()
        }
    }
}

@Composable
private fun ModelChipRow(
    models: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(models) { model ->
            val active = model == selected
            val display = model.substringAfterLast('/').removeSuffix(":free")
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        1.dp,
                        if (active) StudioViolet else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelect(model) },
                color = if (active) StudioViolet.copy(alpha = 0.2f)
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (model.endsWith(":free")) "$display (free)" else display,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) StudioViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

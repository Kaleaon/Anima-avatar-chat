package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.ProviderTestResult
import com.example.data.AiProviderEntity
import com.example.data.AiProviderType
import com.example.ui.theme.KCornerStyle
import com.example.ui.theme.KDensity
import com.example.ui.theme.KLayoutPreset
import com.example.ui.theme.KTheme
import com.example.ui.theme.KThemePalette
import com.example.ui.theme.RoutingMode
import com.example.ui.theme.buildKThemeTokens

@Composable
fun StudioSettingsScreen(
    viewModel: CompanionViewModel,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val settings by viewModel.engineSettings.collectAsStateWithLifecycle()
    val providers by viewModel.aiProviders.collectAsStateWithLifecycle()
    val transient by viewModel.transient.collectAsStateWithLifecycle()

    var editingProvider by remember { mutableStateOf<AiProviderEntity?>(null) }
    var showAddProviderDialog by remember { mutableStateOf(false) }

    val localLlmPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importLocalLlmFile(uri)
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        contentPadding = PaddingValues(
            start = tokens.spacing.md,
            end = tokens.spacing.md,
            top = tokens.spacing.sm,
            bottom = 32.dp
        ),
        modifier = modifier.fillMaxSize()
    ) {
        // --- SECTION 1: KTheme & Linkpoint Layout Engine ---
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = tokens.colorScheme.primary
                )
                Column {
                    Text(
                        text = "KTheme & Layout Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.colorScheme.onBackground
                    )
                    Text(
                        text = "Token-driven palette families & Linkpoint-inspired HUD layouts",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Palette Family Swatches
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(KThemePalette.entries) { palette ->
                    val preview = remember(palette) {
                        buildKThemeTokens(themeConfig.copy(palette = palette))
                    }
                    val selected = themeConfig.palette == palette
                    Surface(
                        onClick = { viewModel.setPalette(palette) },
                        shape = tokens.shapes.card,
                        color = preview.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 2.2.dp else 1.dp,
                            color = if (selected) preview.colorScheme.primary else preview.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .width(172.dp)
                            .testTag("palette_${palette.name.lowercase()}")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(14.dp).clip(CircleShape).background(preview.colorScheme.primary))
                                Box(Modifier.size(14.dp).clip(CircleShape).background(preview.colorScheme.secondary))
                                Box(Modifier.size(14.dp).clip(CircleShape).background(preview.colorScheme.tertiary))
                                Spacer(Modifier.weight(1f))
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected palette",
                                        tint = preview.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = palette.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = preview.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = palette.familyName,
                                style = MaterialTheme.typography.labelSmall,
                                color = preview.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Linkpoint HUD Layout Preset Selector
        item {
            Surface(
                shape = tokens.shapes.card,
                color = tokens.colorScheme.surface,
                border = BorderStroke(1.dp, tokens.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(tokens.spacing.md)
                ) {
                    Text(
                        text = "Stage HUD Layout Preset",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(KLayoutPreset.entries) { preset ->
                            FilterChip(
                                selected = themeConfig.layoutPreset == preset,
                                onClick = { viewModel.setLayoutPreset(preset) },
                                label = { Text(preset.displayName, style = MaterialTheme.typography.labelMedium) },
                                shape = tokens.shapes.chip,
                                modifier = Modifier.testTag("layout_${preset.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = themeConfig.layoutPreset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Corner Geometry",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(KCornerStyle.entries) { corner ->
                            FilterChip(
                                selected = themeConfig.cornerStyle == corner,
                                onClick = { viewModel.setCornerStyle(corner) },
                                label = { Text(corner.displayName) },
                                shape = tokens.shapes.chip
                            )
                        }
                    }

                    Text(
                        text = "Density & Spacing",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KDensity.entries.forEach { dens ->
                            FilterChip(
                                selected = themeConfig.density == dens,
                                onClick = { viewModel.setDensity(dens) },
                                label = { Text(dens.displayName) },
                                shape = tokens.shapes.chip
                            )
                        }
                    }

                    Text(
                        text = "HUD Glass Opacity: ${(themeConfig.hudOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.colorScheme.onSurface
                    )
                    Slider(
                        value = themeConfig.hudOpacity,
                        onValueChange = { viewModel.setHudOpacity(it) },
                        valueRange = 0.50f..0.96f
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Show Live Telemetry Header",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.colorScheme.onSurface
                        )
                        Switch(
                            checked = themeConfig.showTelemetryOverlay,
                            onCheckedChange = { viewModel.setShowTelemetry(it) }
                        )
                    }
                }
            }
        }

        // --- SECTION 2: Hybrid AI Engine & Multi-Provider Sources ---
        item {
            Spacer(modifier = Modifier.height(tokens.spacing.xs))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Sources & Hybrid Router",
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.colorScheme.onBackground
                    )
                    Text(
                        text = "Ollama LAN, On-Device LLM, Gemini, ChatGPT, Claude, Muse & Custom APIs",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showAddProviderDialog = true },
                    modifier = Modifier.testTag("add_ai_provider_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.cd_add_provider),
                        tint = tokens.colorScheme.primary
                    )
                }
            }
        }

        // Routing Policy & Privacy Lock Card
        item {
            Surface(
                shape = tokens.shapes.card,
                color = tokens.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (settings.strictOfflinePrivacyLock) tokens.extended.success
                    else tokens.colorScheme.outline.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(tokens.spacing.md)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = tokens.extended.success
                            )
                            Column {
                                Text(
                                    text = "Strict Offline Privacy Lock",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.colorScheme.onSurface
                                )
                                Text(
                                    text = "Block all cloud APIs; run strictly on LAN Ollama & on-device LLM",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.strictOfflinePrivacyLock,
                            onCheckedChange = { locked ->
                                viewModel.updateEngineSettings { it.copy(strictOfflinePrivacyLock = locked) }
                            },
                            modifier = Modifier.testTag("strict_offline_switch")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoutingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.routingMode == mode,
                                onClick = { viewModel.setRoutingMode(mode) },
                                label = { Text(mode.displayName) },
                                shape = tokens.shapes.chip
                            )
                        }
                    }
                    Text(
                        text = settings.routingMode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Allow Gemini Cloud Fallback",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.colorScheme.onSurface
                        )
                        Switch(
                            checked = settings.enableGeminiFallback && !settings.strictOfflinePrivacyLock,
                            enabled = !settings.strictOfflinePrivacyLock,
                            onCheckedChange = { enabled ->
                                viewModel.updateEngineSettings { it.copy(enableGeminiFallback = enabled) }
                            }
                        )
                    }

                    // On-Device MediaPipe .task Model File Import
                    OutlinedButton(
                        onClick = { localLlmPicker.launch(arrayOf("*/*")) },
                        shape = tokens.shapes.button,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_local_llm_button")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (settings.localLlmFileName.isBlank()) {
                                "Import On-Device LLM (.task / .litertlm)"
                            } else {
                                "Local LLM: ${settings.localLlmFileName}"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Provider Connection Cards
        items(providers, key = { it.id }) { provider ->
            val isActive = settings.activeProviderId == provider.id
            val testResult = transient.providerTestResults[provider.id]
            val isTesting = provider.id in transient.testingProviderIds
            AiProviderCard(
                provider = provider,
                isActive = isActive,
                hasSavedApiKey = provider.encryptedApiKey.isNotBlank(),
                isTesting = isTesting,
                testResult = testResult,
                onSelectActive = { viewModel.selectActiveProvider(provider.id) },
                onToggleEnabled = { viewModel.toggleProviderEnabled(provider, it) },
                onConfigure = { editingProvider = provider },
                onTest = { viewModel.testProvider(provider) },
                onPickDiscoveredModel = { modelName ->
                    viewModel.saveAiProvider(
                        existingId = provider.id,
                        name = provider.name,
                        type = provider.resolvedType(),
                        baseUrl = provider.baseUrl,
                        modelId = modelName,
                        plainApiKey = CompanionViewModel.KEEP_EXISTING_KEY_SENTINEL,
                        supportsVision = provider.supportsVision,
                        isLocal = provider.isLocal,
                        isEnabled = provider.isEnabled
                    )
                },
                onDelete = { viewModel.deleteCustomProvider(provider) }
            )
        }

        // --- SECTION 3: Voice & Barge-In Tuning ---
        item {
            Spacer(modifier = Modifier.height(tokens.spacing.xs))
            Surface(
                shape = tokens.shapes.card,
                color = tokens.colorScheme.surface,
                border = BorderStroke(1.dp, tokens.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(tokens.spacing.md)
                ) {
                    Text(
                        text = "Voice & Barge-In Controls",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Speak AI Replies Automatically", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.speakResponsesAutomatically,
                            onCheckedChange = { v -> viewModel.updateEngineSettings { it.copy(speakResponsesAutomatically = v) } }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mic Barge-In Interruption", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.bargeInEnabled,
                            onCheckedChange = { v -> viewModel.updateEngineSettings { it.copy(bargeInEnabled = v) } }
                        )
                    }
                    if (settings.bargeInEnabled) {
                        Text(
                            text = "Barge-In Sensitivity: ${(settings.bargeInSensitivity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = settings.bargeInSensitivity,
                            onValueChange = { v -> viewModel.updateEngineSettings { it.copy(bargeInSensitivity = v) } },
                            valueRange = 0.15f..0.92f
                        )
                    }
                }
            }
        }
    }

    editingProvider?.let { provider ->
        AiProviderEditorDialog(
            initial = provider,
            onDismiss = { editingProvider = null },
            onSave = { name, type, baseUrl, modelId, plainKey, vision, isLocal, enabled ->
                viewModel.saveAiProvider(
                    existingId = provider.id,
                    name = name,
                    type = type,
                    baseUrl = baseUrl,
                    modelId = modelId,
                    plainApiKey = plainKey,
                    supportsVision = vision,
                    isLocal = isLocal,
                    isEnabled = enabled
                )
                editingProvider = null
            }
        )
    }

    if (showAddProviderDialog) {
        val blank = AiProviderEntity(
            id = "",
            name = "Muse / Custom AI",
            providerType = AiProviderType.CUSTOM_OPENAI.name,
            baseUrl = "https://openrouter.ai/api/v1",
            modelId = "anthropic/claude-3.5-sonnet",
            supportsVision = true,
            isLocal = false,
            isEnabled = true
        )
        AiProviderEditorDialog(
            initial = blank,
            onDismiss = { showAddProviderDialog = false },
            onSave = { name, type, baseUrl, modelId, plainKey, vision, isLocal, enabled ->
                viewModel.saveAiProvider(
                    existingId = null,
                    name = name,
                    type = type,
                    baseUrl = baseUrl,
                    modelId = modelId,
                    plainApiKey = plainKey,
                    supportsVision = vision,
                    isLocal = isLocal,
                    isEnabled = enabled
                )
                showAddProviderDialog = false
            }
        )
    }
}

@Composable
private fun AiProviderCard(
    provider: AiProviderEntity,
    isActive: Boolean,
    hasSavedApiKey: Boolean,
    isTesting: Boolean,
    testResult: ProviderTestResult?,
    onSelectActive: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onConfigure: () -> Unit,
    onTest: () -> Unit,
    onPickDiscoveredModel: (String) -> Unit,
    onDelete: () -> Unit
) {
    val tokens = KTheme.tokens
    val type = provider.resolvedType()
    val icon = when {
        type == AiProviderType.ON_DEVICE_MEDIAPIPE -> Icons.Default.Memory
        provider.isLocal -> Icons.Default.Dns
        else -> Icons.Default.Cloud
    }

    Surface(
        shape = tokens.shapes.card,
        color = tokens.colorScheme.surface,
        border = BorderStroke(
            width = if (isActive) 2.dp else 1.dp,
            color = if (isActive) tokens.colorScheme.primary else tokens.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_card_${provider.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(tokens.spacing.md)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (provider.isLocal) tokens.extended.success else tokens.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${provider.modelId} · ${if (provider.isLocal) "LOCAL" else "CLOUD"}" +
                                if (type.requiresApiKey) {
                                    if (hasSavedApiKey) " · Key Encrypted" else " · Key Needed"
                                } else {
                                    " · Zero-Key"
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(checked = provider.isEnabled, onCheckedChange = onToggleEnabled)
            }

            if (testResult != null) {
                Text(
                    text = testResult.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (testResult.success) tokens.extended.success else tokens.colorScheme.error
                )
                if (testResult.discoveredModels.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(testResult.discoveredModels.take(8)) { modelName ->
                            FilterChip(
                                selected = provider.modelId == modelName,
                                onClick = { onPickDiscoveredModel(modelName) },
                                label = { Text(modelName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onSelectActive,
                    shape = tokens.shapes.button
                ) {
                    Text(if (isActive) "✓ Primary" else "Set Primary")
                }
                IconButton(onClick = onConfigure) {
                    Icon(Icons.Default.Edit, contentDescription = "Configure ${provider.name}", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onTest, enabled = !isTesting) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Test connection", modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (provider.id !in CompanionViewModel.BUILTIN_PROVIDER_IDS) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete custom provider",
                            tint = tokens.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiProviderEditorDialog(
    initial: AiProviderEntity,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        type: AiProviderType,
        baseUrl: String,
        modelId: String,
        plainKey: String,
        vision: Boolean,
        isLocal: Boolean,
        enabled: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var type by remember { mutableStateOf(initial.resolvedType()) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var modelId by remember { mutableStateOf(initial.modelId) }
    var apiKey by remember {
        mutableStateOf(if (initial.encryptedApiKey.isNotBlank()) CompanionViewModel.KEEP_EXISTING_KEY_SENTINEL else "")
    }
    var supportsVision by remember { mutableStateOf(initial.supportsVision) }
    var isLocal by remember { mutableStateOf(initial.isLocal) }
    var isEnabled by remember { mutableStateOf(initial.isEnabled) }

    val selectableTypes = listOf(
        AiProviderType.OLLAMA_LAN,
        AiProviderType.OPENAI_CHATGPT,
        AiProviderType.ANTHROPIC_CLAUDE,
        AiProviderType.MUSE_OPENROUTER,
        AiProviderType.CUSTOM_OPENAI,
        AiProviderType.CUSTOM_ANTHROPIC,
        AiProviderType.GEMINI_FIREBASE,
        AiProviderType.ON_DEVICE_MEDIAPIPE
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Add AI Source" else "Configure ${initial.name}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Provider Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Protocol", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(selectableTypes) { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                type = t
                                if (initial.id.isBlank()) {
                                    baseUrl = t.defaultBaseUrl
                                    modelId = t.defaultModel
                                    isLocal = t.isLocalDefault
                                }
                            },
                            label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (type != AiProviderType.GEMINI_FIREBASE && type != AiProviderType.ON_DEVICE_MEDIAPIPE) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = modelId,
                        onValueChange = { modelId = it },
                        label = { Text("Model ID (e.g. gpt-4o-mini, claude-sonnet-4-20250514, llama3.2)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = if (apiKey == CompanionViewModel.KEEP_EXISTING_KEY_SENTINEL) "" else apiKey,
                        onValueChange = { apiKey = it },
                        label = {
                            Text(
                                if (apiKey == CompanionViewModel.KEEP_EXISTING_KEY_SENTINEL) {
                                    "API Key (Encrypted — leave blank to keep)"
                                } else {
                                    "API Key (Encrypted in Android Keystore)"
                                }
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = type.protocolSummary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Multimodal Vision Capable", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = supportsVision, onCheckedChange = { supportsVision = it })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Local / Self-Hosted (Allowed in Offline Lock)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isLocal, onCheckedChange = { isLocal = it })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enabled in Routing Pool", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(name, type, baseUrl, modelId, apiKey, supportsVision, isLocal, isEnabled)
            }) {
                Text("Save Source")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

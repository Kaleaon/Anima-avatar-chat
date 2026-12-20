package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AssetStorageManager
import com.example.data.AvatarAssetEntity
import com.example.data.VoicePackEntity
import com.example.ui.theme.KTheme
import java.util.UUID

@Composable
fun AssetsScreen(
    viewModel: CompanionViewModel,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    val avatarAssets by viewModel.avatarAssets.collectAsStateWithLifecycle()
    val voicePacks by viewModel.voicePacks.collectAsStateWithLifecycle()
    val activePersona by viewModel.activePersona.collectAsStateWithLifecycle()
    val offlineVoices by viewModel.availableOfflineVoices.collectAsStateWithLifecycle()
    val transient by viewModel.transient.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = 3D Models, 1 = Voice Packs
    var editingVoicePack by remember { mutableStateOf<VoicePackEntity?>(null) }
    var showNewTtsDialog by remember { mutableStateOf(false) }

    val modelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.import3DModel(uri)
    }

    val voicePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importVoicePack(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.sm)
    ) {
        Text(
            text = "3D Rigs & Voice Packs",
            style = MaterialTheme.typography.headlineSmall,
            color = tokens.colorScheme.onBackground
        )
        Text(
            text = "Import rigged .glb, .gltf, or .vrm avatars and offline or self-hosted voice packs.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(tokens.spacing.sm))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("assets_tab_models")
            ) {
                Text("3D Models (${avatarAssets.size})")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("assets_tab_voices")
            ) {
                Text("Voice Packs (${voicePacks.size})")
            }
        }

        if (transient.isImportingAsset) {
            Spacer(modifier = Modifier.height(tokens.spacing.xs))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Spacer(modifier = Modifier.height(tokens.spacing.sm))

        if (selectedTab == 0) {
            Button(
                onClick = { modelPicker.launch(arrayOf("*/*")) },
                shape = tokens.shapes.button,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_3d_model_button")
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Import Rigged .GLB / .GLTF / .VRM Model")
            }

            Spacer(modifier = Modifier.height(tokens.spacing.sm))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(avatarAssets, key = { it.id }) { asset ->
                    val isEquipped = activePersona?.avatarAssetId == asset.id
                    AvatarAssetCard(
                        asset = asset,
                        isEquipped = isEquipped,
                        onEquip = { viewModel.equipAvatarAsset(asset.id) },
                        onDelete = { viewModel.deleteAvatarAsset(asset) }
                    )
                }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { voicePicker.launch(arrayOf("*/*")) },
                    shape = tokens.shapes.button,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_voice_pack_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Pack", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showNewTtsDialog = true },
                    shape = tokens.shapes.button,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_custom_voice_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Voice", maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(tokens.spacing.sm))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(voicePacks, key = { it.id }) { pack ->
                    val isEquipped = activePersona?.voicePackId == pack.id
                    VoicePackCard(
                        pack = pack,
                        isEquipped = isEquipped,
                        onPreview = { viewModel.previewVoicePack(pack) },
                        onEquip = { viewModel.equipVoicePack(pack.id) },
                        onEdit = { editingVoicePack = pack },
                        onDelete = { viewModel.deleteVoicePack(pack) }
                    )
                }
            }
        }
    }

    editingVoicePack?.let { pack ->
        VoicePackEditorDialog(
            initial = pack,
            offlineVoiceNames = offlineVoices.map { it.name },
            onDismiss = { editingVoicePack = null },
            onSave = { updated ->
                viewModel.saveVoicePack(updated)
                editingVoicePack = null
            }
        )
    }

    if (showNewTtsDialog) {
        val template = VoicePackEntity(
            id = "voice_${UUID.randomUUID().toString().take(8)}",
            name = "Custom LAN / Offline Voice",
            sourceType = "SELF_HOSTED_TTS_API",
            localeTag = "en-US",
            pitch = 1.0f,
            speechRate = 1.0f,
            ttsEndpointUrl = "http://192.168.1.100:8880/v1/audio/speech",
            ttsModelName = "kokoro",
            ttsVoiceId = "af_sky"
        )
        VoicePackEditorDialog(
            initial = template,
            offlineVoiceNames = offlineVoices.map { it.name },
            onDismiss = { showNewTtsDialog = false },
            onSave = { created ->
                viewModel.saveVoicePack(created)
                showNewTtsDialog = false
            }
        )
    }
}

@Composable
private fun AvatarAssetCard(
    asset: AvatarAssetEntity,
    isEquipped: Boolean,
    onEquip: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = KTheme.tokens
    val morphs = remember(asset.morphTargetNamesCsv) { asset.morphTargetList() }
    val hasLipSync = remember(morphs) {
        morphs.any { n ->
            val l = n.lowercase()
            l.contains("jaw") || l.contains("viseme") || l.contains("mth") || l == "aa" || l == "oh"
        }
    }

    Surface(
        shape = tokens.shapes.card,
        color = tokens.colorScheme.surface,
        border = BorderStroke(
            width = if (isEquipped) 1.8.dp else 1.dp,
            color = if (isEquipped) tokens.colorScheme.primary else tokens.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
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
                    Surface(
                        shape = tokens.shapes.chip,
                        color = tokens.colorScheme.primaryContainer
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ViewInAr,
                                contentDescription = null,
                                tint = tokens.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = asset.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${asset.format} · ${AssetStorageManager.formatFileSize(asset.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colorScheme.primary
                        )
                    }
                }
                if (asset.format != "BUILTIN") {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete 3D model",
                            tint = tokens.colorScheme.error
                        )
                    }
                }
            }

            Text(
                text = "Blendshapes: ${morphs.size} · Bones: ${asset.boneCount} · Animations: ${asset.animationCount}" +
                    if (hasLipSync) " · Lip-Sync Ready" else " · Procedural Jaw Sync",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isEquipped) {
                    Surface(
                        shape = tokens.shapes.chip,
                        color = tokens.colorScheme.secondaryContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = tokens.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Equipped on Stage",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onEquip,
                        shape = tokens.shapes.button
                    ) {
                        Text("Equip 3D Rig")
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePackCard(
    pack: VoicePackEntity,
    isEquipped: Boolean,
    onPreview: () -> Unit,
    onEquip: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = KTheme.tokens
    Surface(
        shape = tokens.shapes.card,
        color = tokens.colorScheme.surface,
        border = BorderStroke(
            width = if (isEquipped) 1.8.dp else 1.dp,
            color = if (isEquipped) tokens.colorScheme.primary else tokens.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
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
                    Surface(
                        shape = tokens.shapes.chip,
                        color = tokens.colorScheme.secondaryContainer
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = tokens.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pack.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (pack.sourceType) {
                                "SELF_HOSTED_TTS_API" -> "Self-Hosted TTS · ${pack.ttsVoiceId}"
                                "IMPORTED_AUDIO_PACK" -> "Imported Voice Pack · ${pack.localeTag}"
                                else -> "Offline Device TTS · ${pack.localeTag}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colorScheme.secondary
                        )
                    }
                }
                if (!pack.id.startsWith("voice_offline_")) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete voice pack",
                            tint = tokens.colorScheme.error
                        )
                    }
                }
            }

            Text(
                text = "Pitch ${"%.2f".format(pack.pitch)}x · Rate ${"%.2f".format(pack.speechRate)}x" +
                    if (pack.ttsEndpointUrl.isNotBlank()) " · ${pack.ttsEndpointUrl}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onPreview,
                    shape = tokens.shapes.button
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview")
                }
                TextButton(onClick = onEdit) {
                    Text("Tune")
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isEquipped) {
                    Text(
                        text = "Active",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.colorScheme.primary
                    )
                } else {
                    FilledTonalButton(
                        onClick = onEquip,
                        shape = tokens.shapes.button
                    ) {
                        Text("Use")
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePackEditorDialog(
    initial: VoicePackEntity,
    offlineVoiceNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (VoicePackEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var sourceType by remember { mutableStateOf(initial.sourceType) }
    var localeTag by remember { mutableStateOf(initial.localeTag) }
    var pitch by remember { mutableFloatStateOf(initial.pitch) }
    var rate by remember { mutableFloatStateOf(initial.speechRate) }
    var endpointUrl by remember { mutableStateOf(initial.ttsEndpointUrl) }
    var modelName by remember { mutableStateOf(initial.ttsModelName) }
    var voiceId by remember { mutableStateOf(initial.ttsVoiceId) }
    var selectedSystemVoice by remember { mutableStateOf(initial.systemVoiceName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Voice Pack") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Voice Pack Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { sourceType = "ANDROID_OFFLINE_TTS" },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (sourceType == "ANDROID_OFFLINE_TTS") "✓ Offline TTS" else "Offline TTS")
                    }
                    OutlinedButton(
                        onClick = { sourceType = "SELF_HOSTED_TTS_API" },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (sourceType == "SELF_HOSTED_TTS_API") "✓ LAN TTS" else "LAN TTS")
                    }
                }

                if (sourceType == "SELF_HOSTED_TTS_API") {
                    OutlinedTextField(
                        value = endpointUrl,
                        onValueChange = { endpointUrl = it },
                        label = { Text("Kokoro / Piper / OpenAI TTS URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = modelName,
                            onValueChange = { modelName = it },
                            label = { Text("Model") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = voiceId,
                            onValueChange = { voiceId = it },
                            label = { Text("Voice ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = localeTag,
                        onValueChange = { localeTag = it },
                        label = { Text("Locale (e.g. en-US, ja-JP)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (offlineVoiceNames.isNotEmpty()) {
                        Text(
                            text = "Offline voice: ${selectedSystemVoice.ifBlank { "System Default" }}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        TextButton(onClick = {
                            val idx = offlineVoiceNames.indexOf(selectedSystemVoice)
                            selectedSystemVoice = offlineVoiceNames[(idx + 1) % offlineVoiceNames.size]
                        }) {
                            Text("Cycle Device Offline Voice (${offlineVoiceNames.size})")
                        }
                    }
                }

                Text("Pitch: ${"%.2f".format(pitch)}x", style = MaterialTheme.typography.labelMedium)
                Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.6f..1.6f)

                Text("Speech Rate: ${"%.2f".format(rate)}x", style = MaterialTheme.typography.labelMedium)
                Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.6f..1.6f)
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        name = name.trim().ifBlank { "Custom Voice" },
                        sourceType = sourceType,
                        localeTag = localeTag.trim().ifBlank { "en-US" },
                        systemVoiceName = selectedSystemVoice,
                        pitch = pitch,
                        speechRate = rate,
                        ttsEndpointUrl = endpointUrl.trim(),
                        ttsModelName = modelName.trim(),
                        ttsVoiceId = voiceId.trim()
                    )
                )
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

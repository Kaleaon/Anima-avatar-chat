package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AvatarAssetEntity
import com.example.data.PersonaEntity
import com.example.data.VoicePackEntity
import com.example.ui.theme.KTheme

private val MEMORY_CATEGORIES = listOf("ALL", "PREFERENCE", "FACT", "PROJECT", "BOUNDARY")

@Composable
fun PersonasVaultScreen(
    viewModel: CompanionViewModel,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    val personas by viewModel.personas.collectAsStateWithLifecycle()
    val activePersona by viewModel.activePersona.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val settings by viewModel.engineSettings.collectAsStateWithLifecycle()
    val avatarAssets by viewModel.avatarAssets.collectAsStateWithLifecycle()
    val voicePacks by viewModel.voicePacks.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var editingPersona by remember { mutableStateOf<PersonaEntity?>(null) }
    var showCreatePersona by remember { mutableStateOf(false) }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var unlockPinInput by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf(false) }

    val filteredMemories = remember(memories, selectedCategory, searchQuery) {
        memories.filter { m ->
            val catOk = selectedCategory == "ALL" || m.category.equals(selectedCategory, ignoreCase = true)
            val queryOk = searchQuery.isBlank() || m.content.contains(searchQuery, ignoreCase = true)
            catOk && queryOk
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        contentPadding = PaddingValues(
            start = tokens.spacing.md,
            end = tokens.spacing.md,
            top = tokens.spacing.sm,
            bottom = 28.dp
        ),
        modifier = modifier.fillMaxSize()
    ) {
        // Section 1: Persona Studio Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Persona Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.colorScheme.onBackground
                    )
                    Text(
                        text = "Switch companions or calibrate personality traits & system prompts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showCreatePersona = true },
                    modifier = Modifier.testTag("add_persona_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.cd_add_persona),
                        tint = tokens.colorScheme.primary
                    )
                }
            }
        }

        // Persona Cards Carousel
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(personas, key = { it.id }) { persona ->
                    val isSelected = activePersona?.id == persona.id
                    PersonaCard(
                        persona = persona,
                        isSelected = isSelected,
                        onSelect = { viewModel.selectPersona(persona.id) },
                        onEdit = { editingPersona = persona }
                    )
                }
            }
        }

        // Section 2: Encrypted Local Memory Vault
        item {
            Spacer(modifier = Modifier.height(tokens.spacing.xs))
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
                        tint = tokens.extended.success,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Encrypted Memory Vault",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.colorScheme.onBackground
                        )
                        Text(
                            text = "AES-256-GCM local Keystore · ${memories.size} memories",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colorScheme.primary
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = {
                            if (settings.vaultLocked) {
                                showPinDialog = true
                            } else if (settings.vaultPinHash.isNotBlank()) {
                                viewModel.lockVaultNow()
                            } else {
                                showPinDialog = true
                            }
                        },
                        modifier = Modifier.testTag("vault_lock_button")
                    ) {
                        Icon(
                            imageVector = if (settings.vaultLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = stringResource(R.string.cd_vault_lock),
                            tint = if (settings.vaultLocked) tokens.colorScheme.error else tokens.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showAddMemoryDialog = true },
                        modifier = Modifier.testTag("add_memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.cd_add_memory),
                            tint = tokens.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (settings.vaultLocked) {
            item {
                Surface(
                    shape = tokens.shapes.card,
                    color = tokens.colorScheme.surface,
                    border = BorderStroke(1.5.dp, tokens.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(tokens.spacing.lg)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = tokens.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Private Vault Locked",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.colorScheme.onSurface
                        )
                        Text(
                            text = "Enter your Vault PIN to decrypt stored memories and chat transcripts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = unlockPinInput,
                            onValueChange = {
                                unlockPinInput = it
                                unlockError = false
                            },
                            label = { Text("Vault PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            isError = unlockError,
                            singleLine = true,
                            modifier = Modifier.testTag("vault_unlock_pin_input")
                        )
                        if (unlockError) {
                            Text(
                                text = "Incorrect PIN. Please try again.",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.colorScheme.error
                            )
                        }
                        Button(
                            onClick = {
                                val ok = viewModel.unlockVault(unlockPinInput)
                                if (ok) {
                                    unlockPinInput = ""
                                    unlockError = false
                                } else {
                                    unlockError = true
                                }
                            },
                            shape = tokens.shapes.button,
                            modifier = Modifier.testTag("vault_unlock_submit_button")
                        ) {
                            Text("Unlock Vault")
                        }
                    }
                }
            }
        } else {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search encrypted memories…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = tokens.shapes.chip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_search_input")
                )
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(MEMORY_CATEGORIES) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                            shape = tokens.shapes.chip
                        )
                    }
                }
            }

            if (filteredMemories.isEmpty()) {
                item {
                    Surface(
                        shape = tokens.shapes.card,
                        color = tokens.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(tokens.spacing.lg)
                        ) {
                            Text(
                                text = "No memories match this filter",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.colorScheme.onSurface
                            )
                            Text(
                                text = "Pin facts, preferences, or projects so your AI companion remembers them across offline sessions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = { showAddMemoryDialog = true }) {
                                Text("Add Memory Fact")
                            }
                        }
                    }
                }
            } else {
                items(filteredMemories, key = { it.id }) { mem ->
                    MemoryFactCard(
                        memory = mem,
                        onTogglePin = { viewModel.toggleMemoryPinned(mem) },
                        onDelete = { viewModel.deleteMemory(mem.id) }
                    )
                }
            }
        }
    }

    editingPersona?.let { p ->
        PersonaEditorDialog(
            initial = p,
            avatarAssets = avatarAssets,
            voicePacks = voicePacks,
            canDelete = personas.size > 1,
            onDismiss = { editingPersona = null },
            onDelete = {
                viewModel.deletePersona(p)
                editingPersona = null
            },
            onSave = { updated ->
                viewModel.savePersona(updated)
                editingPersona = null
            }
        )
    }

    if (showCreatePersona) {
        val blank = PersonaEntity(
            name = "Orion",
            roleSubtitle = "Personal Research & Companion Agent",
            systemPrompt = "You are Orion, a calm, insightful, locally-hosted 3D AI companion. Keep spoken replies concise and grounded in the user's private memory vault."
        )
        PersonaEditorDialog(
            initial = blank,
            avatarAssets = avatarAssets,
            voicePacks = voicePacks,
            canDelete = false,
            onDismiss = { showCreatePersona = false },
            onDelete = {},
            onSave = { created ->
                viewModel.savePersona(created)
                showCreatePersona = false
            }
        )
    }

    if (showAddMemoryDialog) {
        AddMemoryDialog(
            activePersonaName = activePersona?.name ?: "Nova",
            onDismiss = { showAddMemoryDialog = false },
            onAdd = { cat, text, scoped ->
                viewModel.addMemory(cat, text, scoped)
                showAddMemoryDialog = false
            }
        )
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set Private Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Protect your encrypted memories and chat transcripts behind a 4+ digit local PIN.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("4–8 Digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPin.length >= 4,
                    onClick = {
                        viewModel.setVaultPinAndLock(newPin)
                        showPinDialog = false
                    }
                ) {
                    Text("Lock Vault")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PersonaCard(
    persona: PersonaEntity,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit
) {
    val tokens = KTheme.tokens
    val portraitRes = if (persona.portraitKey == "sol") {
        R.drawable.img_avatar_sol_1797802037665
    } else {
        R.drawable.img_avatar_nova_1797802037321
    }

    Surface(
        onClick = onSelect,
        shape = tokens.shapes.card,
        color = if (isSelected) tokens.colorScheme.primaryContainer.copy(alpha = 0.55f) else tokens.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) tokens.colorScheme.primary else tokens.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .width(228.dp)
            .testTag("persona_card_${persona.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(tokens.spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = portraitRes),
                    contentDescription = "${persona.name} portrait",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = persona.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isSelected) "Active on Stage" else "Tap to equip",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) tokens.colorScheme.primary else tokens.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit ${persona.name}",
                        tint = tokens.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = persona.roleSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Warmth ${(persona.warmth * 100).toInt()}% · Wit ${(persona.playfulness * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colorScheme.primary
            )
        }
    }
}

@Composable
private fun MemoryFactCard(
    memory: DecryptedMemory,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = KTheme.tokens
    Surface(
        shape = tokens.shapes.card,
        color = tokens.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (memory.isPinned) tokens.colorScheme.primary.copy(alpha = 0.45f)
            else tokens.colorScheme.outline.copy(alpha = 0.3f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = memory.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colorScheme.primary
                    )
                    if (memory.isPinned) {
                        Text(
                            text = "· INJECTED IN CONTEXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.extended.success
                        )
                    }
                }
                Text(
                    text = memory.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colorScheme.onSurface
                )
            }
            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (memory.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = "Pin or unpin memory",
                    tint = if (memory.isPinned) tokens.colorScheme.primary else tokens.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete memory",
                    tint = tokens.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PersonaEditorDialog(
    initial: PersonaEntity,
    avatarAssets: List<AvatarAssetEntity>,
    voicePacks: List<VoicePackEntity>,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (PersonaEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var role by remember { mutableStateOf(initial.roleSubtitle) }
    var prompt by remember { mutableStateOf(initial.systemPrompt) }
    var warmth by remember { mutableFloatStateOf(initial.warmth) }
    var playfulness by remember { mutableFloatStateOf(initial.playfulness) }
    var conciseness by remember { mutableFloatStateOf(initial.conciseness) }
    var avatarId by remember { mutableStateOf(initial.avatarAssetId) }
    var voiceId by remember { mutableStateOf(initial.voicePackId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Create Persona" else "Edit ${initial.name}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Companion Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Role / Tagline") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("System Prompt") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Warmth: ${(warmth * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = warmth, onValueChange = { warmth = it })

                Text("Playfulness: ${(playfulness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = playfulness, onValueChange = { playfulness = it })

                Text("Conciseness: ${(conciseness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = conciseness, onValueChange = { conciseness = it })

                if (avatarAssets.isNotEmpty()) {
                    val currentRig = avatarAssets.firstOrNull { it.id == avatarId } ?: avatarAssets.first()
                    TextButton(onClick = {
                        val idx = avatarAssets.indexOfFirst { it.id == avatarId }.coerceAtLeast(0)
                        avatarId = avatarAssets[(idx + 1) % avatarAssets.size].id
                    }) {
                        Text("3D Rig: ${currentRig.name} (Tap to cycle)")
                    }
                }
                if (voicePacks.isNotEmpty()) {
                    val currentVoice = voicePacks.firstOrNull { it.id == voiceId } ?: voicePacks.first()
                    TextButton(onClick = {
                        val idx = voicePacks.indexOfFirst { it.id == voiceId }.coerceAtLeast(0)
                        voiceId = voicePacks[(idx + 1) % voicePacks.size].id
                    }) {
                        Text("Voice: ${currentVoice.name} (Tap to cycle)")
                    }
                }
                if (canDelete) {
                    TextButton(onClick = onDelete) {
                        Text("Delete Persona", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        name = name.trim().ifBlank { "Companion" },
                        roleSubtitle = role.trim(),
                        systemPrompt = prompt.trim(),
                        warmth = warmth,
                        playfulness = playfulness,
                        conciseness = conciseness,
                        avatarAssetId = avatarId,
                        voicePackId = voiceId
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

@Composable
private fun AddMemoryDialog(
    activePersonaName: String,
    onDismiss: () -> Unit,
    onAdd: (category: String, content: String, scopedToPersona: Boolean) -> Unit
) {
    var category by remember { mutableStateOf("PREFERENCE") }
    var content by remember { mutableStateOf("") }
    var scoped by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Encrypted Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MEMORY_CATEGORIES.filter { it != "ALL" }) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Memory fact or preference") },
                    placeholder = { Text("e.g. I run Ollama on my home workstation at night.") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Only for $activePersonaName",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(checked = scoped, onCheckedChange = { scoped = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = content.isNotBlank(),
                onClick = { onAdd(category, content, scoped) }
            ) {
                Text("Encrypt & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

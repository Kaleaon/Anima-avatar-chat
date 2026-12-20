package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ChatTurn
import com.example.ai.CompanionAiRouter
import com.example.ai.ProviderTestResult
import com.example.avatar.AgentState
import com.example.avatar.AvatarExpression
import com.example.avatar.VisemeLipSyncEngine
import com.example.avatar.VisemeWeights
import com.example.data.AiProviderEntity
import com.example.data.AiProviderType
import com.example.data.AnimaDatabase
import com.example.data.AssetStorageManager
import com.example.data.AvatarAssetEntity
import com.example.data.ChatMessageEntity
import com.example.data.MemoryFactEntity
import com.example.data.PersonaEntity
import com.example.data.VaultCrypto
import com.example.data.VoicePackEntity
import com.example.data.seedInitialDataIfNeeded
import com.example.ui.theme.EngineSettings
import com.example.ui.theme.KCornerStyle
import com.example.ui.theme.KDensity
import com.example.ui.theme.KLayoutPreset
import com.example.ui.theme.KThemeConfig
import com.example.ui.theme.KThemePalette
import com.example.ui.theme.KThemePreferencesRepository
import com.example.ui.theme.RoutingMode
import com.example.voice.SystemVoiceOption
import com.example.voice.VoicePipelineManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "CompanionViewModel"

data class DecryptedMemory(
    val id: Long,
    val personaId: Long?,
    val category: String,
    val content: String,
    val isPinned: Boolean,
    val updatedAt: Long
)

data class DecryptedChatMessage(
    val id: Long,
    val role: String,
    val content: String,
    val backendLabel: String,
    val expressionTag: String,
    val hasVisionSnapshot: Boolean,
    val timestamp: Long
)

data class StageTransientState(
    val agentState: AgentState = AgentState.IDLE,
    val streamingReply: String = "",
    val activeBackendBadge: String = "",
    val errorBanner: String? = null,
    val statusToast: String? = null,
    val visionModeActive: Boolean = false,
    val pendingVisionBitmap: Bitmap? = null,
    val expressionDeckOpen: Boolean = false,
    val rigInspectorOpen: Boolean = false,
    val discoveredMorphTargets: List<String> = emptyList(),
    val providerTestResults: Map<String, ProviderTestResult> = emptyMap(),
    val testingProviderIds: Set<String> = emptySet(),
    val isImportingAsset: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class CompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AnimaDatabase.getInstance(application)
    private val dao = db.animaDao()
    val crypto = VaultCrypto(application)
    private val prefsRepo = KThemePreferencesRepository(application)
    private val assetStorage = AssetStorageManager(application)
    private val aiRouter = CompanionAiRouter(application, crypto)

    val lipSyncEngine = VisemeLipSyncEngine()
    val voiceManager = VoicePipelineManager(application, lipSyncEngine, viewModelScope)

    val themeConfig: StateFlow<KThemeConfig> = prefsRepo.themeConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), KThemeConfig())

    val engineSettings: StateFlow<EngineSettings> = prefsRepo.engineSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EngineSettings())

    val personas: StateFlow<List<PersonaEntity>> = dao.observePersonas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val avatarAssets: StateFlow<List<AvatarAssetEntity>> = dao.observeAvatarAssets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voicePacks: StateFlow<List<VoicePackEntity>> = dao.observeVoicePacks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiProviders: StateFlow<List<AiProviderEntity>> = dao.observeAiProviders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activePersona: StateFlow<PersonaEntity?> = combine(personas, engineSettings) { list, settings ->
        list.firstOrNull { it.id == settings.activePersonaId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeAvatarAsset: StateFlow<AvatarAssetEntity?> = combine(activePersona, avatarAssets) { persona, assets ->
        assets.firstOrNull { it.id == persona?.avatarAssetId } ?: assets.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeVoicePack: StateFlow<VoicePackEntity?> = combine(activePersona, voicePacks) { persona, packs ->
        packs.firstOrNull { it.id == persona?.voicePackId } ?: packs.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val memories: StateFlow<List<DecryptedMemory>> = dao.observeAllMemories()
        .map { entities ->
            entities.map { e ->
                DecryptedMemory(
                    id = e.id,
                    personaId = e.personaId,
                    category = e.category,
                    content = crypto.decrypt(e.encryptedContent),
                    isPinned = e.isPinned,
                    updatedAt = e.updatedAt
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<DecryptedChatMessage>> = engineSettings
        .map { it.activePersonaId }
        .flatMapLatest { personaId ->
            dao.observeMessages(personaId).map { list ->
                list.map { m ->
                    DecryptedChatMessage(
                        id = m.id,
                        role = m.role,
                        content = crypto.decrypt(m.encryptedContent),
                        backendLabel = m.backendLabel,
                        expressionTag = m.expressionTag,
                        hasVisionSnapshot = m.hasVisionSnapshot,
                        timestamp = m.timestamp
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val visemeWeights: StateFlow<VisemeWeights> = lipSyncEngine.weights
    val manualMorphOverrides: StateFlow<Map<String, Float>> = lipSyncEngine.manualOverrides
    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val partialTranscript: StateFlow<String> = voiceManager.partialTranscript
    val micAmplitude: StateFlow<Float> = voiceManager.micAmplitude
    val speechAmplitude: StateFlow<Float> = voiceManager.speechAmplitude
    val availableOfflineVoices: StateFlow<List<SystemVoiceOption>> = voiceManager.availableOfflineVoices

    private val _transient = MutableStateFlow(StageTransientState())
    val transient: StateFlow<StageTransientState> = _transient.asStateFlow()

    private var activeGenerationJob: Job? = null

    init {
        viewModelScope.launch {
            seedInitialDataIfNeeded(dao, crypto)
        }
        voiceManager.setCallbacks(
            onTranscript = { spokenText ->
                sendMessage(spokenText, fromVoice = true)
            },
            onCompleted = {
                updateAgentState(if (_transient.value.visionModeActive) AgentState.VISION else AgentState.IDLE)
                if (engineSettings.value.handsFreeAutoLoop && _transient.value.errorBanner == null) {
                    // Gently keep loop ready without forcing an infinite error cycle
                }
            },
            onBargeIn = {
                activeGenerationJob?.cancel()
                lipSyncEngine.triggerExpression(AvatarExpression.SURPRISED)
                updateAgentState(AgentState.LISTENING)
                showToast("Barge-in detected — listening")
                voiceManager.startListening()
            },
            onError = { err ->
                updateAgentState(if (_transient.value.visionModeActive) AgentState.VISION else AgentState.IDLE)
                showToast(err)
            }
        )
    }

    private fun updateAgentState(state: AgentState) {
        lipSyncEngine.setAgentState(state)
        _transient.value = _transient.value.copy(agentState = state)
    }

    fun clearError() {
        _transient.value = _transient.value.copy(errorBanner = null)
    }

    fun clearToast() {
        _transient.value = _transient.value.copy(statusToast = null)
    }

    private fun showToast(message: String) {
        _transient.value = _transient.value.copy(statusToast = message)
    }

    // --- Stage Interactions, Voice & Vision ---

    fun onStageTapped() {
        if (isSpeaking.value) {
            interruptSpeechAndListen()
        } else {
            lipSyncEngine.triggerExpression(AvatarExpression.HAPPY)
        }
    }

    fun interruptSpeechAndListen() {
        activeGenerationJob?.cancel()
        voiceManager.stopSpeaking()
        lipSyncEngine.triggerExpression(AvatarExpression.SURPRISED)
        updateAgentState(AgentState.LISTENING)
        voiceManager.startListening()
    }

    fun toggleVoiceListening() {
        if (isListening.value) {
            voiceManager.stopListening()
            updateAgentState(if (_transient.value.visionModeActive) AgentState.VISION else AgentState.IDLE)
        } else {
            if (isSpeaking.value) {
                voiceManager.stopSpeaking()
            }
            updateAgentState(AgentState.LISTENING)
            voiceManager.startListening()
        }
    }

    fun stopSpeakingOnly() {
        voiceManager.stopSpeaking()
        updateAgentState(if (_transient.value.visionModeActive) AgentState.VISION else AgentState.IDLE)
    }

    fun toggleVisionMode(enabled: Boolean) {
        _transient.value = _transient.value.copy(
            visionModeActive = enabled,
            pendingVisionBitmap = if (!enabled) null else _transient.value.pendingVisionBitmap
        )
        if (!isSpeaking.value && !isListening.value) {
            updateAgentState(if (enabled) AgentState.VISION else AgentState.IDLE)
        }
    }

    fun attachVisionSnapshot(bitmap: Bitmap) {
        _transient.value = _transient.value.copy(pendingVisionBitmap = bitmap)
        lipSyncEngine.triggerExpression(AvatarExpression.SURPRISED)
        showToast("Vision frame attached — ask your companion about it!")
    }

    fun clearPendingVisionSnapshot() {
        _transient.value = _transient.value.copy(pendingVisionBitmap = null)
    }

    fun triggerExpression(expression: AvatarExpression) {
        lipSyncEngine.triggerExpression(expression)
    }

    fun toggleExpressionDeck() {
        _transient.value = _transient.value.copy(expressionDeckOpen = !_transient.value.expressionDeckOpen)
    }

    fun setRigInspectorOpen(open: Boolean) {
        _transient.value = _transient.value.copy(rigInspectorOpen = open)
    }

    fun onDiscoveredMorphTargets(names: List<String>) {
        if (names.isNotEmpty()) {
            _transient.value = _transient.value.copy(discoveredMorphTargets = names)
        }
    }

    fun sendMessage(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        val visionSnapshot = _transient.value.pendingVisionBitmap
        if (text.isEmpty() && visionSnapshot == null) return
        val prompt = text.ifEmpty { "What do you see in this camera frame? Describe it briefly." }

        val persona = activePersona.value ?: return
        val settings = engineSettings.value
        val providerList = aiProviders.value

        activeGenerationJob?.cancel()
        voiceManager.stopSpeaking()
        _transient.value = _transient.value.copy(
            errorBanner = null,
            streamingReply = "",
            pendingVisionBitmap = null
        )

        activeGenerationJob = viewModelScope.launch {
            try {
                // 1. Persist user message encrypted in Room
                dao.insertMessage(
                    ChatMessageEntity(
                        personaId = persona.id,
                        role = "user",
                        encryptedContent = crypto.encrypt(prompt),
                        hasVisionSnapshot = visionSnapshot != null
                    )
                )

                updateAgentState(AgentState.THINKING)

                // 2. Build system prompt enriched with persona traits + pinned encrypted memories
                val relevantMemories = dao.getMemoriesForPersona(persona.id)
                    .filter { it.isPinned }
                    .take(10)
                    .map { "[${it.category}] ${crypto.decrypt(it.encryptedContent)}" }

                val enrichedSystemPrompt = buildString {
                    append(persona.systemPrompt)
                    append("\n\nStyle calibration: warmth=")
                    append((persona.warmth * 100).toInt()).append("%, playfulness=")
                    append((persona.playfulness * 100).toInt()).append("%, conciseness=")
                    append((persona.conciseness * 100).toInt()).append("%.")
                    if (relevantMemories.isNotEmpty()) {
                        append("\n\nPrivate Memory Vault facts about the user (use naturally when relevant):\n")
                        relevantMemories.forEach { append("- ").append(it).append("\n") }
                    }
                }

                // 3. Gather decrypted recent conversation history
                val recentTurns = dao.getRecentMessages(persona.id, 14)
                    .reversed()
                    .dropLast(1) // exclude the message we just inserted
                    .map { ChatTurn(it.role, crypto.decrypt(it.encryptedContent)) }

                // 4. Stream response through Hybrid AI Router
                val result = aiRouter.streamReply(
                    userMessage = prompt,
                    history = recentTurns,
                    systemPrompt = enrichedSystemPrompt,
                    visionBitmap = visionSnapshot,
                    settings = settings,
                    providers = providerList
                ) { accumulated, backend ->
                    _transient.value = _transient.value.copy(
                        streamingReply = accumulated,
                        activeBackendBadge = backend
                    )
                }

                val inferredExpr = VisemeLipSyncEngine.inferExpressionFromReply(result.fullText)
                dao.insertMessage(
                    ChatMessageEntity(
                        personaId = persona.id,
                        role = "assistant",
                        encryptedContent = crypto.encrypt(result.fullText),
                        backendLabel = "${result.providerName} · ${result.modelId}",
                        expressionTag = inferredExpr.name
                    )
                )

                _transient.value = _transient.value.copy(
                    streamingReply = "",
                    activeBackendBadge = "${result.providerName} · ${result.modelId}"
                )
                lipSyncEngine.triggerExpression(inferredExpr)

                val shouldSpeak = settings.speakResponsesAutomatically || fromVoice
                val voicePack = activeVoicePack.value
                if (shouldSpeak && voicePack != null) {
                    updateAgentState(AgentState.SPEAKING)
                    voiceManager.speak(
                        text = result.fullText,
                        voicePack = voicePack,
                        enableBargeIn = settings.bargeInEnabled,
                        bargeInSensitivity = settings.bargeInSensitivity
                    )
                } else {
                    updateAgentState(if (_transient.value.visionModeActive) AgentState.VISION else AgentState.IDLE)
                }
            } catch (e: CancellationException) {
                _transient.value = _transient.value.copy(streamingReply = "")
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Companion turn failed", e)
                updateAgentState(if (_transient.value.visionModeActive) AgentState.VISION else AgentState.IDLE)
                _transient.value = _transient.value.copy(
                    streamingReply = "",
                    errorBanner = e.localizedMessage ?: "Failed to generate companion response."
                )
            }
        }
    }

    fun clearActiveConversation() {
        val personaId = activePersona.value?.id ?: return
        viewModelScope.launch {
            dao.clearConversation(personaId)
            showToast("Conversation cleared")
        }
    }

    // --- Custom 3D Models & Voice Pack Manager ---

    fun import3DModel(uri: Uri) {
        viewModelScope.launch {
            _transient.value = _transient.value.copy(isImportingAsset = true)
            assetStorage.importRigged3DModel(uri).fold(
                onSuccess = { inspected ->
                    dao.upsertAvatarAsset(inspected.asset)
                    // Automatically equip onto active persona for immediate feedback
                    activePersona.value?.let { persona ->
                        dao.upsertPersona(persona.copy(avatarAssetId = inspected.asset.id))
                    }
                    showToast(inspected.summary)
                },
                onFailure = { err ->
                    _transient.value = _transient.value.copy(
                        errorBanner = err.localizedMessage ?: "Failed to import 3D model."
                    )
                }
            )
            _transient.value = _transient.value.copy(isImportingAsset = false)
        }
    }

    fun equipAvatarAsset(assetId: String) {
        val persona = activePersona.value ?: return
        viewModelScope.launch {
            dao.upsertPersona(persona.copy(avatarAssetId = assetId))
            showToast("Avatar rig equipped on ${persona.name}")
        }
    }

    fun deleteAvatarAsset(asset: AvatarAssetEntity) {
        if (asset.format == "BUILTIN") return
        viewModelScope.launch {
            assetStorage.deleteLocalFile(asset.filePath)
            dao.deleteAvatarAsset(asset.id)
            if (activePersona.value?.avatarAssetId == asset.id) {
                activePersona.value?.let { dao.upsertPersona(it.copy(avatarAssetId = "builtin_nova")) }
            }
            showToast("Removed ${asset.name}")
        }
    }

    fun importVoicePack(uri: Uri) {
        viewModelScope.launch {
            _transient.value = _transient.value.copy(isImportingAsset = true)
            assetStorage.importVoicePack(uri).fold(
                onSuccess = { inspected ->
                    dao.upsertVoicePack(inspected.pack)
                    activePersona.value?.let { persona ->
                        dao.upsertPersona(persona.copy(voicePackId = inspected.pack.id))
                    }
                    showToast(inspected.summary)
                },
                onFailure = { err ->
                    _transient.value = _transient.value.copy(
                        errorBanner = err.localizedMessage ?: "Failed to import voice pack."
                    )
                }
            )
            _transient.value = _transient.value.copy(isImportingAsset = false)
        }
    }

    fun saveVoicePack(pack: VoicePackEntity) {
        viewModelScope.launch {
            dao.upsertVoicePack(pack)
            showToast("Saved voice pack: ${pack.name}")
        }
    }

    fun equipVoicePack(packId: String) {
        val persona = activePersona.value ?: return
        viewModelScope.launch {
            dao.upsertPersona(persona.copy(voicePackId = packId))
            showToast("Voice pack assigned to ${persona.name}")
        }
    }

    fun previewVoicePack(pack: VoicePackEntity) {
        updateAgentState(AgentState.SPEAKING)
        voiceManager.previewVoicePack(pack)
    }

    fun deleteVoicePack(pack: VoicePackEntity) {
        if (pack.id.startsWith("voice_offline_")) return
        viewModelScope.launch {
            assetStorage.deleteLocalFile(pack.localPackPath)
            dao.deleteVoicePack(pack.id)
            showToast("Deleted voice pack: ${pack.name}")
        }
    }

    // --- Personas & Encrypted Memory Vault ---

    fun selectPersona(personaId: Long) {
        viewModelScope.launch {
            prefsRepo.updateEngineSettings { it.copy(activePersonaId = personaId) }
        }
    }

    fun savePersona(persona: PersonaEntity) {
        viewModelScope.launch {
            val savedId = dao.upsertPersona(persona)
            prefsRepo.updateEngineSettings { it.copy(activePersonaId = if (persona.id == 0L) savedId else persona.id) }
            showToast("Saved persona: ${persona.name}")
        }
    }

    fun deletePersona(persona: PersonaEntity) {
        if (personas.value.size <= 1) {
            showToast("Keep at least one active companion persona.")
            return
        }
        viewModelScope.launch {
            dao.deletePersona(persona.id)
            val fallbackId = personas.value.firstOrNull { it.id != persona.id }?.id ?: 1L
            prefsRepo.updateEngineSettings { it.copy(activePersonaId = fallbackId) }
        }
    }

    fun addMemory(category: String, content: String, scopeToActivePersona: Boolean) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            dao.upsertMemory(
                MemoryFactEntity(
                    personaId = if (scopeToActivePersona) activePersona.value?.id else null,
                    category = category,
                    encryptedContent = crypto.encrypt(trimmed),
                    isPinned = true
                )
            )
            showToast("Encrypted & stored in private vault")
        }
    }

    fun toggleMemoryPinned(memory: DecryptedMemory) {
        viewModelScope.launch {
            dao.setMemoryPinned(memory.id, !memory.isPinned)
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            dao.deleteMemory(id)
        }
    }

    fun setVaultPinAndLock(pin: String) {
        if (pin.length < 4) {
            showToast("PIN must be at least 4 digits.")
            return
        }
        viewModelScope.launch {
            val hash = crypto.hashPin(pin)
            prefsRepo.updateEngineSettings { it.copy(vaultPinHash = hash, vaultLocked = true) }
            showToast("Private vault locked")
        }
    }

    fun lockVaultNow() {
        viewModelScope.launch {
            prefsRepo.updateEngineSettings { it.copy(vaultLocked = true) }
        }
    }

    fun unlockVault(pin: String): Boolean {
        val stored = engineSettings.value.vaultPinHash
        val ok = stored.isEmpty() || crypto.hashPin(pin) == stored
        if (ok) {
            viewModelScope.launch {
                prefsRepo.updateEngineSettings { it.copy(vaultLocked = false) }
            }
        }
        return ok
    }

    // --- KTheme Customization ---

    fun setPalette(palette: KThemePalette) {
        viewModelScope.launch { prefsRepo.updateThemeConfig { it.copy(palette = palette) } }
    }

    fun setLayoutPreset(preset: KLayoutPreset) {
        viewModelScope.launch { prefsRepo.updateThemeConfig { it.copy(layoutPreset = preset) } }
    }

    fun setCornerStyle(cornerStyle: KCornerStyle) {
        viewModelScope.launch { prefsRepo.updateThemeConfig { it.copy(cornerStyle = cornerStyle) } }
    }

    fun setDensity(density: KDensity) {
        viewModelScope.launch { prefsRepo.updateThemeConfig { it.copy(density = density) } }
    }

    fun setHudOpacity(opacity: Float) {
        viewModelScope.launch { prefsRepo.updateThemeConfig { it.copy(hudOpacity = opacity) } }
    }

    fun setShowTelemetry(show: Boolean) {
        viewModelScope.launch { prefsRepo.updateThemeConfig { it.copy(showTelemetryOverlay = show) } }
    }

    // --- Hybrid AI Engine & Multi-Provider Management (Ollama, On-Device, Gemini, ChatGPT, Claude, Muse, Custom) ---

    fun updateEngineSettings(transform: (EngineSettings) -> EngineSettings) {
        viewModelScope.launch { prefsRepo.updateEngineSettings(transform) }
    }

    fun setRoutingMode(mode: RoutingMode) {
        updateEngineSettings { it.copy(routingMode = mode) }
    }

    fun selectActiveProvider(providerId: String) {
        updateEngineSettings { it.copy(activeProviderId = providerId) }
    }

    fun toggleProviderEnabled(provider: AiProviderEntity, enabled: Boolean) {
        viewModelScope.launch {
            dao.upsertAiProvider(provider.copy(isEnabled = enabled))
        }
    }

    fun saveAiProvider(
        existingId: String?,
        name: String,
        type: AiProviderType,
        baseUrl: String,
        modelId: String,
        plainApiKey: String,
        supportsVision: Boolean,
        isLocal: Boolean,
        isEnabled: Boolean
    ) {
        viewModelScope.launch {
            val id = existingId ?: "provider_${UUID.randomUUID().toString().take(8)}"
            val existing = aiProviders.value.firstOrNull { it.id == id }
            val encryptedKey = when {
                plainApiKey == KEEP_EXISTING_KEY_SENTINEL -> existing?.encryptedApiKey.orEmpty()
                plainApiKey.isBlank() -> ""
                else -> crypto.encrypt(plainApiKey.trim())
            }
            val entity = AiProviderEntity(
                id = id,
                name = name.trim().ifBlank { type.displayName },
                providerType = type.name,
                baseUrl = baseUrl.trim().ifBlank { type.defaultBaseUrl },
                modelId = modelId.trim().ifBlank { type.defaultModel },
                encryptedApiKey = encryptedKey,
                supportsVision = supportsVision,
                isLocal = isLocal,
                isEnabled = isEnabled,
                priorityOrder = existing?.priorityOrder ?: (aiProviders.value.size + 1)
            )
            dao.upsertAiProvider(entity)
            showToast("Saved AI source: ${entity.name}")
        }
    }

    fun deleteCustomProvider(provider: AiProviderEntity) {
        if (provider.id in BUILTIN_PROVIDER_IDS) return
        viewModelScope.launch {
            dao.deleteAiProvider(provider.id)
            if (engineSettings.value.activeProviderId == provider.id) {
                selectActiveProvider("provider_gemini")
            }
            showToast("Removed provider: ${provider.name}")
        }
    }

    fun testProvider(provider: AiProviderEntity) {
        viewModelScope.launch {
            _transient.value = _transient.value.copy(
                testingProviderIds = _transient.value.testingProviderIds + provider.id
            )
            val result = aiRouter.testProviderConnection(provider, engineSettings.value.localLlmFilePath)
            _transient.value = _transient.value.copy(
                testingProviderIds = _transient.value.testingProviderIds - provider.id,
                providerTestResults = _transient.value.providerTestResults + (provider.id to result)
            )
        }
    }

    fun importLocalLlmFile(uri: Uri) {
        viewModelScope.launch {
            _transient.value = _transient.value.copy(isImportingAsset = true)
            assetStorage.importLocalLlmFile(uri).fold(
                onSuccess = { res ->
                    prefsRepo.updateEngineSettings {
                        it.copy(localLlmFilePath = res.filePath, localLlmFileName = res.fileName)
                    }
                    showToast("On-device LLM ready: ${res.fileName} (${AssetStorageManager.formatFileSize(res.sizeBytes)})")
                },
                onFailure = { err ->
                    _transient.value = _transient.value.copy(
                        errorBanner = err.localizedMessage ?: "Failed to import local LLM file."
                    )
                }
            )
            _transient.value = _transient.value.copy(isImportingAsset = false)
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
        aiRouter.release()
    }

    companion object {
        const val KEEP_EXISTING_KEY_SENTINEL = "__KEEP_EXISTING__"
        val BUILTIN_PROVIDER_IDS = setOf(
            "provider_ollama",
            "provider_ondevice",
            "provider_gemini",
            "provider_chatgpt",
            "provider_claude",
            "provider_muse"
        )
    }
}

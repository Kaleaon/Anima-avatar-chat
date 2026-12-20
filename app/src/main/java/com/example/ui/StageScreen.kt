package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.avatar.AgentState
import com.example.avatar.AvatarExpression
import com.example.avatar.AvatarStageView
import com.example.ui.theme.KLayoutPreset
import com.example.ui.theme.KTheme
import com.example.vision.CameraVisionPiP

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StageScreen(
    viewModel: CompanionViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = KTheme.tokens
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val settings by viewModel.engineSettings.collectAsStateWithLifecycle()
    val persona by viewModel.activePersona.collectAsStateWithLifecycle()
    val avatarAsset by viewModel.activeAvatarAsset.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val visemeWeights by viewModel.visemeWeights.collectAsStateWithLifecycle()
    val manualOverrides by viewModel.manualMorphOverrides.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val micAmplitude by viewModel.micAmplitude.collectAsStateWithLifecycle()
    val speechAmplitude by viewModel.speechAmplitude.collectAsStateWithLifecycle()
    val transient by viewModel.transient.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var chatExpanded by remember { mutableStateOf(false) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleVoiceListening()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleVisionMode(true)
        }
    }

    fun requestOrToggleVoice() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            viewModel.toggleVoiceListening()
        } else {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun requestOrToggleVision() {
        if (transient.visionModeActive) {
            viewModel.toggleVisionMode(false)
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            viewModel.toggleVisionMode(true)
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val stageContent: @Composable (Modifier) -> Unit = { stageMod ->
        Box(modifier = stageMod) {
            AvatarStageView(
                modelFilePath = avatarAsset?.filePath?.takeIf { it.isNotBlank() },
                avatarStyleKey = avatarAsset?.styleKey ?: "builtin_nova",
                agentState = transient.agentState,
                visemeWeights = visemeWeights,
                speechAudioAmplitude = speechAmplitude,
                micAmplitude = micAmplitude,
                manualOverrides = manualOverrides,
                lipSyncEngine = viewModel.lipSyncEngine,
                onStageTap = { viewModel.onStageTapped() },
                onLoadedMorphTargets = { viewModel.onDiscoveredMorphTargets(it) },
                modifier = Modifier.fillMaxSize()
            )

            // CameraX Vision Picture-in-Picture Overlay
            if (transient.visionModeActive) {
                CameraVisionPiP(
                    onCaptureBitmap = { bmp -> viewModel.attachVisionSnapshot(bmp) },
                    onClose = { viewModel.toggleVisionMode(false) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 68.dp, end = 12.dp)
                )
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (themeConfig.layoutPreset) {
            KLayoutPreset.CINEMATIC_HUD -> {
                stageContent(Modifier.fillMaxSize())

                // Top Linkpoint-style translucent telemetry pill
                if (themeConfig.showTelemetryOverlay) {
                    StageTelemetryHeader(
                        personaName = persona?.name ?: "Nova",
                        avatarName = avatarAsset?.name ?: "Built-in 3D",
                        agentState = transient.agentState,
                        backendBadge = transient.activeBackendBadge,
                        offlineLocked = settings.strictOfflinePrivacyLock,
                        visionActive = transient.visionModeActive,
                        onToggleVision = { requestOrToggleVision() },
                        onOpenRigInspector = { viewModel.setRigInspectorOpen(true) },
                        onToggleExpressions = { viewModel.toggleExpressionDeck() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xs)
                    )
                }

                // Bottom HUD Deck: Expression tray + expandable chat + voice/text composer
                Column(
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xs)
                ) {
                    StageBanners(
                        errorBanner = transient.errorBanner,
                        partialTranscript = partialTranscript,
                        pendingBitmap = transient.pendingVisionBitmap,
                        onDismissError = { viewModel.clearError() },
                        onClearBitmap = { viewModel.clearPendingVisionSnapshot() }
                    )

                    AnimatedVisibility(
                        visible = transient.expressionDeckOpen,
                        enter = slideInVertically { it / 2 } + fadeIn(),
                        exit = slideOutVertically { it / 2 } + fadeOut()
                    ) {
                        ExpressionPadDeck(onTrigger = { viewModel.triggerExpression(it) })
                    }

                    // Collapsible live transcript drawer
                    if (messages.isNotEmpty() || transient.streamingReply.isNotEmpty()) {
                        Surface(
                            shape = tokens.shapes.hudPanel,
                            color = tokens.extended.hudSurface,
                            border = BorderStroke(1.dp, tokens.extended.hudBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(tokens.spacing.xs)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (transient.streamingReply.isNotEmpty()) "STREAMING REPLY" else "TRANSCRIPT (${messages.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.colorScheme.primary,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                    Row {
                                        IconButton(
                                            onClick = { viewModel.clearActiveConversation() },
                                            modifier = Modifier.testTag("clear_chat_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteSweep,
                                                contentDescription = "Clear conversation",
                                                tint = tokens.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { chatExpanded = !chatExpanded },
                                            modifier = Modifier.testTag("toggle_chat_drawer")
                                        ) {
                                            Icon(
                                                imageVector = if (chatExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                                contentDescription = "Expand or collapse transcript",
                                                tint = tokens.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                TranscriptList(
                                    messages = messages,
                                    streamingReply = transient.streamingReply,
                                    vaultLocked = settings.vaultLocked,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = if (chatExpanded) 240.dp else 96.dp)
                                )
                            }
                        }
                    }

                    VoiceAndTextComposer(
                        inputText = inputText,
                        onInputChange = { inputText = it },
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        micAmplitude = micAmplitude,
                        onSend = {
                            viewModel.sendMessage(inputText)
                            inputText = ""
                        },
                        onToggleVoice = { requestOrToggleVoice() },
                        onBargeIn = { viewModel.interruptSpeechAndListen() },
                        onStopSpeaking = { viewModel.stopSpeakingOnly() }
                    )
                }
            }

            KLayoutPreset.SPLIT_CONSOLE -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.50f)
                    ) {
                        stageContent(Modifier.fillMaxSize())
                        if (themeConfig.showTelemetryOverlay) {
                            StageTelemetryHeader(
                                personaName = persona?.name ?: "Nova",
                                avatarName = avatarAsset?.name ?: "Built-in 3D",
                                agentState = transient.agentState,
                                backendBadge = transient.activeBackendBadge,
                                offlineLocked = settings.strictOfflinePrivacyLock,
                                visionActive = transient.visionModeActive,
                                onToggleVision = { requestOrToggleVision() },
                                onOpenRigInspector = { viewModel.setRigInspectorOpen(true) },
                                onToggleExpressions = { viewModel.toggleExpressionDeck() },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(tokens.spacing.xs)
                            )
                        }
                    }

                    // Lower docked console panel
                    Surface(
                        color = tokens.colorScheme.surface,
                        border = BorderStroke(1.dp, tokens.extended.hudBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.50f)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(tokens.spacing.sm)
                        ) {
                            ExpressionPadDeck(onTrigger = { viewModel.triggerExpression(it) })
                            StageBanners(
                                errorBanner = transient.errorBanner,
                                partialTranscript = partialTranscript,
                                pendingBitmap = transient.pendingVisionBitmap,
                                onDismissError = { viewModel.clearError() },
                                onClearBitmap = { viewModel.clearPendingVisionSnapshot() }
                            )
                            TranscriptList(
                                messages = messages,
                                streamingReply = transient.streamingReply,
                                vaultLocked = settings.vaultLocked,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                            VoiceAndTextComposer(
                                inputText = inputText,
                                onInputChange = { inputText = it },
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                micAmplitude = micAmplitude,
                                onSend = {
                                    viewModel.sendMessage(inputText)
                                    inputText = ""
                                },
                                onToggleVoice = { requestOrToggleVoice() },
                                onBargeIn = { viewModel.interruptSpeechAndListen() },
                                onStopSpeaking = { viewModel.stopSpeakingOnly() }
                            )
                        }
                    }
                }
            }

            KLayoutPreset.LCARS_DECK -> {
                // Asymmetric LCARS Command Deck inspired by KTheme's signature retro-future layout
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.colorScheme.background)
                        .padding(tokens.spacing.xs)
                ) {
                    // Left LCARS Command Elbow Column
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .width(74.dp)
                            .fillMaxHeight()
                    ) {
                        Surface(
                            shape = tokens.shapes.lcarsElbowTopLeft,
                            color = tokens.extended.lcarsPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomStart,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Text(
                                    text = "ANIMA",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.colorScheme.onPrimary
                                )
                            }
                        }

                        LcarsCommandBlock(
                            label = if (isListening) "LIVE" else "VOICE",
                            color = if (isListening) tokens.extended.stateListening else tokens.extended.lcarsSecondary,
                            textColor = tokens.colorScheme.onSecondary,
                            testTag = "lcars_voice_btn",
                            onClick = { requestOrToggleVoice() }
                        )
                        LcarsCommandBlock(
                            label = "VISION",
                            color = if (transient.visionModeActive) tokens.extended.stateVision else tokens.extended.lcarsTertiary,
                            textColor = tokens.colorScheme.onTertiary,
                            testTag = "lcars_vision_btn",
                            onClick = { requestOrToggleVision() }
                        )
                        LcarsCommandBlock(
                            label = "MOODS",
                            color = tokens.extended.lcarsPrimary,
                            textColor = tokens.colorScheme.onPrimary,
                            testTag = "lcars_moods_btn",
                            onClick = { viewModel.toggleExpressionDeck() }
                        )
                        LcarsCommandBlock(
                            label = "RIG",
                            color = tokens.extended.lcarsSecondary,
                            textColor = tokens.colorScheme.onSecondary,
                            testTag = "lcars_rig_btn",
                            onClick = { viewModel.setRigInspectorOpen(true) }
                        )
                        if (isSpeaking) {
                            LcarsCommandBlock(
                                label = "HALT",
                                color = tokens.colorScheme.error,
                                textColor = tokens.colorScheme.onError,
                                testTag = "lcars_bargein_btn",
                                onClick = { viewModel.interruptSpeechAndListen() }
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Surface(
                            shape = tokens.shapes.lcarsElbowBottomLeft,
                            color = tokens.extended.lcarsTertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = transient.agentState.name.take(4),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.colorScheme.onTertiary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Right LCARS Viewport + Console
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        // Top LCARS sweeping telemetry bar
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
                                    .background(tokens.extended.lcarsPrimary)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "${persona?.name?.uppercase() ?: "NOVA"} // ${transient.activeBackendBadge.ifBlank { "HYBRID READY" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.colorScheme.onPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Framed 3D Stage
                        Surface(
                            shape = tokens.shapes.hudPanel,
                            border = BorderStroke(1.5.dp, tokens.extended.lcarsPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.56f)
                        ) {
                            stageContent(Modifier.fillMaxSize())
                        }

                        AnimatedVisibility(visible = transient.expressionDeckOpen) {
                            ExpressionPadDeck(onTrigger = { viewModel.triggerExpression(it) })
                        }

                        StageBanners(
                            errorBanner = transient.errorBanner,
                            partialTranscript = partialTranscript,
                            pendingBitmap = transient.pendingVisionBitmap,
                            onDismissError = { viewModel.clearError() },
                            onClearBitmap = { viewModel.clearPendingVisionSnapshot() }
                        )

                        TranscriptList(
                            messages = messages,
                            streamingReply = transient.streamingReply,
                            vaultLocked = settings.vaultLocked,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.32f)
                        )

                        VoiceAndTextComposer(
                            inputText = inputText,
                            onInputChange = { inputText = it },
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            micAmplitude = micAmplitude,
                            onSend = {
                                viewModel.sendMessage(inputText)
                                inputText = ""
                            },
                            onToggleVoice = { requestOrToggleVoice() },
                            onBargeIn = { viewModel.interruptSpeechAndListen() },
                            onStopSpeaking = { viewModel.stopSpeakingOnly() }
                        )
                    }
                }
            }

            KLayoutPreset.MINIMAL_FOCUS -> {
                stageContent(Modifier.fillMaxSize())

                // Subtle floating top pill
                Surface(
                    shape = CircleShape,
                    color = tokens.extended.hudSurface,
                    border = BorderStroke(1.dp, tokens.extended.hudBorder),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(stateColorFor(transient.agentState))
                        )
                        Text(
                            text = "${persona?.name ?: "Nova"} · ${transient.agentState.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.colorScheme.onSurface
                        )
                    }
                }

                // Floating live caption + centered voice/barge-in orb
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    val caption = transient.streamingReply.ifBlank {
                        partialTranscript.ifBlank {
                            messages.lastOrNull()?.takeIf { !settings.vaultLocked }?.content.orEmpty()
                        }
                    }
                    if (caption.isNotBlank()) {
                        Surface(
                            shape = tokens.shapes.hudPanel,
                            color = tokens.extended.hudSurface,
                            border = BorderStroke(1.dp, tokens.extended.hudBorder)
                        ) {
                            Text(
                                text = caption,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { requestOrToggleVision() },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tokens.extended.hudSurface)
                                .testTag("focus_vision_button")
                        ) {
                            Icon(
                                imageVector = if (transient.visionModeActive) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                contentDescription = stringResource(R.string.cd_vision_toggle),
                                tint = if (transient.visionModeActive) tokens.extended.stateVision else tokens.colorScheme.onSurface
                            )
                        }

                        Surface(
                            onClick = {
                                if (isSpeaking) viewModel.interruptSpeechAndListen()
                                else requestOrToggleVoice()
                            },
                            shape = CircleShape,
                            color = if (isListening) tokens.extended.stateListening
                            else if (isSpeaking) tokens.colorScheme.error
                            else tokens.colorScheme.primary,
                            shadowElevation = 10.dp,
                            modifier = Modifier.testTag("focus_voice_orb")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(68.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isSpeaking -> Icons.Default.PanTool
                                        isListening -> Icons.Default.GraphicEq
                                        else -> Icons.Default.Mic
                                    },
                                    contentDescription = stringResource(R.string.cd_voice_toggle),
                                    tint = tokens.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.triggerExpression(AvatarExpression.WAVE) },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tokens.extended.hudSurface)
                                .testTag("focus_wave_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mood,
                                contentDescription = stringResource(R.string.cd_expressions_toggle),
                                tint = tokens.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }

    // Rig Morph-Target Inspector Sheet
    if (transient.rigInspectorOpen) {
        val inspectTargets = remember(transient.discoveredMorphTargets, avatarAsset) {
            transient.discoveredMorphTargets.ifEmpty {
                avatarAsset?.morphTargetList().orEmpty().ifEmpty {
                    listOf("jawOpen", "mouthSmile", "browInnerUp", "eyeBlinkLeft", "eyeBlinkRight")
                }
            }
        }
        ModalBottomSheet(
            onDismissRequest = { viewModel.setRigInspectorOpen(false) },
            containerColor = tokens.colorScheme.surface
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.sm)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = "3D Rig Blendshape Inspector",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.colorScheme.onSurface
                        )
                        Text(
                            text = "${avatarAsset?.name ?: "Built-in"} · ${inspectTargets.size} targets",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.colorScheme.primary
                        )
                    }
                    TextButton(onClick = { viewModel.lipSyncEngine.clearManualOverrides() }) {
                        Text("Reset")
                    }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    items(inspectTargets) { name ->
                        val value = manualOverrides[name] ?: 0f
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.colorScheme.onSurface
                                )
                                Text(
                                    text = "${(value * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.colorScheme.primary
                                )
                            }
                            Slider(
                                value = value,
                                onValueChange = { viewModel.lipSyncEngine.setManualMorphOverride(name, it) },
                                valueRange = 0f..1f
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun LcarsCommandBlock(
    label: String,
    color: Color,
    textColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp),
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StageTelemetryHeader(
    personaName: String,
    avatarName: String,
    agentState: AgentState,
    backendBadge: String,
    offlineLocked: Boolean,
    visionActive: Boolean,
    onToggleVision: () -> Unit,
    onOpenRigInspector: () -> Unit,
    onToggleExpressions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    Surface(
        shape = tokens.shapes.hudPanel,
        color = tokens.extended.hudSurface,
        border = BorderStroke(1.dp, tokens.extended.hudBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(stateColorFor(agentState))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = personaName,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (offlineLocked) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Strict offline privacy lock enabled",
                                tint = tokens.extended.success,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(agentState.label)
                            append(" · ")
                            append(backendBadge.ifBlank { avatarName })
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleVision,
                    modifier = Modifier.testTag("stage_vision_button")
                ) {
                    Icon(
                        imageVector = if (visionActive) Icons.Default.Videocam else Icons.Default.CameraAlt,
                        contentDescription = stringResource(R.string.cd_vision_toggle),
                        tint = if (visionActive) tokens.extended.stateVision else tokens.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onToggleExpressions,
                    modifier = Modifier.testTag("stage_expressions_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mood,
                        contentDescription = stringResource(R.string.cd_expressions_toggle),
                        tint = tokens.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenRigInspector,
                    modifier = Modifier.testTag("stage_rig_inspector_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(R.string.cd_rig_inspector),
                        tint = tokens.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressionPadDeck(
    onTrigger: (AvatarExpression) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        items(AvatarExpression.entries) { expr ->
            FilterChip(
                selected = false,
                onClick = { onTrigger(expr) },
                shape = tokens.shapes.chip,
                label = {
                    Text(
                        text = expr.label,
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                },
                modifier = Modifier.testTag("expr_pad_${expr.iconKey}")
            )
        }
    }
}

@Composable
private fun StageBanners(
    errorBanner: String?,
    partialTranscript: String,
    pendingBitmap: android.graphics.Bitmap?,
    onDismissError: () -> Unit,
    onClearBitmap: () -> Unit
) {
    val tokens = KTheme.tokens
    if (errorBanner != null) {
        Surface(
            shape = tokens.shapes.card,
            color = tokens.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            ) {
                Text(
                    text = errorBanner,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismissError) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss error",
                        tint = tokens.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
    if (partialTranscript.isNotBlank()) {
        Surface(
            shape = tokens.shapes.chip,
            color = tokens.extended.stateListening.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, tokens.extended.stateListening),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Hearing: \"$partialTranscript\"",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
    if (pendingBitmap != null) {
        Surface(
            shape = tokens.shapes.card,
            color = tokens.extended.hudSurface,
            border = BorderStroke(1.dp, tokens.extended.stateVision),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(8.dp)
            ) {
                Image(
                    bitmap = pendingBitmap.asImageBitmap(),
                    contentDescription = "Attached camera vision frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Text(
                    text = "Vision snapshot attached to next prompt",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.extended.stateVision,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClearBitmap) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove attached vision frame",
                        tint = tokens.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TranscriptList(
    messages: List<DecryptedChatMessage>,
    streamingReply: String,
    vaultLocked: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingReply.length) {
        val target = (messages.size + if (streamingReply.isNotEmpty()) 1 else 0) - 1
        if (target >= 0) {
            listState.animateScrollToItem(target)
        }
    }

    if (vaultLocked) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.padding(12.dp)
        ) {
            Text(
                text = "Vault locked — unlock in Vault tab to view encrypted history.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        items(messages, key = { it.id }) { msg ->
            val isUser = msg.role == "user"
            Column(
                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = tokens.shapes.card,
                    color = if (isUser) tokens.colorScheme.primaryContainer
                    else tokens.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = msg.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isUser) tokens.colorScheme.onPrimaryContainer else tokens.colorScheme.onSurface
                        )
                        if (msg.backendLabel.isNotBlank() || msg.hasVisionSnapshot) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = buildString {
                                    if (msg.hasVisionSnapshot) append("VISION · ")
                                    append(msg.backendLabel)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        if (streamingReply.isNotBlank()) {
            item(key = "streaming") {
                Surface(
                    shape = tokens.shapes.card,
                    color = tokens.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, tokens.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "$streamingReply▌",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceAndTextComposer(
    inputText: String,
    onInputChange: (String) -> Unit,
    isListening: Boolean,
    isSpeaking: Boolean,
    micAmplitude: Float,
    onSend: () -> Unit,
    onToggleVoice: () -> Unit,
    onBargeIn: () -> Unit,
    onStopSpeaking: () -> Unit
) {
    val tokens = KTheme.tokens
    Surface(
        shape = tokens.shapes.hudPanel,
        color = tokens.extended.hudSurface,
        border = BorderStroke(
            width = if (isListening) 1.8.dp else 1.dp,
            color = if (isListening) tokens.extended.stateListening else tokens.extended.hudBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            // Primary Voice / Barge-In Button (48dp+ touch target)
            Surface(
                onClick = { if (isSpeaking) onBargeIn() else onToggleVoice() },
                shape = CircleShape,
                color = when {
                    isSpeaking -> tokens.colorScheme.error
                    isListening -> tokens.extended.stateListening
                    else -> tokens.colorScheme.primary
                },
                modifier = Modifier.testTag("stage_voice_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isSpeaking -> Icons.Default.PanTool
                            isListening -> Icons.Default.GraphicEq
                            else -> Icons.Default.Mic
                        },
                        contentDescription = stringResource(
                            if (isSpeaking) R.string.cd_barge_in else R.string.cd_voice_toggle
                        ),
                        tint = tokens.colorScheme.onPrimary,
                        modifier = Modifier.size((22f + micAmplitude * 6f).dp)
                    )
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = if (isSpeaking) "Tap hand to barge-in or type…"
                        else stringResource(R.string.hint_message_input),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = tokens.shapes.chip,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.colorScheme.primary,
                    unfocusedBorderColor = tokens.colorScheme.outline.copy(alpha = 0.4f),
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("stage_message_input")
            )

            if (isSpeaking) {
                IconButton(
                    onClick = onStopSpeaking,
                    modifier = Modifier.testTag("stage_stop_tts_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop speaking",
                        tint = tokens.colorScheme.error
                    )
                }
            }

            IconButton(
                onClick = onSend,
                modifier = Modifier.testTag("stage_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.cd_send_message),
                    tint = tokens.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun stateColorFor(state: AgentState): Color {
    val ext = KTheme.tokens.extended
    return when (state) {
        AgentState.IDLE -> ext.stateIdle
        AgentState.LISTENING -> ext.stateListening
        AgentState.THINKING -> ext.stateThinking
        AgentState.SPEAKING -> ext.stateSpeaking
        AgentState.VISION -> ext.stateVision
    }
}

package com.example.avatar

import android.annotation.SuppressLint
import android.opengl.Matrix
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.KTheme
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Skybox
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import kotlinx.coroutines.delay
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "AvatarStageView"

@Volatile
private var avatarFilamentReady = false

private fun ensureFilamentUtilsReady(): Boolean {
    if (avatarFilamentReady) return true
    return try {
        Utils.init()
        avatarFilamentReady = true
        true
    } catch (t: Throwable) {
        Log.e(TAG, "Filament native init unavailable; falling back to interactive 3D Canvas", t)
        false
    }
}

/**
 * Holds discovered humanoid skeleton entities and their rest-pose 4x4 local matrices
 * so procedural bone transforms (head tracking, breathing, jaw articulation, waving)
 * compose smoothly without drifting over time.
 */
private data class SkeletalRigBinding(
    val headEntity: Int = 0,
    val headRestMatrix: FloatArray = FloatArray(16).also { Matrix.setIdentityM(it, 0) },
    val neckEntity: Int = 0,
    val neckRestMatrix: FloatArray = FloatArray(16).also { Matrix.setIdentityM(it, 0) },
    val spineEntity: Int = 0,
    val spineRestMatrix: FloatArray = FloatArray(16).also { Matrix.setIdentityM(it, 0) },
    val jawEntity: Int = 0,
    val jawRestMatrix: FloatArray = FloatArray(16).also { Matrix.setIdentityM(it, 0) },
    val rightArmEntity: Int = 0,
    val rightArmRestMatrix: FloatArray = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
)

/**
 * Tracks dynamically created Filament lighting entities for deterministic cleanup on disposal.
 */
private data class StudioLightRig(
    val keyLightEntity: Int,
    val fillLightEntity: Int,
    val rimLightEntity: Int,
    val indirectLight: IndirectLight,
    val skybox: Skybox
)

/**
 * Smooths incoming speech audio amplitudes (0f..1f) with fast attack and natural release,
 * blending live amplitude envelopes with viseme weights to drive both morph targets and jaw bones.
 */
private class ProceduralLipSyncMapper {
    private var smoothedAmp = 0f

    fun update(rawAudioAmplitude: Float, visemes: VisemeWeights, elapsedSec: Float, dt: Float): VisemeWeights {
        val targetAmp = rawAudioAmplitude.coerceIn(0f, 1f)
        val rate = if (targetAmp > smoothedAmp) 22f else 11f
        val alpha = (dt * rate).coerceIn(0f, 1f)
        smoothedAmp += (targetAmp - smoothedAmp) * alpha

        if (smoothedAmp < 0.015f) {
            return visemes
        }

        // Derive organic syllable variation across open/rounded/wide vowel channels from amplitude
        val openOsc = (0.55f + 0.45f * sin(elapsedSec * 14.5f)).coerceIn(0f, 1f)
        val roundOsc = (0.5f + 0.5f * cos(elapsedSec * 9.2f)).coerceIn(0f, 1f)
        val wideOsc = (0.5f + 0.5f * sin(elapsedSec * 11.8f + 1.1f)).coerceIn(0f, 1f)

        val ampJaw = (smoothedAmp * 0.92f).coerceIn(0f, 1f)
        val ampAa = (smoothedAmp * openOsc * 0.88f).coerceIn(0f, 1f)
        val ampOh = (smoothedAmp * roundOsc * 0.62f).coerceIn(0f, 1f)
        val ampEe = (smoothedAmp * wideOsc * 0.54f).coerceIn(0f, 1f)

        return visemes.copy(
            jawOpen = maxOf(visemes.jawOpen, ampJaw),
            aa = maxOf(visemes.aa, ampAa),
            oh = maxOf(visemes.oh, ampOh),
            ee = maxOf(visemes.ee, ampEe)
        )
    }
}

/**
 * Filament 3D stage Composable capable of rendering `.glb`, `.gltf`, and `.vrm` character models
 * with 3-point studio lighting + spherical-harmonics IBL, smooth skeletal bone transformations
 * (head/neck/spine/jaw/arm), and real-time procedural lip-sync driven by speech audio amplitudes
 * and phoneme viseme weights. Falls back seamlessly to the interactive built-in 3D rig when a
 * built-in companion is equipped or when Filament surface init is unavailable.
 */
@Composable
fun AvatarStageView(
    modelFilePath: String?,
    avatarStyleKey: String,
    agentState: AgentState,
    visemeWeights: VisemeWeights,
    speechAudioAmplitude: Float,
    micAmplitude: Float,
    manualOverrides: Map<String, Float>,
    lipSyncEngine: VisemeLipSyncEngine,
    onStageTap: () -> Unit,
    onLoadedMorphTargets: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    var filamentError by remember(modelFilePath) { mutableStateOf<String?>(null) }

    // 60fps animation heartbeat for breathing, blinking, expression smoothing, and viseme transitions
    LaunchedEffect(lipSyncEngine) {
        val startNanos = System.nanoTime()
        var lastNanos = startNanos
        while (true) {
            val now = System.nanoTime()
            val elapsed = (now - startNanos) / 1_000_000_000f
            val dt = (now - lastNanos) / 1_000_000_000f
            lastNanos = now
            lipSyncEngine.stepFrame(elapsed, dt)
            delay(16L)
        }
    }

    val auraColor = when (agentState) {
        AgentState.IDLE -> tokens.extended.stateIdle
        AgentState.LISTENING -> tokens.extended.stateListening
        AgentState.THINKING -> tokens.extended.stateThinking
        AgentState.SPEAKING -> tokens.extended.stateSpeaking
        AgentState.VISION -> tokens.extended.stateVision
    }

    val modelFile = remember(modelFilePath) {
        if (!modelFilePath.isNullOrBlank()) {
            File(modelFilePath).takeIf { it.exists() && it.length() > 16L }
        } else {
            null
        }
    }

    val canUseFilament = modelFile != null && filamentError == null && remember { ensureFilamentUtilsReady() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        tokens.extended.stageBackgroundTop,
                        tokens.extended.stageBackgroundBottom
                    )
                )
            )
            .testTag("avatar_stage_view")
    ) {
        if (canUseFilament && modelFile != null) {
            FilamentCharacterStageSurface(
                modelFile = modelFile,
                visemeWeights = visemeWeights,
                speechAudioAmplitude = speechAudioAmplitude,
                manualOverrides = manualOverrides,
                stageBackgroundColor = tokens.extended.stageBackgroundTop,
                fillAccentColor = tokens.colorScheme.primary,
                rimAuraColor = auraColor,
                onTap = onStageTap,
                onMorphTargetsDiscovered = onLoadedMorphTargets,
                onRenderError = { err -> filamentError = err },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            if (tokens.config.palette.isDark) {
                Image(
                    painter = painterResource(id = R.drawable.img_stage_backdrop_1797802036907),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.36f)
                )
            }

            // Fuse live speech amplitude into visemes for the built-in 3D holographic companion too
            val amplitudeBoostedWeights = remember(visemeWeights, speechAudioAmplitude) {
                if (speechAudioAmplitude > 0.02f) {
                    visemeWeights.copy(
                        jawOpen = maxOf(visemeWeights.jawOpen, (speechAudioAmplitude * 0.9f).coerceIn(0f, 1f)),
                        aa = maxOf(visemeWeights.aa, (speechAudioAmplitude * 0.75f).coerceIn(0f, 1f))
                    )
                } else {
                    visemeWeights
                }
            }

            BuiltInInteractive3DAvatarCanvas(
                avatarStyleKey = avatarStyleKey,
                agentState = agentState,
                visemeWeights = amplitudeBoostedWeights,
                manualOverrides = manualOverrides,
                micAmplitude = maxOf(micAmplitude, speechAudioAmplitude * 0.65f),
                onTap = onStageTap,
                modifier = Modifier.fillMaxSize()
            )

            if (filamentError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.colorScheme.errorContainer.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 140.dp, start = 16.dp, end = 16.dp)
                ) {
                    Text(
                        text = "3D Renderer Fallback: $filamentError",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun FilamentCharacterStageSurface(
    modelFile: File,
    visemeWeights: VisemeWeights,
    speechAudioAmplitude: Float,
    manualOverrides: Map<String, Float>,
    stageBackgroundColor: Color,
    fillAccentColor: Color,
    rimAuraColor: Color,
    onTap: () -> Unit,
    onMorphTargetsDiscovered: (List<String>) -> Unit,
    onRenderError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestWeights = remember { mutableStateOf(visemeWeights) }
    val latestSpeechAmp = remember { mutableStateOf(speechAudioAmplitude) }
    val latestOverrides = remember { mutableStateOf(manualOverrides) }
    val latestRimColor = remember { mutableStateOf(rimAuraColor) }

    latestWeights.value = visemeWeights
    latestSpeechAmp.value = speechAudioAmplitude
    latestOverrides.value = manualOverrides
    latestRimColor.value = rimAuraColor

    val morphIndexMap = remember(modelFile.absolutePath) { mutableMapOf<Int, List<String>>() }
    val lipSyncMapper = remember(modelFile.absolutePath) { ProceduralLipSyncMapper() }
    var skeletalRig by remember(modelFile.absolutePath) { mutableStateOf(SkeletalRigBinding()) }
    var modelViewerRef by remember { mutableStateOf<ModelViewer?>(null) }
    var lightRigRef by remember { mutableStateOf<StudioLightRig?>(null) }
    var frameCallbackRef by remember { mutableStateOf<Choreographer.FrameCallback?>(null) }

    DisposableEffect(modelFile.absolutePath) {
        onDispose {
            frameCallbackRef?.let { Choreographer.getInstance().removeFrameCallback(it) }
            frameCallbackRef = null
            val viewer = modelViewerRef
            val lights = lightRigRef
            if (viewer != null) {
                runCatching {
                    val engine = viewer.engine
                    if (lights != null) {
                        destroyStudioLighting(viewer, engine, lights)
                    }
                    viewer.destroyModel()
                }.onFailure { e ->
                    Log.w(TAG, "Error releasing Filament stage resources", e)
                }
            }
            lightRigRef = null
            modelViewerRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceView(ctx).apply {
                try {
                    val viewer = ModelViewer(this)
                    modelViewerRef = viewer

                    // 1. Setup 3-Point Studio Lighting + Ambient Spherical Harmonics IBL + KTheme Skybox
                    val studioLights = installStudioLighting(
                        viewer = viewer,
                        backgroundColor = stageBackgroundColor,
                        fillColor = fillAccentColor,
                        rimColor = rimAuraColor
                    )
                    lightRigRef = studioLights

                    // 2. Load .glb, .vrm (glTF 2.0 binary), or .gltf (+ external buffers/textures)
                    val bytes = modelFile.readBytes()
                    val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
                        put(bytes)
                        rewind()
                    }
                    if (modelFile.extension.equals("gltf", ignoreCase = true)) {
                        viewer.loadModelGltfAsync(buffer) { uri ->
                            val sibling = File(modelFile.parentFile, uri)
                            if (sibling.exists()) {
                                val data = sibling.readBytes()
                                ByteBuffer.allocateDirect(data.size).apply {
                                    put(data)
                                    rewind()
                                }
                            } else {
                                ByteBuffer.allocateDirect(0)
                            }
                        }
                    } else {
                        // Both .glb and .vrm share the glTF 2.0 binary container format
                        viewer.loadModelGlb(buffer)
                    }
                    viewer.transformToUnitCube()

                    // 3. Discover Morph Targets & Humanoid Skeletal Rig Bones
                    val discoveredNames = linkedSetOf<String>()
                    viewer.asset?.let { asset ->
                        val rm = viewer.engine.renderableManager
                        for (entity in asset.entities) {
                            if (rm.hasComponent(entity)) {
                                val inst = rm.getInstance(entity)
                                val count = rm.getMorphTargetCount(inst)
                                if (count > 0) {
                                    val rawNames = runCatching { asset.getMorphTargetNames(entity) }
                                        .getOrNull()
                                        .orEmpty()
                                    val names = (0 until count).map { idx ->
                                        rawNames.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: "morph_$idx"
                                    }
                                    morphIndexMap[entity] = names
                                    discoveredNames.addAll(names)
                                }
                            }
                        }
                        skeletalRig = discoverSkeletalBones(viewer.engine, asset)
                    }
                    onMorphTargetsDiscovered(discoveredNames.toList())

                    // 4. Touch Orbit / Zoom + Tap-to-Barge-In detection
                    var downX = 0f
                    var downY = 0f
                    setOnTouchListener { _, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                downX = event.x
                                downY = event.y
                            }
                            MotionEvent.ACTION_UP -> {
                                val dx = event.x - downX
                                val dy = event.y - downY
                                if (dx * dx + dy * dy < 320f) {
                                    onTap()
                                }
                            }
                        }
                        viewer.onTouchEvent(event)
                        true
                    }

                    // 5. Real-time Choreographer Frame Loop
                    val startNanos = System.nanoTime()
                    var prevNanos = startNanos
                    val rotScratch = FloatArray(16)
                    val outScratch = FloatArray(16)
                    val choreographer = Choreographer.getInstance()

                    val callback = object : Choreographer.FrameCallback {
                        override fun doFrame(frameTimeNanos: Long) {
                            choreographer.postFrameCallback(this)
                            try {
                                val elapsedSec = (frameTimeNanos - startNanos) / 1_000_000_000f
                                val dt = ((frameTimeNanos - prevNanos) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
                                prevNanos = frameTimeNanos

                                // Update rim light dynamically to reflect active AgentState aura
                                val lm = viewer.engine.lightManager
                                if (lm.hasComponent(studioLights.rimLightEntity)) {
                                    val c = latestRimColor.value
                                    lm.setColor(lm.getInstance(studioLights.rimLightEntity), c.red, c.green, c.blue)
                                }

                                // Step embedded glTF/VRM skeletal clip if present
                                viewer.animator?.let { anim ->
                                    if (anim.animationCount > 0) {
                                        anim.applyAnimation(0, elapsedSec)
                                        anim.updateBoneMatrices()
                                    }
                                }

                                // Fuse live speech audio amplitude with phoneme visemes
                                val fusedWeights = lipSyncMapper.update(
                                    rawAudioAmplitude = latestSpeechAmp.value,
                                    visemes = latestWeights.value,
                                    elapsedSec = elapsedSec,
                                    dt = dt
                                )

                                // Apply smooth procedural skeletal bone transforms (head, neck, spine, jaw, arm)
                                applyProceduralBoneTransforms(
                                    engine = viewer.engine,
                                    rig = skeletalRig,
                                    weights = fusedWeights,
                                    rotScratch = rotScratch,
                                    outScratch = outScratch
                                )

                                // Apply real-time morph-target weights across ARKit / Oculus / VRM channels
                                val asset = viewer.asset
                                if (asset != null && morphIndexMap.isNotEmpty()) {
                                    val rm = viewer.engine.renderableManager
                                    val overrides = latestOverrides.value
                                    for ((entity, names) in morphIndexMap) {
                                        if (rm.hasComponent(entity)) {
                                            val inst = rm.getInstance(entity)
                                            val outWeights = FloatArray(names.size) { i ->
                                                val name = names[i]
                                                overrides[name] ?: mapBlendshapeWeight(name, fusedWeights)
                                            }
                                            rm.setMorphWeights(inst, outWeights, 0)
                                        }
                                    }
                                }

                                viewer.render(frameTimeNanos)
                            } catch (e: Exception) {
                                Log.w(TAG, "Filament render frame warning", e)
                            }
                        }
                    }
                    frameCallbackRef = callback
                    choreographer.postFrameCallback(callback)
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to initialize Filament character stage", t)
                    onRenderError(t.localizedMessage ?: "Unsupported 3D character model")
                }
            }
        }
    )
}

/**
 * Installs a balanced 3-point studio lighting rig (Key + Fill + Reactive Rim)
 * alongside 1-band spherical harmonics ambient IBL and a KTheme-synced skybox.
 */
private fun installStudioLighting(
    viewer: ModelViewer,
    backgroundColor: Color,
    fillColor: Color,
    rimColor: Color
): StudioLightRig {
    val engine = viewer.engine
    val scene = viewer.scene
    val em = EntityManager.get()

    val skybox = Skybox.Builder()
        .color(backgroundColor.red, backgroundColor.green, backgroundColor.blue, 1.0f)
        .build(engine)
    scene.skybox = skybox

    // Spherical harmonics ambient IBL (1 band = 3 RGB floats) so PBR skin & cloth never clip dark
    val shIrradiance = floatArrayOf(0.85f, 0.88f, 0.94f)
    val indirectLight = IndirectLight.Builder()
        .irradiance(1, shIrradiance)
        .intensity(28_000f)
        .build(engine)
    scene.indirectLight = indirectLight

    // Key light: warm-neutral front-left upper directional light
    val keyEntity = em.create()
    LightManager.Builder(LightManager.Type.DIRECTIONAL)
        .color(1.0f, 0.97f, 0.93f)
        .intensity(88_000f)
        .direction(-0.48f, -0.72f, -0.50f)
        .castShadows(true)
        .build(engine, keyEntity)
    scene.addEntity(keyEntity)

    // Fill light: soft opposite-side fill tinted gently with active KTheme primary
    val fillEntity = em.create()
    LightManager.Builder(LightManager.Type.DIRECTIONAL)
        .color(
            (0.70f + fillColor.red * 0.30f).coerceIn(0f, 1f),
            (0.70f + fillColor.green * 0.30f).coerceIn(0f, 1f),
            (0.70f + fillColor.blue * 0.30f).coerceIn(0f, 1f)
        )
        .intensity(34_000f)
        .direction(0.65f, -0.25f, -0.55f)
        .castShadows(false)
        .build(engine, fillEntity)
    scene.addEntity(fillEntity)

    // Rim light: crisp rear backlight driven live by AgentState aura color
    val rimEntity = em.create()
    LightManager.Builder(LightManager.Type.DIRECTIONAL)
        .color(rimColor.red, rimColor.green, rimColor.blue)
        .intensity(46_000f)
        .direction(0.18f, -0.38f, 0.90f)
        .castShadows(false)
        .build(engine, rimEntity)
    scene.addEntity(rimEntity)

    return StudioLightRig(
        keyLightEntity = keyEntity,
        fillLightEntity = fillEntity,
        rimLightEntity = rimEntity,
        indirectLight = indirectLight,
        skybox = skybox
    )
}

private fun destroyStudioLighting(viewer: ModelViewer, engine: Engine, rig: StudioLightRig) {
    val scene = viewer.scene
    val em = EntityManager.get()
    listOf(rig.keyLightEntity, rig.fillLightEntity, rig.rimLightEntity).forEach { entity ->
        scene.removeEntity(entity)
        engine.destroyEntity(entity)
        em.destroy(entity)
    }
    scene.indirectLight = null
    engine.destroyIndirectLight(rig.indirectLight)
    scene.skybox = null
    engine.destroySkybox(rig.skybox)
}

/**
 * Inspects glTF / VRM node names to bind humanoid bones (head, neck, spine/chest, jaw, right arm)
 * and captures each bone's rest-pose local 4x4 transform matrix.
 */
private fun discoverSkeletalBones(engine: Engine, asset: FilamentAsset): SkeletalRigBinding {
    val tm = engine.transformManager
    var head = 0
    val headMat = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    var neck = 0
    val neckMat = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    var spine = 0
    val spineMat = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    var jaw = 0
    val jawMat = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    var rightArm = 0
    val rightArmMat = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    for (entity in asset.entities) {
        if (!tm.hasComponent(entity)) continue
        val rawName = runCatching { asset.getName(entity) }.getOrNull() ?: continue
        val n = rawName.lowercase()
        val inst = tm.getInstance(entity)

        when {
            head == 0 && (n == "head" || n.endsWith("_head") || n.endsWith(":head") || n.contains("bip_c_head")) -> {
                head = entity
                tm.getTransform(inst, headMat)
            }
            neck == 0 && (n == "neck" || n.endsWith("_neck") || n.endsWith(":neck") || n.contains("bip_c_neck")) -> {
                neck = entity
                tm.getTransform(inst, neckMat)
            }
            spine == 0 && (n.contains("upperchest") || n == "chest" || n == "spine2" || n == "spine1" || n.contains("bip_c_chest")) -> {
                spine = entity
                tm.getTransform(inst, spineMat)
            }
            jaw == 0 && (n == "jaw" || n.contains("jaw_") || n.endsWith("_jaw") || n.contains("chin")) -> {
                jaw = entity
                tm.getTransform(inst, jawMat)
            }
            rightArm == 0 && (n.contains("rightupperarm") || n.contains("bip_r_upperarm") || n.endsWith(":rightarm")) -> {
                rightArm = entity
                tm.getTransform(inst, rightArmMat)
            }
        }
    }

    return SkeletalRigBinding(
        headEntity = head,
        headRestMatrix = headMat,
        neckEntity = neck,
        neckRestMatrix = neckMat,
        spineEntity = spine,
        spineRestMatrix = spineMat,
        jawEntity = jaw,
        jawRestMatrix = jawMat,
        rightArmEntity = rightArm,
        rightArmRestMatrix = rightArmMat
    )
}

/**
 * Applies smooth, non-accumulating procedural bone rotations relative to each bone's rest matrix
 * inside a single Filament local transform transaction.
 */
private fun applyProceduralBoneTransforms(
    engine: Engine,
    rig: SkeletalRigBinding,
    weights: VisemeWeights,
    rotScratch: FloatArray,
    outScratch: FloatArray
) {
    val tm = engine.transformManager
    tm.openLocalTransformTransaction()
    try {
        // Spine/Chest subtle breathing pitch
        if (rig.spineEntity != 0 && tm.hasComponent(rig.spineEntity)) {
            val breathPitch = weights.breathingOffset * 1.8f
            Matrix.setRotateEulerM(rotScratch, 0, breathPitch, 0f, 0f)
            Matrix.multiplyMM(outScratch, 0, rig.spineRestMatrix, 0, rotScratch, 0)
            tm.setTransform(tm.getInstance(rig.spineEntity), outScratch)
        }

        // Neck carries 35% of head rotation for natural organic motion
        if (rig.neckEntity != 0 && tm.hasComponent(rig.neckEntity)) {
            Matrix.setRotateEulerM(
                rotScratch,
                0,
                weights.headPitch * 0.35f,
                weights.headYaw * 0.35f,
                weights.headRoll * 0.35f
            )
            Matrix.multiplyMM(outScratch, 0, rig.neckRestMatrix, 0, rotScratch, 0)
            tm.setTransform(tm.getInstance(rig.neckEntity), outScratch)
        }

        // Head carries remaining 65% rotation
        if (rig.headEntity != 0 && tm.hasComponent(rig.headEntity)) {
            Matrix.setRotateEulerM(
                rotScratch,
                0,
                weights.headPitch * 0.65f,
                weights.headYaw * 0.65f,
                weights.headRoll * 0.65f
            )
            Matrix.multiplyMM(outScratch, 0, rig.headRestMatrix, 0, rotScratch, 0)
            tm.setTransform(tm.getInstance(rig.headEntity), outScratch)
        }

        // Procedural Jaw Bone articulation (drives speech lip-sync even on models without morph targets)
        if (rig.jawEntity != 0 && tm.hasComponent(rig.jawEntity)) {
            val jawPitchDeg = (weights.jawOpen * 22f).coerceIn(0f, 26f)
            Matrix.setRotateEulerM(rotScratch, 0, jawPitchDeg, 0f, 0f)
            Matrix.multiplyMM(outScratch, 0, rig.jawRestMatrix, 0, rotScratch, 0)
            tm.setTransform(tm.getInstance(rig.jawEntity), outScratch)
        }

        // Greeting Wave gesture on Right Upper Arm bone
        if (rig.rightArmEntity != 0 && tm.hasComponent(rig.rightArmEntity) && abs(weights.wavePhase) > 0.01f) {
            val liftZ = -35f - weights.wavePhase * 28f
            val swayY = (weights.wavePhase - 0.5f) * 24f
            Matrix.setRotateEulerM(rotScratch, 0, 0f, swayY, liftZ)
            Matrix.multiplyMM(outScratch, 0, rig.rightArmRestMatrix, 0, rotScratch, 0)
            tm.setTransform(tm.getInstance(rig.rightArmEntity), outScratch)
        }
    } finally {
        tm.commitLocalTransformTransaction()
    }
}

private fun mapBlendshapeWeight(rawName: String, w: VisemeWeights): Float {
    val n = rawName.lowercase()
    return when {
        n.contains("jawopen") || n == "jaw_open" || n == "mouthopen" -> w.jawOpen
        n.contains("viseme_aa") || n == "aa" || n.contains("mth_a") || n == "a" -> w.aa
        n.contains("viseme_e") || n == "ee" || n.contains("mth_e") || n == "e" -> w.ee
        n.contains("viseme_i") || n == "ih" || n.contains("mth_i") || n == "i" -> w.ih
        n.contains("viseme_o") || n == "oh" || n.contains("mth_o") || n == "o" || n.contains("mouthfunnel") -> w.oh
        n.contains("viseme_u") || n == "ou" || n.contains("mth_u") || n == "u" || n.contains("mouthpucker") -> w.ou
        n.contains("viseme_ff") || n == "fv" -> w.fv
        n.contains("viseme_pp") || n == "mbp" || n.contains("mouthclose") -> w.mbp
        n.contains("smile") || n.contains("happy") || n.contains("joy") -> w.smile
        n.contains("blinkleft") || n.contains("blink_l") -> w.blinkLeft
        n.contains("blinkright") || n.contains("blink_r") -> w.blinkRight
        n.contains("blink") -> maxOf(w.blinkLeft, w.blinkRight)
        n.contains("brow") -> w.browUp
        else -> 0f
    }.coerceIn(0f, 1f)
}

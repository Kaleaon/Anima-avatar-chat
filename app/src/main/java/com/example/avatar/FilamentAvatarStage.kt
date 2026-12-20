package com.example.avatar

import android.annotation.SuppressLint
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.KTheme
import com.google.android.filament.Filament
import com.google.android.filament.Skybox
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import kotlinx.coroutines.delay
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "FilamentAvatarStage"

@Volatile
private var filamentInitialized = false

private fun ensureFilamentInitialized(): Boolean {
    if (filamentInitialized) return true
    return try {
        Utils.init()
        filamentInitialized = true
        true
    } catch (t: Throwable) {
        Log.e(TAG, "Filament native init failed; using interactive 3D Canvas renderer", t)
        false
    }
}

/**
 * Interactive 3D avatar stage supporting:
 * 1. Native Google Filament PBR rendering for imported rigged .glb/.gltf/.vrm files
 *    with real-time ARKit/Oculus/VRM morph-target lip-sync & skeletal animations.
 * 2. High-craft built-in 3D holographic companion rig (Nova / Sol / Custom) rendered
 *    at 60fps with drag-orbit, pinch-zoom, eye tracking, blinking, and phoneme lip-sync.
 */
@Composable
fun InteractiveAvatarStage(
    modelFilePath: String?,
    avatarStyleKey: String,
    agentState: AgentState,
    visemeWeights: VisemeWeights,
    manualOverrides: Map<String, Float>,
    micAmplitude: Float,
    lipSyncEngine: VisemeLipSyncEngine,
    onStageTap: () -> Unit,
    onLoadedMorphTargets: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    var filamentError by remember(modelFilePath) { mutableStateOf<String?>(null) }

    // Drive 60fps animation frame loop for lip-sync, breathing, blinking, and expression smoothing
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

    val customModelFile = remember(modelFilePath) {
        if (!modelFilePath.isNullOrBlank()) File(modelFilePath).takeIf { it.exists() && it.length() > 16 } else null
    }

    val useFilament = customModelFile != null && filamentError == null && remember { ensureFilamentInitialized() }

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
            .testTag("avatar_3d_stage")
    ) {
        if (useFilament && customModelFile != null) {
            FilamentRiggedModelView(
                modelFile = customModelFile,
                visemeWeights = visemeWeights,
                manualOverrides = manualOverrides,
                backgroundColor = tokens.extended.stageBackgroundTop,
                onTap = onStageTap,
                onMorphTargetsDiscovered = onLoadedMorphTargets,
                onRenderError = { err -> filamentError = err },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Subtle studio backdrop texture for dark KTheme families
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

            BuiltInInteractive3DAvatarCanvas(
                avatarStyleKey = avatarStyleKey,
                agentState = agentState,
                visemeWeights = visemeWeights,
                manualOverrides = manualOverrides,
                micAmplitude = micAmplitude,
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
private fun FilamentRiggedModelView(
    modelFile: File,
    visemeWeights: VisemeWeights,
    manualOverrides: Map<String, Float>,
    backgroundColor: Color,
    onTap: () -> Unit,
    onMorphTargetsDiscovered: (List<String>) -> Unit,
    onRenderError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestWeights = remember { mutableStateOf(visemeWeights) }
    val latestOverrides = remember { mutableStateOf(manualOverrides) }
    latestWeights.value = visemeWeights
    latestOverrides.value = manualOverrides

    val morphIndexMap = remember(modelFile.absolutePath) { mutableMapOf<Int, List<String>>() }
    var modelViewerRef by remember { mutableStateOf<ModelViewer?>(null) }
    var frameCallbackRef by remember { mutableStateOf<Choreographer.FrameCallback?>(null) }

    DisposableEffect(modelFile.absolutePath) {
        onDispose {
            frameCallbackRef?.let { Choreographer.getInstance().removeFrameCallback(it) }
            frameCallbackRef = null
            try {
                modelViewerRef?.destroyModel()
            } catch (e: Exception) {
                Log.w(TAG, "Error cleaning up Filament model", e)
            }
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

                    // Match KTheme stage color
                    val skybox = Skybox.Builder()
                        .color(
                            backgroundColor.red,
                            backgroundColor.green,
                            backgroundColor.blue,
                            1.0f
                        )
                        .build(viewer.engine)
                    viewer.scene.skybox = skybox

                    val bytes = modelFile.readBytes()
                    val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
                        put(bytes)
                        rewind()
                    }

                    // .vrm files are glTF 2.0 binary containers, loaded cleanly via loadModelGlb
                    if (modelFile.extension.equals("gltf", ignoreCase = true)) {
                        viewer.loadModelGltfAsync(buffer) { uri ->
                            val sibling = File(modelFile.parentFile, uri)
                            if (sibling.exists()) {
                                val b = sibling.readBytes()
                                ByteBuffer.allocateDirect(b.size).apply {
                                    put(b)
                                    rewind()
                                }
                            } else {
                                ByteBuffer.allocateDirect(0)
                            }
                        }
                    } else {
                        viewer.loadModelGlb(buffer)
                    }
                    viewer.transformToUnitCube()

                    // Inspect morph targets across entities for lip-sync mapping
                    val discoveredNames = linkedSetOf<String>()
                    viewer.asset?.let { asset ->
                        val rm = viewer.engine.renderableManager
                        for (entity in asset.entities) {
                            if (rm.hasComponent(entity)) {
                                val inst = rm.getInstance(entity)
                                val count = rm.getMorphTargetCount(inst)
                                if (count > 0) {
                                    val rawNames = runCatching { asset.getMorphTargetNames(entity) }.getOrNull().orEmpty()
                                    val names = (0 until count).map { idx ->
                                        rawNames.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: "morph_$idx"
                                    }
                                    morphIndexMap[entity] = names
                                    discoveredNames.addAll(names)
                                }
                            }
                        }
                    }
                    onMorphTargetsDiscovered(discoveredNames.toList())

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

                    val startTime = System.nanoTime()
                    val choreographer = Choreographer.getInstance()
                    val callback = object : Choreographer.FrameCallback {
                        override fun doFrame(frameTimeNanos: Long) {
                            choreographer.postFrameCallback(this)
                            try {
                                val seconds = (frameTimeNanos - startTime) / 1_000_000_000f
                                viewer.animator?.let { anim ->
                                    if (anim.animationCount > 0) {
                                        anim.applyAnimation(0, seconds)
                                        anim.updateBoneMatrices()
                                    }
                                }

                                // Drive live ARKit/Oculus/VRM morph targets from VisemeLipSyncEngine
                                val asset = viewer.asset
                                if (asset != null && morphIndexMap.isNotEmpty()) {
                                    val rm = viewer.engine.renderableManager
                                    val w = latestWeights.value
                                    val overrides = latestOverrides.value
                                    for ((entity, names) in morphIndexMap) {
                                        if (rm.hasComponent(entity)) {
                                            val inst = rm.getInstance(entity)
                                            val outWeights = FloatArray(names.size) { i ->
                                                val name = names[i]
                                                overrides[name] ?: mapMorphNameToWeight(name, w)
                                            }
                                            rm.setMorphWeights(inst, outWeights, 0)
                                        }
                                    }
                                }
                                viewer.render(frameTimeNanos)
                            } catch (e: Exception) {
                                Log.w(TAG, "Frame render exception", e)
                            }
                        }
                    }
                    frameCallbackRef = callback
                    choreographer.postFrameCallback(callback)
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to load Filament 3D model", t)
                    onRenderError(t.localizedMessage ?: "Unsupported 3D asset")
                }
            }
        }
    )
}

private fun mapMorphNameToWeight(rawName: String, w: VisemeWeights): Float {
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

/**
 * Interactive 3D perspective-projected holographic avatar stage for built-in companions
 * (Nova / Sol / Custom) with full drag-orbit, pinch-zoom, eye tracking, blinking,
 * phoneme-driven viseme mouth deformation, and state-reactive orbital rings.
 */
@Composable
internal fun BuiltInInteractive3DAvatarCanvas(
    avatarStyleKey: String,
    agentState: AgentState,
    visemeWeights: VisemeWeights,
    manualOverrides: Map<String, Float>,
    micAmplitude: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KTheme.tokens
    var userYawDeg by remember { mutableFloatStateOf(0f) }
    var userPitchDeg by remember { mutableFloatStateOf(0f) }
    var userZoom by remember { mutableFloatStateOf(1f) }

    val smoothYaw by animateFloatAsState(
        targetValue = (userYawDeg + visemeWeights.headYaw).coerceIn(-45f, 45f),
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.78f),
        label = "avatarYaw"
    )
    val smoothPitch by animateFloatAsState(
        targetValue = (userPitchDeg + visemeWeights.headPitch).coerceIn(-30f, 30f),
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.78f),
        label = "avatarPitch"
    )

    val auraColor = when (agentState) {
        AgentState.IDLE -> tokens.extended.stateIdle
        AgentState.LISTENING -> tokens.extended.stateListening
        AgentState.THINKING -> tokens.extended.stateThinking
        AgentState.SPEAKING -> tokens.extended.stateSpeaking
        AgentState.VISION -> tokens.extended.stateVision
    }

    val isWarmRig = avatarStyleKey == "builtin_sol"
    val primaryRigColor = if (isWarmRig) Color(0xFFE8A598) else tokens.colorScheme.primary
    val secondaryRigColor = if (isWarmRig) Color(0xFFF3D5B5) else tokens.colorScheme.secondary
    val skinToneBase = if (isWarmRig) Color(0xFF422634) else Color(0xFF152638)
    val skinToneHighlight = if (isWarmRig) Color(0xFF6B3E52) else Color(0xFF23425E)

    val effectiveJaw = (manualOverrides["jawOpen"] ?: visemeWeights.jawOpen).coerceIn(0f, 1f)
    val effectiveSmile = (manualOverrides["mouthSmile"] ?: visemeWeights.smile).coerceIn(0f, 1f)
    val effectiveBrow = (manualOverrides["browInnerUp"] ?: visemeWeights.browUp).coerceIn(0f, 1f)
    val effectiveBlinkL = (manualOverrides["eyeBlinkLeft"] ?: visemeWeights.blinkLeft).coerceIn(0f, 1f)
    val effectiveBlinkR = (manualOverrides["eyeBlinkRight"] ?: visemeWeights.blinkRight).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    userYawDeg = (userYawDeg + pan.x * 0.22f).coerceIn(-38f, 38f)
                    userPitchDeg = (userPitchDeg + pan.y * 0.18f).coerceIn(-24f, 24f)
                    userZoom = (userZoom * zoom).coerceIn(0.75f, 1.45f)
                }
            }
            .pointerInput(onTap) {
                detectTapGestures(
                    onDoubleTap = {
                        userYawDeg = 0f
                        userPitchDeg = 0f
                        userZoom = 1f
                    },
                    onTap = { onTap() }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val minDim = minOf(w, h)
        val scale = (minDim / 420f) * userZoom
        val center = Offset(w * 0.5f, h * 0.43f + visemeWeights.breathingOffset * 5f * scale)

        val yawRad = (smoothYaw * PI / 180.0).toFloat()
        val pitchRad = (smoothPitch * PI / 180.0).toFloat()
        val parallaxX = sin(yawRad) * 42f * scale
        val parallaxY = sin(pitchRad) * 28f * scale

        // 1. Volumetric Stage Halo & Reactive Audio Ring
        val audioBoost = (micAmplitude * 26f + effectiveJaw * 18f) * scale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    auraColor.copy(alpha = 0.28f + effectiveJaw * 0.12f),
                    auraColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = center,
                radius = 195f * scale + audioBoost
            ),
            radius = 195f * scale + audioBoost,
            center = center
        )

        // 2. Orbital Holographic Telemetry Rings (3D tilted ellipses)
        drawOrbitalRing(
            center = center,
            rx = 148f * scale + audioBoost * 0.3f,
            ry = 48f * scale,
            rotationDeg = -18f + smoothYaw * 0.35f,
            color = auraColor.copy(alpha = 0.42f),
            strokeWidth = 2.2f * scale
        )
        drawOrbitalRing(
            center = center,
            rx = 132f * scale,
            ry = 40f * scale,
            rotationDeg = 22f - smoothYaw * 0.45f,
            color = secondaryRigColor.copy(alpha = 0.32f),
            strokeWidth = 1.6f * scale
        )

        // 3. Bust / Shoulders Silhouette with 3D Shoulder Parallax
        val shoulderCenter = Offset(center.x - parallaxX * 0.22f, center.y + 132f * scale)
        val bustPath = Path().apply {
            moveTo(shoulderCenter.x - 110f * scale, shoulderCenter.y + 68f * scale)
            quadraticTo(
                shoulderCenter.x - 95f * scale,
                shoulderCenter.y - 26f * scale,
                shoulderCenter.x - 28f * scale,
                shoulderCenter.y - 34f * scale
            )
            lineTo(shoulderCenter.x + 28f * scale, shoulderCenter.y - 34f * scale)
            quadraticTo(
                shoulderCenter.x + 95f * scale,
                shoulderCenter.y - 26f * scale,
                shoulderCenter.x + 110f * scale,
                shoulderCenter.y + 68f * scale
            )
            close()
        }
        drawPath(
            path = bustPath,
            brush = Brush.verticalGradient(
                colors = listOf(skinToneHighlight, skinToneBase.copy(alpha = 0.92f)),
                startY = shoulderCenter.y - 40f * scale,
                endY = shoulderCenter.y + 70f * scale
            )
        )
        drawPath(
            path = bustPath,
            color = primaryRigColor.copy(alpha = 0.65f),
            style = Stroke(width = 2.2f * scale, join = StrokeJoin.Round)
        )

        // Collarbone luminous seam
        drawLine(
            color = auraColor.copy(alpha = 0.72f),
            start = Offset(shoulderCenter.x - 52f * scale, shoulderCenter.y + 8f * scale),
            end = Offset(shoulderCenter.x, shoulderCenter.y + 24f * scale),
            strokeWidth = 2.5f * scale,
            cap = StrokeCap.Round
        )
        drawLine(
            color = auraColor.copy(alpha = 0.72f),
            start = Offset(shoulderCenter.x + 52f * scale, shoulderCenter.y + 8f * scale),
            end = Offset(shoulderCenter.x, shoulderCenter.y + 24f * scale),
            strokeWidth = 2.5f * scale,
            cap = StrokeCap.Round
        )

        // Neck column
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(skinToneBase, skinToneHighlight),
                startY = center.y + 66f * scale,
                endY = center.y + 112f * scale
            ),
            topLeft = Offset(center.x - 22f * scale - parallaxX * 0.1f, center.y + 64f * scale),
            size = Size(44f * scale, 48f * scale),
            cornerRadius = CornerRadius(14f * scale, 14f * scale)
        )

        // 4. Sculpted 3D Head Geometry with Roll & Jaw Articulation
        rotate(degrees = visemeWeights.headRoll, pivot = center) {
            val headWidth = 148f * scale
            val headHeight = 186f * scale + effectiveJaw * 10f * scale
            val headTopLeft = Offset(
                center.x - headWidth * 0.5f + parallaxX * 0.18f,
                center.y - headHeight * 0.52f + parallaxY * 0.18f
            )

            val headPath = Path().apply {
                val cx = headTopLeft.x + headWidth * 0.5f
                val topY = headTopLeft.y
                val bottomY = headTopLeft.y + headHeight
                val leftX = headTopLeft.x
                val rightX = headTopLeft.x + headWidth
                val jawShift = effectiveJaw * 7f * scale

                moveTo(cx, topY)
                cubicTo(
                    rightX + 8f * scale, topY + headHeight * 0.04f,
                    rightX + 4f * scale, topY + headHeight * 0.54f,
                    rightX - 16f * scale, topY + headHeight * 0.78f
                )
                quadraticTo(
                    cx + 26f * scale, bottomY - 4f * scale + jawShift,
                    cx, bottomY + jawShift
                )
                quadraticTo(
                    cx - 26f * scale, bottomY - 4f * scale + jawShift,
                    leftX + 16f * scale, topY + headHeight * 0.78f
                )
                cubicTo(
                    leftX - 4f * scale, topY + headHeight * 0.54f,
                    leftX - 8f * scale, topY + headHeight * 0.04f,
                    cx, topY
                )
                close()
            }

            // Faceted PBR-inspired metallic gradient fill
            drawPath(
                path = headPath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        skinToneHighlight,
                        skinToneBase,
                        skinToneBase.copy(alpha = 0.96f)
                    ),
                    center = Offset(
                        center.x - 24f * scale + parallaxX * 0.5f,
                        center.y - 36f * scale + parallaxY * 0.5f
                    ),
                    radius = 155f * scale
                )
            )
            // Rim light outline
            drawPath(
                path = headPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryRigColor.copy(alpha = 0.95f),
                        secondaryRigColor.copy(alpha = 0.45f),
                        auraColor.copy(alpha = 0.85f)
                    ),
                    start = Offset(headTopLeft.x, headTopLeft.y),
                    end = Offset(headTopLeft.x + headWidth, headTopLeft.y + headHeight)
                ),
                style = Stroke(width = 2.6f * scale, join = StrokeJoin.Round)
            )

            // Crown / Visor geometric accent lines
            val faceCenter = Offset(center.x + parallaxX * 0.55f, center.y + parallaxY * 0.45f)
            val crownPath = Path().apply {
                moveTo(faceCenter.x - 52f * scale, faceCenter.y - 54f * scale)
                lineTo(faceCenter.x - 22f * scale, faceCenter.y - 68f * scale)
                lineTo(faceCenter.x + 22f * scale, faceCenter.y - 68f * scale)
                lineTo(faceCenter.x + 52f * scale, faceCenter.y - 54f * scale)
            }
            drawPath(
                path = crownPath,
                color = primaryRigColor.copy(alpha = 0.55f),
                style = Stroke(width = 2.0f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 5. Expressive Eyebrows
            val browLift = effectiveBrow * 11f * scale
            val leftBrowY = faceCenter.y - 31f * scale - browLift
            val rightBrowY = faceCenter.y - 31f * scale - browLift
            drawLine(
                color = primaryRigColor,
                start = Offset(faceCenter.x - 44f * scale, leftBrowY + 3f * scale),
                end = Offset(faceCenter.x - 14f * scale, leftBrowY - effectiveBrow * 3f * scale),
                strokeWidth = 3.2f * scale,
                cap = StrokeCap.Round
            )
            drawLine(
                color = primaryRigColor,
                start = Offset(faceCenter.x + 14f * scale, rightBrowY - effectiveBrow * 3f * scale),
                end = Offset(faceCenter.x + 44f * scale, rightBrowY + 3f * scale),
                strokeWidth = 3.2f * scale,
                cap = StrokeCap.Round
            )

            // 6. Luminous Expressive Eyes with Blinking & Gaze Tracking
            drawRigEye(
                eyeCenter = Offset(faceCenter.x - 29f * scale, faceCenter.y - 10f * scale),
                scale = scale,
                blinkAmount = effectiveBlinkL,
                gazeX = sin(yawRad) * 5f * scale,
                gazeY = sin(pitchRad) * 3.5f * scale,
                irisColor = auraColor
            )
            drawRigEye(
                eyeCenter = Offset(faceCenter.x + 29f * scale, faceCenter.y - 10f * scale),
                scale = scale,
                blinkAmount = effectiveBlinkR,
                gazeX = sin(yawRad) * 5f * scale,
                gazeY = sin(pitchRad) * 3.5f * scale,
                irisColor = auraColor
            )

            // Subtle sculpted nose bridge
            val nosePath = Path().apply {
                moveTo(faceCenter.x, faceCenter.y - 4f * scale)
                lineTo(faceCenter.x + parallaxX * 0.08f, faceCenter.y + 18f * scale)
                lineTo(faceCenter.x - 5f * scale + parallaxX * 0.08f, faceCenter.y + 21f * scale)
            }
            drawPath(
                path = nosePath,
                color = primaryRigColor.copy(alpha = 0.45f),
                style = Stroke(width = 2f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 7. Real-Time Phoneme-to-Viseme Animated Mouth
            val mouthCenter = Offset(faceCenter.x, faceCenter.y + 44f * scale + effectiveJaw * 4f * scale)
            val mouthWidth = (
                36f +
                    visemeWeights.ee * 12f +
                    effectiveSmile * 14f -
                    visemeWeights.oh * 12f -
                    visemeWeights.ou * 15f
                ).coerceIn(16f, 56f) * scale
            val mouthOpenHeight = (
                2.5f +
                    effectiveJaw * 24f +
                    visemeWeights.aa * 10f +
                    visemeWeights.oh * 11f -
                    visemeWeights.mbp * 12f
                ).coerceIn(1.5f, 34f) * scale
            val cornerLift = effectiveSmile * 10f * scale

            val mouthPath = Path().apply {
                moveTo(mouthCenter.x - mouthWidth * 0.5f, mouthCenter.y - cornerLift * 0.6f)
                quadraticTo(
                    mouthCenter.x,
                    mouthCenter.y - mouthOpenHeight * 0.42f,
                    mouthCenter.x + mouthWidth * 0.5f,
                    mouthCenter.y - cornerLift * 0.6f
                )
                quadraticTo(
                    mouthCenter.x,
                    mouthCenter.y + mouthOpenHeight * 0.95f + cornerLift * 0.2f,
                    mouthCenter.x - mouthWidth * 0.5f,
                    mouthCenter.y - cornerLift * 0.6f
                )
                close()
            }

            if (mouthOpenHeight > 5f * scale) {
                drawPath(
                    path = mouthPath,
                    color = Color(0xFF070C14).copy(alpha = 0.85f)
                )
                // Inner luminous vocal core pulse when speaking
                drawOval(
                    color = auraColor.copy(alpha = (0.35f + effectiveJaw * 0.45f).coerceIn(0f, 0.85f)),
                    topLeft = Offset(mouthCenter.x - mouthWidth * 0.28f, mouthCenter.y - mouthOpenHeight * 0.12f),
                    size = Size(mouthWidth * 0.56f, mouthOpenHeight * 0.48f)
                )
            }
            drawPath(
                path = mouthPath,
                color = primaryRigColor,
                style = Stroke(width = 2.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // 8. Greeting Wave Halo Indicator when WAVE expression is active
        if (visemeWeights.wavePhase > 0.05f) {
            val handPos = Offset(
                center.x + 115f * scale,
                center.y + 42f * scale - visemeWeights.wavePhase * 28f * scale
            )
            drawCircle(
                color = auraColor.copy(alpha = 0.35f * visemeWeights.wavePhase),
                radius = 22f * scale,
                center = handPos
            )
            drawCircle(
                color = primaryRigColor.copy(alpha = 0.85f),
                radius = 9f * scale,
                center = handPos
            )
        }
    }
}

private fun DrawScope.drawOrbitalRing(
    center: Offset,
    rx: Float,
    ry: Float,
    rotationDeg: Float,
    color: Color,
    strokeWidth: Float
) {
    rotate(degrees = rotationDeg, pivot = center) {
        drawOval(
            color = color,
            topLeft = Offset(center.x - rx, center.y - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = strokeWidth)
        )
    }
}

private fun DrawScope.drawRigEye(
    eyeCenter: Offset,
    scale: Float,
    blinkAmount: Float,
    gazeX: Float,
    gazeY: Float,
    irisColor: Color
) {
    val openness = (1f - blinkAmount).coerceIn(0.06f, 1f)
    val rx = 15f * scale
    val ry = 10.5f * scale * openness

    if (openness < 0.16f) {
        drawLine(
            color = irisColor,
            start = Offset(eyeCenter.x - rx, eyeCenter.y),
            end = Offset(eyeCenter.x + rx, eyeCenter.y),
            strokeWidth = 3f * scale,
            cap = StrokeCap.Round
        )
        return
    }

    drawOval(
        color = Color(0xFF0A1420),
        topLeft = Offset(eyeCenter.x - rx, eyeCenter.y - ry),
        size = Size(rx * 2f, ry * 2f)
    )
    val irisCenter = Offset(eyeCenter.x + gazeX, eyeCenter.y + gazeY * openness)
    val irisRadius = (6.8f * scale).coerceAtMost(ry * 0.92f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, irisColor, irisColor.copy(alpha = 0.4f)),
            center = irisCenter,
            radius = irisRadius * 1.4f
        ),
        radius = irisRadius,
        center = irisCenter
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.9f),
        radius = (2.1f * scale).coerceAtMost(irisRadius * 0.4f),
        center = Offset(irisCenter.x - 2.2f * scale, irisCenter.y - 2.2f * scale)
    )
    drawOval(
        color = irisColor.copy(alpha = 0.85f),
        topLeft = Offset(eyeCenter.x - rx, eyeCenter.y - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = 2.0f * scale)
    )
}

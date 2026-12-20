package com.example.avatar

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AgentState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    VISION("Vision Active")
}

enum class AvatarExpression(val label: String, val iconKey: String) {
    NEUTRAL("Calm", "neutral"),
    HAPPY("Happy", "happy"),
    LAUGH("Joy", "laugh"),
    SURPRISED("Surprised", "surprised"),
    PENSIVE("Pensive", "pensive"),
    WINK("Wink", "wink"),
    NOD("Nod", "nod"),
    WAVE("Greet", "wave")
}

@Immutable
data class VisemeWeights(
    val aa: Float = 0f,
    val ee: Float = 0f,
    val ih: Float = 0f,
    val oh: Float = 0f,
    val ou: Float = 0f,
    val fv: Float = 0f,
    val mbp: Float = 0f,
    val jawOpen: Float = 0f,
    val smile: Float = 0.12f,
    val blinkLeft: Float = 0f,
    val blinkRight: Float = 0f,
    val browUp: Float = 0f,
    val headYaw: Float = 0f,
    val headPitch: Float = 0f,
    val headRoll: Float = 0f,
    val breathingOffset: Float = 0f,
    val wavePhase: Float = 0f
)

/**
 * Phoneme-to-viseme and procedural expression driver inspired by TalkMateAI,
 * talking-avatar-with-ai (Rhubarb visemes), and Duix-Mobile motion states.
 */
class VisemeLipSyncEngine {

    private val _weights = MutableStateFlow(VisemeWeights())
    val weights: StateFlow<VisemeWeights> = _weights.asStateFlow()

    @Volatile
    private var targetAa = 0f
    @Volatile
    private var targetEe = 0f
    @Volatile
    private var targetIh = 0f
    @Volatile
    private var targetOh = 0f
    @Volatile
    private var targetOu = 0f
    @Volatile
    private var targetFv = 0f
    @Volatile
    private var targetMbp = 0f
    @Volatile
    private var targetJaw = 0f

    @Volatile
    private var activeExpression: AvatarExpression = AvatarExpression.NEUTRAL
    @Volatile
    private var activeAgentState: AgentState = AgentState.IDLE
    @Volatile
    private var expressionStartedMs: Long = 0L
    @Volatile
    private var speechActive: Boolean = false
    @Volatile
    private var currentWord: String = ""
    @Volatile
    private var wordStartedMs: Long = 0L

    // Manual rig inspector overrides keyed by morph target name
    private val _manualOverrides = MutableStateFlow<Map<String, Float>>(emptyMap())
    val manualOverrides: StateFlow<Map<String, Float>> = _manualOverrides.asStateFlow()

    private var nextBlinkTimeSec = 2.8f
    private var blinkTimerSec = 0f

    fun setAgentState(state: AgentState) {
        activeAgentState = state
        if (state != AgentState.SPEAKING) {
            speechActive = false
            clearMouthTargets()
        }
    }

    fun triggerExpression(expression: AvatarExpression) {
        activeExpression = expression
        expressionStartedMs = System.currentTimeMillis()
    }

    fun setManualMorphOverride(name: String, weight: Float) {
        val current = _manualOverrides.value.toMutableMap()
        if (weight <= 0.005f) {
            current.remove(name)
        } else {
            current[name] = weight.coerceIn(0f, 1f)
        }
        _manualOverrides.value = current
    }

    fun clearManualOverrides() {
        _manualOverrides.value = emptyMap()
    }

    fun onSpeechWordBoundary(word: String) {
        speechActive = true
        currentWord = word.lowercase()
        wordStartedMs = System.currentTimeMillis()
        applyWordToVisemes(currentWord, 0)
    }

    fun onAudioAmplitude(rmsNormalized: Float) {
        if (!speechActive) return
        val level = rmsNormalized.coerceIn(0f, 1f)
        targetJaw = (targetJaw * 0.5f + level * 0.65f).coerceIn(0f, 1f)
    }

    fun onSpeechFinished() {
        speechActive = false
        currentWord = ""
        clearMouthTargets()
    }

    private fun clearMouthTargets() {
        targetAa = 0f
        targetEe = 0f
        targetIh = 0f
        targetOh = 0f
        targetOu = 0f
        targetFv = 0f
        targetMbp = 0f
        targetJaw = 0f
    }

    /**
     * Step animation smoothly at display frame rate (~60fps).
     */
    fun stepFrame(elapsedSeconds: Float, deltaSeconds: Float) {
        val dt = deltaSeconds.coerceIn(0.001f, 0.08f)

        // Advance phoneme window inside current spoken word for fluid syllable motion
        if (speechActive) {
            if (currentWord.isNotEmpty()) {
                val msInWord = (System.currentTimeMillis() - wordStartedMs).coerceAtLeast(0L)
                val charIdx = ((msInWord / 68L).toInt()).coerceIn(0, currentWord.lastIndex)
                applyWordToVisemes(currentWord, charIdx)
            } else {
                // Synthetic cadence fallback when TTS engine doesn't fire onRangeStart
                val pulse = ((sin(elapsedSeconds * 16.0) + sin(elapsedSeconds * 9.5) * 0.5 + 1.5) / 3.0).toFloat()
                targetJaw = (pulse * 0.72f).coerceIn(0f, 0.85f)
                targetAa = (pulse * 0.65f).coerceIn(0f, 0.8f)
                targetOh = ((1f - pulse) * 0.35f).coerceIn(0f, 0.5f)
                targetEe = (sin(elapsedSeconds * 11.0).toFloat().coerceAtLeast(0f) * 0.4f)
            }
        }

        // Natural blinking cadence
        blinkTimerSec += dt
        var autoBlink = 0f
        if (blinkTimerSec >= nextBlinkTimeSec) {
            val blinkPhase = (blinkTimerSec - nextBlinkTimeSec) / 0.16f
            if (blinkPhase < 1f) {
                autoBlink = sin(blinkPhase * PI).toFloat().coerceIn(0f, 1f)
            } else {
                blinkTimerSec = 0f
                nextBlinkTimeSec = 2.6f + ((elapsedSeconds * 1.37f) % 2.9f)
            }
        }

        // Expression target curves
        val exprAgeSec = (System.currentTimeMillis() - expressionStartedMs) / 1000f
        if (activeExpression != AvatarExpression.NEUTRAL && exprAgeSec > 4.2f && !speechActive) {
            activeExpression = AvatarExpression.NEUTRAL
        }

        var targetSmile = 0.14f
        var targetBrow = 0f
        var targetBlinkL = autoBlink
        var targetBlinkR = autoBlink
        var targetYaw = sin(elapsedSeconds * 0.55f) * 4.5f
        var targetPitch = cos(elapsedSeconds * 0.42f) * 2.5f
        var targetRoll = sin(elapsedSeconds * 0.38f) * 1.8f
        var wavePhase = 0f

        when (activeAgentState) {
            AgentState.LISTENING -> {
                targetPitch -= 4f
                targetBrow = 0.28f
                targetSmile = 0.22f
            }
            AgentState.THINKING -> {
                targetYaw += 11f
                targetPitch -= 7f
                targetRoll += 5f
                targetBrow = 0.35f
                targetSmile = 0.05f
            }
            AgentState.SPEAKING -> {
                targetPitch += sin(elapsedSeconds * 3.8f) * 3.5f
                targetYaw += sin(elapsedSeconds * 1.9f) * 4.0f
                targetSmile = 0.28f
            }
            AgentState.VISION -> {
                targetPitch -= 3f
                targetBrow = 0.42f
                targetSmile = 0.30f
            }
            AgentState.IDLE -> Unit
        }

        when (activeExpression) {
            AvatarExpression.HAPPY -> {
                targetSmile = 0.85f
                targetBrow = 0.25f
            }
            AvatarExpression.LAUGH -> {
                targetSmile = 1.0f
                targetBrow = 0.45f
                if (!speechActive) targetJaw = 0.38f + sin(elapsedSeconds * 14f) * 0.14f
            }
            AvatarExpression.SURPRISED -> {
                targetBrow = 0.95f
                targetSmile = 0.1f
                if (!speechActive) {
                    targetOh = 0.72f
                    targetJaw = 0.58f
                }
            }
            AvatarExpression.PENSIVE -> {
                targetYaw += 14f
                targetPitch -= 8f
                targetRoll -= 7f
                targetSmile = 0.0f
                targetBrow = 0.42f
            }
            AvatarExpression.WINK -> {
                targetBlinkR = 1.0f
                targetBlinkL = 0.0f
                targetSmile = 0.75f
                targetRoll += 6f
            }
            AvatarExpression.NOD -> {
                targetPitch += sin(exprAgeSec * 9f) * 12f
                targetSmile = 0.55f
            }
            AvatarExpression.WAVE -> {
                wavePhase = (sin(exprAgeSec * 10f) * 0.5f + 0.5f).coerceIn(0f, 1f)
                targetRoll += sin(exprAgeSec * 5f) * 7f
                targetSmile = 0.78f
            }
            AvatarExpression.NEUTRAL -> Unit
        }

        val cur = _weights.value
        val mouthLerp = (dt * 18f).coerceIn(0f, 1f)
        val faceLerp = (dt * 9f).coerceIn(0f, 1f)
        val blinkLerp = (dt * 28f).coerceIn(0f, 1f)

        _weights.value = VisemeWeights(
            aa = lerp(cur.aa, targetAa, mouthLerp),
            ee = lerp(cur.ee, targetEe, mouthLerp),
            ih = lerp(cur.ih, targetIh, mouthLerp),
            oh = lerp(cur.oh, targetOh, mouthLerp),
            ou = lerp(cur.ou, targetOu, mouthLerp),
            fv = lerp(cur.fv, targetFv, mouthLerp),
            mbp = lerp(cur.mbp, targetMbp, mouthLerp),
            jawOpen = lerp(cur.jawOpen, targetJaw, mouthLerp),
            smile = lerp(cur.smile, targetSmile, faceLerp),
            blinkLeft = lerp(cur.blinkLeft, targetBlinkL, blinkLerp),
            blinkRight = lerp(cur.blinkRight, targetBlinkR, blinkLerp),
            browUp = lerp(cur.browUp, targetBrow, faceLerp),
            headYaw = lerp(cur.headYaw, targetYaw, faceLerp),
            headPitch = lerp(cur.headPitch, targetPitch, faceLerp),
            headRoll = lerp(cur.headRoll, targetRoll, faceLerp),
            breathingOffset = sin(elapsedSeconds * 1.45f),
            wavePhase = wavePhase
        )
    }

    private fun applyWordToVisemes(word: String, index: Int) {
        clearMouthTargets()
        val ch = word.getOrNull(index) ?: return
        when (ch) {
            'a' -> {
                targetAa = 0.85f
                targetJaw = 0.72f
            }
            'e' -> {
                targetEe = 0.82f
                targetJaw = 0.42f
            }
            'i', 'y' -> {
                targetIh = 0.76f
                targetJaw = 0.34f
            }
            'o' -> {
                targetOh = 0.85f
                targetJaw = 0.64f
            }
            'u', 'w' -> {
                targetOu = 0.84f
                targetJaw = 0.46f
            }
            'f', 'v' -> {
                targetFv = 0.78f
                targetJaw = 0.22f
            }
            'm', 'b', 'p' -> {
                targetMbp = 0.90f
                targetJaw = 0.08f
            }
            in 'a'..'z' -> {
                targetIh = 0.38f
                targetJaw = 0.32f
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        fun inferExpressionFromReply(text: String): AvatarExpression {
            val lower = text.lowercase()
            return when {
                listOf("haha", "lol", "hilarious", "funny", "😄", "😂").any { it in lower } -> AvatarExpression.LAUGH
                listOf("wow", "whoa", "amazing", "incredible", "surpris", "😮").any { it in lower } -> AvatarExpression.SURPRISED
                listOf("hello", "hey ", "hi ", "welcome", "good morning", "good evening").any { it in lower } -> AvatarExpression.WAVE
                listOf("hmm", "consider", "let's think", "interesting", "analyz", "ponder").any { it in lower } -> AvatarExpression.PENSIVE
                listOf("glad", "happy", "great", "love", "awesome", "wonderful", "sure!", "😊").any { it in lower } -> AvatarExpression.HAPPY
                else -> AvatarExpression.NOD
            }
        }
    }
}

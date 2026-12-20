package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.avatar.VisemeLipSyncEngine
import com.example.data.VoicePackEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

private const val TAG = "VoicePipelineManager"

data class SystemVoiceOption(
    val name: String,
    val localeTag: String,
    val isOffline: Boolean
)

/**
 * Manages hands-free speech recognition, live mic VAD barge-in interruption,
 * local offline Android TextToSpeech with word-boundary viseme timing,
 * self-hosted Kokoro/Piper LAN TTS synthesis, and imported voice pack sample playback.
 */
class VoicePipelineManager(
    private val context: Context,
    private val lipSyncEngine: VisemeLipSyncEngine,
    private val scope: CoroutineScope
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ttsHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var bargeInJob: Job? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _micAmplitude = MutableStateFlow(0f)
    val micAmplitude: StateFlow<Float> = _micAmplitude.asStateFlow()

    private val _speechAmplitude = MutableStateFlow(0f)
    val speechAmplitude: StateFlow<Float> = _speechAmplitude.asStateFlow()

    private var speechEnvelopeJob: Job? = null

    private val _availableOfflineVoices = MutableStateFlow<List<SystemVoiceOption>>(emptyList())
    val availableOfflineVoices: StateFlow<List<SystemVoiceOption>> = _availableOfflineVoices.asStateFlow()

    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onSpeechCompleted: (() -> Unit)? = null
    private var onBargeInTriggered: (() -> Unit)? = null
    private var onVoiceError: ((String) -> Unit)? = null

    private var activeSpokenText: String = ""

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            if (ttsReady) {
                refreshAvailableVoices()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                        startSpeechEnvelopePulse()
                    }

                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        val safeStart = start.coerceIn(0, activeSpokenText.length)
                        val safeEnd = end.coerceIn(safeStart, activeSpokenText.length)
                        val word = activeSpokenText.substring(safeStart, safeEnd).trim()
                        if (word.isNotEmpty()) {
                            lipSyncEngine.onSpeechWordBoundary(word)
                            val vowelEnergy = word.count { it.lowercaseChar() in "aeiouy" }.toFloat() /
                                word.length.coerceAtLeast(1)
                            val amp = (0.42f + vowelEnergy * 0.55f).coerceIn(0.35f, 0.98f)
                            _speechAmplitude.value = amp
                            lipSyncEngine.onAudioAmplitude(amp)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        stopSpeechEnvelopePulse()
                        stopBargeInMonitor()
                        lipSyncEngine.onSpeechFinished()
                        onSpeechCompleted?.invoke()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        stopSpeechEnvelopePulse()
                        stopBargeInMonitor()
                        lipSyncEngine.onSpeechFinished()
                    }
                })
            }
        }
    }

    fun refreshAvailableVoices() {
        val engine = tts ?: return
        runCatching {
            val voices = engine.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired }
                .sortedBy { it.locale.toLanguageTag() }
                .take(30)
                .map { v ->
                    SystemVoiceOption(
                        name = v.name,
                        localeTag = v.locale.toLanguageTag(),
                        isOffline = !v.isNetworkConnectionRequired
                    )
                }
            _availableOfflineVoices.value = voices
        }
    }

    fun setCallbacks(
        onTranscript: (String) -> Unit,
        onCompleted: () -> Unit,
        onBargeIn: () -> Unit,
        onError: (String) -> Unit
    ) {
        onFinalTranscript = onTranscript
        onSpeechCompleted = onCompleted
        onBargeInTriggered = onBargeIn
        onVoiceError = onError
    }

    fun startListening() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            onVoiceError?.invoke("Microphone permission is needed for hands-free voice chat.")
            return
        }
        stopSpeaking()
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onVoiceError?.invoke("On-device speech recognition service is unavailable on this device.")
                return@post
            }
            runCatching {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _partialTranscript.value = ""
                    }

                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _micAmplitude.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _micAmplitude.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _micAmplitude.value = 0f
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech heard — tap mic to try again."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out."
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                            else -> "Speech recognizer error ($error)"
                        }
                        if (error != SpeechRecognizer.ERROR_CLIENT) {
                            onVoiceError?.invoke(msg)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _micAmplitude.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull().orEmpty().trim()
                        _partialTranscript.value = ""
                        if (spoken.isNotEmpty()) {
                            onFinalTranscript?.invoke(spoken)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                }
                recognizer.startListening(intent)
                _isListening.value = true
            }.onFailure { e ->
                _isListening.value = false
                onVoiceError?.invoke(e.localizedMessage ?: "Failed to start microphone listener.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            }
            _isListening.value = false
            _micAmplitude.value = 0f
            _partialTranscript.value = ""
        }
    }

    fun speak(
        text: String,
        voicePack: VoicePackEntity,
        enableBargeIn: Boolean,
        bargeInSensitivity: Float
    ) {
        val clean = text
            .replace(Regex("[*#`_]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) return

        stopSpeaking()
        activeSpokenText = clean

        if (voicePack.sourceType == "SELF_HOSTED_TTS_API" && voicePack.ttsEndpointUrl.isNotBlank()) {
            scope.launch {
                val ok = playSelfHostedTts(clean, voicePack, enableBargeIn, bargeInSensitivity)
                if (!ok) {
                    speakWithLocalAndroidTts(clean, voicePack, enableBargeIn, bargeInSensitivity)
                }
            }
        } else {
            speakWithLocalAndroidTts(clean, voicePack, enableBargeIn, bargeInSensitivity)
        }
    }

    private fun speakWithLocalAndroidTts(
        cleanText: String,
        voicePack: VoicePackEntity,
        enableBargeIn: Boolean,
        bargeInSensitivity: Float
    ) {
        val engine = tts
        if (!ttsReady || engine == null) {
            onVoiceError?.invoke("Offline Text-to-Speech engine is initializing…")
            return
        }
        val locale = Locale.forLanguageTag(voicePack.localeTag.ifBlank { "en-US" })
        engine.language = locale
        if (voicePack.systemVoiceName.isNotBlank()) {
            engine.voices?.firstOrNull { it.name == voicePack.systemVoiceName }?.let {
                engine.voice = it
            }
        }
        engine.setPitch(voicePack.pitch.coerceIn(0.5f, 1.8f))
        engine.setSpeechRate(voicePack.speechRate.coerceIn(0.5f, 1.8f))

        _isSpeaking.value = true
        lipSyncEngine.onSpeechWordBoundary(cleanText.substringBefore(' '))
        if (enableBargeIn) {
            startBargeInMonitor(bargeInSensitivity)
        }
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "anima_${UUID.randomUUID()}")
    }

    private suspend fun playSelfHostedTts(
        text: String,
        voicePack: VoicePackEntity,
        enableBargeIn: Boolean,
        bargeInSensitivity: Float
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("model", voicePack.ttsModelName.ifBlank { "kokoro" })
                .put("input", text)
                .put("voice", voicePack.ttsVoiceId.ifBlank { "af_sky" })
                .put("response_format", "mp3")

            val req = Request.Builder()
                .url(voicePack.ttsEndpointUrl)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val audioBytes = ttsHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.bytes() ?: error("Empty TTS audio")
            }

            val tmpFile = File(context.cacheDir, "tts_${System.currentTimeMillis()}.mp3")
            tmpFile.writeBytes(audioBytes)
            withContext(Dispatchers.Main) {
                playAudioFileWithLipSync(tmpFile.absolutePath, text, enableBargeIn, bargeInSensitivity)
            }
            true
        }.getOrElse { e ->
            Log.w(TAG, "Self-hosted TTS unreachable, falling back to local Android TTS", e)
            false
        }
    }

    fun previewVoicePack(voicePack: VoicePackEntity) {
        if (voicePack.sampleAudioPath.isNotBlank() && File(voicePack.sampleAudioPath).exists()) {
            playAudioFileWithLipSync(
                filePath = voicePack.sampleAudioPath,
                caption = "Voice pack sample preview ready on Anima stage.",
                enableBargeIn = false,
                bargeInSensitivity = 0.6f
            )
        } else {
            speak(
                text = "Hello! I am using the ${voicePack.name} voice profile, synced directly to my 3D avatar.",
                voicePack = voicePack,
                enableBargeIn = false,
                bargeInSensitivity = 0.6f
            )
        }
    }

    private fun playAudioFileWithLipSync(
        filePath: String,
        caption: String,
        enableBargeIn: Boolean,
        bargeInSensitivity: Float
    ) {
        stopSpeaking()
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                setOnCompletionListener {
                    _isSpeaking.value = false
                    stopSpeechEnvelopePulse()
                    stopBargeInMonitor()
                    lipSyncEngine.onSpeechFinished()
                    onSpeechCompleted?.invoke()
                }
                start()
            }
            mediaPlayer = player
            _isSpeaking.value = true
            startSpeechEnvelopePulse()
            if (enableBargeIn) startBargeInMonitor(bargeInSensitivity)
            // Drive cadence visemes across words while audio plays
            scope.launch {
                val words = caption.split(Regex("\\s+")).filter { it.isNotBlank() }
                val stepMs = if (words.isNotEmpty() && player.duration > 0) {
                    (player.duration / words.size).toLong().coerceIn(110L, 420L)
                } else {
                    200L
                }
                for (word in words) {
                    if (!_isSpeaking.value) break
                    lipSyncEngine.onSpeechWordBoundary(word)
                    delay(stepMs)
                }
            }
        }.onFailure { e ->
            Log.e(TAG, "Audio clip playback failed", e)
            _isSpeaking.value = false
        }
    }

    /**
     * Real-time microphone energy (VAD) monitor for instant barge-in interruption
     * while the avatar is speaking (inspired by Duix-Mobile & TalkMateAI).
     */
    private fun startBargeInMonitor(sensitivity: Float) {
        stopBargeInMonitor()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        bargeInJob = scope.launch(Dispatchers.IO) {
            // Brief grace period so initial speaker burst doesn't self-trigger
            delay(450L)
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return@launch

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull() ?: return@launch

            try {
                if (recorder.state != AudioRecord.STATE_INITIALIZED) return@launch
                recorder.startRecording()
                val pcm = ShortArray(minBuf / 2)
                // Higher sensitivity -> lower amplitude threshold needed to barge in
                val threshold = (0.55f - sensitivity.coerceIn(0.1f, 0.95f) * 0.42f).coerceIn(0.10f, 0.50f)
                var hotFrames = 0

                while (isActive && _isSpeaking.value) {
                    val read = recorder.read(pcm, 0, pcm.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val norm = pcm[i] / 32768.0
                            sumSq += norm * norm
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        _micAmplitude.value = (rms * 3.5f).coerceIn(0f, 1f)
                        if (rms >= threshold) {
                            hotFrames++
                            if (hotFrames >= 3) {
                                withContext(Dispatchers.Main) {
                                    stopSpeaking()
                                    onBargeInTriggered?.invoke()
                                }
                                break
                            }
                        } else {
                            hotFrames = (hotFrames - 1).coerceAtLeast(0)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Barge-in monitor stopped", e)
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                _micAmplitude.value = 0f
            }
        }
    }

    private fun stopBargeInMonitor() {
        bargeInJob?.cancel()
        bargeInJob = null
    }

    private fun startSpeechEnvelopePulse() {
        speechEnvelopeJob?.cancel()
        speechEnvelopeJob = scope.launch {
            var phase = 0f
            while (isActive && _isSpeaking.value) {
                phase += 0.34f
                val pulse = (0.36f + 0.34f * kotlin.math.sin(phase.toDouble()).toFloat() +
                    0.18f * kotlin.math.cos((phase * 1.7f).toDouble()).toFloat()).coerceIn(0.12f, 0.92f)
                _speechAmplitude.value = pulse
                lipSyncEngine.onAudioAmplitude(pulse)
                delay(32L)
            }
            _speechAmplitude.value = 0f
        }
    }

    private fun stopSpeechEnvelopePulse() {
        speechEnvelopeJob?.cancel()
        speechEnvelopeJob = null
        _speechAmplitude.value = 0f
    }

    fun stopSpeaking() {
        stopSpeechEnvelopePulse()
        stopBargeInMonitor()
        runCatching { tts?.stop() }
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _isSpeaking.value = false
        lipSyncEngine.onSpeechFinished()
    }

    fun release() {
        stopListening()
        stopSpeaking()
        runCatching { speechRecognizer?.destroy() }
        runCatching { tts?.shutdown() }
    }
}

package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.AiProviderEntity
import com.example.data.AiProviderType
import com.example.data.VaultCrypto
import com.example.ui.theme.EngineSettings
import com.example.ui.theme.RoutingMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "CompanionAiRouter"
private const val PRIMARY_GEMINI_TIMEOUT_MS = 25_000L
private const val FALLBACK_GEMINI_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ChatTurn(
    val role: String, // "user" | "assistant"
    val text: String
)

data class AiStreamResult(
    val fullText: String,
    val providerName: String,
    val modelId: String
)

data class ProviderTestResult(
    val success: Boolean,
    val message: String,
    val discoveredModels: List<String> = emptyList()
)

/**
 * Unified hybrid AI router supporting:
 * - Self-hosted Ollama LAN (/api/chat streaming NDJSON)
 * - On-Device MediaPipe GenAI (.task / .litertlm)
 * - Gemini via Firebase AI Logic (gemini-4-hydrogen -> gemini-3.5-flash-lite failover)
 * - OpenAI / ChatGPT, Anthropic / Claude, Muse / OpenRouter, and Custom OpenAI/Anthropic servers
 */
class CompanionAiRouter(
    private val context: Context,
    private val crypto: VaultCrypto
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val probeClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private var cachedLocalLlmPath: String = ""
    private var cachedLocalLlm: LlmInference? = null

    private fun createGeminiModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun isTransientGeminiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    suspend fun streamReply(
        userMessage: String,
        history: List<ChatTurn>,
        systemPrompt: String,
        visionBitmap: Bitmap?,
        settings: EngineSettings,
        providers: List<AiProviderEntity>,
        onDelta: (accumulatedText: String, activeBackend: String) -> Unit
    ): AiStreamResult {
        val candidates = resolveCandidateChain(settings, providers)
        if (candidates.isEmpty()) {
            val reason = if (settings.strictOfflinePrivacyLock) {
                "Strict Offline Privacy Lock is ON, and no local LAN Ollama server or imported .task on-device LLM is ready. Configure a local server or import a .task model in Studio."
            } else {
                "No AI providers are enabled. Enable a provider in Studio."
            }
            throw IllegalStateException(reason)
        }

        val attemptErrors = mutableListOf<String>()
        for (provider in candidates) {
            currentCoroutineContext().ensureActive()
            val type = provider.resolvedType()
            // Skip cloud providers when Strict Offline Privacy Lock is engaged
            if (settings.strictOfflinePrivacyLock && !provider.isLocal) {
                continue
            }
            // Skip providers requiring an API key if the user hasn't configured one yet in Auto Hybrid
            val apiKey = crypto.decrypt(provider.encryptedApiKey).trim()
            if (type.requiresApiKey && apiKey.isEmpty()) {
                if (settings.routingMode == RoutingMode.PINNED_PROVIDER) {
                    throw IllegalStateException("${provider.name} requires an API key. Add it in Studio → AI Providers.")
                }
                continue
            }
            // Skip On-Device provider in Auto Hybrid if no local model file is imported yet
            if (type == AiProviderType.ON_DEVICE_MEDIAPIPE && settings.localLlmFilePath.isBlank()) {
                if (settings.routingMode == RoutingMode.PINNED_PROVIDER) {
                    throw IllegalStateException("No on-device LLM model imported. Import a .task or .litertlm model in Studio.")
                }
                continue
            }

            try {
                return when (type) {
                    AiProviderType.OLLAMA_LAN -> streamOllama(
                        provider = provider,
                        systemPrompt = systemPrompt,
                        history = history,
                        userMessage = userMessage,
                        visionBitmap = visionBitmap,
                        onDelta = onDelta
                    )
                    AiProviderType.ON_DEVICE_MEDIAPIPE -> runOnDeviceMediaPipe(
                        modelPath = settings.localLlmFilePath,
                        systemPrompt = systemPrompt,
                        history = history,
                        userMessage = userMessage,
                        onDelta = onDelta
                    )
                    AiProviderType.GEMINI_FIREBASE -> streamGeminiFirebase(
                        systemPrompt = systemPrompt,
                        history = history,
                        userMessage = userMessage,
                        visionBitmap = visionBitmap,
                        onDelta = onDelta
                    )
                    AiProviderType.OPENAI_CHATGPT,
                    AiProviderType.MUSE_OPENROUTER,
                    AiProviderType.CUSTOM_OPENAI -> streamOpenAiCompatible(
                        provider = provider,
                        apiKey = apiKey,
                        systemPrompt = systemPrompt,
                        history = history,
                        userMessage = userMessage,
                        visionBitmap = visionBitmap,
                        onDelta = onDelta
                    )
                    AiProviderType.ANTHROPIC_CLAUDE,
                    AiProviderType.CUSTOM_ANTHROPIC -> streamAnthropicCompatible(
                        provider = provider,
                        apiKey = apiKey,
                        systemPrompt = systemPrompt,
                        history = history,
                        userMessage = userMessage,
                        visionBitmap = visionBitmap,
                        onDelta = onDelta
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Provider ${provider.name} failed: ${e.message}", e)
                attemptErrors.add("${provider.name}: ${e.localizedMessage ?: "failed"}")
                if (settings.routingMode == RoutingMode.PINNED_PROVIDER) {
                    throw e
                }
            }
        }

        throw IllegalStateException(
            attemptErrors.joinToString("\n").ifBlank {
                "All configured AI routes failed. Check your connection or Studio settings."
            }
        )
    }

    private fun resolveCandidateChain(
        settings: EngineSettings,
        providers: List<AiProviderEntity>
    ): List<AiProviderEntity> {
        if (settings.routingMode == RoutingMode.PINNED_PROVIDER) {
            return providers.filter { it.id == settings.activeProviderId }
        }
        val enabled = providers.filter { it.isEnabled }.sortedBy { it.priorityOrder }.toMutableList()
        // Move user's active preferred provider to front if it is enabled
        val active = enabled.firstOrNull { it.id == settings.activeProviderId }
        val localFirst = enabled.filter { it.isLocal }
        val cloudRest = enabled.filter { !it.isLocal }
        val ordered = linkedSetOf<AiProviderEntity>()
        ordered.addAll(localFirst)
        if (active != null && !active.isLocal) ordered.add(active)
        ordered.addAll(cloudRest)
        if (!settings.enableGeminiFallback) {
            ordered.removeAll { it.resolvedType() == AiProviderType.GEMINI_FIREBASE && it.id != settings.activeProviderId }
        }
        return ordered.toList()
    }

    private suspend fun streamGeminiFirebase(
        systemPrompt: String,
        history: List<ChatTurn>,
        userMessage: String,
        visionBitmap: Bitmap?,
        onDelta: (String, String) -> Unit
    ): AiStreamResult {
        val primary = createGeminiModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        val fallback = createGeminiModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)

        val chatHistory: List<Content> = history.takeLast(12).map { turn ->
            content(role = if (turn.role == "assistant") "model" else "user") {
                text(turn.text)
            }
        }
        val userContent: Content = content("user") {
            if (visionBitmap != null) {
                image(visionBitmap)
            }
            text(userMessage)
        }

        suspend fun runModel(model: GenerativeModel, label: String): AiStreamResult {
            val acc = StringBuilder()
            if (visionBitmap != null) {
                val fullContent = chatHistory + userContent
                model.generateContentStream(fullContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onDelta(acc.toString(), label)
                    }
                }
            } else {
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onDelta(acc.toString(), label)
                    }
                }
            }
            val result = acc.toString().trim()
            if (result.isBlank()) error("Gemini returned an empty response.")
            return AiStreamResult(result, label, if (label.contains("Lite")) "gemini-3.5-flash-lite" else "gemini-4-hydrogen")
        }

        return try {
            withTimeout(PRIMARY_GEMINI_TIMEOUT_MS) {
                runModel(primary, "Gemini 4 Hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini timed out; failing over to Flash-Lite", e)
            withTimeout(FALLBACK_GEMINI_TIMEOUT_MS) {
                runModel(fallback, "Gemini Flash-Lite")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientGeminiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini transient error; failing over to Flash-Lite", e)
            withTimeout(FALLBACK_GEMINI_TIMEOUT_MS) {
                runModel(fallback, "Gemini Flash-Lite")
            }
        }
    }

    private suspend fun streamOllama(
        provider: AiProviderEntity,
        systemPrompt: String,
        history: List<ChatTurn>,
        userMessage: String,
        visionBitmap: Bitmap?,
        onDelta: (String, String) -> Unit
    ): AiStreamResult = withContext(Dispatchers.IO) {
        val url = provider.baseUrl.trimEnd('/') + "/api/chat"
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.takeLast(12).forEach { turn ->
                put(JSONObject().put("role", turn.role).put("content", turn.text))
            }
            val userObj = JSONObject()
                .put("role", "user")
                .put("content", userMessage)
            if (visionBitmap != null) {
                userObj.put("images", JSONArray().put(bitmapToBase64Jpeg(visionBitmap)))
            }
            put(userObj)
        }
        val payload = JSONObject()
            .put("model", provider.modelId.ifBlank { "llama3.2" })
            .put("messages", messages)
            .put("stream", true)

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val acc = StringBuilder()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} from Ollama (${provider.baseUrl})")
            }
            val source = response.body?.charStream()?.buffered() ?: error("Empty stream from Ollama")
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = source.readLine() ?: break
                if (line.isBlank()) continue
                val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                val delta = obj.optJSONObject("message")?.optString("content").orEmpty()
                if (delta.isNotEmpty()) {
                    acc.append(delta)
                    onDelta(acc.toString(), "${provider.name} (${provider.modelId})")
                }
                if (obj.optBoolean("done", false)) break
            }
        }
        val text = acc.toString().trim()
        if (text.isBlank()) error("Ollama returned an empty reply.")
        AiStreamResult(text, provider.name, provider.modelId)
    }

    private suspend fun streamOpenAiCompatible(
        provider: AiProviderEntity,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userMessage: String,
        visionBitmap: Bitmap?,
        onDelta: (String, String) -> Unit
    ): AiStreamResult = withContext(Dispatchers.IO) {
        val base = provider.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.takeLast(12).forEach { turn ->
                put(JSONObject().put("role", turn.role).put("content", turn.text))
            }
            if (visionBitmap != null && provider.supportsVision) {
                val b64 = bitmapToBase64Jpeg(visionBitmap)
                val parts = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", userMessage))
                    .put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                    )
                put(JSONObject().put("role", "user").put("content", parts))
            } else {
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
        }

        val payload = JSONObject()
            .put("model", provider.modelId)
            .put("messages", messages)
            .put("stream", true)

        val builder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        if (provider.resolvedType() == AiProviderType.MUSE_OPENROUTER) {
            builder.header("X-Title", "Anima 3D Companion")
        }

        val acc = StringBuilder()
        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(180)
                error("HTTP ${response.code} from ${provider.name}: $errBody")
            }
            val reader = response.body?.charStream()?.buffered() ?: error("Empty response stream")
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = reader.readLine() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val choices = obj.optJSONArray("choices") ?: continue
                if (choices.length() == 0) continue
                val delta = choices.optJSONObject(0)
                    ?.optJSONObject("delta")
                    ?.optString("content")
                    .orEmpty()
                if (delta.isNotEmpty()) {
                    acc.append(delta)
                    onDelta(acc.toString(), "${provider.name} (${provider.modelId})")
                }
            }
        }
        val text = acc.toString().trim()
        if (text.isBlank()) error("${provider.name} returned an empty response.")
        AiStreamResult(text, provider.name, provider.modelId)
    }

    private suspend fun streamAnthropicCompatible(
        provider: AiProviderEntity,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userMessage: String,
        visionBitmap: Bitmap?,
        onDelta: (String, String) -> Unit
    ): AiStreamResult = withContext(Dispatchers.IO) {
        val base = provider.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/messages")) base else "$base/messages"

        val messages = JSONArray().apply {
            history.takeLast(12).forEach { turn ->
                put(JSONObject().put("role", turn.role).put("content", turn.text))
            }
            if (visionBitmap != null && provider.supportsVision) {
                val b64 = bitmapToBase64Jpeg(visionBitmap)
                val blocks = JSONArray()
                    .put(
                        JSONObject()
                            .put("type", "image")
                            .put(
                                "source",
                                JSONObject()
                                    .put("type", "base64")
                                    .put("media_type", "image/jpeg")
                                    .put("data", b64)
                            )
                    )
                    .put(JSONObject().put("type", "text").put("text", userMessage))
                put(JSONObject().put("role", "user").put("content", blocks))
            } else {
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
        }

        val payload = JSONObject()
            .put("model", provider.modelId)
            .put("max_tokens", 1024)
            .put("system", systemPrompt)
            .put("messages", messages)
            .put("stream", true)

        val request = Request.Builder()
            .url(url)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val acc = StringBuilder()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(180)
                error("HTTP ${response.code} from ${provider.name}: $errBody")
            }
            val reader = response.body?.charStream()?.buffered() ?: error("Empty Anthropic stream")
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = reader.readLine() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                if (obj.optString("type") == "content_block_delta") {
                    val delta = obj.optJSONObject("delta")?.optString("text").orEmpty()
                    if (delta.isNotEmpty()) {
                        acc.append(delta)
                        onDelta(acc.toString(), "${provider.name} (${provider.modelId})")
                    }
                }
            }
        }
        val text = acc.toString().trim()
        if (text.isBlank()) error("${provider.name} returned an empty response.")
        AiStreamResult(text, provider.name, provider.modelId)
    }

    private suspend fun runOnDeviceMediaPipe(
        modelPath: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userMessage: String,
        onDelta: (String, String) -> Unit
    ): AiStreamResult = withContext(Dispatchers.IO) {
        val modelFile = File(modelPath)
        if (!modelFile.exists()) {
            error("Imported on-device model file not found at $modelPath.")
        }
        val llm = synchronized(this) {
            if (cachedLocalLlm != null && cachedLocalLlmPath == modelPath) {
                cachedLocalLlm!!
            } else {
                cachedLocalLlm?.close()
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelPath)
                    .setMaxTokens(512)
                    .build()
                LlmInference.createFromOptions(context, options).also {
                    cachedLocalLlm = it
                    cachedLocalLlmPath = modelPath
                }
            }
        }

        val prompt = buildString {
            append("System: ").append(systemPrompt).append("\n\n")
            history.takeLast(6).forEach { turn ->
                append(if (turn.role == "user") "User: " else "Assistant: ")
                append(turn.text).append("\n")
            }
            append("User: ").append(userMessage).append("\nAssistant:")
        }

        val reply = llm.generateResponse(prompt).trim()
        if (reply.isBlank()) error("On-device LLM returned an empty response.")
        onDelta(reply, "On-Device (${modelFile.name})")
        AiStreamResult(reply, "On-Device Local LLM", modelFile.name)
    }

    suspend fun testProviderConnection(
        provider: AiProviderEntity,
        localLlmFilePath: String
    ): ProviderTestResult = withContext(Dispatchers.IO) {
        runCatching {
            when (provider.resolvedType()) {
                AiProviderType.OLLAMA_LAN -> {
                    val url = provider.baseUrl.trimEnd('/') + "/api/tags"
                    probeClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code} at $url")
                        val body = resp.body?.string().orEmpty()
                        val arr = JSONObject(body).optJSONArray("models")
                        val models = buildList {
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                        ProviderTestResult(
                            success = true,
                            message = "Connected to Ollama (${models.size} models discovered)",
                            discoveredModels = models
                        )
                    }
                }
                AiProviderType.ON_DEVICE_MEDIAPIPE -> {
                    if (localLlmFilePath.isBlank() || !File(localLlmFilePath).exists()) {
                        ProviderTestResult(false, "Import a MediaPipe .task or .litertlm model file first.")
                    } else {
                        ProviderTestResult(true, "Local model ready: ${File(localLlmFilePath).name}")
                    }
                }
                AiProviderType.GEMINI_FIREBASE -> {
                    ProviderTestResult(true, "Firebase AI Logic provisioned (gemini-4-hydrogen + Flash-Lite failover)")
                }
                AiProviderType.OPENAI_CHATGPT,
                AiProviderType.MUSE_OPENROUTER,
                AiProviderType.CUSTOM_OPENAI -> {
                    val apiKey = crypto.decrypt(provider.encryptedApiKey).trim()
                    val url = provider.baseUrl.trimEnd('/') + "/models"
                    val req = Request.Builder().url(url).get().apply {
                        if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey")
                    }.build()
                    probeClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code} — verify Base URL & API key")
                        val data = runCatching { JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") }.getOrNull()
                        val models = buildList {
                            if (data != null) {
                                for (i in 0 until minOf(data.length(), 15)) {
                                    data.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                        ProviderTestResult(
                            success = true,
                            message = "Connected (${models.size} models listed)",
                            discoveredModels = models
                        )
                    }
                }
                AiProviderType.ANTHROPIC_CLAUDE,
                AiProviderType.CUSTOM_ANTHROPIC -> {
                    val apiKey = crypto.decrypt(provider.encryptedApiKey).trim()
                    if (apiKey.isBlank()) {
                        ProviderTestResult(false, "Enter your Anthropic API key first.")
                    } else {
                        val url = provider.baseUrl.trimEnd('/') + "/models"
                        val req = Request.Builder()
                            .url(url)
                            .header("x-api-key", apiKey)
                            .header("anthropic-version", "2023-06-01")
                            .get()
                            .build()
                        probeClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("HTTP ${resp.code} — verify Anthropic API key")
                            ProviderTestResult(true, "Authenticated with ${provider.name} API")
                        }
                    }
                }
            }
        }.getOrElse { e ->
            ProviderTestResult(false, e.localizedMessage ?: "Connection failed")
        }
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val maxDim = 768
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun release() {
        runCatching { cachedLocalLlm?.close() }
        cachedLocalLlm = null
    }
}

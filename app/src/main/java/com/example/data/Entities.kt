package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "personas")
data class PersonaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val roleSubtitle: String,
    val systemPrompt: String,
    val warmth: Float = 0.72f,
    val playfulness: Float = 0.45f,
    val conciseness: Float = 0.65f,
    val avatarAssetId: String = "builtin_nova",
    val voicePackId: String = "voice_offline_clear",
    val portraitKey: String = "nova",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val personaId: Long? = null,
    val category: String = "PREFERENCE",
    val encryptedContent: String,
    val isPinned: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val personaId: Long,
    val role: String, // "user" | "assistant"
    val encryptedContent: String,
    val backendLabel: String = "",
    val expressionTag: String = "NEUTRAL",
    val hasVisionSnapshot: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "avatar_assets")
data class AvatarAssetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val format: String, // BUILTIN | GLB | GLTF | VRM
    val filePath: String = "",
    val fileSizeBytes: Long = 0L,
    val morphTargetNamesCsv: String = "",
    val boneCount: Int = 0,
    val animationCount: Int = 0,
    val styleKey: String = "builtin_nova",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun morphTargetList(): List<String> =
        morphTargetNamesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(tableName = "voice_packs")
data class VoicePackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sourceType: String, // ANDROID_OFFLINE_TTS | IMPORTED_AUDIO_PACK | SELF_HOSTED_TTS_API
    val localeTag: String = "en-US",
    val systemVoiceName: String = "",
    val pitch: Float = 1.0f,
    val speechRate: Float = 1.02f,
    val ttsEndpointUrl: String = "",
    val ttsModelName: String = "kokoro",
    val ttsVoiceId: String = "af_sky",
    val localPackPath: String = "",
    val sampleAudioPath: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

enum class AiProviderType(
    val displayName: String,
    val protocolSummary: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val isLocalDefault: Boolean,
    val requiresApiKey: Boolean
) {
    OLLAMA_LAN(
        displayName = "Ollama / LAN Server",
        protocolSummary = "Self-hosted Ollama /api/chat",
        defaultBaseUrl = "http://192.168.1.100:11434",
        defaultModel = "llama3.2",
        isLocalDefault = true,
        requiresApiKey = false
    ),
    ON_DEVICE_MEDIAPIPE(
        displayName = "On-Device Local LLM",
        protocolSummary = "Offline MediaPipe .task / .litertlm",
        defaultBaseUrl = "local://device",
        defaultModel = "on-device-llm",
        isLocalDefault = true,
        requiresApiKey = false
    ),
    GEMINI_FIREBASE(
        displayName = "Gemini (Firebase AI Logic)",
        protocolSummary = "Zero-key Gemini 4 Hydrogen + Flash-Lite failover",
        defaultBaseUrl = "firebase://ai-logic",
        defaultModel = "gemini-4-hydrogen",
        isLocalDefault = false,
        requiresApiKey = false
    ),
    OPENAI_CHATGPT(
        displayName = "ChatGPT (OpenAI)",
        protocolSummary = "OpenAI /v1/chat/completions",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        isLocalDefault = false,
        requiresApiKey = true
    ),
    ANTHROPIC_CLAUDE(
        displayName = "Claude (Anthropic)",
        protocolSummary = "Anthropic /v1/messages",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-20250514",
        isLocalDefault = false,
        requiresApiKey = true
    ),
    MUSE_OPENROUTER(
        displayName = "Muse / OpenRouter",
        protocolSummary = "OpenAI-compatible multi-model hub",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini",
        isLocalDefault = false,
        requiresApiKey = true
    ),
    CUSTOM_OPENAI(
        displayName = "Custom OpenAI-Compatible",
        protocolSummary = "LM Studio, vLLM, LocalAI, Groq, Mistral, DeepSeek",
        defaultBaseUrl = "http://192.168.1.100:1234/v1",
        defaultModel = "local-model",
        isLocalDefault = true,
        requiresApiKey = false
    ),
    CUSTOM_ANTHROPIC(
        displayName = "Custom Anthropic-Compatible",
        protocolSummary = "Custom /v1/messages endpoint",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-5-haiku-latest",
        isLocalDefault = false,
        requiresApiKey = true
    )
}

@Entity(tableName = "ai_providers")
data class AiProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val providerType: String, // AiProviderType.name
    val baseUrl: String,
    val modelId: String,
    val encryptedApiKey: String = "",
    val supportsVision: Boolean = true,
    val isLocal: Boolean = false,
    val isEnabled: Boolean = true,
    val priorityOrder: Int = 10
) {
    fun resolvedType(): AiProviderType =
        runCatching { AiProviderType.valueOf(providerType) }.getOrDefault(AiProviderType.CUSTOM_OPENAI)
}

package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PersonaEntity::class,
        MemoryFactEntity::class,
        ChatMessageEntity::class,
        AvatarAssetEntity::class,
        VoicePackEntity::class,
        AiProviderEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AnimaDatabase : RoomDatabase() {
    abstract fun animaDao(): AnimaDao

    companion object {
        @Volatile
        private var INSTANCE: AnimaDatabase? = null

        fun getInstance(context: Context): AnimaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AnimaDatabase::class.java,
                    "anima_companion_vault.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

/**
 * Seeds default companions, built-in 3D rigs, offline voice packs, starter memories,
 * and multi-provider AI templates (Ollama LAN, On-Device, Gemini, ChatGPT, Claude, Muse).
 */
suspend fun seedInitialDataIfNeeded(dao: AnimaDao, crypto: VaultCrypto) {
    if (dao.countAvatarAssets() == 0) {
        dao.upsertAvatarAsset(
            AvatarAssetEntity(
                id = "builtin_nova",
                name = "Nova Rig (Built-in 3D)",
                format = "BUILTIN",
                filePath = "",
                fileSizeBytes = 0L,
                morphTargetNamesCsv = "jawOpen,viseme_aa,viseme_E,viseme_I,viseme_O,viseme_U,mouthSmile,eyeBlinkLeft,eyeBlinkRight,browInnerUp",
                boneCount = 12,
                animationCount = 4,
                styleKey = "builtin_nova"
            )
        )
        dao.upsertAvatarAsset(
            AvatarAssetEntity(
                id = "builtin_sol",
                name = "Sol Rig (Warm Studio 3D)",
                format = "BUILTIN",
                filePath = "",
                fileSizeBytes = 0L,
                morphTargetNamesCsv = "jawOpen,viseme_aa,viseme_E,viseme_I,viseme_O,viseme_U,mouthSmile,eyeBlinkLeft,eyeBlinkRight,browInnerUp",
                boneCount = 12,
                animationCount = 4,
                styleKey = "builtin_sol"
            )
        )
    }

    if (dao.countVoicePacks() == 0) {
        dao.upsertVoicePack(
            VoicePackEntity(
                id = "voice_offline_clear",
                name = "Device Offline — Clear Neutral",
                sourceType = "ANDROID_OFFLINE_TTS",
                localeTag = "en-US",
                pitch = 1.02f,
                speechRate = 1.04f
            )
        )
        dao.upsertVoicePack(
            VoicePackEntity(
                id = "voice_offline_warm",
                name = "Device Offline — Warm Companion",
                sourceType = "ANDROID_OFFLINE_TTS",
                localeTag = "en-US",
                pitch = 0.94f,
                speechRate = 0.96f
            )
        )
        dao.upsertVoicePack(
            VoicePackEntity(
                id = "voice_lan_kokoro",
                name = "Self-Hosted Kokoro / Piper LAN",
                sourceType = "SELF_HOSTED_TTS_API",
                localeTag = "en-US",
                pitch = 1.0f,
                speechRate = 1.0f,
                ttsEndpointUrl = "http://192.168.1.100:8880/v1/audio/speech",
                ttsModelName = "kokoro",
                ttsVoiceId = "af_sky"
            )
        )
    }

    if (dao.countPersonas() == 0) {
        dao.upsertPersona(
            PersonaEntity(
                id = 1L,
                name = "Nova",
                roleSubtitle = "Self-Hosted Systems & Creative Companion",
                systemPrompt = "You are Nova, a warm, articulate, privacy-first 3D AI companion running locally alongside the user. Keep spoken replies conversational, natural, and concise (2-4 sentences unless asked for detail) so lip-sync and voice cadence feel fluid.",
                warmth = 0.78f,
                playfulness = 0.55f,
                conciseness = 0.72f,
                avatarAssetId = "builtin_nova",
                voicePackId = "voice_offline_clear",
                portraitKey = "nova"
            )
        )
        dao.upsertPersona(
            PersonaEntity(
                id = 2L,
                name = "Sol",
                roleSubtitle = "Expressive Muse & Brainstorming Partner",
                systemPrompt = "You are Sol, an encouraging, imaginative, empathetic 3D companion who remembers the user's creative projects and personal preferences. Speak naturally with warmth and curiosity.",
                warmth = 0.92f,
                playfulness = 0.74f,
                conciseness = 0.60f,
                avatarAssetId = "builtin_sol",
                voicePackId = "voice_offline_warm",
                portraitKey = "sol"
            )
        )
        dao.upsertMemory(
            MemoryFactEntity(
                personaId = null,
                category = "PREFERENCE",
                encryptedContent = crypto.encrypt("Prefers concise, natural spoken answers that work smoothly with hands-free voice chat."),
                isPinned = true
            )
        )
        dao.upsertMemory(
            MemoryFactEntity(
                personaId = null,
                category = "BOUNDARY",
                encryptedContent = crypto.encrypt("Prioritizes local-first privacy and self-hosted AI workflows whenever available."),
                isPinned = true
            )
        )
    }

    if (dao.countAiProviders() == 0) {
        val defaultProviders = listOf(
            AiProviderEntity(
                id = "provider_ollama",
                name = "Ollama / Self-Hosted LAN",
                providerType = AiProviderType.OLLAMA_LAN.name,
                baseUrl = AiProviderType.OLLAMA_LAN.defaultBaseUrl,
                modelId = AiProviderType.OLLAMA_LAN.defaultModel,
                supportsVision = true,
                isLocal = true,
                isEnabled = true,
                priorityOrder = 1
            ),
            AiProviderEntity(
                id = "provider_ondevice",
                name = "On-Device MediaPipe LLM",
                providerType = AiProviderType.ON_DEVICE_MEDIAPIPE.name,
                baseUrl = "local://device",
                modelId = "imported-local-llm",
                supportsVision = false,
                isLocal = true,
                isEnabled = true,
                priorityOrder = 2
            ),
            AiProviderEntity(
                id = "provider_gemini",
                name = "Gemini (Firebase AI Logic)",
                providerType = AiProviderType.GEMINI_FIREBASE.name,
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-4-hydrogen",
                supportsVision = true,
                isLocal = false,
                isEnabled = true,
                priorityOrder = 3
            ),
            AiProviderEntity(
                id = "provider_chatgpt",
                name = "ChatGPT (OpenAI)",
                providerType = AiProviderType.OPENAI_CHATGPT.name,
                baseUrl = AiProviderType.OPENAI_CHATGPT.defaultBaseUrl,
                modelId = AiProviderType.OPENAI_CHATGPT.defaultModel,
                supportsVision = true,
                isLocal = false,
                isEnabled = false,
                priorityOrder = 4
            ),
            AiProviderEntity(
                id = "provider_claude",
                name = "Claude (Anthropic)",
                providerType = AiProviderType.ANTHROPIC_CLAUDE.name,
                baseUrl = AiProviderType.ANTHROPIC_CLAUDE.defaultBaseUrl,
                modelId = AiProviderType.ANTHROPIC_CLAUDE.defaultModel,
                supportsVision = true,
                isLocal = false,
                isEnabled = false,
                priorityOrder = 5
            ),
            AiProviderEntity(
                id = "provider_muse",
                name = "Muse / OpenRouter",
                providerType = AiProviderType.MUSE_OPENROUTER.name,
                baseUrl = AiProviderType.MUSE_OPENROUTER.defaultBaseUrl,
                modelId = AiProviderType.MUSE_OPENROUTER.defaultModel,
                supportsVision = true,
                isLocal = false,
                isEnabled = false,
                priorityOrder = 6
            )
        )
        defaultProviders.forEach { dao.upsertAiProvider(it) }
    }
}

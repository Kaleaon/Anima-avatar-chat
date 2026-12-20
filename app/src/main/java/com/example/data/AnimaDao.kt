package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimaDao {

    // Personas
    @Query("SELECT * FROM personas ORDER BY id ASC")
    fun observePersonas(): Flow<List<PersonaEntity>>

    @Query("SELECT COUNT(*) FROM personas")
    suspend fun countPersonas(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersona(persona: PersonaEntity): Long

    @Query("DELETE FROM personas WHERE id = :id")
    suspend fun deletePersona(id: Long)

    // Encrypted Memory Vault
    @Query("SELECT * FROM memory_facts ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllMemories(): Flow<List<MemoryFactEntity>>

    @Query("SELECT * FROM memory_facts WHERE personaId IS NULL OR personaId = :personaId ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getMemoriesForPersona(personaId: Long): List<MemoryFactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: MemoryFactEntity): Long

    @Query("UPDATE memory_facts SET isPinned = :pinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setMemoryPinned(id: Long, pinned: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun deleteMemory(id: Long)

    // Chat Transcript
    @Query("SELECT * FROM chat_messages WHERE personaId = :personaId ORDER BY timestamp ASC")
    fun observeMessages(personaId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE personaId = :personaId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessages(personaId: Long, limit: Int = 16): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE personaId = :personaId")
    suspend fun clearConversation(personaId: Long)

    // 3D Avatar Assets
    @Query("SELECT * FROM avatar_assets ORDER BY createdAt ASC")
    fun observeAvatarAssets(): Flow<List<AvatarAssetEntity>>

    @Query("SELECT COUNT(*) FROM avatar_assets")
    suspend fun countAvatarAssets(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAvatarAsset(asset: AvatarAssetEntity)

    @Query("DELETE FROM avatar_assets WHERE id = :id")
    suspend fun deleteAvatarAsset(id: String)

    // Voice Packs
    @Query("SELECT * FROM voice_packs ORDER BY createdAt ASC")
    fun observeVoicePacks(): Flow<List<VoicePackEntity>>

    @Query("SELECT COUNT(*) FROM voice_packs")
    suspend fun countVoicePacks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVoicePack(pack: VoicePackEntity)

    @Query("DELETE FROM voice_packs WHERE id = :id")
    suspend fun deleteVoicePack(id: String)

    // AI Providers (Ollama, On-Device, Gemini, ChatGPT, Claude, Muse, Custom)
    @Query("SELECT * FROM ai_providers ORDER BY priorityOrder ASC")
    fun observeAiProviders(): Flow<List<AiProviderEntity>>

    @Query("SELECT * FROM ai_providers ORDER BY priorityOrder ASC")
    suspend fun getAiProvidersOnce(): List<AiProviderEntity>

    @Query("SELECT COUNT(*) FROM ai_providers")
    suspend fun countAiProviders(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiProvider(provider: AiProviderEntity)

    @Update
    suspend fun updateAiProvider(provider: AiProviderEntity)

    @Query("DELETE FROM ai_providers WHERE id = :id")
    suspend fun deleteAiProvider(id: String)
}

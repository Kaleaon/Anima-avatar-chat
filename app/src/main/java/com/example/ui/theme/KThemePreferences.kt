package com.example.ui.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.animaDataStore: DataStore<Preferences> by preferencesDataStore(name = "anima_ktheme_prefs")

enum class RoutingMode(val displayName: String, val subtitle: String) {
    AUTO_HYBRID(
        "Auto Hybrid",
        "LAN / Self-Hosted → On-Device → Active Cloud Provider → Gemini Fallback"
    ),
    PINNED_PROVIDER(
        "Pinned Provider",
        "Route exclusively through your selected provider"
    )
}

data class EngineSettings(
    val routingMode: RoutingMode = RoutingMode.AUTO_HYBRID,
    val activeProviderId: String = "provider_gemini",
    val strictOfflinePrivacyLock: Boolean = false,
    val enableGeminiFallback: Boolean = true,
    val localLlmFilePath: String = "",
    val localLlmFileName: String = "",
    val bargeInEnabled: Boolean = true,
    val bargeInSensitivity: Float = 0.58f,
    val handsFreeAutoLoop: Boolean = true,
    val speakResponsesAutomatically: Boolean = true,
    val activePersonaId: Long = 1L,
    val vaultLocked: Boolean = false,
    val vaultPinHash: String = ""
)

class KThemePreferencesRepository(private val context: Context) {

    private object Keys {
        val PALETTE = stringPreferencesKey("ktheme_palette")
        val LAYOUT_PRESET = stringPreferencesKey("ktheme_layout_preset")
        val CORNER_STYLE = stringPreferencesKey("ktheme_corner_style")
        val DENSITY = stringPreferencesKey("ktheme_density")
        val HUD_OPACITY = floatPreferencesKey("ktheme_hud_opacity")
        val SHOW_TELEMETRY = booleanPreferencesKey("ktheme_show_telemetry")

        val ROUTING_MODE = stringPreferencesKey("engine_routing_mode")
        val ACTIVE_PROVIDER_ID = stringPreferencesKey("engine_active_provider_id")
        val STRICT_OFFLINE = booleanPreferencesKey("engine_strict_offline")
        val GEMINI_FALLBACK = booleanPreferencesKey("engine_gemini_fallback")
        val LOCAL_LLM_PATH = stringPreferencesKey("engine_local_llm_path")
        val LOCAL_LLM_NAME = stringPreferencesKey("engine_local_llm_name")
        val BARGE_IN_ENABLED = booleanPreferencesKey("voice_barge_in_enabled")
        val BARGE_IN_SENSITIVITY = floatPreferencesKey("voice_barge_in_sensitivity")
        val HANDS_FREE_LOOP = booleanPreferencesKey("voice_hands_free_loop")
        val AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
        val ACTIVE_PERSONA_ID = longPreferencesKey("active_persona_id")
        val VAULT_LOCKED = booleanPreferencesKey("vault_locked")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
    }

    val themeConfigFlow: Flow<KThemeConfig> = context.animaDataStore.data.map { prefs ->
        KThemeConfig(
            palette = prefs[Keys.PALETTE]?.let { runCatching { KThemePalette.valueOf(it) }.getOrNull() }
                ?: KThemePalette.TERMINAL_INK,
            layoutPreset = prefs[Keys.LAYOUT_PRESET]?.let { runCatching { KLayoutPreset.valueOf(it) }.getOrNull() }
                ?: KLayoutPreset.CINEMATIC_HUD,
            cornerStyle = prefs[Keys.CORNER_STYLE]?.let { runCatching { KCornerStyle.valueOf(it) }.getOrNull() }
                ?: KCornerStyle.ROUNDED,
            density = prefs[Keys.DENSITY]?.let { runCatching { KDensity.valueOf(it) }.getOrNull() }
                ?: KDensity.STANDARD,
            hudOpacity = prefs[Keys.HUD_OPACITY] ?: 0.84f,
            showTelemetryOverlay = prefs[Keys.SHOW_TELEMETRY] ?: true
        )
    }

    val engineSettingsFlow: Flow<EngineSettings> = context.animaDataStore.data.map { prefs ->
        EngineSettings(
            routingMode = prefs[Keys.ROUTING_MODE]?.let { runCatching { RoutingMode.valueOf(it) }.getOrNull() }
                ?: RoutingMode.AUTO_HYBRID,
            activeProviderId = prefs[Keys.ACTIVE_PROVIDER_ID] ?: "provider_gemini",
            strictOfflinePrivacyLock = prefs[Keys.STRICT_OFFLINE] ?: false,
            enableGeminiFallback = prefs[Keys.GEMINI_FALLBACK] ?: true,
            localLlmFilePath = prefs[Keys.LOCAL_LLM_PATH] ?: "",
            localLlmFileName = prefs[Keys.LOCAL_LLM_NAME] ?: "",
            bargeInEnabled = prefs[Keys.BARGE_IN_ENABLED] ?: true,
            bargeInSensitivity = prefs[Keys.BARGE_IN_SENSITIVITY] ?: 0.58f,
            handsFreeAutoLoop = prefs[Keys.HANDS_FREE_LOOP] ?: true,
            speakResponsesAutomatically = prefs[Keys.AUTO_SPEAK] ?: true,
            activePersonaId = prefs[Keys.ACTIVE_PERSONA_ID] ?: 1L,
            vaultLocked = prefs[Keys.VAULT_LOCKED] ?: false,
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH] ?: ""
        )
    }

    suspend fun updateThemeConfig(transform: (KThemeConfig) -> KThemeConfig) {
        context.animaDataStore.edit { prefs ->
            val current = KThemeConfig(
                palette = prefs[Keys.PALETTE]?.let { runCatching { KThemePalette.valueOf(it) }.getOrNull() }
                    ?: KThemePalette.TERMINAL_INK,
                layoutPreset = prefs[Keys.LAYOUT_PRESET]?.let { runCatching { KLayoutPreset.valueOf(it) }.getOrNull() }
                    ?: KLayoutPreset.CINEMATIC_HUD,
                cornerStyle = prefs[Keys.CORNER_STYLE]?.let { runCatching { KCornerStyle.valueOf(it) }.getOrNull() }
                    ?: KCornerStyle.ROUNDED,
                density = prefs[Keys.DENSITY]?.let { runCatching { KDensity.valueOf(it) }.getOrNull() }
                    ?: KDensity.STANDARD,
                hudOpacity = prefs[Keys.HUD_OPACITY] ?: 0.84f,
                showTelemetryOverlay = prefs[Keys.SHOW_TELEMETRY] ?: true
            )
            val updated = transform(current)
            prefs[Keys.PALETTE] = updated.palette.name
            prefs[Keys.LAYOUT_PRESET] = updated.layoutPreset.name
            prefs[Keys.CORNER_STYLE] = updated.cornerStyle.name
            prefs[Keys.DENSITY] = updated.density.name
            prefs[Keys.HUD_OPACITY] = updated.hudOpacity
            prefs[Keys.SHOW_TELEMETRY] = updated.showTelemetryOverlay
        }
    }

    suspend fun updateEngineSettings(transform: (EngineSettings) -> EngineSettings) {
        context.animaDataStore.edit { prefs ->
            val current = EngineSettings(
                routingMode = prefs[Keys.ROUTING_MODE]?.let { runCatching { RoutingMode.valueOf(it) }.getOrNull() }
                    ?: RoutingMode.AUTO_HYBRID,
                activeProviderId = prefs[Keys.ACTIVE_PROVIDER_ID] ?: "provider_gemini",
                strictOfflinePrivacyLock = prefs[Keys.STRICT_OFFLINE] ?: false,
                enableGeminiFallback = prefs[Keys.GEMINI_FALLBACK] ?: true,
                localLlmFilePath = prefs[Keys.LOCAL_LLM_PATH] ?: "",
                localLlmFileName = prefs[Keys.LOCAL_LLM_NAME] ?: "",
                bargeInEnabled = prefs[Keys.BARGE_IN_ENABLED] ?: true,
                bargeInSensitivity = prefs[Keys.BARGE_IN_SENSITIVITY] ?: 0.58f,
                handsFreeAutoLoop = prefs[Keys.HANDS_FREE_LOOP] ?: true,
                speakResponsesAutomatically = prefs[Keys.AUTO_SPEAK] ?: true,
                activePersonaId = prefs[Keys.ACTIVE_PERSONA_ID] ?: 1L,
                vaultLocked = prefs[Keys.VAULT_LOCKED] ?: false,
                vaultPinHash = prefs[Keys.VAULT_PIN_HASH] ?: ""
            )
            val updated = transform(current)
            prefs[Keys.ROUTING_MODE] = updated.routingMode.name
            prefs[Keys.ACTIVE_PROVIDER_ID] = updated.activeProviderId
            prefs[Keys.STRICT_OFFLINE] = updated.strictOfflinePrivacyLock
            prefs[Keys.GEMINI_FALLBACK] = updated.enableGeminiFallback
            prefs[Keys.LOCAL_LLM_PATH] = updated.localLlmFilePath
            prefs[Keys.LOCAL_LLM_NAME] = updated.localLlmFileName
            prefs[Keys.BARGE_IN_ENABLED] = updated.bargeInEnabled
            prefs[Keys.BARGE_IN_SENSITIVITY] = updated.bargeInSensitivity
            prefs[Keys.HANDS_FREE_LOOP] = updated.handsFreeAutoLoop
            prefs[Keys.AUTO_SPEAK] = updated.speakResponsesAutomatically
            prefs[Keys.ACTIVE_PERSONA_ID] = updated.activePersonaId
            prefs[Keys.VAULT_LOCKED] = updated.vaultLocked
            prefs[Keys.VAULT_PIN_HASH] = updated.vaultPinHash
        }
    }
}

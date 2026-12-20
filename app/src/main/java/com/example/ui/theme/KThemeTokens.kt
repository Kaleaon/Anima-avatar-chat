package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Palette families inspired by Kaleaon's KTheme & Linkpoint Design token architecture.
 * Zero visual attributes are hardcoded in screens; all screens read from LocalKThemeTokens.
 */
enum class KThemePalette(
    val displayName: String,
    val familyName: String,
    val tagline: String,
    val isDark: Boolean
) {
    TERMINAL_INK(
        displayName = "Ink Terminal",
        familyName = "Terminal & Neon",
        tagline = "Obsidian stage with luminous cyan telemetry",
        isDark = true
    ),
    SLATE_CYAN(
        displayName = "Slate Cyan",
        familyName = "Terminal & Neon",
        tagline = "Deep slate HUD with crisp electric teal accents",
        isDark = true
    ),
    DAYLIGHT_AERO(
        displayName = "Frutiger Aero",
        familyName = "Daylight",
        tagline = "Translucent sky glass with airy azure highlights",
        isDark = false
    ),
    DAYLIGHT_CLINICAL(
        displayName = "Calm Clinical",
        familyName = "Daylight",
        tagline = "Precision ivory workspace with clean mint accents",
        isDark = false
    ),
    METAL_ROSE_GOLD(
        displayName = "Burgundy Rose Gold",
        familyName = "Metal & Jewel",
        tagline = "Velvet garnet studio with burnished rose-gold trim",
        isDark = true
    ),
    LCARS_COMMAND(
        displayName = "LCARS Console",
        familyName = "LCARS Retro-Future",
        tagline = "Asymmetric amber, peach, and lilac command framing",
        isDark = true
    )
}

/**
 * Linkpoint-inspired customizable HUD layout presets.
 */
enum class KLayoutPreset(
    val displayName: String,
    val description: String
) {
    CINEMATIC_HUD(
        displayName = "Cinematic HUD",
        description = "Full-bleed 3D stage with floating telemetry & slide-up transcript"
    ),
    SPLIT_CONSOLE(
        displayName = "Split Console",
        description = "Upper 3D viewport docked over live transcript & expression deck"
    ),
    LCARS_DECK(
        displayName = "LCARS Deck",
        description = "Asymmetric command rail, elbow headers & telemetry readout"
    ),
    MINIMAL_FOCUS(
        displayName = "Minimal Focus",
        description = "Distraction-free full-screen avatar with floating voice orb"
    )
}

enum class KCornerStyle(val displayName: String) {
    SHARP("Sharp"),
    ROUNDED("Rounded"),
    PILL("Soft Pill"),
    LCARS_ELBOW("LCARS Elbow")
}

enum class KDensity(val displayName: String, val multiplier: Float) {
    COMPACT("Compact", 0.85f),
    STANDARD("Standard", 1.0f),
    SPACIOUS("Spacious", 1.18f)
}

@Immutable
data class KThemeConfig(
    val palette: KThemePalette = KThemePalette.TERMINAL_INK,
    val layoutPreset: KLayoutPreset = KLayoutPreset.CINEMATIC_HUD,
    val cornerStyle: KCornerStyle = KCornerStyle.ROUNDED,
    val density: KDensity = KDensity.STANDARD,
    val hudOpacity: Float = 0.84f,
    val showTelemetryOverlay: Boolean = true
)

@Immutable
data class KThemeExtendedColors(
    val stageBackgroundTop: Color,
    val stageBackgroundBottom: Color,
    val hudSurface: Color,
    val hudBorder: Color,
    val accentGlow: Color,
    val stateIdle: Color,
    val stateListening: Color,
    val stateThinking: Color,
    val stateSpeaking: Color,
    val stateVision: Color,
    val lcarsPrimary: Color,
    val lcarsSecondary: Color,
    val lcarsTertiary: Color,
    val success: Color,
    val warning: Color
)

@Immutable
data class KThemeSpacing(
    val xxs: Dp,
    val xs: Dp,
    val sm: Dp,
    val md: Dp,
    val lg: Dp,
    val xl: Dp
)

@Immutable
data class KThemeShapes(
    val card: Shape,
    val hudPanel: Shape,
    val button: Shape,
    val chip: Shape,
    val lcarsElbowTopLeft: Shape,
    val lcarsElbowBottomLeft: Shape
)

@Immutable
data class KThemeTokens(
    val config: KThemeConfig,
    val colorScheme: ColorScheme,
    val extended: KThemeExtendedColors,
    val spacing: KThemeSpacing,
    val shapes: KThemeShapes
)

fun buildKThemeTokens(config: KThemeConfig): KThemeTokens {
    val alpha = config.hudOpacity.coerceIn(0.45f, 0.98f)
    val (scheme, ext) = when (config.palette) {
        KThemePalette.TERMINAL_INK -> darkColorScheme(
            primary = Color(0xFF22D3EE),
            onPrimary = Color(0xFF04222B),
            primaryContainer = Color(0xFF0E3A47),
            onPrimaryContainer = Color(0xFFCCF6FF),
            secondary = Color(0xFF34D399),
            onSecondary = Color(0xFF05291D),
            secondaryContainer = Color(0xFF103A2D),
            onSecondaryContainer = Color(0xFFD1FAE5),
            tertiary = Color(0xFF818CF8),
            onTertiary = Color(0xFF141740),
            background = Color(0xFF080C12),
            onBackground = Color(0xFFE6EDF6),
            surface = Color(0xFF0F1622),
            onSurface = Color(0xFFE6EDF6),
            surfaceVariant = Color(0xFF192434),
            onSurfaceVariant = Color(0xFF9FB0C6),
            outline = Color(0xFF2A3B52),
            error = Color(0xFFF87171),
            onError = Color(0xFF3B0909)
        ) to KThemeExtendedColors(
            stageBackgroundTop = Color(0xFF060A10),
            stageBackgroundBottom = Color(0xFF0E1A27),
            hudSurface = Color(0xFF101826).copy(alpha = alpha),
            hudBorder = Color(0xFF22D3EE).copy(alpha = 0.28f),
            accentGlow = Color(0xFF22D3EE),
            stateIdle = Color(0xFF22D3EE),
            stateListening = Color(0xFF34D399),
            stateThinking = Color(0xFF818CF8),
            stateSpeaking = Color(0xFF38BDF8),
            stateVision = Color(0xFFFBBF24),
            lcarsPrimary = Color(0xFF22D3EE),
            lcarsSecondary = Color(0xFF34D399),
            lcarsTertiary = Color(0xFF818CF8),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24)
        )

        KThemePalette.SLATE_CYAN -> darkColorScheme(
            primary = Color(0xFF2DD4BF),
            onPrimary = Color(0xFF042622),
            primaryContainer = Color(0xFF134440),
            onPrimaryContainer = Color(0xFFCCFBF1),
            secondary = Color(0xFF60A5FA),
            onSecondary = Color(0xFF08203D),
            secondaryContainer = Color(0xFF173154),
            onSecondaryContainer = Color(0xFFDBEAFE),
            tertiary = Color(0xFFF472B6),
            onTertiary = Color(0xFF3B0823),
            background = Color(0xFF0F172A),
            onBackground = Color(0xFFF1F5F9),
            surface = Color(0xFF1E293B),
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = Color(0xFF283548),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF3B4D66),
            error = Color(0xFFFB7185),
            onError = Color(0xFF3F0812)
        ) to KThemeExtendedColors(
            stageBackgroundTop = Color(0xFF0B1222),
            stageBackgroundBottom = Color(0xFF16253A),
            hudSurface = Color(0xFF182436).copy(alpha = alpha),
            hudBorder = Color(0xFF2DD4BF).copy(alpha = 0.30f),
            accentGlow = Color(0xFF2DD4BF),
            stateIdle = Color(0xFF2DD4BF),
            stateListening = Color(0xFF4ADE80),
            stateThinking = Color(0xFF60A5FA),
            stateSpeaking = Color(0xFF38BDF8),
            stateVision = Color(0xFFF59E0B),
            lcarsPrimary = Color(0xFF2DD4BF),
            lcarsSecondary = Color(0xFF60A5FA),
            lcarsTertiary = Color(0xFFF472B6),
            success = Color(0xFF4ADE80),
            warning = Color(0xFFF59E0B)
        )

        KThemePalette.DAYLIGHT_AERO -> lightColorScheme(
            primary = Color(0xFF0284C7),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD8F0FE),
            onPrimaryContainer = Color(0xFF063A5C),
            secondary = Color(0xFF0D9488),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Color(0xFF063D38),
            tertiary = Color(0xFF6366F1),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFEBF5FC),
            onBackground = Color(0xFF0F1E2E),
            surface = Color(0xFFF8FCFF),
            onSurface = Color(0xFF0F1E2E),
            surfaceVariant = Color(0xFFDCECF8),
            onSurfaceVariant = Color(0xFF3D566E),
            outline = Color(0xFFA7C8E0),
            error = Color(0xFFDC2626),
            onError = Color(0xFFFFFFFF)
        ) to KThemeExtendedColors(
            stageBackgroundTop = Color(0xFFD6ECFA),
            stageBackgroundBottom = Color(0xFFF4FAFF),
            hudSurface = Color(0xFFFFFFFF).copy(alpha = alpha),
            hudBorder = Color(0xFF0284C7).copy(alpha = 0.25f),
            accentGlow = Color(0xFF0284C7),
            stateIdle = Color(0xFF0284C7),
            stateListening = Color(0xFF059669),
            stateThinking = Color(0xFF4F46E5),
            stateSpeaking = Color(0xFF0EA5E9),
            stateVision = Color(0xFFD97706),
            lcarsPrimary = Color(0xFF0284C7),
            lcarsSecondary = Color(0xFF0D9488),
            lcarsTertiary = Color(0xFF6366F1),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706)
        )

        KThemePalette.DAYLIGHT_CLINICAL -> lightColorScheme(
            primary = Color(0xFF0F766E),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD5F5F0),
            onPrimaryContainer = Color(0xFF063B37),
            secondary = Color(0xFF2563EB),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFDBEAFE),
            onSecondaryContainer = Color(0xFF0E2B6B),
            tertiary = Color(0xFF7C3AED),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFF5F7F8),
            onBackground = Color(0xFF111827),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111827),
            surfaceVariant = Color(0xFFE7ECEF),
            onSurfaceVariant = Color(0xFF4B5563),
            outline = Color(0xFFCBD5E1),
            error = Color(0xFFB91C1C),
            onError = Color(0xFFFFFFFF)
        ) to KThemeExtendedColors(
            stageBackgroundTop = Color(0xFFE8EEF1),
            stageBackgroundBottom = Color(0xFFF8FAFB),
            hudSurface = Color(0xFFFFFFFF).copy(alpha = alpha),
            hudBorder = Color(0xFF0F766E).copy(alpha = 0.22f),
            accentGlow = Color(0xFF0F766E),
            stateIdle = Color(0xFF0F766E),
            stateListening = Color(0xFF16A34A),
            stateThinking = Color(0xFF2563EB),
            stateSpeaking = Color(0xFF0891B2),
            stateVision = Color(0xFFEA580C),
            lcarsPrimary = Color(0xFF0F766E),
            lcarsSecondary = Color(0xFF2563EB),
            lcarsTertiary = Color(0xFF7C3AED),
            success = Color(0xFF16A34A),
            warning = Color(0xFFEA580C)
        )

        KThemePalette.METAL_ROSE_GOLD -> darkColorScheme(
            primary = Color(0xFFE8A598),
            onPrimary = Color(0xFF33120D),
            primaryContainer = Color(0xFF52252A),
            onPrimaryContainer = Color(0xFFFFE5DF),
            secondary = Color(0xFFF3D5B5),
            onSecondary = Color(0xFF36220B),
            secondaryContainer = Color(0xFF4B3321),
            onSecondaryContainer = Color(0xFFFFEBD6),
            tertiary = Color(0xFFD884B8),
            onTertiary = Color(0xFF360B26),
            background = Color(0xFF140B11),
            onBackground = Color(0xFFF8ECEB),
            surface = Color(0xFF22131D),
            onSurface = Color(0xFFF8ECEB),
            surfaceVariant = Color(0xFF311C2A),
            onSurfaceVariant = Color(0xFFCBB0BC),
            outline = Color(0xFF5A3747),
            error = Color(0xFFFF8A8A),
            onError = Color(0xFF420A0A)
        ) to KThemeExtendedColors(
            stageBackgroundTop = Color(0xFF11080E),
            stageBackgroundBottom = Color(0xFF261420),
            hudSurface = Color(0xFF24131E).copy(alpha = alpha),
            hudBorder = Color(0xFFE8A598).copy(alpha = 0.34f),
            accentGlow = Color(0xFFE8A598),
            stateIdle = Color(0xFFE8A598),
            stateListening = Color(0xFFF3D5B5),
            stateThinking = Color(0xFFD884B8),
            stateSpeaking = Color(0xFFF4B6A8),
            stateVision = Color(0xFFFBBF24),
            lcarsPrimary = Color(0xFFE8A598),
            lcarsSecondary = Color(0xFFF3D5B5),
            lcarsTertiary = Color(0xFFD884B8),
            success = Color(0xFF6EE7B7),
            warning = Color(0xFFF3D5B5)
        )

        KThemePalette.LCARS_COMMAND -> darkColorScheme(
            primary = Color(0xFFFF9F1C),
            onPrimary = Color(0xFF140B00),
            primaryContainer = Color(0xFF422700),
            onPrimaryContainer = Color(0xFFFFE3B8),
            secondary = Color(0xFFFFBF69),
            onSecondary = Color(0xFF1A0F00),
            secondaryContainer = Color(0xFF4A3210),
            onSecondaryContainer = Color(0xFFFFECCE),
            tertiary = Color(0xFF9D8DF1),
            onTertiary = Color(0xFF130D36),
            background = Color(0xFF000000),
            onBackground = Color(0xFFFFF4E0),
            surface = Color(0xFF111116),
            onSurface = Color(0xFFFFF4E0),
            surfaceVariant = Color(0xFF1D1D28),
            onSurfaceVariant = Color(0xFFD0C4B4),
            outline = Color(0xFFFF9F1C),
            error = Color(0xFFFF595E),
            onError = Color(0xFF290002)
        ) to KThemeExtendedColors(
            stageBackgroundTop = Color(0xFF000000),
            stageBackgroundBottom = Color(0xFF0F0D18),
            hudSurface = Color(0xFF121218).copy(alpha = alpha),
            hudBorder = Color(0xFFFF9F1C).copy(alpha = 0.72f),
            accentGlow = Color(0xFFFF9F1C),
            stateIdle = Color(0xFFFF9F1C),
            stateListening = Color(0xFF9D8DF1),
            stateThinking = Color(0xFFFFBF69),
            stateSpeaking = Color(0xFF64DFDF),
            stateVision = Color(0xFFFF595E),
            lcarsPrimary = Color(0xFFFF9F1C),
            lcarsSecondary = Color(0xFFFFBF69),
            lcarsTertiary = Color(0xFF9D8DF1),
            success = Color(0xFF64DFDF),
            warning = Color(0xFFFF9F1C)
        )
    }

    val m = config.density.multiplier
    val spacing = KThemeSpacing(
        xxs = (4f * m).dp,
        xs = (8f * m).dp,
        sm = (12f * m).dp,
        md = (16f * m).dp,
        lg = (24f * m).dp,
        xl = (32f * m).dp
    )

    val shapes = when (config.cornerStyle) {
        KCornerStyle.SHARP -> KThemeShapes(
            card = RoundedCornerShape(4.dp),
            hudPanel = RoundedCornerShape(6.dp),
            button = RoundedCornerShape(4.dp),
            chip = RoundedCornerShape(4.dp),
            lcarsElbowTopLeft = RoundedCornerShape(topStart = 20.dp, bottomStart = 4.dp, topEnd = 4.dp, bottomEnd = 4.dp),
            lcarsElbowBottomLeft = RoundedCornerShape(bottomStart = 20.dp, topStart = 4.dp, topEnd = 4.dp, bottomEnd = 4.dp)
        )
        KCornerStyle.ROUNDED -> KThemeShapes(
            card = RoundedCornerShape(16.dp),
            hudPanel = RoundedCornerShape(20.dp),
            button = RoundedCornerShape(14.dp),
            chip = RoundedCornerShape(12.dp),
            lcarsElbowTopLeft = RoundedCornerShape(topStart = 28.dp, bottomStart = 6.dp, topEnd = 12.dp, bottomEnd = 12.dp),
            lcarsElbowBottomLeft = RoundedCornerShape(bottomStart = 28.dp, topStart = 6.dp, topEnd = 12.dp, bottomEnd = 12.dp)
        )
        KCornerStyle.PILL -> KThemeShapes(
            card = RoundedCornerShape(24.dp),
            hudPanel = RoundedCornerShape(28.dp),
            button = RoundedCornerShape(50),
            chip = RoundedCornerShape(50),
            lcarsElbowTopLeft = RoundedCornerShape(topStart = 32.dp, bottomStart = 8.dp, topEnd = 24.dp, bottomEnd = 24.dp),
            lcarsElbowBottomLeft = RoundedCornerShape(bottomStart = 32.dp, topStart = 8.dp, topEnd = 24.dp, bottomEnd = 24.dp)
        )
        KCornerStyle.LCARS_ELBOW -> KThemeShapes(
            card = RoundedCornerShape(topStart = 28.dp, bottomStart = 8.dp, topEnd = 10.dp, bottomEnd = 22.dp),
            hudPanel = RoundedCornerShape(topStart = 32.dp, bottomStart = 12.dp, topEnd = 8.dp, bottomEnd = 24.dp),
            button = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 6.dp, bottomEnd = 6.dp),
            chip = RoundedCornerShape(50),
            lcarsElbowTopLeft = RoundedCornerShape(topStart = 34.dp, bottomStart = 4.dp, topEnd = 4.dp, bottomEnd = 4.dp),
            lcarsElbowBottomLeft = RoundedCornerShape(bottomStart = 34.dp, topStart = 4.dp, topEnd = 4.dp, bottomEnd = 4.dp)
        )
    }

    return KThemeTokens(
        config = config,
        colorScheme = scheme,
        extended = ext,
        spacing = spacing,
        shapes = shapes
    )
}

val LocalKThemeTokens = staticCompositionLocalOf {
    buildKThemeTokens(KThemeConfig())
}

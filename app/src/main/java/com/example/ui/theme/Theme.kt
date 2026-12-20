package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember

@Composable
fun AnimaKTheme(
    config: KThemeConfig = KThemeConfig(),
    content: @Composable () -> Unit
) {
    val tokens = remember(config) { buildKThemeTokens(config) }
    CompositionLocalProvider(LocalKThemeTokens provides tokens) {
        MaterialTheme(
            colorScheme = tokens.colorScheme,
            typography = Typography,
            content = content
        )
    }
}

object KTheme {
    val tokens: KThemeTokens
        @Composable
        get() = LocalKThemeTokens.current
}

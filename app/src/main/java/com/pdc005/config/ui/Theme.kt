package com.pdc005.config.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFFC8371E), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD3), onPrimaryContainer = Color(0xFF3E0500),
    secondaryContainer = Color(0xFFF8E6E1), onSecondaryContainer = Color(0xFF2C1510),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFEC5F43), onPrimary = Color(0xFF2A0700),
    primaryContainer = Color(0xFF8C2410), onPrimaryContainer = Color(0xFFFFDAD3),
    secondaryContainer = Color(0xFF3A221B), onSecondaryContainer = Color(0xFFF8E6E1),
)

@Composable
fun PdcTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

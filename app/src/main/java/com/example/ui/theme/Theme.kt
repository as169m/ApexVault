package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.core.model.AppThemePreset

val LocalApexColors = staticCompositionLocalOf {
    extendedColorsForPreset(AppThemePreset.APEX_CYBER_BLUE)
}

@Composable
fun ApexVaultTheme(
    preset: AppThemePreset = AppThemePreset.APEX_CYBER_BLUE,
    content: @Composable () -> Unit
) {
    val colorScheme = colorSchemeForPreset(preset)
    val extendedColors = extendedColorsForPreset(preset)

    CompositionLocalProvider(LocalApexColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ApexTypography,
            content = content
        )
    }
}

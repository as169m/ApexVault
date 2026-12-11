package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.core.model.AppThemePreset

// Default Apex Cyber Blue AMOLED Palette
val ApexBg = Color(0xFF080C14)
val ApexSurface = Color(0xFF0F172A)
val ApexElevated = Color(0xFF111827)
val ApexSecondarySurface = Color(0xFF1E293B)
val ApexCyan = Color(0xFF00D9FF)
val ApexSecurityGreen = Color(0xFF22C55E)
val ApexDevPurple = Color(0xFF7C3AED)
val ApexWarningAmber = Color(0xFFF59E0B)
val ApexDangerRed = Color(0xFFEF4444)
val ApexTextPrimary = Color(0xFFF8FAFC)
val ApexTextSecondary = Color(0xFF94A3B8)
val ApexBorder = Color(0xFF243244)

@Immutable
data class ApexExtendedColors(
    val securityGreen: Color,
    val devPurple: Color,
    val warningAmber: Color,
    val dangerRed: Color,
    val borderSubtle: Color,
    val elevatedSurface: Color,
    val codeBackground: Color
)

fun colorSchemeForPreset(preset: AppThemePreset): ColorScheme = when (preset) {
    AppThemePreset.APEX_CYBER_BLUE -> darkColorScheme(
        primary = ApexCyan,
        onPrimary = Color(0xFF002029),
        primaryContainer = Color(0xFF003B4A),
        onPrimaryContainer = Color(0xFFBDF2FF),
        secondary = ApexDevPurple,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFF2A1B54),
        onSecondaryContainer = Color(0xFFE5DBFF),
        tertiary = ApexSecurityGreen,
        onTertiary = Color(0xFF022C16),
        background = ApexBg,
        onBackground = ApexTextPrimary,
        surface = ApexSurface,
        onSurface = ApexTextPrimary,
        surfaceVariant = ApexSecondarySurface,
        onSurfaceVariant = ApexTextSecondary,
        outline = ApexBorder,
        outlineVariant = Color(0xFF1B2636),
        error = ApexDangerRed,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF450A0A),
        onErrorContainer = Color(0xFFFECACA)
    )

    AppThemePreset.MIDNIGHT_AMOLED -> darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF001E2E),
        primaryContainer = Color(0xFF082F49),
        onPrimaryContainer = Color(0xFFBAE6FD),
        secondary = Color(0xFF818CF8),
        onSecondary = Color(0xFF0F1035),
        secondaryContainer = Color(0xFF1E1B4B),
        onSecondaryContainer = Color(0xFFE0E7FF),
        tertiary = ApexSecurityGreen,
        onTertiary = Color(0xFF022C16),
        background = Color(0xFF000000),
        onBackground = Color(0xFFF8FAFC),
        surface = Color(0xFF090D16),
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF131A29),
        onSurfaceVariant = Color(0xFF94A3B8),
        outline = Color(0xFF1F2A3C),
        outlineVariant = Color(0xFF141B29),
        error = ApexDangerRed,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF450A0A),
        onErrorContainer = Color(0xFFFECACA)
    )

    AppThemePreset.MATRIX_GREEN -> darkColorScheme(
        primary = Color(0xFF22C55E),
        onPrimary = Color(0xFF03230F),
        primaryContainer = Color(0xFF0B3B1E),
        onPrimaryContainer = Color(0xFFBBF7D0),
        secondary = Color(0xFF10B981),
        onSecondary = Color(0xFF022C22),
        secondaryContainer = Color(0xFF064E3B),
        onSecondaryContainer = Color(0xFFA7F3D0),
        tertiary = Color(0xFF00D9FF),
        onTertiary = Color(0xFF002029),
        background = Color(0xFF050B07),
        onBackground = Color(0xFFECFDF5),
        surface = Color(0xFF0B1610),
        onSurface = Color(0xFFECFDF5),
        surfaceVariant = Color(0xFF13261C),
        onSurfaceVariant = Color(0xFF86A796),
        outline = Color(0xFF1D3B2B),
        outlineVariant = Color(0xFF12271C),
        error = ApexDangerRed,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF450A0A),
        onErrorContainer = Color(0xFFFECACA)
    )

    AppThemePreset.EMERALD_SECURITY -> darkColorScheme(
        primary = Color(0xFF34D399),
        onPrimary = Color(0xFF022C22),
        primaryContainer = Color(0xFF065F46),
        onPrimaryContainer = Color(0xFFD1FAE5),
        secondary = Color(0xFF38BDF8),
        onSecondary = Color(0xFF082F49),
        secondaryContainer = Color(0xFF0C4A6E),
        onSecondaryContainer = Color(0xFFE0F2FE),
        tertiary = Color(0xFFFBBF24),
        onTertiary = Color(0xFF2B1B00),
        background = Color(0xFF071112),
        onBackground = Color(0xFFF0FDFA),
        surface = Color(0xFF0E1D1F),
        onSurface = Color(0xFFF0FDFA),
        surfaceVariant = Color(0xFF182E31),
        onSurfaceVariant = Color(0xFF99B8BC),
        outline = Color(0xFF234247),
        outlineVariant = Color(0xFF162B2E),
        error = ApexDangerRed,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF450A0A),
        onErrorContainer = Color(0xFFFECACA)
    )

    AppThemePreset.NORD_FROST -> darkColorScheme(
        primary = Color(0xFF88C0D0),
        onPrimary = Color(0xFF152229),
        primaryContainer = Color(0xFF2E4352),
        onPrimaryContainer = Color(0xFFD8DEE9),
        secondary = Color(0xFF81A1C1),
        onSecondary = Color(0xFF1B2430),
        secondaryContainer = Color(0xFF3B4252),
        onSecondaryContainer = Color(0xFFE5E9F0),
        tertiary = Color(0xFFA3BE8C),
        onTertiary = Color(0xFF1E2917),
        background = Color(0xFF1F2430),
        onBackground = Color(0xFFECEFF4),
        surface = Color(0xFF2E3440),
        onSurface = Color(0xFFECEFF4),
        surfaceVariant = Color(0xFF3B4252),
        onSurfaceVariant = Color(0xFFB8C2D4),
        outline = Color(0xFF4C566A),
        outlineVariant = Color(0xFF434C5E),
        error = Color(0xFFBF616A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF4D1F24),
        onErrorContainer = Color(0xFFF8D7DA)
    )

    AppThemePreset.PROFESSIONAL_LIGHT -> lightColorScheme(
        primary = Color(0xFF0284C7),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE0F2FE),
        onPrimaryContainer = Color(0xFF075985),
        secondary = Color(0xFF6D28D9),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEDE9FE),
        onSecondaryContainer = Color(0xFF4C1D95),
        tertiary = Color(0xFF15803D),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF4F7FB),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFEAF0F7),
        onSurfaceVariant = Color(0xFF475569),
        outline = Color(0xFFCBD5E1),
        outlineVariant = Color(0xFFE2E8F0),
        error = Color(0xFFDC2626),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF991B1B)
    )
}

fun extendedColorsForPreset(preset: AppThemePreset): ApexExtendedColors = if (preset.isLight) {
    ApexExtendedColors(
        securityGreen = Color(0xFF16A34A),
        devPurple = Color(0xFF6D28D9),
        warningAmber = Color(0xFFD97706),
        dangerRed = Color(0xFFDC2626),
        borderSubtle = Color(0xFFD6E0EC),
        elevatedSurface = Color(0xFFFFFFFF),
        codeBackground = Color(0xFFEFF4FA)
    )
} else {
    ApexExtendedColors(
        securityGreen = ApexSecurityGreen,
        devPurple = Color(0xFF9D6BFF),
        warningAmber = ApexWarningAmber,
        dangerRed = ApexDangerRed,
        borderSubtle = if (preset == AppThemePreset.MIDNIGHT_AMOLED) Color(0xFF1C2738) else ApexBorder,
        elevatedSurface = if (preset == AppThemePreset.MIDNIGHT_AMOLED) Color(0xFF0D121F) else ApexElevated,
        codeBackground = Color(0xFF090F1C)
    )
}

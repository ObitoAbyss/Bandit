package com.obitoabyss.bandit.ui.theme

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
import com.obitoabyss.bandit.data.AppThemeMode

private val BanditDarkColors = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF062028),
    primaryContainer = Color(0xFF0E3A47),
    onPrimaryContainer = Color(0xFFA5F3FC),
    secondary = Color(0xFF38BDF8),
    background = Color(0xFF090F1A),
    surface = Color(0xFF0F172A),
    surfaceContainerLow = Color(0xFF131D31),
    surfaceContainer = Color(0xFF162136),
    surfaceVariant = Color(0xFF1E293B),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9)
)

private val BanditAmoledColors = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF001F26),
    primaryContainer = Color(0xFF0B2E38),
    onPrimaryContainer = Color(0xFFA5F3FC),
    secondary = Color(0xFF38BDF8),
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0B0B0E),
    surfaceContainer = Color(0xFF101014),
    surfaceVariant = Color(0xFF18181D),
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF8FAFC)
)

private val BanditLightColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF0891B2),
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F9),
    surfaceContainer = Color(0xFFEFF4F9),
    surfaceVariant = Color(0xFFE2E8F0)
)

@Composable
fun BanditTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val colorScheme = when (themeMode) {
        AppThemeMode.SYSTEM -> when {
            useDynamic && systemDark -> dynamicDarkColorScheme(context)
            useDynamic && !systemDark -> dynamicLightColorScheme(context)
            systemDark -> BanditDarkColors
            else -> BanditLightColors
        }
        AppThemeMode.LIGHT -> if (useDynamic) dynamicLightColorScheme(context) else BanditLightColors
        AppThemeMode.DARK -> if (useDynamic) dynamicDarkColorScheme(context) else BanditDarkColors
        AppThemeMode.AMOLED -> BanditAmoledColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

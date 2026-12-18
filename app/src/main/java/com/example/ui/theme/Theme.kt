package com.example.ui.theme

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

private val DarkColorScheme = darkColorScheme(
    primary = TealBright,
    onPrimary = DeepObsidian,
    primaryContainer = TealDarkContainer,
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = AmberWarm,
    onSecondary = DeepObsidian,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberSoft,
    background = DeepObsidian,
    onBackground = Color(0xFFF8FAFC),
    surface = SlateSurface,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = SlateCard,
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = SlateBorder,
    error = CrimsonError
)

private val LightColorScheme = lightColorScheme(
    primary = TealEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF134E4A),
    secondary = AmberWarm,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF78350F),
    background = ParchmentBg,
    onBackground = InkText,
    surface = ParchmentCard,
    onSurface = InkText,
    surfaceVariant = ParchmentVariant,
    onSurfaceVariant = Color(0xFF334155),
    outline = Color(0xFFCBD5E1),
    error = CrimsonError
)

@Composable
fun UTranslateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = UTranslateTypography,
        content = content
    )
}

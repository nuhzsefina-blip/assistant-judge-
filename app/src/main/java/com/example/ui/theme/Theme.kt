package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = JudicialDarkPrimary,
    onPrimary = JudicialDarkOnPrimary,
    primaryContainer = JudicialDarkPrimaryContainer,
    onPrimaryContainer = JudicialDarkOnPrimaryContainer,
    secondary = JudicialDarkSecondary,
    onSecondary = JudicialDarkOnSecondary,
    secondaryContainer = JudicialDarkSecondaryContainer,
    onSecondaryContainer = JudicialDarkOnSecondaryContainer,
    tertiary = JudicialDarkTertiary,
    onTertiary = JudicialDarkOnTertiary,
    tertiaryContainer = JudicialDarkTertiaryContainer,
    onTertiaryContainer = JudicialDarkOnTertiaryContainer,
    background = JudicialDarkBackground,
    onBackground = JudicialDarkOnBackground,
    surface = JudicialDarkSurface,
    onSurface = JudicialDarkOnSurface,
    surfaceVariant = JudicialDarkSurfaceVariant,
    onSurfaceVariant = JudicialDarkOnSurfaceVariant,
    outline = JudicialDarkOutline
)

private val LightColorScheme = lightColorScheme(
    primary = JudicialEmeraldPrimary,
    onPrimary = JudicialEmeraldOnPrimary,
    primaryContainer = JudicialEmeraldPrimaryContainer,
    onPrimaryContainer = JudicialEmeraldOnPrimaryContainer,
    secondary = JudicialGoldSecondary,
    onSecondary = JudicialGoldOnSecondary,
    secondaryContainer = JudicialGoldSecondaryContainer,
    onSecondaryContainer = JudicialGoldOnSecondaryContainer,
    tertiary = JudicialSlateTertiary,
    onTertiary = JudicialSlateOnTertiary,
    tertiaryContainer = JudicialSlateTertiaryContainer,
    onTertiaryContainer = JudicialSlateOnTertiaryContainer,
    background = JudicialLightBackground,
    onBackground = JudicialLightOnBackground,
    surface = JudicialLightSurface,
    onSurface = JudicialLightOnSurface,
    surfaceVariant = JudicialLightSurfaceVariant,
    onSurfaceVariant = JudicialLightOnSurfaceVariant,
    outline = JudicialLightOutline
)

@Composable
fun judicialOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.85f),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Keep consistent judicial emerald theme branding
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}

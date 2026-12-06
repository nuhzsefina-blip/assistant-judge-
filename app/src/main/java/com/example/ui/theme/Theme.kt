package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkJudicialColorScheme = darkColorScheme(
    primary = JudicialGold,
    onPrimary = ChamberMidnight,
    primaryContainer = JudicialGoldTint,
    onPrimaryContainer = JudicialGold,
    secondary = EmeraldTeal,
    onSecondary = ChamberMidnight,
    secondaryContainer = EmeraldTealTint,
    onSecondaryContainer = EmeraldTeal,
    tertiary = DefendantBlue,
    onTertiary = ChamberMidnight,
    tertiaryContainer = DefendantBlueTint,
    onTertiaryContainer = DefendantBlue,
    error = CoralDanger,
    onError = ChamberMidnight,
    errorContainer = CoralDangerTint,
    onErrorContainer = CoralDanger,
    background = ChamberMidnight,
    onBackground = IvoryHeading,
    surface = ChamberCard,
    onSurface = SlateBody,
    surfaceVariant = ChamberCardElevated,
    onSurfaceVariant = MutedLabel,
    outline = ChamberBorder,
    outlineVariant = ChamberBorderStrong
)

private val LightJudicialColorScheme = lightColorScheme(
    primary = LightGoldAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF5E7C3),
    onPrimaryContainer = JudicialNavyText,
    secondary = LightTealAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9F3EB),
    onSecondaryContainer = Color(0xFF0A4736),
    tertiary = Color(0xFF28559A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCE7FA),
    onTertiaryContainer = Color(0xFF163566),
    error = Color(0xFFB3261E),
    onError = Color.White,
    background = ParchmentBg,
    onBackground = JudicialNavyText,
    surface = ParchmentCard,
    onSurface = JudicialNavyText,
    surfaceVariant = ParchmentInput,
    onSurfaceVariant = MutedLightText,
    outline = ParchmentBorder,
    outlineVariant = ParchmentBorder
)

val JudicialShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun JudicialAssistantTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkJudicialColorScheme else LightJudicialColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JudicialTypography,
        shapes = JudicialShapes,
        content = content
    )
}

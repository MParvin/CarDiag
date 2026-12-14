package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkCockpitScheme = darkColorScheme(
  primary = CyanTelemetry,
  onPrimary = OnCyanTelemetry,
  primaryContainer = CyanTelemetryContainer,
  onPrimaryContainer = CyanTelemetry,
  secondary = AmberIgnition,
  onSecondary = Color(0xFF261A00),
  secondaryContainer = AmberContainer,
  onSecondaryContainer = AmberIgnition,
  tertiary = EmeraldHealthy,
  onTertiary = Color(0xFF00210E),
  tertiaryContainer = EmeraldContainer,
  onTertiaryContainer = EmeraldHealthy,
  error = CrimsonFault,
  onError = Color(0xFF2B0004),
  errorContainer = CrimsonContainer,
  onErrorContainer = Color(0xFFFFDAD6),
  background = CockpitCarbon,
  onBackground = TextPrimaryDark,
  surface = CockpitSlate,
  onSurface = TextPrimaryDark,
  surfaceVariant = CockpitSurface,
  onSurfaceVariant = TextSecondaryDark,
  surfaceContainerLow = CockpitSlate,
  surfaceContainer = CockpitSurface,
  surfaceContainerHigh = CockpitSurfaceHigh,
  outline = CockpitOutline,
  outlineVariant = CockpitOutlineDim
)

private val LightCockpitScheme = lightColorScheme(
  primary = CyanPrimaryLight,
  onPrimary = Color.White,
  primaryContainer = CyanContainerLight,
  onPrimaryContainer = Color(0xFF001F25),
  secondary = Color(0xFFB26A00),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFFFE0B2),
  onSecondaryContainer = Color(0xFF331B00),
  tertiary = Color(0xFF007A3D),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFC8F7DC),
  onTertiaryContainer = Color(0xFF00210E),
  error = Color(0xFFC62828),
  onError = Color.White,
  errorContainer = Color(0xFFFFDAD6),
  onErrorContainer = Color(0xFF410002),
  background = LightBg,
  onBackground = TextPrimaryLight,
  surface = LightSurface,
  onSurface = TextPrimaryLight,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = TextSecondaryLight,
  surfaceContainerLow = LightBg,
  surfaceContainer = LightSurface,
  surfaceContainerHigh = LightSurfaceVariant,
  outline = LightOutline,
  outlineVariant = Color(0xFFE2E8F0)
)

@Composable
fun DenaDiagTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit
) {
  // Intentional automotive cockpit palette (dark-first with clean light mode support)
  val colorScheme = if (darkTheme) DarkCockpitScheme else LightCockpitScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = AppTypography,
    content = content
  )
}

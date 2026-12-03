package org.npu.face_control.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB593),
    onPrimary = Color(0xFF552713),
    primaryContainer = Color(0xFF633420),
    onPrimaryContainer = Color(0xFFFFD9C8),
    secondary = Color(0xFFE9C6A8),
    onSecondary = Color(0xFF3C2517),
    secondaryContainer = Color(0xFF4E3428),
    onSecondaryContainer = Color(0xFFFFDBCA),
    tertiary = Color(0xFFBED3A1),
    tertiaryContainer = Color(0xFF324328),
    onTertiaryContainer = Color(0xFFDAE9C9),
    background = Color(0xFF211814),
    onBackground = Color(0xFFF9E8DE),
    surface = Color(0xFF281E19),
    surfaceContainer = Color(0xFF352621),
    onSurface = Color(0xFFF9E8DE),
    onSurfaceVariant = Color(0xFFDBC4B7),
    outline = Color(0xFFAA8D80),
    outlineVariant = Color(0xFF604940)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF933F28),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCA),
    onPrimaryContainer = Color(0xFF572919),
    secondary = Color(0xFF795743),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF2DFCF),
    onSecondaryContainer = Color(0xFF4B3023),
    tertiary = Color(0xFF406038),
    tertiaryContainer = Color(0xFFE3ECCD),
    onTertiaryContainer = Color(0xFF304B26),
    background = Color(0xFFFFF8EF),
    onBackground = Color(0xFF352720),
    surface = Color(0xFFFFFBF6),
    surfaceContainer = Color(0xFFF7EBDD),
    onSurface = Color(0xFF352720),
    onSurfaceVariant = Color(0xFF6B5144),
    outline = Color(0xFF97786D),
    outlineVariant = Color(0xFFE4CDBF)
)

private val SettingsColors = lightColorScheme(
    primary = Color(0xFF24558C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5F0FE),
    onPrimaryContainer = Color(0xFF16385E),
    secondary = Color(0xFF525579),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFEDFA),
    onSecondaryContainer = Color(0xFF333454),
    tertiary = Color(0xFF27625F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE5F3F1),
    onTertiaryContainer = Color(0xFF234C49),
    background = Color.White,
    onBackground = Color(0xFF172333),
    surface = Color.White,
    onSurface = Color(0xFF172333),
    onSurfaceVariant = Color(0xFF475568),
    surfaceVariant = Color(0xFFEAF0F6),
    surfaceContainer = Color(0xFFF0F4F8),
    surfaceContainerLow = Color(0xFFF7F9FC),
    surfaceContainerHigh = Color(0xFFEAF0F6),
    outline = Color(0xFF6D7B8D),
    outlineVariant = Color(0xFFD6DEE8),
    surfaceTint = Color(0xFF24558C)
)

@Composable
fun FaceControlTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}

@Composable
fun FaceControlSettingsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SettingsColors, typography = Typography, content = content)
}

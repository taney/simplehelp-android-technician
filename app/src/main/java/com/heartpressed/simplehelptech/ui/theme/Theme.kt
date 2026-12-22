package com.heartpressed.simplehelptech.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Purple = Color(0xFF8B5CFF)
val Blue = Color(0xFF3BA4FF)
val Cyan = Color(0xFF54D3FB)
val Bg = Color(0xFF070B14)
val Surface = Color(0xFF101624)
val SurfaceAlt = Color(0xFF171E2E)
val ClipboardSurface = Color(0xFF141820)
val Online = Color(0xFF3DDC97)
val Offline = Color(0xFF7A8499)
val Danger = Color(0xFFFF6B7A)

private val DarkColors = darkColorScheme(
    primary = Purple,
    onPrimary = Color.White,
    secondary = Blue,
    onSecondary = Color.White,
    tertiary = Cyan,
    background = Bg,
    onBackground = Color(0xFFF4F7FF),
    surface = Surface,
    onSurface = Color(0xFFF4F7FF),
    surfaceVariant = SurfaceAlt,
    onSurfaceVariant = Color(0xFFC5CEE0),
    error = Danger,
    outline = Color(0xFF2A3550),
)

@Composable
fun SimpleHelpTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content,
    )
}

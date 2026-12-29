package com.salz.rxplayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFFF0445A)
val Ink = Color(0xFF0C0C0E)
val Panel = Color(0xFF17171A)
val PanelHigh = Color(0xFF222227)
val TextPrimary = Color(0xFFF4F1EA)
val TextSecondary = Color(0xFFA1A1AA)
val Outline = Color(0xFF3A3A40)

private val RxColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Color(0xFFF2B8A2),
    onSecondary = Color(0xFF2A0F07),
    background = Ink,
    onBackground = TextPrimary,
    surface = Ink,
    onSurface = TextPrimary,
    surfaceVariant = PanelHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Panel,
    outline = Outline,
)

@Composable
fun RxPlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RxColorScheme, content = content)
}

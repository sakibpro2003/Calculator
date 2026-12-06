package com.bytecalc.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Yellow = Color(0xFFFFD60A)
val YellowDim = Color(0xFF8A7300)
val Black = Color(0xFF000000)
val KeyGrey = Color(0xFF1C1C1E)
val KeyOp = Color(0xFF2C2C2E)
val Line = Color(0xFF3A3A3C)
val TextDim = Color(0xFF8E8E93)
val ErrorRed = Color(0xFFFF6B6B)

private val scheme = darkColorScheme(
    primary = Yellow,
    onPrimary = Black,
    primaryContainer = YellowDim,
    onPrimaryContainer = Color.White,
    secondary = Yellow,
    onSecondary = Black,
    background = Black,
    onBackground = Color.White,
    surface = Black,
    onSurface = Color.White,
    surfaceVariant = KeyGrey,
    onSurfaceVariant = TextDim,
    surfaceContainer = KeyGrey,
    surfaceContainerHigh = KeyOp,
    surfaceContainerHighest = KeyOp,
    surfaceContainerLow = Color(0xFF0E0E0F),
    surfaceContainerLowest = Black,
    outline = Line,
    outlineVariant = Line,
    error = ErrorRed
)

@Composable
fun ByteCalcTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}

package io.github.raiven4ever.minnow.presentation.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private const val GREEN_ARGB = 0xff395f3b
private const val INK_ARGB = 0xff20291f
private const val MUTED_ARGB = 0xff586457
private const val TONAL_ARGB = 0xffe8ede4
private const val PAPER_ARGB = 0xfff8f8f4

internal val green = Color(GREEN_ARGB)
internal val ink = Color(INK_ARGB)
internal val muted = Color(MUTED_ARGB)
internal val palette = lightColorScheme(
    primary = green, onPrimary = Color.White, secondaryContainer = Color(TONAL_ARGB),
    onSecondaryContainer = green, surface = Color(PAPER_ARGB), onSurface = ink
)

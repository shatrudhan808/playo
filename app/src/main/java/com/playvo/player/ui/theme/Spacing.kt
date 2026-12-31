package com.playvo.player.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class MediaXSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val miniPlayerHeight: Dp = 68.dp,
    val bottomBarHeight: Dp = 74.dp,
    val touchTargetMin: Dp = 48.dp
)

object MediaXRadii {
    val chip: Dp = 12.dp
    val card: Dp = 16.dp
    val hero: Dp = 24.dp
}

val LocalMediaXSpacing = staticCompositionLocalOf { MediaXSpacing() }

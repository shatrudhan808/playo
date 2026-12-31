package com.playvo.player.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val MediaXShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(MediaXRadii.chip),
    medium = RoundedCornerShape(MediaXRadii.card),
    large = RoundedCornerShape(MediaXRadii.hero),
    extraLarge = RoundedCornerShape(28.dp)
)

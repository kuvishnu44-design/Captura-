package com.brand.gamerec.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val BrandCardShape = RoundedCornerShape(16.dp)
val BrandButtonShape = RoundedCornerShape(12.dp)
val BrandChipShape = CircleShape

val CapturaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = BrandButtonShape,   // 12dp buttons & inputs
    medium = BrandCardShape,    // 16dp cards
    large = BrandCardShape,     // 16dp cards
    extraLarge = BrandCardShape // 16dp sheets/cards
)

package com.brand.screenrec.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val BrandCardShape = RoundedCornerShape(16.dp)
val BrandButtonShape = RoundedCornerShape(12.dp)
val BrandChipShape = CircleShape

val CapturaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = BrandButtonShape,
    medium = BrandCardShape,
    large = BrandCardShape,
    extraLarge = BrandCardShape
)

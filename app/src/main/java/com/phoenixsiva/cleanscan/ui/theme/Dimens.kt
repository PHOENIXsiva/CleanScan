package com.phoenixsiva.cleanscan.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class CleanScanSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp
)

@Immutable
data class CleanScanRadius(
    val card: Dp = 12.dp,
    val button: Dp = 12.dp,
    val fab: Dp = 16.dp,
    val sheet: Dp = 20.dp
)

val LocalCleanScanSpacing = staticCompositionLocalOf { CleanScanSpacing() }
val LocalCleanScanRadius = staticCompositionLocalOf { CleanScanRadius() }

val CleanScanShapes = Shapes(
    small = RoundedCornerShape(12.dp),   // button
    medium = RoundedCornerShape(12.dp),  // card
    large = RoundedCornerShape(16.dp),   // fab
    extraLarge = RoundedCornerShape(20.dp) // sheet
)

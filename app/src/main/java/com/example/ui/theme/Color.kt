package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val StudioObsidian = Color(0xFF080A12)
val StudioCharcoal = Color(0xFF0F1320)
val StudioSurface = Color(0xFF151A2B)
val StudioSurfaceElevated = Color(0xFF1C2338)
val StudioBorder = Color(0xFF28314D)
val StudioBorderBright = Color(0xFF3B4770)

val ElectricViolet = Color(0xFF8B5CF6)
val VioletGlow = Color(0xFFA78BFA)
val ElectricBlue = Color(0xFF3B82F6)
val CyanSpark = Color(0xFF22D3EE)

val EmeraldSuccess = Color(0xFF10B981)
val AmberWarning = Color(0xFFF59E0B)
val RoseError = Color(0xFFEF4444)

val TextPrimary = Color(0xFFF3F6FF)
val TextSecondary = Color(0xFFA3B0CC)
val TextMuted = Color(0xFF6B7896)

val StudioPrimaryGradient = Brush.linearGradient(
    colors = listOf(ElectricViolet, ElectricBlue)
)

val StudioAccentGradient = Brush.horizontalGradient(
    colors = listOf(ElectricViolet, Color(0xFF6366F1), CyanSpark)
)

val StudioCardGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF1B1638), Color(0xFF111A33))
)

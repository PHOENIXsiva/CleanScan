package com.phoenixsiva.cleanscan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Android default sans-serif resolves to Roboto (matching replica/design/tokens.json)
private val CleanScanFontFamily = FontFamily.SansSerif

private val HeadlineStyle = TextStyle(
    fontFamily = CleanScanFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 24.sp,
    lineHeight = 32.sp,
    letterSpacing = 0.sp
)

private val TitleStyle = TextStyle(
    fontFamily = CleanScanFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 18.sp,
    lineHeight = 24.sp,
    letterSpacing = 0.sp
)

private val BodyStyle = TextStyle(
    fontFamily = CleanScanFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.15.sp
)

private val LabelStyle = TextStyle(
    fontFamily = CleanScanFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.1.sp
)

private val CaptionStyle = TextStyle(
    fontFamily = CleanScanFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp
)

val Typography = Typography(
    headlineLarge = HeadlineStyle,
    headlineMedium = HeadlineStyle,
    headlineSmall = HeadlineStyle,
    titleLarge = TitleStyle,
    titleMedium = TitleStyle,
    titleSmall = LabelStyle,
    bodyLarge = BodyStyle,
    bodyMedium = BodyStyle,
    bodySmall = CaptionStyle,
    labelLarge = LabelStyle,
    labelMedium = LabelStyle,
    labelSmall = CaptionStyle
)

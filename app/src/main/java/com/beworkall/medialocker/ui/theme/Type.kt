package com.beworkall.medialocker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Two voices, no font files.
 *
 * Bundling a typeface would add weight for no security benefit, and downloading one
 * is impossible in an app with no INTERNET permission — so the type does its work
 * through role and spacing instead. The system sans carries prose; the system mono
 * carries anything the user counts, types, or verifies: digits, codes, file sizes,
 * key fingerprints. Wide tracking on the mono makes a 6-digit PIN readable at a glance.
 */
private val Mono = FontFamily.Monospace

val NumeralStyle = TextStyle(
    fontFamily = Mono,
    fontSize = 28.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 4.sp
)

val CodeStyle = TextStyle(
    fontFamily = Mono,
    fontSize = 13.sp,
    letterSpacing = 1.sp
)

val EyebrowStyle = TextStyle(
    fontFamily = Mono,
    fontSize = 11.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 2.sp
)

val LockerTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 30.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Normal
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelSmall = EyebrowStyle
)

package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val EditorialSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val EditorialMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium)
)

fun createEditorialTypography(scale: Float = 1.0f): Typography {
    fun s(value: Float) = (value * scale).sp
    return Typography(
        headlineMedium = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(24f),
            lineHeight = s(32f),
            letterSpacing = (-0.25).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(20f),
            lineHeight = s(28f),
            letterSpacing = 0.sp
        ),
        titleLarge = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(19f),
            lineHeight = s(27f)
        ),
        titleMedium = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(16f),
            lineHeight = s(23f),
            letterSpacing = 0.1.sp
        ),
        titleSmall = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(14f),
            lineHeight = s(20f),
            letterSpacing = 0.1.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(15.5f),
            lineHeight = s(25f),
            letterSpacing = 0.15.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(14f),
            lineHeight = s(22f),
            letterSpacing = 0.15.sp
        ),
        bodySmall = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(12.5f),
            lineHeight = s(18f),
            letterSpacing = 0.2.sp
        ),
        labelLarge = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(13.5f),
            lineHeight = s(18f),
            letterSpacing = 0.1.sp
        ),
        labelMedium = TextStyle(
            fontFamily = EditorialSansFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(12f),
            lineHeight = s(16f),
            letterSpacing = 0.2.sp
        ),
        labelSmall = TextStyle(
            fontFamily = EditorialMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(11f),
            lineHeight = s(15f),
            letterSpacing = 0.3.sp
        )
    )
}

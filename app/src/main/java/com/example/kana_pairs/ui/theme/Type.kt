package com.example.kana_pairs.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val defaults = Typography()

val KanaTypography = Typography(
    titleLarge = defaults.titleLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp),
    titleMedium = defaults.titleMedium.copy(fontWeight = FontWeight.Bold),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp),
)

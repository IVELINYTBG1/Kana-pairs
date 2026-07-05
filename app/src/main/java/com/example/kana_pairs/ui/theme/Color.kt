package com.example.kana_pairs.ui.theme

import androidx.compose.ui.graphics.Color

/** Duolingo's signature palette — used for buttons, ratings, streaks. */
object Duo {
    val Green = Color(0xFF58CC02)
    val GreenEdge = Color(0xFF46A302)
    val Blue = Color(0xFF1CB0F6)
    val BlueEdge = Color(0xFF1899D6)
    val Red = Color(0xFFFF4B4B)
    val RedEdge = Color(0xFFD33131)
    val Orange = Color(0xFFFF9600)
    val OrangeEdge = Color(0xFFCC7A00)
    val Yellow = Color(0xFFFFC800)
    val Purple = Color(0xFFCE82FF)
}

// GitHub-dark inspired neutrals: a deep, true dark mode.
val DarkBackground = Color(0xFF0D1117)
val DarkSurface = Color(0xFF151B23)
val DarkSurfaceVariant = Color(0xFF1F262E)
val DarkOnBackground = Color(0xFFE6EDF3)
val DarkOnSurfaceVariant = Color(0xFF9BA4AF)
val DarkOutline = Color(0xFF3A424C)
val DarkOutlineVariant = Color(0xFF262D36)

val LightBackground = Color(0xFFF6F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEFF1F4)
val LightOnBackground = Color(0xFF1F2328)
val LightOnSurfaceVariant = Color(0xFF59636E)
val LightOutline = Color(0xFFD0D7DE)
val LightOutlineVariant = Color(0xFFE7EBEF)

/** GitHub-style heatmap scales, level 0 (empty) → 4 (hottest). */
val HeatmapDark = listOf(
    Color(0xFF21262D), Color(0xFF0E4429), Color(0xFF006D32), Color(0xFF26A641), Color(0xFF39D353),
)
val HeatmapLight = listOf(
    Color(0xFFEBEDF0), Color(0xFF9BE9A8), Color(0xFF40C463), Color(0xFF30A14E), Color(0xFF216E39),
)

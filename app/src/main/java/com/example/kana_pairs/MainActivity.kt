package com.example.kana_pairs

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.kana_pairs.data.Settings
import com.example.kana_pairs.data.ThemeMode
import com.example.kana_pairs.ui.BrowseScreen
import com.example.kana_pairs.ui.HomeScreen
import com.example.kana_pairs.ui.ReviewScreen
import com.example.kana_pairs.ui.SettingsScreen
import com.example.kana_pairs.ui.SyncScreen
import com.example.kana_pairs.ui.theme.KanaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as KanaApp).container
        setContent {
            val settings by container.settings.flow.collectAsState(initial = Settings())
            val dark = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }
            DisposableEffect(dark) {
                // Keep system bar icon contrast in sync with the in-app theme choice.
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                onDispose {}
            }
            KanaTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    KanaNav()
                }
            }
        }
    }
}

@Composable
private fun KanaNav() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onStudy = { nav.navigate("review") },
                onBrowse = { nav.navigate("browse") },
                onSettings = { nav.navigate("settings") },
                onSync = { nav.navigate("sync") },
            )
        }
        composable("review") { ReviewScreen(onExit = { nav.popBackStack() }) }
        composable("browse") { BrowseScreen(onBack = { nav.popBackStack() }) }
        composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
        composable("sync") { SyncScreen(onBack = { nav.popBackStack() }) }
    }
}

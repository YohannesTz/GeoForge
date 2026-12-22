package com.github.yohannestz.geoforge

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.github.yohannestz.geoforge.data.settings.AppSettings
import com.github.yohannestz.geoforge.ui.map.MapScreen
import com.github.yohannestz.geoforge.ui.settings.SettingsScreen
import com.github.yohannestz.geoforge.ui.theme.GeoForgeTheme
import com.github.yohannestz.geoforge.ui.theme.isDark

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settingsFlow = (application as GeoForgeApp).container.settings.settings

        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val dark = settings.themeMode.isDark()

            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }

            GeoForgeTheme(darkTheme = dark) {
                val nav = rememberNavController()
                NavHost(
                    navController = nav,
                    startDestination = "map",
                    enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
                    exitTransition = { fadeOut() },
                    popEnterTransition = { fadeIn() },
                    popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
                ) {
                    composable("map") {
                        MapScreen(onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } }, dark = dark)
                    }
                    composable("settings") {
                        SettingsScreen(onBack = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}

package com.crazyapps.mikhuy

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.crazyapps.mikhuy.config.AppConfig
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.config.androidPlatform

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Dark theme only: light system bar icons on the dark app background.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        hideSystemBars()

        val config = AppConfig(
            dataMode = DataMode.parse(BuildConfig.DATA_MODE),
            apiBaseUrl = BuildConfig.API_BASE_URL,
            apiToken = BuildConfig.API_TOKEN,
            googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
            userAgent = "Mikhuy/${BuildConfig.VERSION_NAME} (Android)",
            appVersion = BuildConfig.VERSION_NAME,
            debugTools = BuildConfig.DEBUG,
        )
        val platform = androidPlatform(applicationContext, config)
        setContent {
            App(platform)
        }
    }

    /**
     * Landscape game layout: the mockups use the full 844 × 390 frame, so the system bars are hidden
     * and come back temporarily with a swipe from the edge.
     */
    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

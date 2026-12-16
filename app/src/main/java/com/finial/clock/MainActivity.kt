package com.finial.clock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finial.clock.domain.AppSettings
import com.finial.clock.ui.FinialApp
import com.finial.clock.ui.theme.FinialTheme

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val container = (applicationContext as FinialApplication).container

        setContent {
            val settings by container.preferences.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val windowSizeClass = calculateWindowSizeClass(this)

            FinialTheme(
                themeMode = settings.themeMode,
                useDynamicColor = settings.useDynamicColor
            ) {
                FinialApp(widthSizeClass = windowSizeClass.widthSizeClass)
            }
        }
    }
}

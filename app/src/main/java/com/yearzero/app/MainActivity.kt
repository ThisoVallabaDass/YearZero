package com.yearzero.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import com.yearzero.app.ui.navigation.YearZeroApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = appContainer.settings
        setContent {
            val mode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            YearZeroTheme(mode) { YearZeroApp() }
        }
    }
}

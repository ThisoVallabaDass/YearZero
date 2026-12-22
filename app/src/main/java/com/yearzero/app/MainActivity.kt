package com.yearzero.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.service.GuardianKeepAliveService
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import com.yearzero.app.core.ui.motion.VoyageEffectsHost
import com.yearzero.app.feature.finance.capture.PaymentListener
import com.yearzero.app.ui.navigation.YearZeroApp

class MainActivity : ComponentActivity() {
    private var requestedTab by mutableStateOf<String?>(null)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { GuardianKeepAliveService.start(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestedTab = intent.getStringExtra(OpenTab.EXTRA)
        val settings = appContainer.settings
        setContent {
            val mode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            YearZeroTheme(mode) {
                val light = MaterialTheme.colorScheme.background.luminance() > .5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                VoyageEffectsHost(settings) {
                    YearZeroApp(requestedTab = requestedTab, onTabRequestHandled = { requestedTab = null })
                }
            }
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        GuardianKeepAliveService.start(this)
    }

    override fun onStart() {
        super.onStart()
        appContainer.vaultLock.onReturn()
    }

    override fun onResume() {
        super.onResume()
        PaymentListener.requestReconnect(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) appContainer.vaultLock.onLeave()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(OpenTab.EXTRA)?.let { requestedTab = it }
    }
}

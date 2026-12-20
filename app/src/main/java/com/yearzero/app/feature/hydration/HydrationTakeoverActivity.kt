package com.yearzero.app.feature.hydration

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.motion.LiquidHeart
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Tier 2 water alert: covers the screen until water is logged or deliberately postponed. */
class HydrationTakeoverActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val container = appContainer
        setContent {
            val mode by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val status by container.hydration.observeStatus()
                .collectAsStateWithLifecycle(initialValue = HydrationStatus(null, 0, 2000, 0))
            val scope = rememberCoroutineScope()
            BackHandler { /* Log water or postpone; back does not dismiss. */ }

            fun logAndClose(ml: Int) {
                scope.launch {
                    container.hydration.log(ml)
                    NotificationManagerCompat.from(this@HydrationTakeoverActivity).cancel(NotificationIds.HYDRATION)
                    delay(700)
                    finish()
                }
            }

            YearZeroTheme(mode) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Water break, captain", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${status.consumedMl} / ${status.goalMl} ml · ${status.behindMl} ml behind pace",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(28.dp))
                        LiquidHeart(progress = status.progress, size = 168.dp, color = WaterBlue)
                        Spacer(Modifier.height(28.dp))
                        Text(
                            "Drink now and log it to clear this screen.",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(250, 500, 750).forEach { ml ->
                                Button(onClick = { logAndClose(ml) }, modifier = Modifier.weight(1f)) { Text("+$ml") }
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                        HoldToConfirmButton(
                            text = "Hold to postpone 30 min",
                            onConfirm = {
                                scope.launch {
                                    val until = System.currentTimeMillis() + 30 * Times.MINUTE
                                    container.hydrationSettings.snooze(until)
                                    HydrationScheduler.scheduleNext(this@HydrationTakeoverActivity, until)
                                    NotificationManagerCompat.from(this@HydrationTakeoverActivity).cancel(NotificationIds.HYDRATION)
                                    finish()
                                }
                            },
                            holdMillis = 1500,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    companion object {
        val WaterBlue = Color(0xFF3B8EA5)

        fun intent(context: Context): Intent =
            Intent(context, HydrationTakeoverActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

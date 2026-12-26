package com.yearzero.app.feature.hydration

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.yearzero.app.core.service.Overlays
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.motion.LiquidHeart
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.motion.VoyageEffectsHost
import com.yearzero.app.core.ui.cabin.CabinScreen
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val WaterBlue = Color(0xFF3B8EA5)

/**
 * Tier 2 water alert: covers the screen until water is logged or deliberately postponed.
 * From the background it is drawn as an overlay ([WaterTakeover.show]); the activity is used by
 * the full-screen notification on the lock screen and by the in-app preview.
 */
object WaterTakeover {
    suspend fun show(context: Context): Boolean = Overlays.show(context) { dismiss ->
        WaterTakeoverHost(context, onDone = dismiss)
    }
}

@Composable
private fun WaterTakeoverHost(context: Context, onDone: () -> Unit) {
    val container = context.appContainer
    val status by container.hydration.observeStatus()
        .collectAsStateWithLifecycle(initialValue = HydrationStatus(null, 0, 2000, 0))
    val scope = rememberCoroutineScope()
    WaterTakeoverContent(
        status = status,
        onLog = { ml ->
            scope.launch {
                container.hydration.log(ml)
                NotificationManagerCompat.from(context).cancel(NotificationIds.HYDRATION)
                delay(700)
                onDone()
            }
        },
        onPostpone = {
            scope.launch {
                val until = System.currentTimeMillis() + 30 * Times.MINUTE
                container.hydrationSettings.snooze(until)
                HydrationScheduler.scheduleNext(context, until)
                NotificationManagerCompat.from(context).cancel(NotificationIds.HYDRATION)
                onDone()
            }
        }
    )
}

@Composable
fun WaterTakeoverContent(status: HydrationStatus, onLog: (Int) -> Unit, onPostpone: () -> Unit) {
    val playCue = LocalVoyageCue.current
    CabinScreen(HarborScene.SHIP) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            HarborBanner("Water break", "Refuel your voyage", HarborScene.SHIP)
            Spacer(Modifier.height(8.dp))
            Text(
                "${status.consumedMl} / ${status.goalMl} ml · ${status.behindMl} ml behind pace",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            LiquidHeart(progress = status.progress, size = 112.dp, color = WaterBlue)
            Spacer(Modifier.height(18.dp))
            Text("Drink now and log it to clear this screen.", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(250, 500, 750).forEach { ml ->
                    Button(onClick = { playCue(VoyageCue.WATER); onLog(ml) }, modifier = Modifier.weight(1f)) { Text("+$ml") }
                }
            }
            Spacer(Modifier.height(28.dp))
            HoldToConfirmButton(
                text = "Hold to postpone 30 min",
                onConfirm = onPostpone,
                holdMillis = 1500,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

class HydrationTakeoverActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        val container = appContainer
        setContent {
            val mode by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            BackHandler { /* Log water or postpone; back does not dismiss. */ }
            YearZeroTheme(mode) { VoyageEffectsHost(container.settings) { WaterTakeoverHost(this@HydrationTakeoverActivity, onDone = { finish() }) } }
        }
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, HydrationTakeoverActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

package com.yearzero.app.feature.impulse

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.service.Overlays
import com.yearzero.app.core.service.goHome
import com.yearzero.app.core.ui.cabin.CabinScreen
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.motion.VoyageEffectsHost
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import com.yearzero.app.feature.impulse.data.ImpulseOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The ways out of an urge, in the order they are offered. */
enum class UrgeExit(val label: String) {
    WATER("Drink 250 ml of water"),
    LEARN("Open today's learning"),
    VIDEO("Play my distraction video"),
    MOVE("Quick reset: 20 push-ups, then come back"),
    /** Only offered when the browsing shield opened this. */
    FALSE_ALARM("It wasn't that"),
    LAPSE("Hold to log a lapse")
}

/** Does what the button said; [home] leaves whatever app was open underneath. */
private suspend fun Context.carryOut(exit: UrgeExit, home: Boolean) {
    val container = appContainer
    when (exit) {
        UrgeExit.WATER -> {
            withContext(Dispatchers.IO) { container.hydration.log(250) }
            goHome()
        }
        UrgeExit.LEARN -> startActivity(OpenTab.intent(this, OpenTab.VOYAGE))
        UrgeExit.VIDEO -> {
            val target = withContext(Dispatchers.IO) { container.impulseSettings.currentTarget() }
            YouTubeRedirect.open(this, target)
        }
        UrgeExit.MOVE -> goHome()
        UrgeExit.LAPSE -> if (home) goHome()
        UrgeExit.FALSE_ALARM -> Unit
    }
}

/** Urge reset: a pause with better headings, opened by hand from Discipline or by tapping one of Nila's notifications. */
class ImpulsePopupActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = appContainer

        setContent {
            val mode by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val scope = rememberCoroutineScope()
            YearZeroTheme(mode) {
                VoyageEffectsHost(container.settings) {
                    UrgeResetContent("Good call opening this first. The urge passes in a few minutes if you change heading now.", byShield = false) { exit ->
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                container.impulse.log(if (exit == UrgeExit.LAPSE) ImpulseOutcome.CONTINUED else ImpulseOutcome.RESISTED)
                            }
                            carryOut(exit, home = false)
                            finish()
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, ImpulsePopupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        fun open(context: Context) = context.startActivity(intent(context))
    }
}

/** The same pause, opened over the browser the moment the shield refuses an adult site. */
object UrgeOverlay {
    /** [eventId] is the record already made for it. Returns false if the screen may not be covered, for example during a payment. */
    suspend fun show(context: Context, eventId: Long): Boolean {
        val container = context.applicationContext.appContainer
        return Overlays.show(context) { dismiss ->
            UrgeResetContent("I blocked that page. The urge passes in a few minutes if you change heading now.", byShield = true) { exit ->
                container.appScope.launch(Dispatchers.Main) {
                    withContext(Dispatchers.IO) {
                        when (exit) {
                            UrgeExit.FALSE_ALARM -> container.impulse.delete(eventId)
                            UrgeExit.LAPSE -> container.impulse.log(ImpulseOutcome.CONTINUED)
                            else -> Unit // Already counted as an urge you were steered away from.
                        }
                    }
                    context.applicationContext.carryOut(exit, home = true)
                    dismiss()
                }
            }
        }
    }
}

@Composable
private fun UrgeResetContent(message: String, byShield: Boolean, onExit: (UrgeExit) -> Unit) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext.appContainer
    val streak by container.impulse.observeCleanStreakDays().collectAsStateWithLifecycle(initialValue = 0)
    CabinScreen(HarborScene.BEACON) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            HarborBanner("Hold the helm", "Choose your next heading", HarborScene.BEACON)
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Text(
                when (streak) {
                    0 -> "Your streak starts today."
                    1 -> "1 day clean. Keep the streak alive."
                    else -> "$streak days clean. Keep the streak alive."
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(Modifier.height(28.dp))

            val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            Button(onClick = { onExit(UrgeExit.WATER) }, modifier = buttonModifier) { Text(UrgeExit.WATER.label) }
            listOf(UrgeExit.LEARN, UrgeExit.VIDEO, UrgeExit.MOVE).forEach { exit ->
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(onClick = { onExit(exit) }, modifier = buttonModifier) { Text(exit.label) }
            }
            if (byShield) TextButton(onClick = { onExit(UrgeExit.FALSE_ALARM) }, modifier = Modifier.padding(top = 8.dp)) { Text(UrgeExit.FALSE_ALARM.label) }

            Spacer(Modifier.height(if (byShield) 12.dp else 28.dp))
            HoldToConfirmButton(
                text = UrgeExit.LAPSE.label,
                onConfirm = { onExit(UrgeExit.LAPSE) },
                holdMillis = 2500,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Logging a lapse restarts your streak. Being honest still counts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

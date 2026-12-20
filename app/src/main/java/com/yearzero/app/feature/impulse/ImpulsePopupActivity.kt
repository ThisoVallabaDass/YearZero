package com.yearzero.app.feature.impulse

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import com.yearzero.app.feature.impulse.data.ImpulseOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Stage 1 of the Impulse Guardian: pause the urge and offer a better heading. */
class ImpulsePopupActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = appContainer
        val triggeredIn = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)

        setContent {
            val mode by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val streak by container.impulse.observeCleanStreakDays().collectAsStateWithLifecycle(initialValue = 0)
            val config by container.impulseSettings.config.collectAsStateWithLifecycle(initialValue = ImpulseConfig())
            val scope = rememberCoroutineScope()
            BackHandler { /* Pick a heading; back does not dismiss. */ }

            fun resisted(then: suspend () -> Unit) {
                scope.launch {
                    if (!preview) withContext(Dispatchers.IO) { container.impulse.log(ImpulseOutcome.RESISTED) }
                    ImpulseWatch.clear()
                    then()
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
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.size(84.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    PirateIcons.LogPose, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(44.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Text("Hold the helm, captain.", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "This is the course you said you'd steer away from. The urge passes in a few minutes if you change heading now.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            if (streak == 1) "1 day clean. Keep the streak alive." else "$streak days clean. Keep the streak alive.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.height(28.dp))

                        val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        Button(onClick = {
                            resisted {
                                withContext(Dispatchers.IO) { container.hydration.log(250) }
                                goHome(this@ImpulsePopupActivity)
                            }
                        }, modifier = buttonModifier) { Text("Drink 250 ml of water") }
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(onClick = {
                            resisted { startActivity(OpenTab.intent(this@ImpulsePopupActivity, OpenTab.VOYAGE)) }
                        }, modifier = buttonModifier) { Text("Open today's learning") }
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(onClick = {
                            resisted { YouTubeRedirect.open(this@ImpulsePopupActivity, config.youtubeTarget) }
                        }, modifier = buttonModifier) { Text("Play my distraction video") }
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(onClick = {
                            resisted { goHome(this@ImpulsePopupActivity) }
                        }, modifier = buttonModifier) { Text("Quick reset: 20 push-ups, then come back") }

                        Spacer(Modifier.height(28.dp))
                        HoldToConfirmButton(
                            text = "Hold to continue anyway",
                            onConfirm = {
                                scope.launch {
                                    if (!preview) withContext(Dispatchers.IO) { container.impulse.log(ImpulseOutcome.CONTINUED) }
                                    if (!preview && triggeredIn.isNotEmpty()) ImpulseWatch.arm(triggeredIn)
                                    finish()
                                }
                            },
                            holdMillis = 2500,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "If you continue, YearZero will close it and open your video instead.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    companion object {
        private const val EXTRA_PACKAGE = "triggered_package"
        private const val EXTRA_PREVIEW = "preview"

        fun launch(context: Context, triggeredPackage: String, preview: Boolean = false) {
            val intent = Intent(context, ImpulsePopupActivity::class.java)
                .putExtra(EXTRA_PACKAGE, triggeredPackage)
                .putExtra(EXTRA_PREVIEW, preview)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            try {
                context.startActivity(intent)
            } catch (_: RuntimeException) {
            }
        }

        fun goHome(context: Context) {
            context.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

package com.yearzero.app.core.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.yearzero.app.appContainer
import com.yearzero.app.core.ui.motion.VoyageEffectsHost
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen interruptions drawn as overlay windows instead of activities.
 *
 * Android 15+ refuses most activity starts from the background (an alarm, or a limit that runs
 * out while you keep scrolling), but a "display over other apps" window is always allowed. Nothing
 * is drawn while a payment app is open, because Google Pay then refuses to pay ([PaymentGuard]).
 */
object Overlays {
    private const val PAYMENT_CHECK_MILLIS = 500L
    /** The usage log can trail the screen by a moment. */
    private const val LOG_LAG_MILLIS = 3_000L

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var current: OverlayWindow? = null

    val isShowing: Boolean get() = current != null

    /**
     * Shows [content] over everything; it receives a dismiss callback. Returns false if the screen
     * may not be covered, so the caller can post a notification instead.
     */
    suspend fun show(context: Context, content: @Composable (dismiss: () -> Unit) -> Unit): Boolean {
        val app = context.applicationContext
        val mayCover = withContext(Dispatchers.IO) { Settings.canDrawOverlays(app) && app.appContainer.paymentGuard.isClear() }
        if (!mayCover) return false
        return withContext(Dispatchers.Main) {
            current?.dismiss()
            val window = OverlayWindow(app)
            val themed: @Composable (() -> Unit) -> Unit = { dismiss ->
                val mode by app.appContainer.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
                YearZeroTheme(mode) { VoyageEffectsHost(app.appContainer.settings) { content(dismiss) } }
            }
            val shown = window.show(themed)
            current = if (shown) window else null
            if (shown) app.appContainer.appScope.launch { closeIfPaying(app, window) }
            shown
        }
    }

    fun dismiss() {
        main.post { current?.dismiss(); current = null }
    }

    /** A payment app can still be opened underneath, from a notification or the recent-apps screen. */
    private suspend fun closeIfPaying(context: Context, window: OverlayWindow) {
        val screen = context.getSystemService(PowerManager::class.java)
        var from = System.currentTimeMillis() - LOG_LAG_MILLIS
        while (current === window) {
            val now = System.currentTimeMillis()
            if (screen.isInteractive && context.appContainer.paymentGuard.paymentOpenedSince(from, now)) dismiss()
            from = now - LOG_LAG_MILLIS
            delay(PAYMENT_CHECK_MILLIS)
        }
    }
}

/** Leaves the current app for the home screen. */
fun Context.goHome() = startActivity(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)

private class OverlayWindow(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null

    fun show(content: @Composable (dismiss: () -> Unit) -> Unit): Boolean {
        val o = OverlayOwner().also { it.start() }
        val v = ComposeView(context).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setContent { content { Overlays.dismiss() } }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE
        )
        if (Build.VERSION.SDK_INT >= 30) params.fitInsetsTypes = 0 // Also cover the strip behind the navigation bar.
        return try {
            wm.addView(v, params)
            view = v
            owner = o
            true
        } catch (_: RuntimeException) {
            o.stop()
            false
        }
    }

    fun dismiss() {
        view?.let { runCatching { wm.removeView(it) } }
        owner?.stop()
        view = null
        owner = null
    }
}

/** Minimal lifecycle + saved-state owner so Compose can run outside an activity. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    fun start() {
        savedState.performAttach()
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}

package com.yearzero.app.core.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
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
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.theme.YearZeroTheme
import com.yearzero.app.core.ui.motion.VoyageEffectsHost
import java.lang.ref.WeakReference

/**
 * Full-screen interruptions drawn as overlay windows instead of activities.
 *
 * Android 15+ refuses most activity starts from the background (an alarm, or a limit that runs
 * out while you keep scrolling), but an overlay window is always allowed: the Guardian's
 * accessibility overlay when it is on, otherwise a "display over other apps" overlay.
 */
object Overlays {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var guardian: WeakReference<AccessibilityService>? = null
    private var current: OverlayWindow? = null

    fun attachGuardian(service: AccessibilityService) {
        guardian = WeakReference(service)
    }

    fun detachGuardian(service: AccessibilityService) {
        if (guardian?.get() === service) guardian = null
        main.post { current?.dismiss(); current = null }
    }

    /** True if an overlay can be shown right now. */
    fun available(context: Context): Boolean = guardian?.get() != null || Settings.canDrawOverlays(context)

    /** Shows [content] over everything; it receives a dismiss callback. Returns false if no overlay is possible. */
    fun show(context: Context, content: @Composable (dismiss: () -> Unit) -> Unit): Boolean {
        if (!available(context)) return false
        main.post {
            current?.dismiss()
            val host = guardian?.get()
            val window = if (host != null) {
                OverlayWindow(host, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            } else {
                OverlayWindow(context.applicationContext, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            }
            current = window
            val themed: @Composable (() -> Unit) -> Unit = { dismiss ->
                val mode by context.appContainer.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
                YearZeroTheme(mode) { VoyageEffectsHost(context.appContainer.settings) { content(dismiss) } }
            }
            if (!window.show(themed)) current = null
        }
        return true
    }

    fun dismiss() {
        main.post { current?.dismiss(); current = null }
    }
}

private class OverlayWindow(private val context: Context, private val type: Int) {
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
        @Suppress("DEPRECATION")
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            PixelFormat.OPAQUE
        )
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

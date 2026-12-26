package com.yearzero.app.core.ui.scene

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.View
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay

/**
 * The surface a 3D scene is drawn on. It draws only when [requestRender] asks for it, keeps the
 * loaded scene while it is paused, and can draw at a lower resolution than the screen's.
 */
@SuppressLint("ViewConstructor")
class SceneSurface(context: Context, renderer: Renderer) : GLSurfaceView(context) {
    private var share = 0f
    private var running = true

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(SmoothEdges())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO      // the things in the scene are announced by the layer above it
        isFocusable = false
    }

    /** Draws at this share of the screen's pixels in each direction; the picture is stretched to fit. */
    fun resolution(next: Float) {
        if (next == share) return
        share = next
        applyResolution()
    }

    private fun applyResolution() {
        if (share <= 0f || width <= 0 || height <= 0) return
        if (share >= .999f) holder.setSizeFromLayout() else holder.setFixedSize((width * share).toInt().coerceAtLeast(2), (height * share).toInt().coerceAtLeast(2))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { applyResolution() }
    }

    /** Stops the drawing thread while the scene is not on screen. */
    fun run(next: Boolean) {
        if (next == running) return
        running = next
        if (next) onResume() else onPause()
    }

    /** 24-bit depth with smoothed edges if the phone has it; plainer formats otherwise. Never throws. */
    private class SmoothEdges : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig? {
            for (wish in WISHES) {
                val found = arrayOfNulls<EGLConfig>(1)
                val count = IntArray(1)
                val attributes = intArrayOf(
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, wish[0],
                    EGL10.EGL_RENDERABLE_TYPE, ES3, EGL10.EGL_SAMPLE_BUFFERS, if (wish[1] > 0) 1 else 0, EGL10.EGL_SAMPLES, wish[1], EGL10.EGL_NONE
                )
                if (egl.eglChooseConfig(display, attributes, found, 1, count) && count[0] > 0 && found[0] != null) return found[0]
            }
            return null
        }
        private companion object {
            const val ES3 = 0x40
            val WISHES = arrayOf(intArrayOf(24, 4), intArrayOf(24, 2), intArrayOf(24, 0), intArrayOf(16, 4), intArrayOf(16, 0))
        }
    }

    companion object {
        /** Whether this phone says it can do OpenGL ES 3 at all. */
        fun supported(context: Context): Boolean =
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000
    }
}

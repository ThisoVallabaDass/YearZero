package com.yearzero.app.feature.navigation

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.util.Log
import com.yearzero.app.core.ui.scene.*
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

internal class ChartRenderer(private val assets: AssetManager, private val light: String,
                             private val onFail: () -> Unit) : GLSurfaceView.Renderer {
    @Volatile var frame = ChartFrame()
    private var ready = false
    private var aspect = 1f
    private lateinit var scenery: ShaderProgram
    private lateinit var paint: ShaderProgram
    private lateinit var mesh: GlMesh

    private fun shader(name: String): ShaderProgram {
        fun read(suffix: String) = assets.open("navigation/$name.$suffix").bufferedReader().use { it.readText() }
        return ShaderProgram(name, read("vert"), read("frag"))
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        try {
            scenery = shader("room")
            paint = shader("chart")
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val bitmap = assets.open("cabin/stills/home_$light.webp").use { BitmapFactory.decodeStream(it,null,options) }
                ?: throw SceneUnsupported("Room texture failed")
            try { GlTexture.picture(bitmap).bind(0) } finally { bitmap.recycle() }
            scenery.use()
            scenery.set("room",0)
            mesh = GlMesh.upload(Archipelago().vertices(), intArrayOf(3,3,1))
            paint.use()
            Isle.entries.forEachIndexed { i, port -> paint.set("ports[$i]", port.point.x, port.point.y, 0f, 0f) }
            glEnable(GL_DEPTH_TEST)
            glProblem()?.let { throw SceneUnsupported("Chart setup $it") }
            ready = true
        } catch (e: Exception) {
            Log.w("NavigationRoom","Using the drawn chart",e)
            onFail()
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        aspect = width.toFloat()/height.coerceAtLeast(1)
        glViewport(0,0,width,height)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!ready) return
        val f = frame
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        scenery.use()
        scenery.set("env",aspect,f.time,f.light,0f)
        glBindVertexArray(0)
        glDrawArrays(GL_TRIANGLES,0,3)
        paint.use()
        paint.set("view",f.origin.x,f.origin.y,f.scale,f.scale*aspect)
        paint.set("sailing",f.ship.x,f.ship.y,f.heading,f.light)
        paint.set("clockTurn",f.time,f.angle)
        paint.set("chosen",f.leg)
        mesh.arrays(GL_TRIANGLES,mesh.count)
    }
}

package com.yearzero.app.feature.library

import android.content.res.AssetManager
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.viewinterop.AndroidView
import com.yearzero.app.core.ui.scene.GlMesh
import com.yearzero.app.core.ui.scene.SceneSurface
import com.yearzero.app.core.ui.scene.ShaderProgram
import com.yearzero.app.core.ui.scene.glProblem
import com.yearzero.app.core.ui.scene.SceneUnsupported
import kotlinx.coroutines.delay
import kotlin.math.*
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

// The drawer must sit above the bottom edge even when the device is held sideways.
private const val WIDTH_FOCAL = 1.20f
private const val HEIGHT_FOCAL = .718f

internal data class LibraryFrame(
    val time: Float = 0f, val entry: Float = 1f, val turn: Float = 0f, val book: Int = 0,
    val light: Float = 1f, val ladder: Float = 0f, val drawer: Float = 0f,
    val sand: Float = 0f, val globe: Float = 0f
) {
    val x get() = when(book) { 1 -> -.36f; 2 -> .36f; else -> 0f } * sin(PI.toFloat()*turn)
    val y get() = 2.5f - .66f*turn
    val z get() = 5.6f + 2.45f*(1-entry) - 1.34f*turn

    fun project(px: Float,py: Float,pz: Float,w: Float,h: Float): Offset {
        val lens = min(WIDTH_FOCAL*w,HEIGHT_FOCAL*h)/(z-pz)
        return Offset(w*.5f+(px-x)*lens,h*.44f-(py-y)*lens)
    }
}

/** GL resources belong to this surface's context and are released when leaving the room. */
private class LibraryRenderer(private val assets: AssetManager, private val fail: () -> Unit) : GLSurfaceView.Renderer {
    @Volatile var frame = LibraryFrame()
    private lateinit var paint: ShaderProgram
    private lateinit var room: GlMesh
    private lateinit var spines: GlMesh
    private var ready = false
    private var aspect = 1f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        try {
            fun code(ext: String) = assets.open("library/archive.$ext").bufferedReader().use { it.readText() }
            paint = ShaderProgram("library",code("vert"),code("frag"))
            val mesh = LibraryMesh()
            val slots = intArrayOf(3,2,3,2)
            room = GlMesh.upload(mesh.room(),slots)
            spines = GlMesh.upload(mesh.book(),slots)
            glEnable(GL_DEPTH_TEST)
            glClearColor(.115f,.068f,.07f,1f)
            glProblem()?.let { throw SceneUnsupported("Library setup $it") }
            ready = true
        } catch (e: Exception) {
            Log.w("ShipsLibrary","Opening the plain catalogue",e)
            fail()
        }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int,h: Int) {
        if (!ready) return
        // Wide views expose every shelf. Software drivers can stop the emulator
        // during this draw, before the app gets a GL error or can recover.
        val driver = glGetString(GL_RENDERER).orEmpty()
        if (w > h && (driver.contains("SwiftShader", true) || driver.contains("llvmpipe", true))) {
            ready = false
            fail()
            return
        }
        glViewport(0,0,w,h)
        aspect = w.toFloat()/h.coerceAtLeast(1)
        paint.use()
        paint.set("screen",w.toFloat(),h.toFloat())
        paint.set("focal",min(WIDTH_FOCAL,HEIGHT_FOCAL/aspect),min(WIDTH_FOCAL*aspect,HEIGHT_FOCAL))
    }

    override fun onDrawFrame(gl: GL10?) {
        if(!ready) return
        val f = frame
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        paint.use()
        paint.set("eye",f.x,f.y,f.z)
        paint.set("stage",f.time,f.entry,f.turn,f.light)
        paint.set("props",f.ladder,f.drawer,f.sand,f.globe)
        paint.set("selected",f.book)
        paint.set("books",0)
        room.arrays(GL_TRIANGLES,room.count)
        paint.set("books",1)
        glBindVertexArray(spines.vao)
        glDrawArraysInstanced(GL_TRIANGLES,0,spines.count,if(aspect<.8f) 448 else 896)
    }
}

@Composable
internal fun LibraryScene(frame: LibraryFrame, visible: Boolean, onFailure: () -> Unit) {
    val context = LocalContext.current
    val renderer = remember { LibraryRenderer(context.assets,onFailure) }
    val metrics = LocalResources.current.displayMetrics
    // Keep small screens sharp and avoid resizing the surface during a page transition.
    val nativeSize = min(metrics.widthPixels, metrics.heightPixels) <= 960
    val view = remember { SceneSurface(context,renderer) }
    val target by rememberUpdatedState(frame)
    var time by remember { mutableFloatStateOf(0f) }
    AndroidView({view}, Modifier.fillMaxSize(),onRelease = { it.run(false) })
    DisposableEffect(visible) {
        view.run(visible)
        onDispose { view.run(false) }
    }
    LaunchedEffect(visible,nativeSize) {
        if(!visible) return@LaunchedEffect
        view.resolution(if(nativeSize) 1f else .84f)
        var last = withFrameNanos { it }
        while(true) {
            val now = withFrameNanos { it }
            val dt = (now-last)*1e-9f
            last=now
            time+=dt.coerceAtMost(.065f)
            renderer.frame = target.copy(time=time)
            view.requestRender()
            delay(24)
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t=time
        val w=size.width
        val h=size.height
        val warm=Color(0xffffb13a)
        val rad=min(w*.20f,h*.15f)
        for (i in -1..1) {
            val pt=if (i==0) frame.project(.64f,1.34f,1.86f,w,h) else frame.project(i*1.15f,3.49f,1.08f,w,h)
            drawCircle(Brush.radialGradient(listOf(warm.copy((.56f+.04f*sin(t*9))*frame.entry),Color.Transparent),pt,rad),rad,pt)
        }
        repeat(62) { i ->
            val u=((i*163%487)/487f+.015f*sin(t*.61f+i))
            val v=((i*31%71)/71f+t*.009f)%1f
            drawCircle(Color(0xffffe0aa).copy((.36f+.26f*sin(t+i))*frame.entry),
                (.00072f+.00037f*(i%4))*min(w,h),Offset(w*u,h*v))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(.52f),Color.Transparent,Color.Transparent,Color.Black.copy(.60f))))
    }
}

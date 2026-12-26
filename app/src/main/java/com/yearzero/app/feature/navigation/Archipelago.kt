package com.yearzero.app.feature.navigation

import androidx.compose.ui.geometry.Offset
import kotlin.math.*
import kotlin.random.Random

/** All distances are in table radii. The touch layer and vertex shader share this orthographic camera. */
internal data class ChartFrame(
    val origin: Offset = Offset(.5f, .5f), val scale: Float = .45f, val angle: Float = 0f,
    val ship: Offset = Offset.Zero, val heading: Float = 0f, val time: Float = 0f, val light: Float = 1f,
    /** The leg whose island is ringed; the islands stand in the order of the legs. */
    val leg: Int = -1
) {
    fun turn(at: Offset) = Offset(cos(angle) * at.x - sin(angle) * at.y, sin(angle) * at.x + cos(angle) * at.y)
    fun project(at: Offset, width: Float, height: Float) =
        Offset(width * origin.x, height * origin.y) + turn(at).let { Offset(it.x, it.y * .76f) } * (width * scale)
}

/** A single, static vertex buffer. Only the water, pennants, ship and camera move in the shader. */
internal class Archipelago {
    private val random = Random(2027)
    private var data = FloatArray(240_000)
    private var used = 0
    private var material = 0f
    private var cx = 0f
    private var cz = 0f
    private data class P(val x: Float, val y: Float, val z: Float)
    private fun vertex(v: P, color: Int, shade: Float) {
        if (used + 7 > data.size) data = data.copyOf(data.size * 2)
        data[used++] = v.x + cx
        data[used++] = v.y
        data[used++] = v.z + cz
        data[used++] = (color shr 16) * shade / 255f
        data[used++] = (color shr 8 and 255) * shade / 255f
        data[used++] = (color and 255) * shade / 255f
        data[used++] = material
    }
    private fun tri(a: P, b: P, c: P, color: Int, light: Float = 1f) {
        vertex(a,color,light); vertex(b,color,light); vertex(c,color,light)
    }
    private fun ring(x: Float, z: Float, y: Float, a: Float, b: Float, h: Float, color: Int,
                     count: Int = 16, flat: Float = 1f, rough: Float = 0f, dx: Float = 0f) {
        fun pt(i: Int, top: Boolean): P {
            val t = (2 * PI * i / count).toFloat()
            val r = (if (top) b else a) * (1f + rough * (sin(3*t) + cos(7*t) * .56f + sin(11*t) * .26f))
            return P(x + cos(t)*r + if (top) dx else 0f, y + if (top) h else 0f, z + flat*sin(t)*r)
        }
        var last = pt(0,false)
        var high = pt(0,true)
        for (i in 1..count) {
            val next = pt(i,false)
            val up = pt(i,true)
            val light = .80f - .19f * cos(i*6.283f/count + .7f)
            tri(last, next, up, color, light)
            if (b > 0f) {
                tri(last, high, up, color, light)
                tri(high, up, P(x+dx,y+h,z), color)
            }
            last = next
            high = up
        }
    }
    private fun palm(x: Float, z: Float, h: Float) {
        val lean = x * .18f
        ring(x,z,.033f,.007f,.004f,h,0x96603d,7,dx=lean)
        val y = h + .034f
        val p = P(x+lean,y,z)
        for (j in 0..7) {
            val t = j*.7854f + h*16
            val s = h * (.57f + random.nextFloat() * .47f)
            fun leaf(f: Float, side: Float, dy: Float) = P(p.x+s*(cos(t)*f-sin(t)*side),y+s*dy,z+s*(sin(t)*f+cos(t)*side))
            val mid = leaf(.51f,0f,.27f)
            val tip = leaf(1f,0f,-.22f)
            for (side in listOf(-.155f,.155f)) {
                val edge = leaf(.45f,side,.11f)
                val green = if (j%2 == 0) 0x7cca5b else 0x32a466
                tri(p,edge,mid,green)
                tri(edge,mid,tip,green,if (side < 0) .72f else .94f)
            }
        }
    }
    private fun island(port: Isle) {
        cx = port.point.x
        cz = port.point.y
        ring(0f,0f,-.015f,.207f,.178f,.042f,0xffdb90,48,.8f,.113f)
        ring(-.012f,-.018f,.025f,.163f,.144f,.015f,0x85c659,42,.76f,.125f)
        repeat(19) {
            val a = random.nextFloat()*6.28f
            val r = .012f + random.nextFloat()*.022f
            val d = if (it%5==0) .232f else .13f
            val x = cos(a)*d
            val z = sin(a)*d*.76f
            val y = if (d > .2f) -.008f else .035f
            val c = if (d > .2f) 0x987e67 else if (it%2==0) 0x2c895c else 0x47a855
            ring(x,z,y,r,r*.7f,r,c,9,rough=.13f)
            ring(x,z,y+r,r*.7f,0f,r*.4f,c,9)
        }
        when (port) {
            Isle.SUMMIT, Isle.PEAKS -> {
                for (i in -1..1) {
                    val h = if (i == 0) .21f else .11f
                    val x = i*.075f
                    ring(x,-.03f,.034f,.093f,.034f,h*.72f,0x708278,12,.82f,.16f,.027f)
                    ring(x+.027f,-.03f,.034f+h*.72f,.035f,.006f,h*.28f,
                        if (port == Isle.SUMMIT) 0xfff9dc else 0xb0d875,12,.82f,.16f)
                }
            }
            Isle.RUINS -> {
                repeat(5) {
                    val x = (it - 2)*.037f
                    val h = if (it % 2 == 0) .12f else .065f
                    ring(x,-.04f,.03f,.017f,.013f,h,0xffdeac,10)
                    ring(x,-.04f,.03f+h,.021f,.022f,.016f,0xfff1bd,8)
                }
            }
            Isle.LIGHTHOUSE -> {
                ring(0f,0f,.03f,.057f,.031f,.18f,0xffecc6)
                ring(0f,0f,.096f,.049f,.042f,.041f,0xef5132)
                ring(0f,0f,.20f,.052f,.052f,.016f,0x3a3548)
                ring(0f,0f,.215f,.032f,.032f,.041f,0xffcf4c)
                ring(0f,0f,.255f,.052f,0f,.046f,0xf24e36)
            }
            Isle.VILLAGE -> {
                for (i in -1..1) {
                    val x = i*.065f
                    val h = if (i==0) .128f else .076f
                    ring(x,-.025f,.04f,.044f,.044f,h,0xffcf81,8)
                    ring(x,-.025f,.04f+h,.06f,.002f,.08f,0xc64d32,8)
                }
            }
        }
        palm(-.109f,.03f,.087f)
        palm(.066f,.073f,.064f)
        palm(.123f,-.026f,.084f)
    }
    private fun vessel() {
        cx = 0f; cz = 0f
        material = 1f
        ring(0f,0f,.005f,.046f,.079f,.053f,0x783623,16,.46f)
        ring(0f,0f,.058f,.081f,.082f,.012f,0xffc35c,16,.48f)
        ring(0f,0f,.067f,.005f,.004f,.164f,0x63342a,8)
        for (i in 0..1) {
            val y = .086f+i*.063f
            val w = .065f-i*.018f
            for (k in 0..7) {
                fun sail(j: Int, high: Boolean): P {
                    val u = j/4f-1f
                    return P(u*w*(if (high) .8f else 1f), y+.012f*u*u+if (high) .052f else 0f, .041f-.03f*u*u)
                }
                val color = if (i==1 && k in 3..4) 0xff9644 else 0xfff6d6
                tri(sail(k,false),sail(k+1,false),sail(k,true),color)
                tri(sail(k,true),sail(k+1,true),sail(k+1,false),color)
            }
        }
        tri(P(0f,.23f,0f),P(.069f,.214f,0f),P(0f,.198f,0f),0xff4430)
    }
    fun vertices(): FloatArray {
        material = 3f
        // Fluted pedestal, stepped brass collars and the thick rounded apron.
        ring(0f,0f,-1.93f,.81f,.43f,1.51f,0x774023,20,rough=.032f)
        ring(0f,0f,-.8f,.555f,.558f,.045f,0xe6a44b,96)
        ring(0f,0f,-.72f,.54f,.54f,.018f,0xe6a44b,96)
        ring(0f,0f,-.58f,.52f,1.07f,.38f,0x72311c,64)
        ring(0f,0f,-.29f,1.02f,1.03f,.03f,0xf6b356,96)
        ring(0f,0f,-.24f,1.05f,1.124f,.079f,0x994325,96)
        ring(0f,0f,-.162f,1.124f,1.124f,.153f,0xa46132,160)
        ring(0f,0f,-.149f,1.132f,1.132f,.013f,0xfdd284,160)
        ring(0f,0f,-.044f,1.132f,1.132f,.012f,0xfdd284,160)
        material = 2f
        ring(0f,0f,-.01f,1.122f,1.122f,.01f,0xffffff,160)
        material = 0f
        Isle.entries.forEach(::island)
        vessel()
        return data.copyOf(used)
    }
}

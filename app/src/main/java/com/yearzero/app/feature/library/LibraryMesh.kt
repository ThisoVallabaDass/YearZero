package com.yearzero.app.feature.library

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Coordinates in metres. The desk faces +z. All moving parts share a single static vertex buffer. */
internal class LibraryMesh {
    private var stream = FloatArray(330_000)
    private var tail = 0
    private var joint = 0
    private var angle = 0f
    private var tx = 0f
    private var tz = 0f
    private val tau = (2 * PI).toFloat()
    private val oak = 0x934a25
    private val walnut = 0x58271e
    private val dark = 0x301923
    private val gilt = 0xe6ad52
    private val ivory = 0xffe1a5
    private val red = 0x9a302d
    private val teal = 0x136059

    private fun v(x: Float, y: Float, z: Float, u: Float, w: Float, color: Int, shade: Float, mat: Int) {
        if (tail+10 > stream.size) stream = stream.copyOf(stream.size*2)
        stream[tail++] = tx + x*cos(angle)-z*sin(angle)
        stream[tail++] = y
        stream[tail++] = tz + z*cos(angle)+x*sin(angle)
        stream[tail++] = u
        stream[tail++] = w
        stream[tail++] = (color shr 16)*shade/255f
        stream[tail++] = (color shr 8 and 255)*shade/255f
        stream[tail++] = (color and 255)*shade/255f
        stream[tail++] = mat.toFloat()
        stream[tail++] = joint.toFloat()
    }

    private fun box(x: Float, y: Float, z: Float, width: Float, height: Float, depth: Float, color: Int, mat: Int = 0) {
        val a = width*.5f
        val b = height*.5f
        val c = depth*.5f
        fun face(dir: Int, sign: Float, shade: Float) {
            fun corner(i: Float, j: Float) {
                val dx = if (dir == 0) sign else i
                val dy = if (dir == 1) sign else j
                val dz = when (dir) { 0 -> i; 1 -> j; else -> sign }
                v(x+a*dx,y+b*dy,z+c*dz,.5f+.5f*i,.5f+.5f*j,color,shade,mat)
            }
            corner(-1f,-1f); corner(1f,-1f); corner(-1f,1f)
            corner(-1f,1f); corner(1f,1f); corner(1f,-1f)
        }
        face(2,1f,1f); face(2,-1f,.65f)
        face(0,-1f,.74f); face(0,1f,.71f)
        face(1,1f,1.16f); face(1,-1f,.43f)
    }

    private fun lathe(x: Float,y: Float,z: Float,low: Float,high: Float,h: Float,color: Int,mat: Int=1,n: Int=20) {
        for (i in 0 until n) {
            fun p(j: Int, upper: Boolean) {
                val a = tau*j/n
                val r = if(upper) high else low
                val shade = .74f+.22f*sin(a)+.14f*cos(3f*a)
                v(x+r*cos(a),if(upper) y+h else y,z+r*sin(a),j.toFloat()/n,if(upper) 1f else 0f,color,shade,mat)
            }
            p(i,false);p(i,true);p(i+1,false)
            p(i+1,false);p(i,true);p(i+1,true)
            if(high>0f) {
                p(i,true);p(i+1,true);v(x,y+h,z,.5f,.5f,color,1f,mat)
            }
        }
    }

    private fun round(x: Float,y: Float,z: Float,r: Float,color: Int,mat: Int=1) {
        for (i in -6..5) {
            val a = tau*i/24
            val b = tau*(i+1)/24
            lathe(x,y+sin(a)*r,z,cos(a)*r,cos(b)*r,(sin(b)-sin(a))*r,color,mat)
        }
    }

    private fun arch(radius: Float, z: Float, color: Int, mat: Int) {
        fun p(x: Float,y: Float) = v(x,y,z,x,y,color,1f,mat)
        val top = 3.10f
        for (i in 0..47) {
            val a = i*tau/96
            val b = (i+1)*tau/96
            p(0f,top);p(radius*cos(a),top+radius*sin(a));p(radius*cos(b),top+radius*sin(b))
        }
        p(-radius,.58f);p(radius,.58f);p(-radius,top)
        p(-radius,top);p(radius,top);p(radius,.58f)
    }

    private fun window() {
        arch(1.24f,-.38f,walnut,0)
        arch(1.17f,-.36f,gilt,1)
        arch(1.14f,-.34f,oak,0)
        arch(1.055f,-.30f,ivory,3)
        for (i in -1..1) box(i*.55f,2.37f,-.27f,.045f,3.27f,.064f,walnut)
        for (y in listOf(1.62f,2.36f,3.1f)) box(0f,y,-.25f,2.14f,.047f,.07f,oak)
        box(0f,.98f,-.11f,2.3f,.14f,.43f,oak)
        for (side in listOf(-1,1)) {
            for (i in 0..17) for (j in 0..11) {
                fun point(k: Int,l: Int) {
                    val u=k/18f
                    val h=l/12f
                    val width=.18f+.51f*h*h+.22f*(1f-h)*(1f-h)
                    val fold=sin(u*27f)
                    v(side*(1.13f-u*width),1.45f+h*2.89f+.05f*fold,-.06f+fold*.071f,
                        u,h,red,.78f+.25f*fold,4)
                }
                point(i,j);point(i+1,j);point(i,j+1)
                point(i,j+1);point(i+1,j+1);point(i+1,j)
            }
        }
    }

    /** Each case uses the same instanced, rounded book spines. */
    private fun cases() {
        for (i in -4..4) {
            if (i == 0) continue
            val x = if (i>0) .49f+1.36f*i else -.49f+1.36f*i
            box(x,2.55f,-.175f,1.34f,5.1f,.14f,dark)
            for (s in listOf(-1,1)) {
                box(x+.66f*s,2.56f,.102f,.11f,5.08f,.52f,oak)
                box(x+.66f*s,2.56f,.38f,.046f,5.08f,.04f,gilt,1)
                for(y in listOf(.74f,4.57f)) box(x+.66f*s,y,.15f,.17f,.12f,.56f,gilt,1)
            }
            for (level in 0..8) {
                val y = .77f+.48f*level
                box(x,y,.10f,1.27f,.071f,.49f,oak)
                box(x,y+.012f,.351f,1.3f,.012f,.016f,gilt,1)
            }
            box(x,.40f,.10f,1.3f,.68f,.45f,walnut)
            for (k in listOf(-1,1)) {
                box(x+k*.305f,.4f,.325f,.55f,.55f,.035f,oak)
                box(x+k*.305f,.4f,.345f,.44f,.44f,.02f,walnut)
                lathe(x+k*.305f,.36f,.398f,.037f,.04f,.066f,gilt,1,8)
            }
        }
        for (i in -5..5) box(i*1.4f,4.79f,.04f,1.397f,.29f,.78f,walnut)
        box(0f,4.65f,.24f,15f,.08f,.47f,gilt,1)
        box(0f,4.58f,.24f,15f,.08f,.55f,oak)
    }

    private fun steps() {
        tx = 3.16f; tz = 1.12f
        lathe(0f,0f,0f,.09f,.08f,5.1f,oak,0)
        for (i in 0..22) {
            angle = i*.4f
            box(.43f,i*.206f,0f,.82f,.064f,.36f,oak)
            lathe(.79f,i*.206f,0f,.022f,.019f,.65f,gilt,1,7)
            box(.79f,i*.206f+.64f,0f,.066f,.068f,.36f,walnut)
        }
        tx=0f;tz=0f;angle=0f
        joint=6
        for (s in listOf(-1,1)) box(-1.72f+s*.21f,1.61f,.55f,.052f,3.22f,.069f,oak)
        for (i in 0..10) box(-1.72f,.23f+i*.286f,.55f,.44f,.042f,.085f,if(i%3==0) gilt else oak)
        joint=0
    }

    private fun lamp(x: Float,y: Float,z: Float,hanging: Boolean) {
        if(hanging) lathe(x,y+.18f,z,.012f,.012f,2f,walnut)
        else {
            lathe(x,y-.32f,z,.124f,.055f,.06f,gilt)
            lathe(x,y-.26f,z,.023f,.023f,.22f,gilt)
        }
        lathe(x,y-.12f,z,.115f,.13f,.04f,gilt)
        lathe(x,y-.08f,z,.10f,.10f,.235f,ivory,2)
        for (i in 0..5) lathe(x+cos(tau*i/6)*.1f,y-.08f,z+sin(tau*i/6)*.1f,.008f,.008f,.24f,walnut,1,5)
        lathe(x,y+.155f,z,.138f,.145f,.03f,gilt)
        lathe(x,y+.185f,z,.14f,.052f,.09f,walnut,1)
        round(x,y+.285f,z,.031f,gilt)
    }

    private fun desk() {
        for (i in -4..4) box(0f,.91f,2.08f+i*.166f,2.37f,.096f,.165f,oak)
        box(0f,.845f,2.08f,2.405f,.07f,1.55f,walnut)
        box(0f,.808f,2.08f,2.395f,.014f,1.544f,gilt,1)
        box(0f,.64f,2.08f,2.21f,.32f,1.39f,walnut)
        joint=7
        box(0f,.63f,2.79f,.78f,.24f,.11f,oak)
        round(0f,.63f,2.88f,.045f,gilt)
        joint=0
        for (s in listOf(-1,1)) {
            lathe(s*.96f,0f,2.66f,.09f,.12f,.62f,oak,0)
            // Upholstered reading chairs at the ends of the desk.
            box(s*1.39f,.60f,1.49f,.69f,.17f,.79f,red,7)
            box(s*1.64f,1.04f,1.49f,.17f,1.14f,.83f,walnut)
            box(s*1.60f,1.10f,1.49f,.135f,.92f,.76f,red,7)
            for (k in listOf(-1,1)) lathe(s*1.63f,0f,1.49f+k*.38f,.04f,.04f,1.61f,oak,0)
        }
        box(0f,.969f,2.1f,1.58f,.012f,1.14f,gilt,1)
        box(0f,.981f,2.1f,1.55f,.012f,1.12f,0x195448,7)
        for (k in 0..2) {
            box(-.62f,.996f+.115f*k,1.84f,.5f,.11f,.4f,listOf(red,teal,0x274171)[k],6)
        }
        for (s in listOf(-1,1)) {
            box(.21f*s,1.01f,2.32f,.418f,.03f,.581f,red,7)
            box(.21f*s,1.045f,2.32f,.395f,.044f,.54f,ivory,5)
        }
        box(.018f,1.072f,2.38f,.034f,.008f,.64f,red,7)
        lamp(.64f,1.31f,1.86f,false)
        for (k in 0..2) {
            lathe(.86f+.065f*k,.96f,2.38f+k*.07f,.051f,.051f,.28f+.048f*k,ivory,5)
            lathe(.86f+.065f*k,1.09f,2.38f+k*.07f,.054f,.054f,.044f,red)
        }
        joint=8
        for (y in listOf(.97f,1.26f)) lathe(-.79f,y,2.44f,.096f,.096f,.025f,gilt)
        for (s in listOf(-1,1)) lathe(-.79f+s*.074f,.99f,2.44f,.009f,.009f,.29f,gilt,1,7)
        lathe(-.79f,.99f,2.44f,.065f,.006f,.132f,ivory)
        lathe(-.79f,1.12f,2.44f,.006f,.066f,.14f,0x8ad7db)
        joint=9
        round(-.46f,1.34f,.23f,.249f,0x39a3a1,8)
        joint=0
        lathe(-.46f,.975f,.23f,.156f,.011f,.16f,gilt)
    }

    fun room(): FloatArray {
        for (i in -20..20) box(i*.356f,-.035f,2f,.351f,.07f,7f,oak)
        box(0f,2.6f,-.52f,18f,5.6f,.23f,walnut)
        box(0f,5.04f,2f,18f,.16f,7f,oak)
        for (i in -7..7) box(i*1.03f,4.86f,2f,.16f,.22f,7f,walnut)
        window(); cases(); steps(); desk()
        for (s in listOf(-1,1)) {
            joint=if(s<0) 10 else 11
            lamp(s*1.15f,3.46f,1.08f,true)
            joint=if(s<0) 1 else 2
            for(i in 0..11) box(s*(i+.5f)*.42f,2.35f,4.12f,.417f,5.5f,.13f,oak)
            for (y in listOf(1.28f,3.24f)) box(s*2.45f,y,4.21f,4.9f,.17f,.07f,walnut)
            box(s*.04f,2.35f,4.21f,.073f,5.45f,.061f,gilt,1)
            round(s*.22f,2.20f,4.29f,.085f,gilt)
        }
        joint=12
        box(-.21f,1.079f,2.32f,.395f,.007f,.54f,ivory,5)
        return stream.copyOf(tail)
    }

    /** One unit book repeated by the GPU. Each instance takes its location and dye from its ID. */
    fun book(): FloatArray {
        tail=0; joint=0
        box(0f,.5f,0f,1f,1f,1f,0xffffff,6)
        return stream.copyOf(tail)
    }
}

package com.yearzero.app.feature.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

internal val gold = Color(0xffffd58b)
internal val navy = Color(0xff101e31)
internal val paper = Color(0xffffebc5)

internal fun DrawScope.drawRoom(f: ChartFrame, fallback: Boolean, wide: Boolean, route: List<Offset>, here: Int) {
    val t = f.time
    val w = size.width
    val h = size.height
    val r = f.scale*w
    fun point(p: Offset) = f.project(p,w,h)
    val c = point(Offset.Zero)
    if (fallback) {
        drawRect(Brush.verticalGradient(listOf(Color(0xbb12172c),navy)))
        scale(1f,.76f,c) {
            drawCircle(Color(0xff693927),r*1.104f,c)
            for (a in listOf(1f,1.04f,1.09f)) drawCircle(gold,r*a,c,style=Stroke(r*.008f))
            drawCircle(Brush.radialGradient(listOf(Color(0xff127b93),Color(0xff11375c)),c,r),r,c)
            for (i in 1..4) drawCircle(gold.copy(.24f),r*i/5,c,style=Stroke(1.2f))
        }
        Isle.entries.forEach { port ->
            val p = point(port.point)
            drawCircle(Color(0xff68e6cb),r*.172f,p)
            drawCircle(gold,r*.146f,p)
            drawCircle(Color(0xff3d995e),r*.122f,p)
            if (port.ordinal==f.leg) drawCircle(gold,r*.20f,p,style=Stroke(4f))
        }
    }
    if (!wide && !fallback) {
        // A pair of brass constellation tracings over the stern windows.
        val stars = listOf(Offset(.09f,.26f),Offset(.16f,.22f),Offset(.24f,.24f),Offset(.31f,.17f),
            Offset(.37f,.20f),Offset(.42f,.145f))
        for (side in 0..1) {
            var previous: Offset? = null
            stars.forEachIndexed { i, s ->
                val p = Offset((if (side == 0) s.x else 1f-s.x)*w, (if (side == 0) s.y else s.y*.76f+.064f)*h)
                previous?.let { drawLine(gold.copy(.48f),it,p,w*.0016f) }
                val light = .78f + .22f*cos(t*1.5f+i)
                drawCircle(gold.copy(.24f*light),w*.013f,p)
                drawCircle(paper.copy(light),w*.005f,p)
                previous = p
            }
        }
        repeat(48) { i ->
            val p = Offset(((i*139)%277/277f + sin(i+t*.6f)*.014f)*w, ((i*29%59/59f+t*.009f)%1)*h)
            drawCircle(gold.copy(.45f+.3f*sin(t+i)),w*.002f,p)
        }
    }
    val compass = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        textSize = r*.060f
        color = 0xffffedb0.toInt()
        isFakeBoldText = true
    }
    for ((i, name) in listOf("N","E","S","W").withIndex()) {
        val a = (i-1)*PI.toFloat()*.5f
        val p = point(Offset(cos(a),sin(a))*.899f)
        drawCircle(navy.copy(.84f),r*.047f,p)
        drawContext.canvas.nativeCanvas.drawText(name,p.x,p.y+r*.021f,compass)
    }
    // The course from harbor to harbor: gold behind you, pale ahead.
    for (leg in 1..route.lastIndex) {
        val from = route[leg-1]
        val way = route[leg]-from
        val dots = max(3, (way.getDistance()*28).toInt())
        for (i in 1 until dots) drawCircle(if (leg <= here) gold else paper.copy(.55f), r*.011f, point(from+way*(i.toFloat()/dots)))
    }
    if (fallback) {
        val p = point(f.ship)
        drawPath(Path().apply {
            moveTo(p.x-r*.066f,p.y); lineTo(p.x+r*.066f,p.y); lineTo(p.x,p.y-r*.14f); close()
        },paper)
        drawLine(gold,p-Offset(r*.06f,-r*.02f),p+Offset(r*.06f,r*.02f),r*.026f)
    }
}

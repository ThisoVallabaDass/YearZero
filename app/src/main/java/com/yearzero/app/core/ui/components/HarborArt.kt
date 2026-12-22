package com.yearzero.app.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class HarborScene { SHIP, BEACON, MAP, LIGHTHOUSE, TREASURE }

private val Gold = Color(0xFFF4C77C)
private val Ivory = Color(0xFFFFF1CD)
private val Coral = Color(0xFFE36E53)
private val Ink = Color(0xFF092C42)
private val Azure = Color(0xFF278C9A)

/** A small, original nautical illustration system, drawn locally and animated without video/assets. */
@Composable
fun HarborBanner(title: String, subtitle: String, scene: HarborScene, modifier: Modifier = Modifier, detail: String? = null) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF102B43), Color(0xFF154E63), Color(0xFF276B73))))
            .border(1.dp, Color(0xFF527C7D), shape)
            .padding(start = 18.dp, top = 10.dp, end = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = Ivory)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD3E3E2))
            detail?.let {
                Text(it, color = Gold, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        HarborArtwork(scene, Modifier.weight(1f).height(136.dp))
    }
}

@Composable
fun HarborArtwork(scene: HarborScene, modifier: Modifier = Modifier) {
    val motion = LocalVoyageEffects.current.motion
    val phase = if (motion) {
        val transition = rememberInfiniteTransition(label = "harbor")
        transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(6500, easing = LinearEasing)), label = "tide")
    } else remember { mutableFloatStateOf(0f) }
    Canvas(modifier) {
        val k = min(size.width / 190f, size.height / 156f)
        if (k <= 0f) return@Canvas
        translate((size.width - 190f * k) / 2f, (size.height - 156f * k) / 2f) {
            scale(k, k, pivot = Offset.Zero) {
                val t = phase.value
                when (scene) {
                    HarborScene.SHIP -> shipScene(t)
                    HarborScene.BEACON -> beaconScene(t)
                    HarborScene.MAP -> mapScene(t)
                    HarborScene.LIGHTHOUSE -> lighthouseScene(t)
                    HarborScene.TREASURE -> treasureScene(t)
                }
            }
        }
    }
}

private fun DrawScope.poly(color: Color, vararg points: Pair<Float, Float>) {
    if (points.isEmpty()) return
    drawPath(Path().apply {
        moveTo(points[0].first, points[0].second)
        points.drop(1).forEach { lineTo(it.first, it.second) }
        close()
    }, color)
}
private fun DrawScope.line(color: Color, x1: Float, y1: Float, x2: Float, y2: Float, width: Float = 1.5f) =
    drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)

private fun DrawScope.stars(t: Float) {
    listOf(16f to 29f, 46f to 11f, 85f to 20f, 170f to 17f, 157f to 44f, 31f to 66f).forEachIndexed { i, p ->
        val a = .55f + .22f * sin(t + i)
        val c = Ivory.copy(alpha = a)
        line(c, p.first - 2.5f, p.second, p.first + 2.5f, p.second, 1.1f)
        line(c, p.first, p.second - 2.5f, p.first, p.second + 2.5f, 1.1f)
    }
}

private fun DrawScope.waves(t: Float, y: Float, color: Color, amplitude: Float = 3f, fill: Boolean = false) {
    val path = Path()
    for (x in 0..190 step 4) {
        val h = y + amplitude * sin(x / 20f + t)
        if (x == 0) path.moveTo(x.toFloat(), h) else path.lineTo(x.toFloat(), h)
    }
    if (fill) {
        path.lineTo(190f, 156f)
        path.lineTo(0f, 156f)
        path.close()
        drawPath(path, color)
    } else drawPath(path, color, style = Stroke(width = 1.3f, cap = StrokeCap.Round))
}

private fun DrawScope.sky(t: Float) {
    drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = .24f), Color.Transparent), center = Offset(137f, 54f), radius = 61f),
        radius = 61f, center = Offset(137f, 54f))
    drawCircle(Gold, 29f, Offset(137f, 54f))
    // Thin horizon bands evoke an engraved maritime print.
    for (n in 0..4) line(Color(0xFF276B73).copy(alpha = .6f), 110f, 65f + n * 4f, 164f, 65f + n * 4f, 1f)
    stars(t)
    for (i in 0..2) {
        val x = 19f + i * 25f + 3f * sin(t + i)
        val y = 48f + i * 5f
        drawPath(Path().apply { moveTo(x - 6, y); quadraticTo(x - 2, y - 6, x, y); quadraticTo(x + 3, y - 5, x + 7, y) }, Ivory.copy(alpha = .8f), style = Stroke(1.4f))
    }
}

private fun DrawScope.shipScene(t: Float) {
    sky(t)
    waves(t * .8f, 113f, Color(0xFF358B8D), 3.5f, true)
    translate(0f, 2f * sin(t)) {
        rotate(2.5f * sin(t), Offset(91f, 111f)) {
            // A bespoke two-masted explorer, not a replica of an existing fictional ship.
            val hull = Path().apply {
                moveTo(18f, 94f); quadraticTo(32f, 106f, 64f, 107f); lineTo(150f, 101f)
                lineTo(173f, 86f); quadraticTo(164f, 118f, 145f, 125f)
                lineTo(55f, 125f); quadraticTo(30f, 122f, 18f, 94f); close()
            }
            drawPath(hull, Brush.verticalGradient(listOf(Color(0xFFD8884C), Color(0xFF754D39), Color(0xFF3C3336)), 86f, 126f))
            drawPath(hull, Gold, style = Stroke(1.4f))
            line(Gold, 36f, 113f, 155f, 113f, 1.7f)
            line(Ink, 49f, 122f, 145f, 122f, 1.5f)
            for (x in listOf(61f, 86f, 111f, 136f)) {
                drawCircle(Ink, 4.5f, Offset(x, 118f)); drawCircle(Gold, 4.5f, Offset(x, 118f), style = Stroke(1.1f))
            }
            line(Gold, 65f, 16f, 65f, 109f, 3.2f)
            line(Gold, 119f, 36f, 119f, 105f, 2.4f)
            line(Gold.copy(alpha = .85f), 65f, 23f, 32f, 102f, 1f)
            line(Gold.copy(alpha = .85f), 119f, 39f, 158f, 101f, 1f)
            val main = Path().apply {
                moveTo(69f, 32f); quadraticTo(105f, 39f, 112f, 75f)
                quadraticTo(92f, 68f, 69f, 83f); close()
            }
            drawPath(main, Brush.horizontalGradient(listOf(Color(0xFFF6DFA8), Ivory, Color(0xFFB98B62)), 69f, 115f))
            drawPath(main, Color(0xFFD49D61), style = Stroke(1f))
            val fore = Path().apply { moveTo(123f, 45f); quadraticTo(149f, 53f, 153f, 83f); quadraticTo(136f, 75f, 123f, 90f); close() }
            drawPath(fore, Ivory); drawPath(fore, Gold, style = Stroke(1f))
            val outer = Path().apply { moveTo(60f, 35f); lineTo(60f, 89f); quadraticTo(38f, 84f, 29f, 92f); quadraticTo(43f, 59f, 60f, 35f); close() }
            drawPath(outer, Color(0xFFE5BA7C))
            line(Color(0xFFC29769), 75f, 47f, 76f, 72f, 1f)
            // Original four-point compass emblem on the sail.
            poly(Coral, 88f to 46f, 91f to 56f, 101f to 59f, 91f to 62f, 88f to 71f, 85f to 62f, 76f to 59f, 85f to 56f)
            val flag = Path().apply { moveTo(65f, 16f); quadraticTo(76f, 12f + 2f * sin(t), 91f, 18f); lineTo(87f, 27f); quadraticTo(76f, 21f, 65f, 23f); close() }
            drawPath(flag, Coral)
        }
    }
    waves(t, 128f, Color(0xFF176475), 3.1f, true)
    waves(-t, 138f, Color(0xFF0E4B64), 4f, true)
    waves(t, 133f, Color(0xFF9DDCD0).copy(alpha = .65f), 2f)
    waves(-t, 148f, Color(0xFF58B9BB).copy(alpha = .75f), 2.4f)
}

private fun DrawScope.beaconScene(t: Float) {
    stars(t)
    val center = Offset(101f, 78f)
    drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = .36f), Color.Transparent), center = center, radius = 70f), radius = 70f, center = center)
    for (r in listOf(51f, 63f)) drawCircle(Gold.copy(alpha = .25f + .12f * sin(t)), r, center, style = Stroke(1.25f))
    rotate(t * 8f, center) {
        for (i in 0..7) {
            val a = i * PI.toFloat() / 4f
            line(Gold.copy(alpha = .75f), center.x + 57f * cos(a), center.y + 57f * sin(a), center.x + 63f * cos(a), center.y + 63f * sin(a), 1.5f)
        }
    }
    drawCircle(Color(0xFF15384B), 43f, center)
    drawCircle(Gold, 43f, center, style = Stroke(2.5f))
    // An original compass-radio oracle with radial brass casing.
    drawCircle(Color(0xFF0C2537), 33f, center)
    rotate(8f * sin(t), center) {
        poly(Gold, 101f to 40f, 110f to 76f, 101f to 82f, 92f to 76f)
        poly(Azure, 101f to 116f, 92f to 80f, 101f to 74f, 110f to 80f)
        line(Ivory, 76f, 78f, 126f, 78f, 1f)
        drawCircle(Ivory, 4.5f, center)
    }
    waves(t, 145f, Color(0xFF72C4C2).copy(alpha = .6f), 2.5f)
}

private fun DrawScope.mapScene(t: Float) {
    val paper = Path().apply {
        moveTo(21f, 27f); lineTo(159f, 15f); lineTo(174f, 124f); lineTo(36f, 139f); close()
    }
    drawPath(paper, Color(0xFF0A293A).copy(alpha = .7f))
    translate(-3f, -4f) {
        drawPath(paper, Color(0xFFE9C581))
        drawPath(paper, Color(0xFFFCE9B7), style = Stroke(2f))
        val islands = listOf(
            listOf(38f to 45f, 55f to 37f, 68f to 43f, 64f to 60f, 48f to 64f),
            listOf(102f to 30f, 125f to 26f, 139f to 38f, 129f to 55f, 106f to 51f),
            listOf(64f to 98f, 84f to 84f, 103f to 91f, 106f to 117f, 79f to 121f),
            listOf(132f to 95f, 148f to 81f, 164f to 93f, 159f to 112f, 140f to 117f)
        )
        islands.forEach { poly(Color(0xFF5E977C), *it.toTypedArray()) }
        for (n in 0..15) {
            val x = 43f + n * 7.3f
            val y = 74f + 18f * sin(n / 4f)
            drawCircle(Color(0xFF86523E), 1.8f, Offset(x, y))
        }
        line(Coral, 137f, 89f, 149f, 101f, 4f); line(Coral, 149f, 89f, 137f, 101f, 4f)
        val x = 65f + 7f * sin(t)
        val y = 85f + 3f * sin(t)
        poly(Ink, (x - 10f) to y, (x + 11f) to y, (x + 5f) to (y + 6f), (x - 6f) to (y + 6f))
        poly(Ivory, x to (y - 18f), x to (y - 2f), (x + 11f) to (y - 2f))
        line(Ink, x, y - 18f, x, y, 1.5f)
    }
}

private fun DrawScope.lighthouseScene(t: Float) {
    sky(t)
    waves(t, 122f, Color(0xFF266B79), 3f, true)
    poly(Color(0xFF27485A), 40f to 137f, 64f to 117f, 99f to 116f, 119f to 127f, 137f to 141f)
    poly(Color(0xFFE7D3A5), 77f to 47f, 108f to 47f, 117f to 126f, 68f to 126f)
    poly(Coral, 74f to 70f, 111f to 70f, 113f to 86f, 72f to 86f)
    poly(Coral, 71f to 102f, 115f to 102f, 117f to 120f, 69f to 120f)
    drawRoundRect(Ink, Offset(79f, 34f), Size(27f, 19f), CornerRadius(3f))
    drawRect(Gold, Offset(84f, 37f), Size(17f, 13f))
    poly(Coral, 73f to 34f, 92f to 18f, 112f to 34f)
    val beam = 9f * sin(t)
    poly(Gold.copy(alpha = .17f), 101f to 41f, 189f to (11f + beam), 189f to (81f + beam))
    poly(Ivory.copy(alpha = .22f), 101f to 43f, 189f to (33f + beam), 189f to (57f + beam))
    drawCircle(Ivory, 4f, Offset(92.5f, 43f))
    drawRoundRect(Ink, Offset(87f, 104f), Size(12f, 22f), CornerRadius(4f))
    waves(-t, 143f, Color(0xFF154E68), 3f, true)
    waves(t, 147f, Color(0xFF71C4C3), 2f)
}

private fun DrawScope.treasureScene(t: Float) {
    stars(t)
    drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = .30f), Color.Transparent), center = Offset(101f, 88f), radius = 75f), radius = 75f, center = Offset(101f, 88f))
    // Brass-bound wooden chest and independently animated treasures.
    translate(0f, sin(t) * 1.3f) {
        drawRoundRect(Color(0xFF784D36), Offset(37f, 77f), Size(120f, 57f), CornerRadius(7f))
        drawRoundRect(Color(0xFFB8874A), Offset(37f, 50f), Size(120f, 42f), CornerRadius(17f, 17f))
        drawRect(Color(0xFFB8874A), Offset(37f, 71f), Size(120f, 18f))
        line(Gold, 39f, 87f, 155f, 87f, 3f)
        line(Color(0xFF4F3334), 40f, 106f, 155f, 106f, 1.5f)
        line(Color(0xFF4F3334), 40f, 121f, 155f, 121f, 1.5f)
        for (x in listOf(51f, 134f)) {
            drawRoundRect(Gold, Offset(x, 53f), Size(11f, 80f), CornerRadius(3f))
            for (y in listOf(63f, 80f, 106f, 124f)) drawCircle(Color(0xFF9D6D3E), 2f, Offset(x + 5.5f, y))
        }
        drawRoundRect(Ivory, Offset(86f, 80f), Size(23f, 24f), CornerRadius(3f))
        drawCircle(Ink, 3.5f, Offset(97.5f, 89f)); line(Ink, 97.5f, 89f, 97.5f, 97f, 3f)
    }
    for (i in 0..3) {
        val p = Offset(52f + i * 27f, 29f + 4f * sin(t + i))
        drawCircle(Gold, 7f, p)
        drawCircle(Color(0xFFB58549), 4.7f, p, style = Stroke(1.3f))
        line(Ivory, p.x - 2f, p.y - 2f, p.x + 2f, p.y + 2f, 1.3f)
    }
}

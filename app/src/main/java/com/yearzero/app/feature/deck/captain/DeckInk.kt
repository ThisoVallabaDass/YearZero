package com.yearzero.app.feature.deck.captain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.yearzero.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One line of the captain's log: what it is, and what it says. */
data class LogLine(val name: String, val value: String)

/**
 * Writes on the ship: the name board, the two studs, the journal and the chart. Each result is a
 * picture with a clear background that the renderer lays over the painted surface.
 */
internal class DeckInk(context: Context) {
    private val engraved = font(context, R.font.cinzel, Typeface.SERIF)
    private val hand = font(context, R.font.fell_italic, Typeface.create(Typeface.SERIF, Typeface.ITALIC))
    private val print = font(context, R.font.fell_roman, Typeface.SERIF)

    private fun font(context: Context, id: Int, other: Typeface): Typeface = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: other

    private fun pen(face: Typeface, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, weight: Int = 0) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = face; textSize = size; this.color = color; textAlign = align
        if (weight > 0) fontVariationSettings = "'wght' $weight"
    }

    private fun sheet(ink: Ink) = createBitmap(ink.width, ink.height)

    /** Makes the letters smaller until [text] fits [room]; if that is not enough, the end is left out. */
    private fun fitted(p: TextPaint, text: String, room: Float, smallest: Float): String {
        while (p.measureText(text) > room && p.textSize > smallest) p.textSize = (p.textSize - 1f).coerceAtLeast(smallest)
        return if (p.measureText(text) <= room) text else TextUtils.ellipsize(text, p, room, TextUtils.TruncateAt.END).toString()
    }

    /** Gold letters cut into the board: a dark edge above, light below. */
    fun board(title: String, line: String): Bitmap {
        val bitmap = sheet(Ink.BOARD)
        val c = Canvas(bitmap)
        val room = 700f
        val big = pen(engraved, 62f, GOLD, Paint.Align.CENTER, 700)
        val upper = fitted(big, title.uppercase(), room, 34f)
        val small = pen(print, 50f, CREAM, Paint.Align.CENTER)
        val lower = fitted(small, line, room, 32f)
        for ((p, text, y) in listOf(Triple(big, upper, 118f), Triple(small, lower, 188f))) {
            val color = p.color
            p.color = CUT; c.drawText(text, 512f, y - 3f, p)
            p.color = color; c.drawText(text, 512f, y, p)
        }
        return bitmap
    }

    /** The signs on the studs: sound on or off, and a cogwheel. */
    fun studs(sound: Boolean): Bitmap {
        val bitmap = sheet(Ink.STUDS)
        val c = Canvas(bitmap)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD; style = Paint.Style.STROKE; strokeWidth = 8f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val full = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
        // a speaking trumpet
        val horn = Path().apply { moveTo(40f, 67f); lineTo(54f, 67f); lineTo(76f, 48f); lineTo(76f, 112f); lineTo(54f, 93f); lineTo(40f, 93f); close() }
        c.drawPath(horn, full); c.drawPath(horn, line.apply { strokeWidth = 5f }); line.strokeWidth = 8f
        if (sound) {
            c.drawArc(RectF(68f, 60f, 104f, 100f), -52f, 104f, false, line)
            c.drawArc(RectF(66f, 44f, 124f, 116f), -48f, 96f, false, line)
        } else { c.drawLine(92f, 68f, 118f, 94f, line); c.drawLine(118f, 68f, 92f, 94f, line) }
        // a cogwheel
        val cog = Path()
        val teeth = 8
        for (k in 0 until teeth) {
            val a = 2 * PI * k / teeth
            for ((i, turn) in floatArrayOf(-.20f, -.13f, .13f, .20f).withIndex()) {
                val r = if (i == 1 || i == 2) 40f else 30f
                val x = (sin(a + turn) * r).toFloat(); val y = (-cos(a + turn) * r).toFloat()
                if (k == 0 && i == 0) cog.moveTo(x, y) else cog.lineTo(x, y)
            }
        }
        cog.close(); cog.addCircle(0f, 0f, 13f, Path.Direction.CCW); cog.fillType = Path.FillType.EVEN_ODD
        c.withTranslation(240f, 80f) { drawPath(cog, full) }
        return bitmap
    }

    /** Left page: the day in lines. Right page: Nila's word on it. The rules of the paper lie 46 pixels apart. */
    fun journal(heading: String, lines: List<LogLine>, guide: String, verdict: String, next: String): Bitmap {
        val bitmap = sheet(Ink.JOURNAL)
        val c = Canvas(bitmap)
        val head = pen(engraved, 31f, RUST, Paint.Align.CENTER, 700)
        c.drawText(fitted(head, heading, 350f, 20f), 262f, 76f, head)
        c.drawText(fitted(head.apply { textSize = 31f }, guide, 350f, 20f), 762f, 76f, head)
        val name = pen(hand, 36f, FADED); val value = pen(print, 38f, BLACK, Paint.Align.RIGHT)
        var y = 166f
        for (l in lines.take(10)) {
            name.textSize = 36f; value.textSize = 38f
            c.drawText(l.name, 98f, y, name)
            c.drawText(fitted(value, l.value, 372f - name.measureText(l.name) - 18f, 24f), 470f, y, value)
            y += 46f
        }
        val said = paragraph(c, verdict, pen(print, 39f, BLACK), 598f, 124f, 372, 5)
        if (next.isNotBlank()) {
            val at = 124f + (said + 1) * 46f
            val label = pen(hand, 36f, RUST)
            c.drawText("Next", 598f, at + 42f - 46f + 0f, label)
            paragraph(c, next, pen(print, 37f, BLACK), 598f, at, 372, ((RULES_END - at) / 46f).toInt().coerceIn(1, 6))
        }
        return bitmap
    }

    /** Text set on the paper's rules; returns how many it took. */
    private fun paragraph(c: Canvas, text: String, p: TextPaint, x: Float, top: Float, width: Int, most: Int): Int {
        val natural = p.fontMetrics.let { it.descent - it.ascent }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, p, width).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(46f - natural, 1f).setIncludePad(false).setMaxLines(most).setEllipsize(TextUtils.TruncateAt.END).setEllipsizedWidth(width).build()
        c.withTranslation(x, top + 42f + p.fontMetrics.ascent) { layout.draw(this) }
        return layout.lineCount
    }

    /** Today's stretch of the course in the title box, and the names of the islands it touches. */
    fun chart(over: String, title: String, isles: List<String>): Bitmap {
        val bitmap = sheet(Ink.CHART)
        val c = Canvas(bitmap)
        val small = pen(hand, 23f, RUST, Paint.Align.CENTER)
        c.drawText(fitted(small, over, 306f, 16f), 249f, 105f, small)
        val big = pen(print, 28f, BLACK, Paint.Align.CENTER)
        c.drawText(fitted(big, title, 306f, 19f), 249f, 132f, big)
        for ((name, at) in isles.zip(DeckObject.CHART_ISLE_PIXELS)) {
            val p = pen(engraved, 25f, INK_BLUE, Paint.Align.CENTER, 800)
            val text = fitted(p, name, 214f, 17f)
            val y = at[1] + 46f
            val halo = TextPaint(p).apply { style = Paint.Style.STROKE; strokeWidth = 7f; strokeJoin = Paint.Join.ROUND; color = HALO }
            c.drawText(text, at[0].toFloat(), y, halo); c.drawText(text, at[0].toFloat(), y, p)
        }
        return bitmap
    }

    private companion object {
        const val GOLD = 0xFFFFE0A0.toInt(); const val CREAM = 0xFFFBEBCB.toInt(); const val CUT = 0xD0280F05.toInt()
        const val BLACK = 0xF22A1C12.toInt(); const val FADED = 0xE66B4A2C.toInt(); const val RUST = 0xF0943C22.toInt()
        const val INK_BLUE = 0xF0123450.toInt(); const val HALO = 0xD9F1E6C8.toInt()
        const val RULES_END = 640f
    }
}

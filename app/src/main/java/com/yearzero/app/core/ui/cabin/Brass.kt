package com.yearzero.app.core.ui.cabin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yearzero.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The ship's colours (Grand Voyage brief, section 7). */
object ShipColors {
    val Navy = Color(0xFF071B2C)
    val Ocean = Color(0xFF174B70)
    val Wood = Color(0xFF795032)
    val Gold = Color(0xFFCBA35C)
    val Cream = Color(0xFFF4E5C8)
    val Amber = Color(0xFFFFB347)
}

/** Engraved capitals for names and headings on board. Cinzel, SIL Open Font License. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val EngravedFamily = FontFamily(
    Font(R.font.cinzel, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.cinzel, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(750)))
)
val EngravedTitle = TextStyle(fontFamily = EngravedFamily, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = .3.sp)
val EngravedLabel = TextStyle(fontFamily = EngravedFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 15.sp, letterSpacing = .6.sp)

private val PlateLight = Color(0xFFFBE3A8)
private val PlateMid = Color(0xFFD9A94F)
private val PlateDark = Color(0xFF9A6B26)
private val OnBrass = Color(0xFF2E1A0B)

/** A polished brass plate: the main thing to do on a panel. */
@Composable
fun BrassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState(); val over by source.collectIsHoveredAsState(); val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.graphicsLayer { val s = if (down) .97f else 1f; scaleX = s; scaleY = s }.alpha(if (enabled) 1f else .5f)
            .shadow(if (down) 1.dp else 5.dp, shape).clip(shape)
            .background(Brush.verticalGradient(if (down) listOf(PlateMid, PlateDark) else listOf(PlateLight, PlateMid, PlateDark)))
            .border(if (over || focused) 2.dp else 1.dp, Color(0xFFFFF4D2).copy(alpha = if (over || focused) 1f else .75f), shape)
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = OnBrass); Spacer(Modifier.width(8.dp)) }
        Text(text, color = OnBrass, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** The quieter choice beside a [BrassButton]: only an edge of gold. */
@Composable
fun RopeButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState(); val over by source.collectIsHoveredAsState(); val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    val ink = LocalContentColor.current
    Row(
        modifier.alpha(if (enabled) 1f else .5f).clip(shape).background(ink.copy(alpha = if (down) .16f else if (over || focused) .10f else .05f))
            .border(BorderStroke(1.dp, edge()), shape)
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** A round enamel knob in a brass ring, for controls that float over the scene. */
@Composable
fun BrassKnob(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 52.dp, lit: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState(); val over by source.collectIsHoveredAsState(); val focused by source.collectIsFocusedAsState()
    Box(
        modifier.size(size).graphicsLayer { val s = if (down) .94f else if (over || focused) 1.05f else 1f; scaleX = s; scaleY = s }
            .enamel(lit || over || focused || down)
            .clip(CircleShape).clickable(source, null, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(size * .48f), tint = if (lit) Color(0xFFFFE6A8) else ShipColors.Cream) }
}

/** Navy enamel in a gold ring, drawn behind round controls. */
fun Modifier.enamel(lit: Boolean): Modifier = shadow(8.dp, CircleShape).drawWithCache {
    val r = size.minDimension / 2f
    val face = Brush.radialGradient(if (lit) listOf(Color(0xFF3C8FC0), Color(0xFF14466B)) else listOf(Color(0xFF1F5B84), Color(0xFF0B2A42)), Offset(size.width * .4f, size.height * .3f), r * 1.5f)
    val ring = Brush.linearGradient(listOf(PlateLight, PlateDark, PlateMid, PlateLight), Offset.Zero, Offset(size.width, size.height))
    onDrawBehind {
        drawCircle(face, r)
        drawCircle(ring, r - r * .065f, style = Stroke(r * .13f))
        drawCircle(Color.Black.copy(alpha = .35f), r * .86f, style = Stroke(r * .03f))
    }
}

/** A small name tag over something in the scene. */
@Composable
fun SceneTag(text: String, modifier: Modifier = Modifier, value: String? = null) {
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier.clip(shape).background(ShipColors.Navy.copy(alpha = .74f)).border(1.dp, ShipColors.Gold.copy(alpha = .85f), shape).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = EngravedLabel.copy(fontSize = 11.sp, letterSpacing = .35.sp),
            color = ShipColors.Cream, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (value != null) Text(value, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, color = Color(0xFFFFD68A), maxLines = 1)
    }
}

@Composable private fun edge(): Color = if (MaterialTheme.colorScheme.surface.luminance() > .5f) Color(0xFF9A6B26) else ShipColors.Gold

/**
 * A sheet of parchment (by day) or a slate of night-blue lacquer (in the dark theme) in a gold
 * frame, with a carved heading. [onClose] puts it away.
 */
@Composable
fun ParchmentPanel(title: String, onClose: () -> Unit, closeText: String, modifier: Modifier = Modifier, over: String? = null, content: @Composable () -> Unit) {
    val day = MaterialTheme.colorScheme.surface.luminance() > .5f
    val shape = RoundedCornerShape(20.dp)
    val paper = if (day) listOf(Color(0xFFFFF7E4), Color(0xFFF1DFB9)) else listOf(Color(0xFF123450), Color(0xFF081D2E))
    val ink = if (day) Color(0xFF2C2118) else Color(0xFFFFF3D9)
    val gold = if (day) Color(0xFFB07E32) else ShipColors.Gold
    CompositionLocalProvider(LocalContentColor provides ink) {
        androidx.compose.foundation.layout.Column(
            modifier.shadow(16.dp, shape).clip(shape).background(Brush.verticalGradient(paper)).drawBehind { frame(gold) }.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    if (over != null) Text(over, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = .78f))
                    Text(title, Modifier.semantics { heading() }, style = EngravedTitle, color = if (day) Color(0xFF6E2F1A) else Color(0xFFFFDF9E))
                }
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = closeText }, contentAlignment = Alignment.Center) {
                    Icon(CloseMark, null, Modifier.size(22.dp), tint = ink)
                }
            }
            Rule(gold, Modifier.padding(top = 4.dp, bottom = 10.dp, end = 8.dp))
            Box(Modifier.padding(end = 8.dp)) { content() }
        }
    }
}

/** A thin gold line with a compass star in the middle. */
@Composable
fun Engraving(modifier: Modifier = Modifier) = Rule(edge(), modifier)

@Composable
private fun Rule(gold: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val m = size.height / 2f; val gap = 14.dp.toPx(); val c = center
        drawLine(Brush.horizontalGradient(listOf(gold.copy(alpha = .1f), gold)), Offset(0f, m), Offset(c.x - gap, m), 1.2.dp.toPx())
        drawLine(Brush.horizontalGradient(listOf(gold, gold.copy(alpha = .1f)), startX = c.x + gap), Offset(c.x + gap, m), Offset(size.width, m), 1.2.dp.toPx())
        drawPath(star(c, m, m * .30f), gold)
    }
}

private fun star(c: Offset, r: Float, q: Float) = Path().apply {
    for (k in 0 until 8) { val a = PI * k / 4; val d = if (k % 2 == 0) r else q; val x = c.x + (sin(a) * d).toFloat(); val y = c.y - (cos(a) * d).toFloat(); if (k == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.frame(gold: Color) {
    val i = 6.dp.toPx(); val r = 15.dp.toPx()
    drawRoundRect(gold.copy(alpha = .85f), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(r), style = Stroke(1.4.dp.toPx()))
    val o = i + 3.5.dp.toPx()
    drawRoundRect(gold.copy(alpha = .35f), Offset(o, o), Size(size.width - 2 * o, size.height - 2 * o), CornerRadius(r - 3.dp.toPx()), style = Stroke(.8.dp.toPx()))
}

private val CloseMark: ImageVector by lazy {
    ImageVector.Builder("CloseMark", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(androidx.compose.ui.graphics.vector.PathBuilder().apply { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }.nodes,
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round)
    }.build()
}

/** Pages of one book, each behind a strip of stitched leather; the open page's strip hangs lower. */
@Composable
fun <T> LeatherBookmarks(pages: List<Pair<T, String>>, open: T, onOpen: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((value, name) in pages) {
            val on = value == open
            Box(
                Modifier.weight(1f).height(52.dp).selectable(on, role = Role.Tab) { onOpen(value) }.drawBehind {
                    val low = if (on) size.height else size.height - 7.dp.toPx(); val notch = 8.dp.toPx(); val inset = 4.dp.toPx()
                    fun strip(i: Float) = Path().apply {
                        moveTo(i, 0f); lineTo(size.width - i, 0f); lineTo(size.width - i, low - i * 1.8f); lineTo(size.width / 2f, low - notch - i * .6f); lineTo(i, low - i * 1.8f); close()
                    }
                    drawPath(strip(0f), Brush.verticalGradient(if (on) listOf(Color(0xFF6E2A1C), Color(0xFF9A4028)) else listOf(Color(0xFF3F2417), Color(0xFF5B3723))))
                    drawPath(strip(inset), Color(0xFFE9C684).copy(alpha = if (on) .95f else .55f), style = Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                }.padding(bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFFFFF0CF) else Color(0xFFF1DDB8), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** One of a few: the chosen one sits on a brass plate. */
@Composable
fun <T> ShipChoice(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(11.dp)
    val ink = LocalContentColor.current
    Row(modifier.fillMaxWidth().clip(shape).background(ink.copy(alpha = .07f)).border(1.dp, edge().copy(alpha = .6f), shape).padding(3.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for ((value, name) in options) {
            val on = value == chosen
            val plate = RoundedCornerShape(8.dp)
            Box(
                Modifier.weight(1f).clip(plate).then(if (on) Modifier.background(Brush.verticalGradient(listOf(PlateLight, PlateMid))) else Modifier)
                    .selectable(on, role = Role.RadioButton) { onChoose(value) }.defaultMinSize(minHeight = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) { Text(name, style = MaterialTheme.typography.labelLarge, color = if (on) OnBrass else ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

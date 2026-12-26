package com.yearzero.app.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.ripple
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role
import com.yearzero.app.core.ui.motion.squish
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.yearzero.app.core.ui.cabin.cabinDepth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * The board every panel is made of: brass-trimmed, lit from above, floating in the cabin, and
 * tipping back into the room as it scrolls away (see cabinDepth). With [onClick] the whole board is
 * one button that sinks a little when pressed.
 */
@Composable
fun ShipPanel(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val trim = if (dark) listOf(Color(0xFFE3BE74), Color(0xFF8A6530), Color(0xFF4E3718))
    else listOf(Color(0xFFD9B46A), Color(0xFFAD8445), Color(0xFF7A5A2C))
    val source = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalContentColor provides contentColorFor(containerColor)) {
        Column(
            Modifier.cabinDepth()
                .then(if (onClick != null) Modifier.squish(source, .97f) else Modifier)
                .then(modifier).fillMaxWidth()
                .shadow(10.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(lerp(containerColor, Color.White, if (dark) .05f else .35f), containerColor, lerp(containerColor, Color.Black, .10f))))
                .border(1.5.dp, Brush.verticalGradient(trim), shape)
                .drawWithContent {
                    drawContent()
                    val r = 2.dp.toPx()
                    val inset = 7.dp.toPx()
                    listOf(Offset(inset, inset), Offset(size.width - inset, inset), Offset(inset, size.height - inset), Offset(size.width - inset, size.height - inset))
                        .forEach { c -> drawCircle(Brush.radialGradient(listOf(trim[0], trim[2]), c - Offset(r / 2f, r / 2f), r * 1.7f), r, c) }
                }
                .then(
                    if (onClick != null) Modifier.clickable(source, ripple(), onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                    else Modifier
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            content = content
        )
    }
}

/** The standard titled panel used across tabs. */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    action: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ShipPanel(modifier, containerColor, onClick, onClickLabel) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.width(3.dp).height(23.dp).background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(2.dp)))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            action?.invoke(this)
        }
        content()
    }
}

/** A big number with a small label underneath. */
@Composable
fun Stat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = MaterialTheme.typography.headlineSmall
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = valueStyle, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun StatRow(vararg stats: Pair<String, String>) {
    // On a 360 dp phone four stats get about 75 dp each; the smaller size keeps "5h 32m" on one line.
    val valueStyle = if (stats.size >= 4) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        stats.forEach { (value, label) -> Stat(value, label, Modifier.weight(1f), valueStyle) }
    }
}

/** Pick a time of day; returns minutes after midnight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeInputDialog(title: String, initialMinute: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMinute / 60, initialMinute = initialMinute % 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

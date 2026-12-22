package com.yearzero.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

private enum class LessonKind { BODY, HEADING, CODE }
private data class LessonBlock(val text: String, val kind: LessonKind)

/** Format common Markdown blocks without changing the stored lesson or its source citations. */
private fun blocks(text: String): List<LessonBlock> = buildList {
    val buffer = mutableListOf<String>()
    var code = false
    fun flush() {
        if (buffer.isNotEmpty()) {
            add(LessonBlock(buffer.joinToString("\n"), if (code) LessonKind.CODE else LessonKind.BODY))
            buffer.clear()
        }
    }
    for (line in text.lines()) {
        val trimmed = line.trim()
        when {
            trimmed.startsWith("```") -> { flush(); code = !code }
            code -> buffer.add(line)
            trimmed.matches(Regex("^#{1,6}\\s+.*")) -> {
                flush()
                add(LessonBlock(trimmed.substringAfter(' ').trim(), LessonKind.HEADING))
            }
            trimmed.isEmpty() -> flush()
            else -> buffer.add(line)
        }
    }
    flush()
}

@Composable
fun LessonText(text: String) {
    val sections = remember(text) { blocks(text) }
    SelectionContainer {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            sections.forEach { block ->
                when (block.kind) {
                    LessonKind.HEADING -> Text(block.text, style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary)
                    LessonKind.BODY -> Text(block.text, style = MaterialTheme.typography.bodyLarge)
                    LessonKind.CODE -> Text(block.text,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState()).padding(12.dp),
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

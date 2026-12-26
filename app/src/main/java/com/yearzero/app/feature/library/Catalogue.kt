package com.yearzero.app.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yearzero.app.feature.learning.SourceText
import com.yearzero.app.ui.voyage.notePrompts
import kotlin.random.Random

internal data class Volume(val key: String, val shelf: Int, val title: String, val text: String, val action: String,
                           val detail: String = "", val open: () -> Unit)

internal val shelves = listOf("All", "Notes", "Lessons", "Research")

/** The paper of the reader's pages. */
internal fun Modifier.vellum() = drawWithCache {
    val paper = Brush.horizontalGradient(0f to Color(0xffd7aa70), .025f to Color(0xfff1d9ad),
        .09f to Color(0xffffedce), .87f to Color(0xfffce9c7), .98f to Color(0xffefd4a6), 1f to Color(0xffce9c64))
    val rand = Random(19)
    val flecks = List(550) { Offset(rand.nextFloat() * size.width, rand.nextFloat() * size.height) }
    onDrawBehind {
        drawRect(paper)
        drawPoints(flecks, PointMode.Points, leather.copy(.1f), strokeWidth = .7.dp.toPx())
        val inset = 6.dp.toPx()
        for (x in listOf(inset, size.width - inset)) drawLine(wine.copy(.32f), Offset(x, 0f), Offset(x, size.height), .7.dp.toPx())
    }
}

internal fun highlighted(text: String, q: String, mark: Color = brass) = buildAnnotatedString {
    append(text)
    if (q.isNotBlank()) {
        var i = text.indexOf(q, ignoreCase = true)
        while (i >= 0) {
            addStyle(SpanStyle(background = mark, fontWeight = FontWeight.Bold), i, i + q.length)
            i = text.indexOf(q, i + q.length, true)
        }
    }
}

/** Search: one box, one row of filters, and what was found. A tap on a result opens it. */
@Composable
internal fun Catalogue(
    shelf: Int, input: String, q: String, books: List<Volume>, loading: Boolean, focus: Boolean,
    onFocusHandled: () -> Unit, onInput: (String) -> Unit, onShelf: (Int) -> Unit, back: () -> Unit,
    onRead: (Volume) -> Unit, template: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) {
        if (focus) {
            withFrameNanos { }
            requester.requestFocus()
            onFocusHandled()
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(q, shelf) { list.scrollToItem(0) }
    val shown = remember(shelf, books) { books.filter { shelf == 0 || it.shelf == shelf } }
    Box(Modifier.fillMaxSize().background(colors.background).imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 740.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.onBackground) }
                SearchBox(input, onInput, Modifier.weight(1f).focusRequester(requester))
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shelves.forEachIndexed { i, name ->
                    Filter(name, if (i == 0) books.size else books.count { it.shelf == i }, i == shelf) { onShelf(i) }
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp)) else Spacer(Modifier.height(2.dp))
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!loading && shown.isEmpty()) {
                    item { Nothing(q, shelf) }
                    // With nothing written yet, three ways to begin a note.
                    if (q.isBlank() && shelf <= 1) items(notePrompts.size) { i ->
                        val p = notePrompts[i]
                        Found(Icons.Filled.Description, p.label, p.title, p.summary, "", "Start this note") { template(i) }
                    }
                }
                items(shown, key = { it.key }) { book ->
                    val preview = remember(q, book.text) {
                        if (q.isBlank()) book.text.lineSequence().map { it.trim().trimStart('#', '-', '*', ' ') }.filter { it.isNotEmpty() }.joinToString(" ").take(180)
                        else SourceText.excerpt(book.text, q)
                    }
                    val kind = when (book.shelf) { 1 -> "Note"; 2 -> "Lesson"; else -> "Saved page" }
                    Found(
                        when (book.shelf) { 1 -> Icons.Filled.Description; 2 -> Icons.Filled.School; else -> Icons.Filled.Public },
                        listOf(kind, book.detail).filter { it.isNotBlank() }.joinToString("  ·  "), book.title, preview, q, "Read"
                    ) { onRead(book) }
                }
            }
        }
    }
}

@Composable
private fun SearchBox(value: String, onValue: (String) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val focus = LocalFocusManager.current
    BasicTextField(
        value, onValue, modifier.semantics { contentDescription = "Search notes, lessons and saved pages" },
        singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { inner ->
            Row(
                Modifier.heightIn(min = 52.dp).background(colors.surfaceContainerHigh, shape).border(1.dp, colors.outlineVariant, shape).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text("Search everything you’ve saved", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                if (value.isNotEmpty()) IconButton({ onValue("") }) { Icon(Icons.Filled.Close, "Clear search", tint = colors.onSurfaceVariant) }
            }
        }
    )
}

@Composable
private fun Filter(name: String, count: Int, on: Boolean, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.clip(shape).background(if (on) colors.primary else Color.Transparent).border(1.dp, if (on) colors.primary else colors.outlineVariant, shape)
            .selectable(on, role = Role.Tab, onClick = click).heightIn(min = 40.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val ink = if (on) colors.onPrimary else colors.onBackground
        Text(name, style = MaterialTheme.typography.labelLarge, color = ink)
        if (count > 0) Text("$count", style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = .75f))
    }
}

@Composable
private fun Found(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, title: String, preview: String, q: String, act: String, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val mark = colors.secondary.copy(alpha = .38f)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerLow).border(1.dp, colors.outlineVariant.copy(alpha = .7f), shape)
            .clickable(role = Role.Button, onClickLabel = act, onClick = click).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(38.dp).background(colors.secondary.copy(alpha = .16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = colors.secondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(highlighted(title, q, mark), style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (preview.isNotBlank()) Text(highlighted(preview, q, mark), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Nothing(q: String, shelf: Int) {
    val (title, text) = when {
        q.isNotBlank() -> "Nothing found" to if (shelf == 0) "Try a shorter word." else "Try a shorter word, or look in All."
        shelf == 2 -> "No lessons yet" to "Plan a course in Voyage and its lessons can be searched here."
        shelf == 3 -> "No saved pages yet" to "Pages found for your courses are kept here."
        else -> "Nothing saved yet" to "Your notes, lessons and saved pages can all be searched here. Begin with one of these:"
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

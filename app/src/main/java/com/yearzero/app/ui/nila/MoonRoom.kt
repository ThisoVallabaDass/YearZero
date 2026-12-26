package com.yearzero.app.ui.nila

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

private val glow = Color(0xffffd78d)
private val midnight = Color(0xff0b192d)
private val night = darkColorScheme(
    primary = glow, onPrimary = midnight, surface = Color(0xff15273d),
    onSurface = Color(0xfffff6e4), onSurfaceVariant = Color(0xffc0cfe0),
    surfaceContainerHighest = Color(0xff243c55), outlineVariant = Color(0xff45607b),
    secondary = Color(0xff8ee1d8), onBackground = Color(0xfffff6e4), background = midnight
)

@Composable
internal fun MoonSky(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = night) {
        CompositionLocalProvider(LocalContentColor provides night.onSurface) {
            Box(Modifier.fillMaxSize().background(midnight).drawBehind {
                drawRect(Brush.radialGradient(listOf(Color(0xff284567), Color.Transparent),
                    Offset(size.width * .52f, size.height * .19f), size.maxDimension * .61f))
                repeat(112) { i ->
                    val x = ((i * 827 + 119) % 997) / 997f
                    val y = ((i * i * 41 + 89) % 991) / 991f
                    drawCircle(if (i % 5 == 0) glow.copy(.55f) else Color.White.copy(.24f),
                        (if (i % 7 == 0) 1.05f else .55f).dp.toPx(), Offset(x * size.width, y * size.height))
                }
            }, contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) { content() }
            }
        }
    }
}

@Composable
fun MoonRoom(back: () -> Unit, settings: () -> Unit, open: (Long) -> Unit,
             vm: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } }
    val today by vm.today.collectAsStateWithLifecycle()
    val ai by vm.ai.collectAsStateWithLifecycle()
    val chats by vm.chats.collectAsStateWithLifecycle()
    val thinking by vm.thinkingIn.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var all by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ask: (String) -> Unit = { prompt ->
        if (!creating && thinking == null && prompt.isNotBlank()) {
            creating = true
            scope.launch {
                try {
                    val id = vm.startThread(prompt.trim())
                    vm.send(id, prompt.trim())
                    text = ""
                    open(id)
                } finally { creating = false }
            }
        }
    }
    MoonSky {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to cabin") }
                Text("N I L A", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center, color = glow, letterSpacing = 3.sp)
                IconButton(settings) { Icon(Icons.Filled.Settings, "AI settings") }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(0.dp, 6.dp, 0.dp, 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                item { Column(Modifier.padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    var cheer by remember { mutableStateOf(false) }
                    LaunchedEffect(cheer) { if (cheer) { kotlinx.coroutines.delay(1700); cheer = false } }
                    val verdict = today?.verdict
                    NilaMoon(if (cheer) NilaMood.HAPPY else if (verdict == null) NilaMood.CONTENT else moodOf(verdict),
                        Modifier.size(114.dp), onTap = { cheer = true })
                    Text(verdict?.headline ?: "What's on your mind?", Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center)
                    Text(verdict?.nextStep ?: "Ask a question, log your day or study with me.",
                        Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center, color = night.onSurfaceVariant)
                } }
                item { SuggestionChips(!creating && thinking == null, ask, edge = 18.dp) }
                if (chats.isNotEmpty()) item {
                    Text("Recent conversations", Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp),
                        style = MaterialTheme.typography.titleMedium, color = glow)
                }
                items(if (all) chats else chats.take(4), key = { it.id }) { chat ->
                    val shape = RoundedCornerShape(18.dp)
                    Box(Modifier.padding(horizontal = 18.dp).background(night.surface.copy(.86f), shape).border(1.dp, Color.White.copy(.09f), shape).padding(8.dp, 4.dp)) {
                        ChatRow(chat, System.currentTimeMillis()) { open(chat.id) }
                    }
                }
                if (chats.size > 4) item {
                    TextButton({ all = !all }) { Text(if (all) "Show fewer" else "Show all ${chats.size}") }
                }
            }
            Column(Modifier.fillMaxWidth().background(midnight.copy(.85f)).padding(14.dp,10.dp)) {
                Text(connectionHint(ai), style = MaterialTheme.typography.bodySmall, color = night.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                Composer(text, { text = it }, { ask(text) }, !creating && thinking == null,
                    if (thinking == null) "Start a new chat…" else "Nila is answering…")
            }
        }
    }
}

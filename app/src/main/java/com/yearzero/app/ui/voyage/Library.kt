package com.yearzero.app.ui.voyage

import android.app.ActivityManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.ui.motion.LocalSceneSettings
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.scene.*
import com.yearzero.app.feature.deck.captain.reducedMotion
import com.yearzero.app.feature.deck.captain.shipHour
import com.yearzero.app.feature.library.*
import com.yearzero.app.ui.nila.NilaViewModel
import kotlinx.coroutines.delay

@Composable
fun KnowledgeSearchScreen(
    onBack: () -> Unit, onOpenNote: (Long) -> Unit, onTopic: (Long) -> Unit,
    template: (Int) -> Unit, direct: Boolean = false,
    vm: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory),
    nila: NilaViewModel = viewModel(factory = NilaViewModel.Factory)
) {
    val context=LocalContext.current
    val settings=LocalSceneSettings.current
    val sound=LocalVoyageEffects.current.sound
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active=state==Lifecycle.State.RESUMED
    val audio=remember { HarborSound(context) }
    val unavailable=remember { !SceneSurface.supported(context) ||
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice }
    var failed by remember { mutableStateOf(false) }
    val reduced=reducedMotion()
    val plain=reduced || settings.style!=SceneStyle.SCENE || unavailable || failed
    DisposableEffect(active,sound,settings.volume) {
        audio.setVolume(if(active && sound) settings.volume else 0f)
        onDispose { audio.setVolume(0f) }
    }
    val play: (DeckSound)->Unit = remember(audio) { audio::play }
    var visited by rememberSaveable { mutableStateOf(false) }
    var catalogue by rememberSaveable { mutableStateOf(direct) }
    var shelf by rememberSaveable { mutableIntStateOf(0) }
    var focus by remember { mutableStateOf(direct) }
    var input by rememberSaveable { mutableStateOf("") }
    var readingKey by rememberSaveable { mutableStateOf<String?>(null) }
    val back: ()->Unit = {
        if(direct || plain) onBack() else {
            input=""; catalogue=false; play(DeckSound.STEP)
        }
    }
    BackHandler(enabled=catalogue && !direct && !plain,onBack=back)
    if(!catalogue && !plain) {
        val light=when(shipHour(settings.sky)) {
            in 7f..17f -> 1f
            in 5f..19f -> .55f
            else -> 0f
        }
        ReadingHall(active,visited,light,sound,onBack,
            browse={i,search -> visited=true; shelf=i; focus=search; catalogue=true },
            onFail={failed=true},newNote={ onOpenNote(0) },play=play)
        return
    }

    var q by remember { mutableStateOf(input.trim()) }
    LaunchedEffect(input) {
        if (input.isNotBlank()) delay(125)
        q=input.trim()
    }
    val allNotes by nila.notes.collectAsStateWithLifecycle()
    val topics by key(q) { remember(q) { vm.libraryTopics(q) }.collectAsStateWithLifecycle(null) }
    val sources by key(q) { remember(q) { vm.librarySources(q) }.collectAsStateWithLifecycle(null) }
    val uri=LocalUriHandler.current
    val volumes=remember(q,allNotes,topics,sources) {
        buildList {
            allNotes.filter { it.title.contains(q,true) || it.body.contains(q,true) }.forEach { n ->
                add(Volume("n${n.id}",1,n.title.ifBlank { "Untitled" },n.body,"Edit note") { onOpenNote(n.id) })
            }
            topics.orEmpty().forEach { lesson ->
                val text=listOf(lesson.objective,lesson.lesson).filter { it.isNotBlank() }.joinToString("\n\n")
                add(Volume("l${lesson.id}",2,lesson.title,text,"Open lesson", "Day ${lesson.dayNumber}") { onTopic(lesson.id) })
            }
            sources.orEmpty().forEach { source ->
                add(Volume("r${source.id}",3,source.sourceTitle,source.content,"Open source","Saved excerpt") {
                    runCatching { uri.openUri(source.sourceUrl) }.onFailure {
                        Toast.makeText(context,"No browser available",Toast.LENGTH_SHORT).show()
                    }
                })
            }
        }
    }
    Catalogue(shelf,input,q,volumes,topics==null || sources==null || input.trim()!=q,focus,
        onFocusHandled={ focus=false },onInput={input=it},onShelf={shelf=it;play(DeckSound.PAPER)},back=back,
        onRead={readingKey=it.key;play(DeckSound.BOOK)},template=template)
    volumes.firstOrNull { it.key == readingKey }?.let { book ->
        VolumeReader(book,q,!plain,play,onClose={readingKey=null},onOpen={ readingKey=null; book.open() })
    }
}

internal data class NotePrompt(val title: String, val label: String, val summary: String, val body: String)

internal val notePrompts = listOf(
    NotePrompt("Evening reflection", "Journal", "One win, one challenge and a plan for tomorrow.",
        "## A win today\n\n\n## What got in the way?\n\n\n## Tomorrow I will…\n"),
    NotePrompt("Lesson recap", "Study", "Explain a concept in your own words and test yourself.",
        "## What I learned\n\n\n## An example\n\n\n## Test myself\n- "),
    NotePrompt("An idea to explore", "Ideas", "Capture a thought and choose one small next step.",
        "## The idea\n\n\n## Why it matters\n\n\n## First step\n- ")
)

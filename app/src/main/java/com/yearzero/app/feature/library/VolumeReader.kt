package com.yearzero.app.feature.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yearzero.app.core.ui.cabin.*
import com.yearzero.app.core.ui.scene.DeckSound

/** Prefer chapter and paragraph boundaries. The reader scrolls within a page at larger font sizes. */
internal fun paginate(body:String, limit:Int=1350):List<String> {
    if(body.isBlank()) return listOf(body)
    val pages=mutableListOf<String>()
    var start=0
    val headings=Regex("(?m)^#{1,6}\\s+").findAll(body).map { it.range.first }.iterator()
    var chapter=if(headings.hasNext()) headings.next() else body.length
    while(start<body.length) {
        while(chapter<=start && headings.hasNext()) chapter=headings.next()
        val max=minOf(start+limit,body.length)
        var end=when {
            chapter in (start+1)..max -> chapter
            max==body.length -> max
            else -> {
                val breakAt=body.lastIndexOf('\n',max-1).takeIf { it>=start+limit/2 }
                    ?: body.lastIndexOf(' ',max-1).takeIf { it>=start+limit/2 }
                if(breakAt!=null) breakAt+1 else max
            }
        }
        if (end<body.length && body[end-1].isHighSurrogate() && end-start>1) end--
        pages+=body.substring(start,end)
        start=end
    }
    return pages
}

@Composable
internal fun VolumeReader(book:Volume,query:String,animated:Boolean,play:(DeckSound)->Unit,onClose:()->Unit,onOpen:()->Unit) {
    val pages=remember(book.key,book.text){paginate(book.text)}
    var page by rememberSaveable(book.key){mutableIntStateOf(pages.indexOfFirst { it.contains(query,true) }.coerceAtLeast(0))}
    var contents by rememberSaveable {mutableStateOf(false)}
    var continuous by rememberSaveable {mutableStateOf(false)}
    var type by rememberSaveable {mutableIntStateOf(18)}
    val turn=remember {Animatable(0f)}
    var shown by remember {mutableIntStateOf(page)}
    LaunchedEffect(pages.size) {
        page=page.coerceIn(pages.indices)
        shown=shown.coerceIn(pages.indices)
    }
    LaunchedEffect(page,animated,continuous) {
        if(page!=shown){
            val direction=if(page>shown) 1 else -1
            val move=animated && !continuous
            play(DeckSound.PAPER)
            if(move) turn.animateTo(-86f*direction,tween(145))
            shown=page
            turn.snapTo(if(move) 76f*direction else 0f)
            if(move) turn.animateTo(0f,tween(210))
        } else turn.snapTo(0f)
    }
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        Box(Modifier.fillMaxSize().background(ink).safeDrawingPadding(),contentAlignment=Alignment.Center) {
            Column(Modifier.fillMaxSize().widthIn(max=780.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max=780.dp).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClose) { Icon(Icons.Default.Close,"Close reader",tint=parchment) }
                    Text(book.title,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,style=EngravedLabel,color=brass)
                    IconButton({contents=true}) { Icon(Icons.AutoMirrored.Filled.List,"Contents and text size",tint=parchment) }
                }
                Box(Modifier.widthIn(max=780.dp).fillMaxWidth().weight(1f).graphicsLayer {
                    transformOrigin=TransformOrigin(0f,.5f);rotationY=turn.value;cameraDistance=18f*density
                }.vellum()) {
                    key(shown,continuous) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp,22.dp)) {
                            Text(if(continuous) shelves[book.shelf] else "PAGE ${shown+1}   /   ${pages.size}",
                                color=wine,style=EngravedLabel)
                            Text(book.title,Modifier.padding(vertical=9.dp).semantics { heading() },
                                style=MaterialTheme.typography.headlineSmall,fontFamily=FontFamily.Serif,color=printInk)
                            HorizontalDivider(color=wine.copy(.45f))
                            SelectionContainer {
                                val body=if(continuous) book.text else pages[shown.coerceIn(pages.indices)]
                                Text(highlighted(body.trim().ifEmpty { "This page is blank." },query),
                                    Modifier.padding(top=16.dp),fontSize=type.sp,lineHeight=(type*1.55f).sp,
                                    fontFamily=FontFamily.Serif,color=printInk)
                            }
                        }
                    }
                }
                Row(Modifier.widthIn(max=780.dp).fillMaxWidth().padding(4.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween) {
                    IconButton({page--},enabled=!continuous && page>0) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,"Previous page",tint=parchment.copy(if(page>0&&!continuous) 1f else .24f))
                    }
                    BrassButton(book.action,onOpen)
                    IconButton({page++},enabled=!continuous && page<pages.lastIndex) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,"Next page",tint=parchment.copy(if(page<pages.lastIndex&&!continuous) 1f else .24f))
                    }
                }
            }
        }
        if(contents) AlertDialog(onDismissRequest={contents=false},title={Text("Contents",style=EngravedTitle)},
            containerColor=parchment,titleContentColor=wine,textContentColor=printInk,
            text={
                LazyColumn {
                    item {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("Continuous reading",Modifier.weight(1f))
                            Switch(continuous,{continuous=it})
                        }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            TextButton({type=(type-2).coerceAtLeast(14)}) { Text("A−",color=wine) }
                            Text("$type sp")
                            TextButton({type=(type+2).coerceAtMost(28)}) { Text("A+",color=wine) }
                        }
                    }
                    itemsIndexed(pages) { i,body ->
                        Text("${i+1}   ${body.trim().trimStart('#',' ').lineSequence().firstOrNull().orEmpty().take(66)}",
                            Modifier.fillMaxWidth().clickable { continuous=false; page=i; contents=false }.padding(vertical=14.dp),
                            color=if(i==page) wine else printInk)
                    }
                }
            },confirmButton={TextButton({contents=false}){Text("Done",color=wine)}})
    }
}

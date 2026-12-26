package com.yearzero.app.feature.library

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yearzero.app.core.ui.cabin.*
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.scene.DeckSound
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.*

internal val ink = Color(0xff111d2b)
internal val leather = Color(0xff51271c)
internal val brass = Color(0xffefbd6b)
internal val parchment = Color(0xffffe9ba)
internal val printInk = Color(0xff351e1a)
internal val wine = Color(0xff793527)

@Composable
internal fun ReadingHall(
    active: Boolean, visited: Boolean, light: Float, sound: Boolean,
    back: () -> Unit, browse: (Int,Boolean) -> Unit, onFail: () -> Unit,
    newNote: () -> Unit, play: (DeckSound) -> Unit
) {
    var arrived by rememberSaveable { mutableStateOf(visited) }
    val entrance = remember { Animatable(if(arrived) 1f else 0f) }
    var section by remember { mutableIntStateOf(0) }
    val take = remember { Animatable(0f) }
    var moved by remember { mutableStateOf(false) }
    var turns by remember { mutableIntStateOf(0) }
    var spins by remember { mutableIntStateOf(0) }
    val ladder by animateFloatAsState(if (moved) 1f else 0f,tween(710),label="ladder")
    val sand by animateFloatAsState(turns.toFloat(),tween(550),label="hourglass")
    val globe by animateFloatAsState(spins.toFloat(),tween(1450),label="globe")
    LaunchedEffect(active,arrived) {
        if (!active) return@LaunchedEffect
        if (arrived) entrance.snapTo(1f) else {
            play(DeckSound.DOOR)
            entrance.animateTo(1f,tween(1530))
            arrived=true
            play(DeckSound.STEP)
        }
    }
    LaunchedEffect(active,section) {
        if(!active || section==0) return@LaunchedEffect
        play(DeckSound.SLIDE)
        take.animateTo(.45f,tween(390))
        play(DeckSound.BOOK)
        take.animateTo(1f,tween(470))
        browse(section,false)
    }
    LaunchedEffect(active,sound) {
        if(active && sound) while(true) { delay(5100); play(DeckSound.EMBERS) }
    }
    val frame=LibraryFrame(entry=entrance.value, turn=take.value, book=section, light=light,
        ladder=ladder, sand=sand, globe=globe)
    BoxWithConstraints(Modifier.fillMaxSize().background(ink)) {
        LibraryScene(frame,active,onFail)
        val w=constraints.maxWidth.toFloat()
        val h=constraints.maxHeight.toFloat()
        val density=LocalDensity.current
        val separate=maxWidth*1.86f>maxHeight
        val short=maxHeight<480.dp
        val compact=maxWidth<392.dp
        val ready=arrived && section==0
        @Composable fun Target(x: Float,y: Float,z: Float,label: String?,description: String,
                               width: Int=62,height: Int=56,fromCenter: Int=0,click: () -> Unit) {
            val p=frame.project(x,y,z,w,h)
            val mw=with(density){width.dp.toPx()}
            val mh=with(density){height.dp.toPx()}
            val centerX=when {
                fromCenter<0 -> min(p.x,w*.5f+with(density){fromCenter.dp.toPx()})
                fromCenter>0 -> max(p.x,w*.5f+with(density){fromCenter.dp.toPx()})
                else -> p.x
            }
            val left=(centerX-mw*.5f).coerceIn(0f,(w-mw).coerceAtLeast(0f))
            Box(Modifier.offset {IntOffset(left.roundToInt(),(p.y-mh*.5f).roundToInt())}
                .size(width.dp,height.dp).semantics(mergeDescendants=true){contentDescription=description}
                .clickable(role=Role.Button,onClick=click),contentAlignment=Alignment.Center) {
                if(label!=null) SceneTag(label)
            }
        }
        if (ready) {
            if (!short) {
                Target(-1.72f+ladder*.66f,1.68f,.78f,null,"Slide ladder",48,64) {
                    moved=!moved;play(DeckSound.LADDER)
                }
                Target(-.46f,1.34f,.23f,null,"Spin globe",48,48) { spins++;play(DeckSound.COMPASS) }
                Target(-.79f,1.13f,2.44f,null,"Turn hourglass",48,48) { turns++;play(DeckSound.WHEEL) }
            }
            Target(-1.55f,2.36f,.27f,"Notes","Notes shelf",88,if(short) 48 else 76,-52) { section=1 }
            Target(1.55f,2.36f,.27f,"Lessons","Lessons shelf",96,if(short) 48 else 76,52) { section=2 }
            Target(-.59f,1.31f,1.84f,"Research","Research volumes",102,52,-56) { section=3 }
            Target(.24f,1.14f,2.27f,"Search","Search the library",90,54,44) { play(DeckSound.PAPER);browse(0,true) }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            BrassKnob(Icons.AutoMirrored.Filled.ArrowBack,"Back",back,size=48.dp)
            Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                LibraryTitle(if(compact) "Library" else "Ship’s Library")
            }
            Spacer(Modifier.size(48.dp))
        }
        if (ready) {
            val small=compact || short || (separate && maxWidth<500.dp)
            BrassButton("New note",newNote,Modifier.align(if(separate) Alignment.BottomEnd else Alignment.BottomCenter).padding(10.dp),
                if(small) null else PirateIcons.Notebook)
            if(!short) ClockFace(frame,w,h)
        } else {
            BrassButton(if(section==0) "Skip entrance" else "Open now", {
                if(section==0) arrived=true else browse(section,false)
            }, Modifier.align(Alignment.BottomCenter).padding(14.dp))
        }
    }
}

@Composable
internal fun LibraryTitle(title:String) {
    val shape=RoundedCornerShape(10.dp)
    Text(title,Modifier.background(leather.copy(.95f),shape).border(1.dp,brass,shape)
        .padding(horizontal=10.dp,vertical=8.dp).semantics { heading() },
        style=EngravedTitle.copy(fontSize=16.sp,lineHeight=20.sp),textAlign=TextAlign.Center,color=parchment)
}

@Composable
private fun ClockFace(frame: LibraryFrame,w:Float,h:Float) {
    val p=frame.project(0f,4.32f,.16f,w,h)
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit){while(true){delay(30_000);now=LocalTime.now()}}
    Canvas(Modifier.fillMaxSize()) {
        val r=min(w,h)*.052f
        drawCircle(leather,r*1.25f,p)
        drawCircle(brass,r*1.08f,p,style=Stroke(r*.08f))
        drawCircle(parchment,r,p)
        fun point(hour:Float,k:Float)=p+Offset(sin(hour*.523599f),-cos(hour*.523599f))*(k*r)
        repeat(12) {drawLine(leather,point(it.toFloat(),.78f),point(it.toFloat(),.936f),r*.044f)}
        drawLine(ink,p,point(now.hour+now.minute/60f,.56f),.095f*r,StrokeCap.Round)
        drawLine(ink,p,point(now.minute*.2f,.72f),.061f*r,StrokeCap.Round)
    }
}

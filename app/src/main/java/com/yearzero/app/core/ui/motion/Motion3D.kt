package com.yearzero.app.core.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/*
 * Small 3D touches for pages: panels swing down into place on hinges, bubbles pop, messages turn
 * in from their side, and anything pressed sinks a little and springs back. All of it is
 * graphicsLayer work (no relayout), and all of it is skipped when animations are turned off.
 */

/**
 * True while a page's opening entrance may still play. The flag is saved with the page, so the
 * entrance plays once, not again on returning to a tab or scrolling back.
 */
@Composable
fun rememberEntrance(lengthMillis: Long = 1_400): Boolean {
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!done) {
            delay(lengthMillis)
            done = true
        }
    }
    return !done
}

/** A panel swings down into place like a board on hinges along its top edge, after [order] earlier ones. */
fun Modifier.swingIn(order: Int, play: Boolean): Modifier = composed {
    if (!play || !LocalVoyageEffects.current.motion) return@composed this
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(70L * order)
        p.animateTo(1f, spring(dampingRatio = .58f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        val v = p.value
        cameraDistance = 12f * density
        transformOrigin = TransformOrigin(.5f, 0f)
        rotationX = (1f - v) * -70f
        translationY = (1f - v) * 24.dp.toPx()
        alpha = v.coerceIn(0f, 1f)
    }
}

/** Pops up from small, springing a little past full size. [origin] is where it grows from. */
fun Modifier.popIn(play: Boolean, delayMillis: Long = 0, origin: TransformOrigin = TransformOrigin.Center): Modifier = composed {
    if (!play || !LocalVoyageEffects.current.motion) return@composed this
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis)
        p.animateTo(1f, spring(dampingRatio = .48f, stiffness = Spring.StiffnessMediumLow))
    }
    graphicsLayer {
        val v = p.value
        transformOrigin = origin
        val s = .35f + .65f * v
        scaleX = s; scaleY = s
        alpha = v.coerceIn(0f, 1f)
    }
}

/** Falls in from above and bounces to rest. */
fun Modifier.dropIn(play: Boolean, delayMillis: Long = 0): Modifier = composed {
    if (!play || !LocalVoyageEffects.current.motion) return@composed this
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis)
        p.animateTo(1f, spring(dampingRatio = .38f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        val v = p.value
        translationY = (1f - v) * -140.dp.toPx()
        rotationZ = (1f - v) * -14f
        alpha = (v * 2f).coerceIn(0f, 1f)
    }
}

/** A message turning in from its own side of the chat, hinged at its bottom corner. */
fun Modifier.turnIn(fromEnd: Boolean, play: Boolean): Modifier = composed {
    if (!play || !LocalVoyageEffects.current.motion) return@composed this
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessMediumLow)) }
    graphicsLayer {
        val v = p.value
        cameraDistance = 10f * density
        transformOrigin = TransformOrigin(if (fromEnd) 1f else 0f, 1f)
        rotationY = (1f - v) * (if (fromEnd) -60f else 60f)
        val s = .7f + .3f * v
        scaleX = s; scaleY = s
        alpha = v.coerceIn(0f, 1f)
    }
}

/** Sinks a little while [source] is pressed and springs back on release. */
fun Modifier.squish(source: InteractionSource, pressedScale: Float = .95f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val motion = LocalVoyageEffects.current.motion
    val scale = animateFloatAsState(if (pressed && motion) pressedScale else 1f, spring(dampingRatio = .45f, stiffness = 800f), label = "squish")
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** A clickable that squishes when pressed; the ripple stays inside [shape]. */
fun Modifier.squishClick(
    shape: Shape = RectangleShape,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = Role.Button,
    onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    squish(source).clip(shape).clickable(
        interactionSource = source, indication = ripple(), enabled = enabled,
        onClickLabel = onClickLabel, role = role, onClick = onClick
    )
}

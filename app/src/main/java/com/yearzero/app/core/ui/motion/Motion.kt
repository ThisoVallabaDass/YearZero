// Ported from Money OS (money-os-phase2). LiquidHeart now defaults to the theme's tertiary (crimson).
package com.yearzero.app.core.ui.motion

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.snapshotFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// 1. Toggle Squash: the thumb stretches flat while pressed and springs across the track.
// ---------------------------------------------------------------------------------------------
@Composable
fun SquashSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val trackW = 54.dp
    val trackH = 32.dp
    val pad = 4.dp
    val squash = spring<Dp>(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium)
    val thumbW by animateDpAsState(if (pressed && enabled) 36.dp else 24.dp, squash, label = "thumbW")
    val thumbH by animateDpAsState(if (pressed && enabled) 20.dp else 24.dp, squash, label = "thumbH")
    val travel by animateFloatAsState(if (checked) 1f else 0f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "travel")
    val track by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, label = "track")
    val thumb by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline, label = "thumb")
    val density = LocalDensity.current
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.5f)
            .size(trackW, trackH)
            .clip(CircleShape)
            .background(track)
            .then(
                if (onCheckedChange != null) Modifier.toggleable(
                    value = checked, enabled = enabled, role = Role.Switch,
                    interactionSource = source, indication = null, onValueChange = onCheckedChange)
                else Modifier
            )
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    val x = lerp(pad, trackW - pad - thumbW, travel)
                    IntOffset(with(density) { x.roundToPx() }, 0)
                }
                .size(thumbW, thumbH)
                .clip(CircleShape)
                .background(thumb)
        )
    }
}

// ---------------------------------------------------------------------------------------------
// 2. Hold to Confirm: press and hold to fill the button, confirm when it completes.
// ---------------------------------------------------------------------------------------------
@Composable
fun HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    holdMillis: Int = 900,
    color: Color = MaterialTheme.colorScheme.error
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var done by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    LaunchedEffect(enabled) {
        if (enabled) { done = false; progress.snapTo(0f) }
    }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color, shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$text. Press and hold to confirm."
                // Accessibility services and tests can confirm with a plain click.
                onClick(label = "Confirm") { if (enabled && !done) { done = true; onConfirm(); true } else false }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = {
                    if (done) return@detectTapGestures
                    val fill = scope.launch {
                        progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        done = true
                        onConfirm()
                    }
                    tryAwaitRelease()
                    if (!done) {
                        fill.cancel()
                        scope.launch { progress.animateTo(0f, tween(220)) }
                    }
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value.coerceIn(0f, 1f)).background(color))
        }
        Text(
            if (done) "Done" else text,
            color = if (progress.value > 0.5f) MaterialTheme.colorScheme.onError else color,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

// ---------------------------------------------------------------------------------------------
// 3. Magnetic Button: the control leans toward your finger and springs back on release.
//    It watches pointer events without consuming them, so clicks still work.
// ---------------------------------------------------------------------------------------------
fun Modifier.magnetic(pull: Float = 0.14f): Modifier = composed {
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    this
        .graphicsLayer { translationX = x.value; translationY = y.value }
        .pointerInput(pull) {
            awaitPointerEventScope {
                var wasDown = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()
                    if (change != null && change.pressed) {
                        wasDown = true
                        val dx = (change.position.x - size.width / 2f) * pull
                        val dy = (change.position.y - size.height / 2f) * pull
                        scope.launch { x.snapTo(dx); y.snapTo(dy) }
                    } else if (wasDown) {
                        wasDown = false
                        val release = spring<Float>(dampingRatio = 0.35f, stiffness = Spring.StiffnessLow)
                        scope.launch { x.animateTo(0f, release) }
                        scope.launch { y.animateTo(0f, release) }
                    }
                }
            }
        }
}

// ---------------------------------------------------------------------------------------------
// 4. Tab Pill Glide: the selected pill slides between tabs, stretching as it travels.
// ---------------------------------------------------------------------------------------------
data class GlideTab(val label: String, val icon: ImageVector, val badgeCount: Int = 0, val badgeDescription: String = "")

@Composable
fun GlideNavBar(tabs: List<GlideTab>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var previous by remember { mutableIntStateOf(selectedIndex) }
    val movingRight = selectedIndex >= previous
    SideEffect { previous = selectedIndex }
    val motion = LocalVoyageEffects.current.motion
    val rail = MaterialTheme.colorScheme.outlineVariant
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth().drawBehind {
            drawLine(rail, Offset.Zero, Offset(size.width, 0f), 1f)
        }.windowInsetsPadding(WindowInsets.navigationBars).height(66.dp)) {
            val tabW = maxWidth / tabs.size
            val pillW = 64.dp
            val inset = (tabW - pillW) / 2
            val lead = spring<Dp>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)
            val trail = spring<Dp>(dampingRatio = 0.9f, stiffness = Spring.StiffnessLow)
            val left by animateDpAsState(tabW * selectedIndex + inset, if (!motion) tween(0) else if (movingRight) trail else lead, label = "pillLeft")
            val right by animateDpAsState(tabW * selectedIndex + inset + pillW, if (!motion) tween(0) else if (movingRight) lead else trail, label = "pillRight")
            Box(
                Modifier.offset(x = left, y = 6.dp).width((right - left).coerceAtLeast(pillW)).height(33.dp)
                    .clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .55f), RoundedCornerShape(10.dp))
            )
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == selectedIndex
                    val tint by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "tabTint")
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) }),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) {
                            BadgedBox(badge = {
                                if (tab.badgeCount > 0) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.semantics { contentDescription = tab.badgeDescription }) {
                                        Text(if (tab.badgeCount > 99) "99+" else tab.badgeCount.toString())
                                    }
                                }
                            }) { Icon(tab.icon, contentDescription = null, tint = tint) }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(tab.label, style = MaterialTheme.typography.labelMedium, color = tint)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 5. Skeleton Fade-off: shimmering placeholders that cross-fade into the real content.
// ---------------------------------------------------------------------------------------------
fun Modifier.shimmer(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val phase by transition.animateFloat(
        initialValue = -1f, targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "shimmerPhase")
    val base = MaterialTheme.colorScheme.surfaceVariant
    val glow = MaterialTheme.colorScheme.surface
    this.drawBehind {
        val w = size.width
        drawRect(Brush.horizontalGradient(
            listOf(base, glow.copy(alpha = 0.9f), base),
            startX = phase * w, endX = phase * w + w * 0.7f))
    }
}

@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp)) {
    Box(modifier.clip(shape).shimmer())
}

@Composable
fun SkeletonFadeOff(loading: Boolean, skeleton: @Composable () -> Unit, content: @Composable () -> Unit) {
    Crossfade(targetState = loading, animationSpec = tween(380), label = "skeleton") { isLoading ->
        if (isLoading) skeleton() else content()
    }
}

/** A generic list-shaped skeleton: a header, a hero card, and a few rows. */
@Composable
fun ListSkeleton(modifier: Modifier = Modifier, rows: Int = 5) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
        SkeletonBlock(Modifier.width(120.dp).height(14.dp))
        SkeletonBlock(Modifier.width(200.dp).height(30.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(150.dp), RoundedCornerShape(22.dp))
        repeat(rows) { SkeletonBlock(Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(16.dp)) }
    }
}

// ---------------------------------------------------------------------------------------------
// 6. Button to Progress: the button shrinks to a spinner while working, then shows a check.
// ---------------------------------------------------------------------------------------------
@Composable
fun ProgressButton(
    text: String,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var showCheck by remember { mutableStateOf(false) }
    var wasLoading by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (wasLoading && !loading) { showCheck = true; delay(900); showCheck = false }
        wasLoading = loading
    }
    val morphed = loading || showCheck
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width by animateDpAsState(if (morphed) 52.dp else maxWidth,
            spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "buttonWidth")
        Button(
            onClick = { if (!morphed) onClick() },
            enabled = enabled,
            modifier = Modifier.width(width).heightIn(min = 48.dp)
                .semantics { if (loading) contentDescription = "Working" },
            contentPadding = PaddingValues(0.dp)
        ) {
            when {
                loading -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = LocalContentColor.current)
                showCheck -> Icon(Icons.Default.Check, contentDescription = "Done")
                else -> Text(text, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 7. Origin-aware Menu: the menu grows out of the corner where it was opened.
// ---------------------------------------------------------------------------------------------
@Composable
fun OriginMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopEnd,
    anchorHeight: Dp = 48.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = expanded
    if (visible.currentState || visible.targetState) {
        val offset = with(LocalDensity.current) { IntOffset(0, anchorHeight.roundToPx()) }
        val origin = when (alignment) {
            Alignment.TopStart -> TransformOrigin(0f, 0f)
            Alignment.TopEnd -> TransformOrigin(1f, 0f)
            Alignment.BottomStart -> TransformOrigin(0f, 1f)
            Alignment.BottomEnd -> TransformOrigin(1f, 1f)
            else -> TransformOrigin.Center
        }
        Popup(alignment = alignment, offset = offset, onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = true)) {
            AnimatedVisibility(
                visibleState = visible,
                enter = scaleIn(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.2f,
                    transformOrigin = origin) + fadeIn(tween(120)),
                exit = scaleOut(tween(140), targetScale = 0.2f, transformOrigin = origin) + fadeOut(tween(110))
            ) {
                Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, shadowElevation = 8.dp,
                    modifier = modifier.padding(4.dp)) {
                    Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                        .widthIn(min = 200.dp, max = 300.dp).padding(vertical = 8.dp), content = content)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 8. Search Expand: a round search button that widens into the full field.
// ---------------------------------------------------------------------------------------------
@Composable
fun ExpandingSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Search",
    placeholder: String? = null
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val open = expanded || query.isNotEmpty()
    val focus = remember { FocusRequester() }
    LaunchedEffect(expanded) { if (expanded) runCatching { focus.requestFocus() } }
    BoxWithConstraints(modifier.fillMaxWidth().height(60.dp)) {
        val full = maxWidth
        val width by animateDpAsState(if (open) full else 56.dp,
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow), label = "searchWidth")
        val reveal = ((width - 56.dp) / (full - 56.dp).coerceAtLeast(1.dp)).coerceIn(0f, 1f)
        Box(Modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(28.dp))) {
            OutlinedTextField(
                value = query, onValueChange = onQueryChange, singleLine = true,
                label = { Text(label) },
                placeholder = placeholder?.let { { Text(it) } },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    IconButton(onClick = { onQueryChange(""); expanded = false }) {
                        Icon(Icons.Default.Close, "Close search")
                    }
                },
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.requiredWidth(full).alpha(reveal).focusRequester(focus)
            )
        }
        if (!open) {
            Surface(
                onClick = { expanded = true }, shape = CircleShape, color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(56.dp).alpha(1f - reveal)
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Search, contentDescription = "Open search") }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 9. Velocity Tilt: rows lean with scroll speed and settle when the list stops.
// ---------------------------------------------------------------------------------------------
@Composable
fun rememberScrollTilt(state: LazyListState, maxDegrees: Float = 7f): State<Float> {
    val tilt = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state) {
        var lastIndex = state.firstVisibleItemIndex
        var lastOffset = state.firstVisibleItemScrollOffset
        var lastTime = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            // Sleep (no per-frame work) until the list moves again.
            if (!state.isScrollInProgress && abs(tilt.floatValue) < 0.05f) {
                tilt.floatValue = 0f
                snapshotFlow { state.isScrollInProgress }.first { it }
                lastIndex = state.firstVisibleItemIndex
                lastOffset = state.firstVisibleItemScrollOffset
                lastTime = androidx.compose.runtime.withFrameNanos { it }
            }
            val now = androidx.compose.runtime.withFrameNanos { it }
            val dtMs = ((now - lastTime) / 1_000_000f).coerceAtLeast(1f)
            val delta = (state.firstVisibleItemIndex - lastIndex) * 240f +
                (state.firstVisibleItemScrollOffset - lastOffset)
            val velocity = delta / dtMs // px per millisecond
            val target = (-velocity * 2.2f).coerceIn(-maxDegrees, maxDegrees)
            tilt.floatValue += (target - tilt.floatValue) * 0.22f
            lastIndex = state.firstVisibleItemIndex
            lastOffset = state.firstVisibleItemScrollOffset
            lastTime = now
        }
    }
    return tilt
}

fun Modifier.velocityTilt(tilt: State<Float>): Modifier = graphicsLayer {
    rotationX = tilt.value
    cameraDistance = 14f * density
    transformOrigin = TransformOrigin(0.5f, 0.5f)
}

// ---------------------------------------------------------------------------------------------
// 10. Liquid Heart: a heart that fills with rippling liquid to show progress.
// ---------------------------------------------------------------------------------------------
@Composable
fun LiquidHeart(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    color: Color = MaterialTheme.colorScheme.tertiary
) {
    val level by animateFloatAsState(progress.coerceIn(0f, 1f),
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessVeryLow), label = "heartLevel")
    val wave = rememberInfiniteTransition(label = "heartWave")
    val phase by wave.animateFloat(0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "heartPhase")
    var pulse by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pulse) 1.12f else 1f,
        spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMedium), label = "heartScale")
    LaunchedEffect(pulse) { if (pulse) { delay(120); pulse = false } }
    LaunchedEffect(progress >= 1f) { if (progress >= 1f) pulse = true }
    Canvas(
        modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }
            .pointerInput(Unit) { detectTapGestures { pulse = true } }
            .semantics { contentDescription = "${(progress.coerceIn(0f, 1f) * 100).toInt()} percent" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val heart = Path().apply {
            moveTo(w / 2f, h * 0.94f)
            cubicTo(w * -0.12f, h * 0.55f, w * 0.04f, h * 0.02f, w / 2f, h * 0.28f)
            cubicTo(w * 0.96f, h * 0.02f, w * 1.12f, h * 0.55f, w / 2f, h * 0.94f)
            close()
        }
        clipPath(heart) {
            drawRect(color.copy(alpha = 0.16f))
            val surface = h * (1f - level)
            val amp = if (level in 0.02f..0.98f) h * 0.035f else 0f
            val liquid = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w) {
                    lineTo(x, surface + sin(x / w * 2f * PI.toFloat() * 1.3f + phase) * amp)
                    x += 3f
                }
                lineTo(w, h)
                close()
            }
            drawPath(liquid, Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color), startY = surface, endY = h))
        }
        drawPath(heart, color, style = Stroke(width = 2.dp.toPx()))
    }
}

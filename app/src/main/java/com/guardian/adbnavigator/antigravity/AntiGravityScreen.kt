// ============================================================
// antigravity/AntiGravityScreen.kt
// ============================================================
package com.guardian.adbnavigator.antigravity

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.pow
import kotlin.math.sqrt

// ── Color palette ─────────────────────────────────────────────
private val PadBackground = Color(0xFF1A1A2E)
private val Cyan = Color(0xFF00E5FF)
private val CyanDim = Color(0xFF00E5FF).copy(alpha = 0.06f)
private val CyanGlow = Color(0xFF00E5FF).copy(alpha = 0.15f)
private val SurfaceDark = Color(0xFF121212)
private val CardDark = Color(0xFF1E1E1E)
private val TextWhite = Color(0xFFE0E0E0)
private val ErrorRed = Color(0xFFFF5252)

@Composable
fun AntiGravityScreen(vm: AntiGravityViewModel) {
    val state by vm.state.collectAsState()
    val density = LocalDensity.current.density

    // Ripple animation state
    var rippleCenter by remember { mutableStateOf(Offset.Zero) }
    var rippleTrigger by remember { mutableIntStateOf(0) }

    // Gesture label visibility
    var showLabel by remember { mutableStateOf(true) }
    val lastGesture = state.lastGesture

    LaunchedEffect(lastGesture) {
        showLabel = true
        delay(1500L)
        showLabel = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
    ) {
        // ── Top bar ───────────────────────────────────────────
        TopBar(state)

        // ── Error banner ──────────────────────────────────────
        AnimatedVisibility(
            visible = state.errorMessage != null,
            enter = slideInVertically() + fadeIn(),
            exit = slideOutVertically() + fadeOut()
        ) {
            state.errorMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ErrorRed.copy(alpha = 0.15f))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "⚠ $msg",
                        color = ErrorRed,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // ── Gesture Pad Surface ───────────────────────────────
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(PadBackground)
                .alpha(state.config.padOpacity)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val downTime = System.currentTimeMillis()
                        val downPos = down.position
                        val viewW = size.width.toFloat()
                        val viewH = size.height.toFloat()
                        val downEdge = vm.engine.detectEdgeZone(
                            downPos.x, downPos.y, viewW, viewH
                        )

                        var latestPos = downPos
                        var totalMovement = 0f
                        var pointerCount = 1

                        // Track continuing drag for continuous scroll
                        var lastDragTime = downTime

                        // Track pointer events until all fingers lift
                        do {
                            val event = awaitPointerEvent()
                            val currentCount = event.changes.size
                            pointerCount = maxOf(pointerCount, currentCount)

                            val lastChange = event.changes.lastOrNull() ?: break
                            val delta = lastChange.position - latestPos
                            totalMovement += sqrt(
                                delta.x.toDouble().pow(2) + delta.y.toDouble().pow(2)
                            ).toFloat()
                            latestPos = lastChange.position

                            // Consume all changes to prevent conflicts
                            event.changes.forEach { it.consume() }

                            // Continuous scroll while single-finger dragging
                            if (pointerCount == 1 && downEdge == EdgeZone.NONE) {
                                val now = System.currentTimeMillis()
                                val dragDx = latestPos.x - downPos.x
                                val dragDy = latestPos.y - downPos.y
                                val elapsed = now - downTime
                                val dragTapMax = vm.engine.dpToPx(state.config.tapMaxMovementDp)

                                if (totalMovement > dragTapMax && elapsed > state.config.tapMaxDurationMs) {
                                    val dir = vm.engine.detectDirection(dragDx, dragDy)
                                    if (dir != SwipeDirection.NONE) {
                                        val velocityDpPerSec = if (elapsed > 0) {
                                            (totalMovement / density) / (elapsed / 1000f)
                                        } else 0f
                                        val speed = vm.engine.classifyVelocity(velocityDpPerSec)
                                        vm.onDragScroll(dir, speed)
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        val duration = System.currentTimeMillis() - downTime
                        val dx = latestPos.x - downPos.x
                        val dy = latestPos.y - downPos.y

                        // Update ripple position
                        rippleCenter = downPos
                        rippleTrigger++

                        // Dispatch based on pointer count + gesture class
                        when (pointerCount) {
                            1 -> {
                                if (downEdge != EdgeZone.NONE) {
                                    // Edge swipe always takes priority
                                    vm.onEdgeSwipe(downEdge)
                                } else {
                                    handleSinglePointer(dx, dy, totalMovement, duration, vm)
                                }
                            }
                            2 -> handleTwoPointer(dx, dy, totalMovement, duration, vm)
                            3 -> vm.onThreeFingerTap()
                        }
                    }
                }
        ) {
            // ── Dot grid texture ──────────────────────────────
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawDotGrid()
            }

            // ── Edge zone glow indicators ─────────────────────
            EdgeZoneOverlay(vm.engine, density)

            // ── Ripple effect ─────────────────────────────────
            if (state.config.showRippleOnGesture) {
                RippleEffect(center = rippleCenter, trigger = rippleTrigger)
            }

            // ── Centre hint ───────────────────────────────────
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .alpha(0.25f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("⊕", fontSize = 32.sp, color = Cyan)
                Text("Touch anywhere", fontSize = 12.sp, color = Cyan)
            }

            // ── Gesture label overlay at bottom ───────────────
            if (state.config.showGestureLabel) {
                 androidx.compose.animation.AnimatedVisibility(
                        visible = showLabel,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = fadeOut(animationSpec = tween(500)),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                 ) {
                        GestureLabel(icon = state.lastGestureIcon, text = state.lastGesture)
                 }
            }
        }

        // ── Quick keys row ────────────────────────────────────
        QuickKeysRow(vm)
    }
}

// ── Single pointer gesture handler ────────────────────────────
private fun handleSinglePointer(
    dx: Float, dy: Float,
    totalMovement: Float,
    duration: Long,
    vm: AntiGravityViewModel
) {
    val gestureClass = vm.engine.classifyGesture(totalMovement, duration)
    when (gestureClass) {
        GestureClass.TAP -> vm.onSingleTap()
        GestureClass.LONG_PRESS -> vm.onLongPress()
        GestureClass.DRAG -> {
            val direction = vm.engine.detectDirection(dx, dy)
            if (direction != SwipeDirection.NONE) {
                val velocityDpPerSec = if (duration > 0) {
                    (totalMovement / vm.engine.dpToPx(1f)) / (duration / 1000f)
                } else 0f
                val speed = vm.engine.classifyVelocity(velocityDpPerSec)
                vm.onDragScroll(direction, speed)
            }
        }
    }
}

// ── Two pointer gesture handler ───────────────────────────────
private fun handleTwoPointer(
    dx: Float, dy: Float,
    totalMovement: Float,
    duration: Long,
    vm: AntiGravityViewModel
) {
    val tapMaxPx = vm.engine.dpToPx(vm.engine.config.tapMaxMovementDp)
    if (totalMovement <= tapMaxPx && duration <= vm.engine.config.twoFingerTapMaxMs) {
        // Two-finger tap
        vm.onTwoFingerTap()
    } else {
        // Two-finger swipe
        val direction = vm.engine.detectDirection(dx, dy)
        vm.onTwoFingerSwipe(direction)
    }
}

// ── Top Bar ───────────────────────────────────────────────────
@Composable
private fun TopBar(state: AntiGravityViewModel.State) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(CardDark)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "AntiGravity",
            color = Cyan,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.weight(1f))

        // Connection indicator
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(
                    if (state.isConnected) Color(0xFF4CAF50) else ErrorRed
                )
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (state.isConnected) "LIVE" else "OFFLINE",
            color = if (state.isConnected) Color(0xFF4CAF50) else ErrorRed,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ── Gesture Label ─────────────────────────────────────────────
@Composable
private fun GestureLabel(icon: String, text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth(0.85f)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Cyan.copy(alpha = 0.15f),
                        Color(0xFF6200EA).copy(alpha = 0.15f)
                    )
                )
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$icon  $text",
            color = TextWhite,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

// ── Dot Grid Drawing ──────────────────────────────────────────
private fun DrawScope.drawDotGrid() {
    val spacing = 32.dp.toPx()
    val dotRadius = 1.5f
    val dotColor = CyanDim

    var x = spacing
    while (x < size.width) {
        var y = spacing
        while (y < size.height) {
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(x, y)
            )
            y += spacing
        }
        x += spacing
    }
}

// ── Edge Zone Overlay ─────────────────────────────────────────
@Composable
private fun EdgeZoneOverlay(engine: GesturePadEngine, density: Float) {
    val leftEdgePx = engine.dpToPx(engine.config.edgeSwipeZoneLeftDp)
    val bottomEdgePx = engine.dpToPx(engine.config.edgeSwipeZoneBottomDp)

    Canvas(modifier = Modifier.fillMaxSize()) {
        // Left edge glow
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(CyanGlow, Color.Transparent),
                startX = 0f,
                endX = leftEdgePx
            ),
            size = androidx.compose.ui.geometry.Size(leftEdgePx, size.height)
        )

        // Bottom edge glow
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, CyanGlow),
                startY = size.height - bottomEdgePx,
                endY = size.height
            ),
            topLeft = Offset(0f, size.height - bottomEdgePx),
            size = androidx.compose.ui.geometry.Size(size.width, bottomEdgePx)
        )
    }
}

// ── Ripple Effect ─────────────────────────────────────────────
@Composable
private fun RippleEffect(center: Offset, trigger: Int) {
    if (trigger == 0) return

    val animatedRadius = remember { Animatable(0f) }
    val animatedAlpha = remember { Animatable(0.4f) }

    LaunchedEffect(trigger) {
        animatedRadius.snapTo(0f)
        animatedAlpha.snapTo(0.4f)
        kotlinx.coroutines.coroutineScope {
            launch {
                animatedRadius.animateTo(
                    targetValue = 120f,
                    animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)
                )
            }
            launch {
                animatedAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            color = Cyan.copy(alpha = animatedAlpha.value),
            radius = animatedRadius.value,
            center = center
        )
    }
}

// ── Quick Keys Row ────────────────────────────────────────────
@Composable
private fun QuickKeysRow(vm: AntiGravityViewModel) {
    val scrollState = androidx.compose.foundation.rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardDark)
            .horizontalScroll(scrollState)
            .padding(vertical = 6.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuickKey(icon = Icons.Default.ArrowBack, label = "Back") { vm.onBackKey() }
        QuickKey(icon = Icons.Default.Home, label = "Home") { vm.onHomeKey() }
        QuickKey(icon = Icons.Default.Lock, label = "Unlock") { vm.onUnlockKey() }
        QuickKey(icon = Icons.Default.ViewCarousel, label = "Recents") { vm.onRecentsKey() }
        QuickKey(icon = Icons.Default.VolumeUp, label = "Vol+") { vm.onVolumeUp() }
        QuickKey(icon = Icons.Default.VolumeDown, label = "Vol−") { vm.onVolumeDown() }
        QuickKey(icon = Icons.Default.PowerSettingsNew, label = "Power") { vm.onPowerKey() }
        QuickKey(icon = Icons.Default.Screenshot, label = "Snap") { vm.onScreenshot() }
    }
}

@Composable
private fun QuickKey(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Cyan,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = TextWhite.copy(alpha = 0.7f),
            fontSize = 10.sp
        )
    }
}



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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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

import androidx.lifecycle.viewmodel.compose.viewModel
import com.guardian.adbnavigator.voice.VoiceCommandEngine

@Composable
fun AntiGravityScreen(vm: AntiGravityViewModel, voiceEngine: VoiceCommandEngine = viewModel()) {
    val missionLog by voiceEngine.log.collectAsState()
    var showDrawer by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080808)) // Deep Carbon
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Top Bar ───────────────────────────────────────────
            StitchHeader(vm.state.collectAsState().value) { showDrawer = !showDrawer }

            // ── Master Pad Area ───────────────────────────────────
            Box(modifier = Modifier.weight(1f)) {
                AntiGravityPadArea(vm)
            }
        }

        // ── Tactical Drawer (Telemetry) ───────────────────────
        AnimatedVisibility(
            visible = showDrawer,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            TacticalTelemetryDrawer(missionLog) { showDrawer = false }
        }
    }
}

@Composable
private fun StitchHeader(state: AntiGravityViewModel.State, onToggleDrawer: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "ANTIGRAVITY",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (state.isConnected) Color(0xFF00E676) else Color(0xFFFF1744))
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.isConnected) "SYSTEMS_NOMINAL" else "LINK_SEVERED",
                    color = if (state.isConnected) Color(0xFF00E676) else Color(0xFFFF1744),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
            }
        }
        Spacer(Modifier.weight(1f))
        
        Surface(
            onClick = onToggleDrawer,
            color = Color.White.copy(alpha = 0.05f),
            shape = CircleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Icon(
                Icons.Default.Terminal,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.padding(10.dp).size(20.dp)
            )
        }
    }
}

@Composable
private fun TacticalTelemetryDrawer(log: List<String>, onClose: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.6f),
        color = Color(0xFF0D0D0D),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "TACTICAL_TELEMETRY",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, null, tint = Color.Gray)
                }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val recentLog = log.takeLast(50)
                items(recentLog.size) { index ->
                    val entry = recentLog[index]
                    Text(
                        text = "» $entry",
                        color = if (entry.contains("Error")) Color(0xFFFF1744) else Color(0xFF00E676),
                        fontSize = 11.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun AntiGravityPadArea(vm: AntiGravityViewModel, modifier: Modifier = Modifier) {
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
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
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
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "⚠ $msg",
                        color = MaterialTheme.colorScheme.error,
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
                .padding(20.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White.copy(alpha = 0.03f))
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(32.dp))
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
                            event.changes.forEach { change -> change.consume() }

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
                        } while (event.changes.any { ch -> ch.pressed })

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
                Text("⊕", fontSize = 32.sp, color = Color.White.copy(alpha = 0.1f))
                Text("SYNA_TOUCH_SURFACE", fontSize = 10.sp, color = Color.White.copy(alpha = 0.1f), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            }

            // ── Gesture label overlay at bottom ───────────────
            if (state.config.showGestureLabel) {
                 androidx.compose.animation.AnimatedVisibility(
                        visible = showLabel,
                        enter = slideInVertically(initialOffsetY = { height -> height }) + fadeIn(),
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
            .height(56.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "AntiGravity",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.weight(1f))

        // Connection indicator
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(
                    if (state.isConnected) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error
                )
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (state.isConnected) "LIVE" else "OFFLINE",
            color = if (state.isConnected) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

// ── Gesture Label ─────────────────────────────────────────────
@Composable
private fun GestureLabel(icon: String, text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .clip(MaterialTheme.shapes.medium)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                    )
                )
            )
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$icon  $text",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
    }
}

// ── Dot Grid Drawing ──────────────────────────────────────────
private fun DrawScope.drawDotGrid() {
    val spacing = 32.dp.toPx()
    val dotRadius = 1.2f
    val dotColor = Color.Gray.copy(alpha = 0.2f)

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
    val color = MaterialTheme.colorScheme.primary

    Canvas(modifier = Modifier.fillMaxSize()) {
        // Left edge glow
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(color.copy(alpha = 0.1f), Color.Transparent),
                startX = 0f,
                endX = leftEdgePx
            ),
            size = androidx.compose.ui.geometry.Size(leftEdgePx, size.height)
        )

        // Bottom edge glow
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, color.copy(alpha = 0.1f)),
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

    val rippleColor = Color(0xFF00E676)
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            color = rippleColor.copy(alpha = animatedAlpha.value),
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
            .padding(bottom = 20.dp, start = 20.dp, end = 20.dp)
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        QuickKey(icon = Icons.Default.ArrowBack, label = "BACK") { vm.onBackKey() }
        QuickKey(icon = Icons.Default.Home, label = "HOME") { vm.onHomeKey() }
        QuickKey(icon = Icons.Default.LockOpen, label = "OPEN") { vm.onUnlockKey() }
        QuickKey(icon = Icons.Default.Apps, label = "APPS") { vm.onRecentsKey() }
        QuickKey(icon = Icons.Default.VolumeUp, label = "VOL+") { vm.onVolumeUp() }
        QuickKey(icon = Icons.Default.VolumeDown, label = "VOL-") { vm.onVolumeDown() }
        QuickKey(icon = Icons.Default.PowerSettingsNew, label = "POWR") { vm.onPowerKey() }
        QuickKey(icon = Icons.Default.Screenshot, label = "SNAP") { vm.onScreenshot() }
    }
}

@Composable
private fun QuickKey(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
        modifier = Modifier.width(64.dp).height(64.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
        }
    }
}



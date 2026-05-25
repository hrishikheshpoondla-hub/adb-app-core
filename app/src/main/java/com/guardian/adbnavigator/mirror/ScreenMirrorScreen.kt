// ============================================================
// mirror/ScreenMirrorScreen.kt (The "All-Out" Hacker View)
// ============================================================
package com.guardian.adbnavigator.mirror

import android.util.Log
import androidx.compose.foundation.*
import com.guardian.adbnavigator.core.MissionCommandBridge
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.view.SurfaceView
import android.view.SurfaceHolder
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect

@Composable
fun ScreenMirrorScreen(viewModel: ScreenMirrorViewModel, onExit: () -> Unit = {}) {
    val isMirroring by viewModel.isMirroring.collectAsState()
    val isHudVisible by viewModel.isHudVisible.collectAsState()
    val missionStatus by viewModel.missionStatus.collectAsState()
    val screenshotPath by viewModel.screenshotPath.collectAsState()
    val batteryLevel by viewModel.batteryLevel.collectAsState()
    
    // THE HACK: High-speed coordinate mapping bridge
    var viewWidth by remember { mutableStateOf(1) }
    var viewHeight by remember { mutableStateOf(1) }
    val scaleX = viewModel.deviceWidth.toFloat() / viewWidth
    val scaleY = viewModel.deviceHeight.toFloat() / viewHeight

    // Swipe Gesture Management Pulse
    var dragStartX by remember { mutableStateOf(0f) }
    var dragStartY by remember { mutableStateOf(0f) }
    var dragCurrentX by remember { mutableStateOf(0f) }
    var dragCurrentY by remember { mutableStateOf(0f) }
    
    var showRotationMenu by remember { mutableStateOf(false) }

    val statusColor = if (missionStatus == MissionCommandBridge.Command.STATUS_HEALING) MaterialTheme.colorScheme.tertiary 
                     else if (isMirroring) MaterialTheme.colorScheme.primary 
                     else MaterialTheme.colorScheme.error

    val infiniteTransition = rememberInfiniteTransition(label = "hudPulse")
    val hudPulse by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val error by viewModel.error.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(
                message = it,
                duration = SnackbarDuration.Long,
                withDismissAction = true
            )
            viewModel.clearError()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ── LAYER 0: THE PORTAL (Video Surface + Interaction Nexus) ─────
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                viewModel.surface = holder.surface
                            }
                            override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, height: Int) {}
                            override fun surfaceDestroyed(h: SurfaceHolder) {
                                viewModel.surface = null
                                if (viewModel.isMirroring.value) viewModel.stopMirroring()
                            }
                        })
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // ── TACTICAL INTERACTION NEXUS (Transparent Gesture Layer) ──
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        viewWidth = size.width.coerceAtLeast(1)
                        viewHeight = size.height.coerceAtLeast(1)
                    }
                    .pointerInput(viewWidth, viewHeight) {
                        detectTapGestures { offset ->
                            val tx = (offset.x * scaleX).toInt()
                            val ty = (offset.y * scaleY).toInt()
                            viewModel.injectTap(tx, ty)
                        }
                    }
                    .pointerInput(viewWidth, viewHeight) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                dragStartX = offset.x; dragStartY = offset.y
                                dragCurrentX = offset.x; dragCurrentY = offset.y
                            },
                            onDragEnd = {
                                val x1 = (dragStartX * scaleX).toInt()
                                val y1 = (dragStartY * scaleY).toInt()
                                val x2 = (dragCurrentX * scaleX).toInt()
                                val y2 = (dragCurrentY * scaleY).toInt()
                                if (Math.abs(x1 - x2) > 20 || Math.abs(y1 - y2) > 20) {
                                    viewModel.injectSwipe(x1, y1, x2, y2)
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                dragCurrentX = change.position.x
                                dragCurrentY = change.position.y
                            }
                        )
                    }
            )
        }

        // ── LAYER 1: TACTICAL HUD ────────────────────────
        if (isHudVisible) {
            // Static Scanlines
            Canvas(modifier = Modifier.fillMaxSize().alpha(0.1f)) {
                val lineGap = 4.dp.toPx()
                for (y in 0 until (size.height / lineGap).toInt()) {
                    drawLine(
                        color = statusColor,
                        start = androidx.compose.ui.geometry.Offset(0f, y * lineGap),
                        end = androidx.compose.ui.geometry.Offset(size.width, y * lineGap),
                        strokeWidth = 0.5.dp.toPx()
                    )
                }
            }

            // ── TOP HUD BAR (NON-OVERLAPPING) ────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 42.dp, start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Status Panel
                GhostPanel(modifier = Modifier.weight(1f, fill = false)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(statusColor.copy(alpha = hudPulse), CircleShape)
                                .border(1.dp, statusColor, CircleShape)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (missionStatus == MissionCommandBridge.Command.STATUS_HEALING) "NITRO KERNEL" else "TELEMETRY",
                            color = statusColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // Battery Indicator
                if (batteryLevel != null) {
                    val battColor = if (batteryLevel!! > 20) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                        Icon(
                            imageVector = Icons.Default.BatteryFull,
                            contentDescription = "Battery",
                            tint = battColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "$batteryLevel%",
                            color = battColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Action Group
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSmallIcon(Icons.AutoMirrored.Filled.ExitToApp) { onExit() } 
                    HudSmallIcon(Icons.Default.PowerSettingsNew) { viewModel.togglePower() }
                    HudSmallIcon(Icons.Default.VisibilityOff) { viewModel.toggleHud() }
                    HudSmallIcon(Icons.Default.DocumentScanner) { viewModel.captureLayout() }
                }
            }

            // ── BOTTOM HUD STACK (CONSOLIDATED) ──────────────
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                // Tactical Navigation Keys (Home/Back/Rec)
                GhostPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HackerKey(text = "HOME", modifier = Modifier.weight(1f)) { viewModel.injectKey("3") }
                        HackerKey(text = "BACK", modifier = Modifier.weight(1f)) { viewModel.injectKey("4") }
                        HackerKey(text = "RECNT", modifier = Modifier.weight(1f)) { viewModel.injectKey("187") }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Main Connection Trigger
                Surface(
                    onClick = { if (isMirroring) viewModel.stopMirroring() else viewModel.startMirroring() },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    color = if (isMirroring) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            if (isMirroring) Icons.Default.PowerSettingsNew else Icons.Default.Bolt,
                            contentDescription = null,
                            tint = if (isMirroring) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            if (isMirroring) "TERMINATE NEURAL LINK" else "ENGAGE TACTICAL PORTAL",
                            color = if (isMirroring) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        )
                    }
                }
            }
        }

        // ── LAYER 2: EMULATOR CONTROL SIDEBAR ────────────
        if (isHudVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(24.dp))
                    .padding(8.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmulatorControlIcon(Icons.Default.PowerSettingsNew) { viewModel.togglePower() }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.width(20.dp))
                    EmulatorControlIcon(Icons.AutoMirrored.Filled.VolumeUp) { viewModel.volumeUp() }
                    EmulatorControlIcon(Icons.AutoMirrored.Filled.VolumeDown) { viewModel.volumeDown() }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.width(20.dp))
                    Box {
                        EmulatorControlIcon(Icons.AutoMirrored.Filled.RotateRight) { showRotationMenu = true }
                        DropdownMenu(
                            expanded = showRotationMenu,
                            onDismissRequest = { showRotationMenu = false },
                            modifier = Modifier.background(Color(0xFF1A1A1A))
                        ) {
                            DropdownMenuItem(
                                text = { Text("Portrait", color = Color.White) },
                                onClick = { viewModel.rotate(0); showRotationMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Landscape (Left)", color = Color.White) },
                                onClick = { viewModel.rotate(1); showRotationMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Reverse Portrait", color = Color.White) },
                                onClick = { viewModel.rotate(2); showRotationMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Landscape (Right)", color = Color.White) },
                                onClick = { viewModel.rotate(3); showRotationMenu = false }
                            )
                        }
                    }
                    EmulatorControlIcon(Icons.Default.CameraAlt) { viewModel.takeScreenshot() }
                    EmulatorControlIcon(Icons.Default.Search) { viewModel.captureLayout() }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.width(20.dp))
                    EmulatorControlIcon(Icons.Default.Close) { onExit() }
                }
            }
        }

        // ── LAYER 3: TACTICAL STATUS OVERLAY ─────────────────────
        if (missionStatus != MissionCommandBridge.Command.STATUS_NORMAL) {
            val bgColor = if (missionStatus == MissionCommandBridge.Command.STATUS_HEALING) {
                Color(0xFFEBC13D).copy(alpha = 0.8f) // Amber/Yellow
            } else {
                Color(0xFFD32F2F).copy(alpha = 0.8f) // Red
            }

            val statusText = if (missionStatus == MissionCommandBridge.Command.STATUS_HEALING) {
                "RECOVERY IN PROGRESS..."
            } else {
                "MAX RECOVERY DEPTH EXCEEDED - INTERVENTION REQUIRED"
            }

            val icon = if (missionStatus == MissionCommandBridge.Command.STATUS_HEALING) {
                Icons.Default.Autorenew
            } else {
                Icons.Default.Error
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor.copy(alpha = 0.2f)) // Subtle full-screen tint
                    .padding(horizontal = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                GhostPanel(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = bgColor,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = statusText,
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp,
                            fontSize = 14.sp
                        )
                        if (missionStatus == MissionCommandBridge.Command.STATUS_HEALING) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "AI IS SELF-CORRECTING MISSION TACTICS",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        } else {
            // Minimized Floating Re-entry button when in Stealth Mode
            IconButton(
                onClick = { viewModel.toggleHud() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(40.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.3f))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape)
            ) {
                Icon(Icons.Default.Visibility, contentDescription = "Show HUD", tint = Color.Gray, modifier = Modifier.size(20.dp))
            }
        }

        // Offline Fallback
        if (!isMirroring) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "PORTAL OFFLINE",
                    color = Color(0xFF00FF7F).copy(alpha = 0.5f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 100.dp)
        )

        // ── LAYER 4: SCREENSHOT PREVIEW ─────────────────────────
        if (screenshotPath != null) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { viewModel.clearScreenshot() }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                ) {
                    coil.compose.AsyncImage(
                        model = java.io.File(screenshotPath!!),
                        contentDescription = "Screenshot Preview",
                        modifier = Modifier.fillMaxWidth().aspectRatio(viewModel.deviceWidth.toFloat() / viewModel.deviceHeight.toFloat()),
                        contentScale = ContentScale.Fit
                    )
                    
                    IconButton(
                        onClick = { viewModel.clearScreenshot() },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GhostPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.clip(MaterialTheme.shapes.medium),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        content = content
    )
}

@Composable
fun HudSmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(38.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HackerKey(text: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(42.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun EmulatorControlIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.05f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.size(24.dp)
        )
    }
}

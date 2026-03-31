// ============================================================
// mirror/ScreenMirrorScreen.kt
// ============================================================
package com.guardian.adbnavigator.mirror

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun ScreenMirrorScreen(vm: ScreenMirrorViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var viewSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }
    var dragStart by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
    ) {
        // ── H.264 SurfaceView ──────────────────────────────────
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { viewSize = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            vm.forwardTap(offset.x, offset.y, viewSize.width, viewSize.height)
                        },
                        onLongPress = { offset ->
                            vm.forwardLongPress(offset.x, offset.y, viewSize.width, viewSize.height)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragStart = it },
                        onDrag = { change, _ ->
                            val end = change.position
                            vm.forwardSwipe(dragStart.x, dragStart.y, end.x, end.y, viewSize.width, viewSize.height)
                            dragStart = end
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // SurfaceView is required for hardware H.264 decoding
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(h: SurfaceHolder) {
                                vm.setSurface(h.surface)
                                vm.startStream()
                            }
                            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hi: Int) {}
                            override fun surfaceDestroyed(h: SurfaceHolder) {
                                vm.stopStream()
                                vm.setSurface(null)
                            }
                        })
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Overlay: loading / error
            if (!state.isStreaming) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFF00E5FF))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = state.error ?: "Connecting H.264 stream…",
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                }
            }

            // FPS badge
            if (state.isStreaming) {
                Text(
                    text = "H.264 Live",
                    color = Color(0xFF00FF88),
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        // ── Navigation Bar ────────────────────────────────────
        val scrollState = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E1E1E))
                .horizontalScroll(scrollState)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavBtn(Icons.Default.ArrowBack, "Back") { vm.sendKeyEvent(4) }
            NavBtn(Icons.Default.Home, "Home") { vm.sendKeyEvent(3) }
            NavBtn(Icons.Default.Lock, "Unlock") { vm.unlock() }
            NavBtn(Icons.Default.ViewCarousel, "Recents") { vm.sendKeyEvent(187) }
            NavBtn(Icons.Default.PowerSettingsNew, "Power") { vm.sendKeyEvent(26) }
            NavBtn(Icons.Default.VolumeUp, "Vol+") { vm.sendKeyEvent(24) }
            NavBtn(Icons.Default.VolumeDown, "Vol-") { vm.sendKeyEvent(25) }
        }
    }
}

@Composable
private fun NavBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = Color(0xFFCCCCCC), modifier = Modifier.size(22.dp))
            Text(label, color = Color.Gray, fontSize = 9.sp)
        }
    }
}

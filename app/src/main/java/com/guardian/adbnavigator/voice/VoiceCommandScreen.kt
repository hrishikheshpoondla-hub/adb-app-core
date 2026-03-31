// ============================================================
// voice/VoiceCommandScreen.kt
// ============================================================
package com.guardian.adbnavigator.voice

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

@Composable
fun VoiceCommandScreen(engine: VoiceCommandEngine = viewModel()) {
    val state by engine.voiceState.collectAsState()
    val log by engine.log.collectAsState()
    val isContinuous by engine.isContinuous.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Auto-scroll the log when new entries appear
    LaunchedEffect(log.size) {
        if (log.isNotEmpty()) {
            listState.animateScrollToItem(log.size - 1)
        }
    }

    // Mic Button Animation
    val infiniteTransition = rememberInfiniteTransition()
    val pulsateScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (state is VoiceCommandEngine.VoiceState.Listening) 1.2f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ── Top Header ───────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "AI Navigator",
                    color = Color(0xFF00E5FF),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Neural Intent Engine Active",
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }
            
            // Continuous Mode Toggle
            Column(horizontalAlignment = Alignment.End) {
                Text("Continuous", color = Color.Gray, fontSize = 10.sp)
                Switch(
                    checked = isContinuous,
                    onCheckedChange = { engine.setContinuous(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF00E5FF),
                        checkedTrackColor = Color(0xFF00E5FF).copy(alpha = 0.3f)
                    )
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── Central Mic Area ─────────────────────────────────
        Box(
            modifier = Modifier
                .size(180.dp)
                .scale(pulsateScale),
            contentAlignment = Alignment.Center
        ) {
            // Ripple Background
            if (state is VoiceCommandEngine.VoiceState.Listening) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF00E5FF).copy(alpha = 0.15f))
                )
            }

            LargeFloatingActionButton(
                onClick = {
                    if (state is VoiceCommandEngine.VoiceState.Listening) {
                        engine.stopListening()
                    } else {
                        engine.startListening()
                    }
                },
                shape = CircleShape,
                containerColor = if (state is VoiceCommandEngine.VoiceState.Listening) Color.Red else Color(0xFF1E1E1E),
                contentColor = Color.White,
                modifier = Modifier.size(80.dp)
            ) {
                Icon(
                    imageVector = if (state is VoiceCommandEngine.VoiceState.Listening) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Voice Input",
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ── Listening Feedback ───────────────────────────────
        val statusText = when (state) {
            is VoiceCommandEngine.VoiceState.Listening -> "Listening..."
            is VoiceCommandEngine.VoiceState.Heard -> "Resolving Intent..."
            is VoiceCommandEngine.VoiceState.Speaking -> (state as VoiceCommandEngine.VoiceState.Speaking).text
            is VoiceCommandEngine.VoiceState.Error -> "Error: ${(state as VoiceCommandEngine.VoiceState.Error).msg}"
            else -> if (isContinuous) "Standby..." else "Tap to speak"
        }

        Text(
            text = statusText,
            color = if (state is VoiceCommandEngine.VoiceState.Error) Color.Red else Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 24.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )

        Spacer(Modifier.height(24.dp))

        // ── Command Log ──────────────────────────────────────
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("NEURAL LOG", color = Color(0xFF00E5FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Divider(modifier = Modifier.padding(vertical = 8.dp), color = Color.DarkGray)
                
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(log) { entry ->
                        Text(
                            text = entry,
                            color = when {
                                entry.startsWith("You:") -> Color.White
                                entry.startsWith("Assistant:") -> Color(0xFF00E5FF)
                                else -> Color.Gray
                            },
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 4.dp),
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Quick Command Tips ───────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CommandTip("Unlock Target")
            CommandTip("Power Level")
            CommandTip("Take Snapshot")
        }
    }

    // Lifecycle: Initialize Engine
    LaunchedEffect(Unit) {
        engine.init()
    }
}

@Composable
private fun CommandTip(text: String) {
    Surface(
        color = Color(0xFF2A2A2A),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.alpha(0.6f)
    ) {
        Text(
            text = text,
            color = Color.Gray,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

package com.guardian.adbnavigator.voice

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

/**
 * VOICE COMMAND SCREEN — Premium Neural Assistant UI
 * Visual Identity: Tactical, Glassmorphic, Alive.
 */
@Composable
fun VoiceCommandScreen(engine: VoiceCommandEngine = viewModel()) {
    val state by engine.voiceState.collectAsState()
    val log by engine.log.collectAsState()
    val isContinuous by engine.isContinuous.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current

    // Auto-scroll logic
    LaunchedEffect(log.size) {
        if (log.isNotEmpty()) listState.animateScrollToItem(log.size - 1)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080808))
    ) {
        // 1. Dynamic Background Gradient
        DynamicNeuralBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── Header ───────────────────────────────────────
            HeaderSection(isContinuous) { engine.setContinuous(it) }

            Spacer(Modifier.height(40.dp))

            // ── Central Assistant Core ───────────────────────
            AssistantCore(state) {
                if (state is VoiceCommandEngine.VoiceState.Listening) engine.stopListening()
                else engine.startListening(context)
            }

            Spacer(Modifier.height(24.dp))

            // ── Status Readout ───────────────────────────────
            StatusReadout(state, isContinuous)

            Spacer(Modifier.height(32.dp))

            // ── Telemetry (Glassmorphism) ────────────────────
            TelemetryCard(log, listState)

            Spacer(Modifier.height(20.dp))

            // ── Tactical Shortcuts ───────────────────────────
            ShortcutRow()
        }
    }

    // Initialize Engine
    LaunchedEffect(Unit) {
        engine.init(context)
    }
}

@Composable
private fun DynamicNeuralBackground() {
    val infiniteTransition = rememberInfiniteTransition()
    val offset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(20000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Canvas(modifier = Modifier.fillMaxSize().alpha(0.4f)) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF1A237E), Color.Transparent),
                center = Offset(offset % size.width, (offset * 0.5f) % size.height),
                radius = 600.dp.toPx()
            ),
            radius = 600.dp.toPx()
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF311B92), Color.Transparent),
                center = Offset(size.width - (offset % size.width), size.height - (offset % size.height)),
                radius = 500.dp.toPx()
            ),
            radius = 500.dp.toPx()
        )
    }
}

@Composable
private fun HeaderSection(isAuto: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "NITRO AI",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF00E676)))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "NEURAL LINK ACTIVE",
                    color = Color(0xFF00E676),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }

        // Tactical Toggle
        Surface(
            color = if (isAuto) Color(0xFF00E676).copy(alpha = 0.1f) else Color.White.copy(alpha = 0.05f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, if (isAuto) Color(0xFF00E676).copy(alpha = 0.3f) else Color.White.copy(alpha = 0.1f)),
            modifier = Modifier.clickable { onToggle(!isAuto) }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (isAuto) Color(0xFF00E676) else Color.Gray
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isAuto) "AUTO-PILOT" else "MANUAL",
                    color = if (isAuto) Color(0xFF00E676) else Color.Gray,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AssistantCore(state: VoiceCommandEngine.VoiceState, onClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition()
    
    // Core Pulse
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    // Rotation for "Thinking" state
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    Box(
        modifier = Modifier
            .size(200.dp)
            .scale(if (state is VoiceCommandEngine.VoiceState.Listening) pulse else 1f),
        contentAlignment = Alignment.Center
    ) {
        // Outer Glow
        Box(
            modifier = Modifier
                .size(160.dp)
                .blur(40.dp)
                .clip(CircleShape)
                .background(
                    when (state) {
                        is VoiceCommandEngine.VoiceState.Listening -> Color(0xFF00E676).copy(alpha = 0.4f)
                        is VoiceCommandEngine.VoiceState.Mission -> Color(0xFF2979FF).copy(alpha = 0.4f)
                        is VoiceCommandEngine.VoiceState.Speaking -> Color(0xFFD500F9).copy(alpha = 0.4f)
                        is VoiceCommandEngine.VoiceState.Error -> Color(0xFFFF1744).copy(alpha = 0.4f)
                        else -> Color(0xFF2979FF).copy(alpha = 0.1f)
                    }
                )
        )

        // The Core Ring
        Canvas(modifier = Modifier.size(140.dp)) {
            val strokeWidth = 2.dp.toPx()
            drawCircle(
                color = Color.White.copy(alpha = 0.1f),
                style = Stroke(width = strokeWidth)
            )
            
            if (state is VoiceCommandEngine.VoiceState.Mission || state is VoiceCommandEngine.VoiceState.Heard) {
                drawArc(
                    color = Color(0xFF2979FF),
                    startAngle = rotation,
                    sweepAngle = 90f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth * 2f, cap = StrokeCap.Round)
                )
            }
        }

        // Inner Button
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(100.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when (state) {
                        is VoiceCommandEngine.VoiceState.Listening -> Icons.Default.GraphicEq
                        is VoiceCommandEngine.VoiceState.Mission -> Icons.Default.DataUsage
                        is VoiceCommandEngine.VoiceState.Speaking -> Icons.Default.VolumeUp
                        else -> Icons.Default.Mic
                    },
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = when (state) {
                        is VoiceCommandEngine.VoiceState.Listening -> Color(0xFF00E676)
                        is VoiceCommandEngine.VoiceState.Mission -> Color(0xFF2979FF)
                        is VoiceCommandEngine.VoiceState.Speaking -> Color(0xFFD500F9)
                        else -> Color.White
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusReadout(state: VoiceCommandEngine.VoiceState, isAuto: Boolean) {
    val text = when (state) {
        is VoiceCommandEngine.VoiceState.Listening -> "MONITORING AUDIO NEXUS..."
        is VoiceCommandEngine.VoiceState.Heard -> "SYNAPTIC RESOLUTION IN PROGRESS..."
        is VoiceCommandEngine.VoiceState.Speaking -> "TRANSMITTING VOICE PULSE..."
        is VoiceCommandEngine.VoiceState.Error -> "SYSTEM MALFUNCTION: ${(state as VoiceCommandEngine.VoiceState.Error).msg.uppercase()}"
        is VoiceCommandEngine.VoiceState.Mission -> (state as VoiceCommandEngine.VoiceState.Mission).status.uppercase()
        else -> if (isAuto) "NITRO STANDBY // PASSIVE SCANNING" else "TAP CORE TO INITIALIZE LINK"
    }

    Text(
        text = text,
        color = when (state) {
            is VoiceCommandEngine.VoiceState.Error -> Color(0xFFFF1744)
            is VoiceCommandEngine.VoiceState.Listening -> Color(0xFF00E676)
            is VoiceCommandEngine.VoiceState.Speaking -> Color(0xFFD500F9)
            else -> Color.White.copy(alpha = 0.7f)
        },
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 40.dp),
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.sp
    )
}

@Composable
private fun ColumnScope.TelemetryCard(log: List<String>, listState: androidx.compose.foundation.lazy.LazyListState) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Terminal, null, modifier = Modifier.size(16.dp), tint = Color.Gray)
                Spacer(Modifier.width(8.dp))
                Text(
                    "NEURAL TELEMETRY LOG",
                    color = Color.Gray,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
            }
            
            Spacer(Modifier.height(16.dp))
            
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(log) { entry ->
                    val isUser = entry.startsWith("You:") || entry.startsWith("User:")
                    val isNim = entry.startsWith("NIM:") || entry.startsWith("Assistant:")
                    val isRalph = entry.startsWith("RALPH")
                    val isError = entry.startsWith("Error:") || entry.startsWith("System:")
                    
                    val color = when {
                        isUser -> Color.White
                        isNim -> Color(0xFFD500F9) // Purple
                        isRalph -> Color(0xFF00E676) // Green
                        isError -> Color(0xFFFF1744) // Red
                        else -> Color(0xFF2979FF) // Blue
                    }

                    Row {
                        Text(
                            text = if (isUser) "> " else "» ",
                            color = color,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Text(
                            text = entry.substringAfter(": ").trim(),
                            color = color.copy(alpha = if (isUser) 1f else 0.85f),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        listOf("SYS_STATUS", "UNLOCK_NODE", "SCREEN_CAP").forEach { tag ->
            Surface(
                modifier = Modifier.weight(1f),
                color = Color.White.copy(alpha = 0.03f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f))
            ) {
                Text(
                    text = tag,
                    color = Color.Gray,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp),
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

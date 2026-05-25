// ============================================================
// jailbreak/JailbreakScreen.kt (Hacker Dashboard Pulse)
// ============================================================
package com.guardian.adbnavigator.jailbreak

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun JailbreakScreen(viewModel: JailbreakViewModel) {
    val state by viewModel.state.collectAsState()
    var isOverdriveActive by remember { mutableStateOf(false) }
    
    // Kinetic Command Deck - Obsidian Base
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E0E))
            .padding(horizontal = 20.dp)
            .statusBarsPadding()
    ) {
        // ── TOP HUD (Diagnostic Data) ────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("KINETIC COMMAND DECK", color = Color(0xFF8EFF71), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("NODE_ID: ${if (state.isConnected) "ADB_V3_ACTIVE" else "OFFLINE"}", color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("FPS: 60", color = Color(0xFF8EFF71), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text("SIG: ${if (state.isConnected) "MAX" else "NULL"}", color = if (state.isConnected) Color(0xFF8EFF71) else Color(0xFFFF7168), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── MODULE 01: TACTICAL OVERDRIVE ────────────────
        CommandModule(title = "TACTICAL OVERDRIVE", status = if (isOverdriveActive) "OVERRIDE_INITIATED" else "STANDBY") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("KERNEL_PRIORITY: HIGH", color = Color.White, fontSize = 12.sp)
                    Text("PULSE_BRIDGE: ${if (state.isConnected) "LOCKED" else "SEARCHING"}", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp)
                }
                Switch(
                    checked = isOverdriveActive,
                    onCheckedChange = { isOverdriveActive = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF8EFF71),
                        checkedTrackColor = Color(0xFF8EFF71).copy(alpha = 0.3f),
                        uncheckedThumbColor = Color.Gray,
                        uncheckedTrackColor = Color.Transparent
                    )
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ── MODULE 02: SYSTEM HIJACK ────────────────────
        CommandModule(title = "SYSTEM HIJACK", status = if (state.isConnected) "READY" else "LINK_REQUIRED") {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { viewModel.elevateToDeviceOwner() },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = androidx.compose.ui.graphics.RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8EFF71)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Text("INITIATE HIJACK (ELEVATE)", color = Color.Black, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
                
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.fetchSystemApps() },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = androidx.compose.ui.graphics.RectangleShape,
                        border = BorderStroke(1.dp, Color(0xFF8EFF71).copy(alpha = 0.4f))
                    ) {
                        Text("SCAN_NODES", color = Color(0xFF8EFF71), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { viewModel.toggleTcpBridge(true) },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = androidx.compose.ui.graphics.RectangleShape,
                        border = BorderStroke(1.dp, Color(0xFF8EFF71).copy(alpha = 0.4f))
                    ) {
                        Text("SHADOW_BRIDGE", color = Color(0xFF8EFF71), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = { viewModel.autoPivot() },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = androidx.compose.ui.graphics.RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, Color(0xFF8EFF71).copy(alpha = 0.6f))
                ) {
                    Text("AUTO_PIVOT_FORCE", color = Color(0xFF8EFF71), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { viewModel.bruteForcePort() },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = androidx.compose.ui.graphics.RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, Color(0xFFFF7168).copy(alpha = 0.6f))
                ) {
                    Text("BRUTE_FORCE_GRID", color = Color(0xFFFF7168), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { viewModel.executePhantomHandshake() },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = androidx.compose.ui.graphics.RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, Color(0xFFEBC13D).copy(alpha = 0.6f))
                ) {
                    Text("PHANTOM_RSA_BYPASS", color = Color(0xFFEBC13D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // ── MODULE 03: ENTROPY BURNER (LOGS) ──────────────
        CommandModule(title = "ENTROPY BURNER", status = "MONITORING") {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Real data status
                LogEntry("[SYS]", state.statusMessage, if (state.isConnected) Color(0xFF8EFF71) else Color(0xFFFF7168))
                
                // Telemetry entries
                LogEntry("[INFO]", "ADB_TUNNEL_STABILIZED", Color(0xFF8EFF71))
                LogEntry("[WARN]", "FRAGMENTATION_PULSE_FAILED", Color(0xFFEBC13D))
                
                // Mapped list entries if any
                state.systemApps.take(10).forEach { app ->
                    LogEntry("[NODE]", app.packageName.take(30) + "...", Color.White.copy(alpha = 0.6f))
                }
                
                if (isOverdriveActive) {
                    LogEntry("[CRIT]", "DYNAMIC_OVERRIDE_ACTIVE", Color(0xFFFF7168))
                }
            }
        }
    }
}

@Composable
fun CommandModule(title: String, status: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = 0.1f)),
        color = Color(0xFF131313),
        shape = androidx.compose.ui.graphics.RectangleShape
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF201F1F))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text(status, color = if (status == "READY" || status == "MONITORING" || status == "OVERRIDE_INITIATED") Color(0xFF8EFF71) else Color(0xFFFF7168), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
fun LogEntry(tag: String, msg: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(tag, color = color, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(45.dp))
        Text(msg, color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, letterSpacing = 0.5.sp)
    }
}

// ============================================================
// settings/SettingsScreen.kt
// ============================================================
package com.guardian.adbnavigator.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsState()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text(
            text = "Nitro Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = Color(0xFF00E5FF),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Master Control & Security Hub",
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray
        )
        
        Spacer(Modifier.height(24.dp))

        // ── System Status Tiles ──────────────────────────────
        Row(modifier = Modifier.fillMaxWidth()) {
            StatusTile(
                modifier = Modifier.weight(1f),
                label = "Bridge",
                value = if (state.isConnected) "ACTIVE" else "OFFLINE",
                icon = Icons.Default.CloudSync,
                color = if (state.isConnected) Color(0xFF4CAF50) else Color(0xFFFF5252)
            )
            Spacer(Modifier.width(12.dp))
            StatusTile(
                modifier = Modifier.weight(1f),
                label = "App Cache",
                value = if (state.isRefreshingApps) "SYNCING" else "READY",
                icon = Icons.Default.Sync,
                color = if (state.isRefreshingApps) Color(0xFFFFC107) else Color(0xFF00E5FF)
            )
        }

        Spacer(Modifier.height(24.dp))

        // ── PIN Configuration ────────────────────────────────
        SectionHeader("Security Pulse (PIN)")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF1E1E1E),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFF2A2A2A))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    state.pin.forEachIndexed { index, digit ->
                        DigitCircle(digit)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { /* Open full calibration / Pin edit */ },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Modify Unlock Pulse", color = Color.Black)
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── Calibration Map ──────────────────────────────────
        SectionHeader("Neural Pointer Map (Calibration)")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF1E1E1E),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                state.coords.forEach { (digit, point) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Digit $digit", color = Color.White, fontSize = 14.sp)
                        Text("X:${point.x} Y:${point.y}", color = Color(0xFF00E5FF), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { viewModel.resetToDefaults() },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, Color.Gray),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Reset to Samsung Defaults", color = Color.Gray)
                }
            }
        }
        
        Spacer(Modifier.height(32.dp))
        
        // ── Action Row ──────────────────────────────────────
        Button(
            onClick = { viewModel.refreshStats() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F1F1F)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Refresh System Sync", color = Color.White)
        }
    }
}

@Composable
fun StatusTile(
    modifier: Modifier,
    label: String,
    value: String,
    icon: ImageVector,
    color: Color
) {
    Surface(
        modifier = modifier,
        color = Color(0xFF1E1E1E),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF2A2A2A))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, color = Color.Gray, fontSize = 12.sp)
            Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = Color.Gray,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
fun DigitCircle(digit: Int) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color(0xFF2A2A2A)),
        contentAlignment = Alignment.Center
    ) {
        Text(digit.toString(), color = Color.White, fontWeight = FontWeight.Bold)
    }
}

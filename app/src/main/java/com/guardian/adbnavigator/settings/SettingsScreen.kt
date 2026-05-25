// ============================================================
// settings/SettingsScreen.kt (PC-Less & Wireless Evolution)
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsState()
    
    var pairIp by remember { mutableStateOf("192.168.0.113") }
    var pairPort by remember { mutableStateOf("37777") }
    var pairCode by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text(
            text = "NITRO CONFIG",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Black
        )
        Text(
            text = "TARGET: SAMSUNG M55S (192.168.0.113)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Autonomous Security & Tactical Bridge",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        Spacer(Modifier.height(24.dp))

        // ── System Status Tiles ──────────────────────────────
        Row(modifier = Modifier.fillMaxWidth()) {
            StatusTile(
                modifier = Modifier.weight(1f),
                label = "BRIDGE",
                value = if (state.isConnected) "ACTIVE" else "OFFLINE",
                icon = Icons.Default.CloudSync,
                color = if (state.isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.width(12.dp))
            StatusTile(
                modifier = Modifier.weight(1f),
                label = "NEURAL SYNC",
                value = if (state.isRefreshingApps) "SYNCING" else "READY",
                icon = Icons.Default.Sync,
                color = if (state.isRefreshingApps) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(24.dp))

        // ── PC-Less Bridge (Wireless Pairing) ──────────────────
        SectionHeader("AUTONOMOUS BRIDGE (WIRELESS)")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
            shape = MaterialTheme.shapes.extraLarge,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("NEURAL PAIRING (OS 11+)", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(16.dp))
                
                Row(modifier = Modifier.fillMaxWidth()) {
                    TextField(
                        value = pairIp, onValueChange = { pairIp = it },
                        modifier = Modifier.weight(1.5f),
                        label = { Text("IP ADDRESS", style = MaterialTheme.typography.labelSmall) },
                        colors = TextFieldDefaults.colors(
                            unfocusedContainerColor = Color.Transparent, 
                            focusedContainerColor = Color.Transparent,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    TextField(
                        value = pairPort, onValueChange = { pairPort = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("PORT", style = MaterialTheme.typography.labelSmall) },
                        colors = TextFieldDefaults.colors(
                            unfocusedContainerColor = Color.Transparent, 
                            focusedContainerColor = Color.Transparent,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = pairCode, onValueChange = { pairCode = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("6-DIGIT PAIRING CODE", style = MaterialTheme.typography.labelSmall) },
                    colors = TextFieldDefaults.colors(
                        unfocusedContainerColor = Color.Transparent, 
                        focusedContainerColor = Color.Transparent,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )

                if (state.pairResult.isNotEmpty() || errorMessage.isNotEmpty()) {
                    Text(
                        text = if (errorMessage.isNotEmpty()) errorMessage else state.pairResult,
                        color = if (errorMessage.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { 
                        val portInt = pairPort.toIntOrNull()
                        if (portInt == null || portInt !in 1..65535) {
                            errorMessage = "Invalid Port Pulse (1-65535)"
                        } else {
                            errorMessage = ""
                            viewModel.pairDevice(pairIp, portInt, pairCode)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("ENGAGE WIRELESS LINK", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        
        // ── Nitro RSA Identity (Auth) ───────────────────────
        SectionHeader("Nitro RSA Identity (Auth Pulse)")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
            shape = MaterialTheme.shapes.extraLarge,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Public Identity Signature:", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Text(
                    text = state.publicKey,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), MaterialTheme.shapes.small)
                        .padding(8.dp),
                    maxLines = 4,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                
                Text(
                    text = "Auth Status: ${state.authPushStatus}",
                    color = if (state.authPushStatus.contains("Injected")) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.forgeNewIdentity() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Forge Key", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { viewModel.pushIdentityToTarget() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Inject Auth", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(
                    text = "Requires Root on M55s for instant injection. Pulsing...",
                    color = Color.Gray.copy(alpha = 0.5f),
                    fontSize = 9.sp,
                    modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally)
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── PIN Configuration ────────────────────────────────
        SectionHeader("Security Pulse (PIN)")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
            shape = MaterialTheme.shapes.extraLarge,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    state.pin.forEach { digit ->
                        DigitCircle(digit)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { /* Open full calibration / Pin edit */ },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("Modify Unlock Pulse", color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }

        Spacer(Modifier.height(32.dp))
        
        Button(
            onClick = { viewModel.refreshStats() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.width(8.dp))
            Text("Refresh System Sync", color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun StatusTile(modifier: Modifier, label: String, value: String, icon: ImageVector, color: Color) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(value, color = color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Text(digit.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
    }
}

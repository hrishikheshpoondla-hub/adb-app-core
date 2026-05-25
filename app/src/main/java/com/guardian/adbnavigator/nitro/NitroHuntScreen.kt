package com.guardian.adbnavigator.nitro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.delay

// Theme: MaterialTheme usage preferred for Fluid Tactical system

@Composable
fun NitroHuntScreen(
    isConnecting: Boolean = false,
    onTriggerLock: () -> Unit,
    onTriggerOverride: () -> Unit,
    onTriggerPhantom: () -> Unit,
    onTriggerPivot: () -> Unit,
    onInitiateBridge: (String, Int) -> Unit
) {
    var scanProgress by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            scanProgress += 0.05f
            if (scanProgress > 1f) scanProgress = 0f
            delay(50)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // RADAR HEADER
        Text(
            text = "NITRO COMMAND DECK",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp,
            modifier = Modifier.padding(top = 24.dp, bottom = 16.dp)
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), thickness = 1.dp)
        Spacer(modifier = Modifier.height(16.dp))

        // SCANNER VISUAL
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                val myIp = AdbConnectionManager.getAllLocalIps().firstOrNull() ?: "127.0.0.1"
                Text(
                    text = "SWEEPING FROM $myIp",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.weight(1f))
                CircularProgressIndicator(
                    progress = scanProgress,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 3.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // TARGET LIST
        Text(
            text = "TARGETS ACQUIRED",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Target",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "SAMSUNG M55",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "IP: 192.168.0.113 | PORT 5555: OPEN",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp, start = 24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        val lastIp = AdbConnectionManager.lastKnownIp ?: "127.0.0.1"
        var targetIp by remember { mutableStateOf(lastIp) }
        var targetPort by remember { mutableStateOf("5555") }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = targetIp,
                onValueChange = { targetIp = it },
                label = { Text("Target IP") },
                modifier = Modifier.weight(0.7f),
                singleLine = true
            )
            OutlinedTextField(
                value = targetPort,
                onValueChange = { targetPort = it },
                label = { Text("Port") },
                modifier = Modifier.weight(0.3f),
                singleLine = true
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        // PAYLOAD ACTIONS
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TacticalButton("PHANTOM RSA BYPASS", outlined = false) { onTriggerPhantom() }
            TacticalButton("AUTO-PIVOT RECOVERY", outlined = false) { onTriggerPivot() }
            TacticalButton("EXECUTE SILENT LOCK", outlined = true) { onTriggerLock() }
            TacticalButton("OVERRIDE MASTER PIN", outlined = true) { onTriggerOverride() }
            TacticalButton("INITIATE SHADOW BRIDGE", outlined = true, isLoading = isConnecting) { 
                onInitiateBridge(targetIp, targetPort.toIntOrNull() ?: 5555) 
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
fun TacticalButton(text: String, outlined: Boolean, isLoading: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        colors = if (outlined) ButtonDefaults.outlinedButtonColors() else ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        shape = MaterialTheme.shapes.medium,
        border = if (outlined) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        enabled = !isLoading
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = if (outlined) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp
            )
        } else {
            Text(
                text = text,
                color = if (outlined) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
    }
}

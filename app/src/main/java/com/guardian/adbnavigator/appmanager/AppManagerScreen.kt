// ============================================================
// appmanager/AppManagerScreen.kt
// ============================================================
package com.guardian.adbnavigator.appmanager

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.lazy.grid.items

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppManagerScreen(vm: AppManagerViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val filteredApps = state.apps.filter { app -> app.packageName.contains(state.searchQuery, ignoreCase = true) }

    LaunchedEffect(Unit) { vm.loadApps() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        // --- Header / Search Section ---------------------------
        val adbState by com.guardian.adbnavigator.core.AdbConnectionManager.state.collectAsState()
        val targetHost = if (adbState is com.guardian.adbnavigator.core.AdbConnectionManager.State.Connected) 
            (adbState as com.guardian.adbnavigator.core.AdbConnectionManager.State.Connected).host else "DISCONNECTED"

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "APP NEXUS",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary
            )
            
            Surface(
                color = if (targetHost == "127.0.0.1") MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.extraSmall,
                border = BorderStroke(1.dp, if (targetHost == "127.0.0.1") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            ) {
                Text(
                    text = if (targetHost == "127.0.0.1") "NODE: USER (SELF)" else "NODE: $targetHost",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (targetHost == "127.0.0.1") MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = "Inventory of Target Applications & Services",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 20.dp)
        )

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { query -> vm.updateSearchQuery(query) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            placeholder = { Text("Search tactical fingerprint...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            shape = MaterialTheme.shapes.medium
        )

        // --- Tab Selection Nexus ---------------------------
        TabRow(
            selectedTabIndex = state.selectedTab,
            containerColor = Color.Transparent,
            divider = {},
            indicator = { positions ->
                if (state.selectedTab < positions.size) {
                    Box(
                        Modifier
                            .tabIndicatorOffset(positions[state.selectedTab])
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        ) {
            Tab(selected = state.selectedTab == 0, onClick = { vm.setTab(0) }) {
                Text("Installed", color = if (state.selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            }
            Tab(selected = state.selectedTab == 1, onClick = { vm.setTab(1) }) {
                Text("Services", color = if (state.selectedTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            }
        }

        Spacer(Modifier.height(16.dp))

        // --- Apps found vs Services found -------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (state.selectedTab == 0) "${filteredApps.size} apps found" else "${state.services.size} services active",
                color = Color.Gray,
                fontSize = 12.sp
            )
            IconButton(onClick = { if (state.selectedTab == 0) vm.loadApps() else vm.loadServices() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color(0xFF00E5FF), modifier = Modifier.size(20.dp))
            }
        }

        // --- Main Nexus List ---------------------------------------
        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.selectedTab == 0) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppRow(
                            app = app,
                            onLaunch = { vm.launchApp(app.packageName) },
                            onForceStop = { vm.forceStop(app.packageName) },
                            onClear = { vm.clearData(app.packageName) },
                            onDisable = { vm.disableApp(app.packageName) },
                            onEnable = { vm.enableApp(app.packageName) }
                        )
                    }
                } else {
                    val filteredServices = state.services.filter { s -> 
                        s.packageName.contains(state.searchQuery, ignoreCase = true) || 
                        s.serviceName.contains(state.searchQuery, ignoreCase = true) 
                    }
                    items(filteredServices, key = { "${it.packageName}:${it.serviceName}" }) { service ->
                        ServiceRow(service, onStop = { vm.forceStop(service.packageName) })
                    }
                }
            }
        }
    }
}

@Composable
fun getAppIcon(packageName: String): androidx.compose.ui.graphics.vector.ImageVector {
    val pkg = packageName.lowercase()
    return when {
        pkg.contains("chrome") || pkg.contains("browser") -> Icons.Default.Public
        pkg.contains("youtube") || pkg.contains("video") -> Icons.Default.SmartDisplay
        pkg.contains("music") || pkg.contains("spotify") -> Icons.Default.LibraryMusic
        pkg.contains("camera") || pkg.contains("photo") -> Icons.Default.CameraAlt
        pkg.contains("mail") || pkg.contains("gmail") -> Icons.Default.Mail
        pkg.contains("maps") || pkg.contains("location") -> Icons.Default.Map
        pkg.contains("whatsapp") || pkg.contains("msg") || pkg.contains("chat") -> Icons.Default.Chat
        pkg.contains("settings") || pkg.contains("config") -> Icons.Default.Settings
        pkg.contains("calendar") -> Icons.Default.CalendarMonth
        pkg.contains("clock") || pkg.contains("alarm") -> Icons.Default.AccessTime
        pkg.contains("calc") -> Icons.Default.Calculate
        pkg.contains("contact") -> Icons.Default.Contacts
        pkg.contains("dialer") || pkg.contains("phone") || pkg.contains("telecom") -> Icons.Default.Phone
        else -> Icons.Default.Android
    }
}

@Composable
fun AppGridCard(app: AppInfo, onLaunch: () -> Unit) {
    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clickable(onClick = onLaunch),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = androidx.compose.ui.graphics.RectangleShape // Brutalist 0dp
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), androidx.compose.ui.graphics.RectangleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getAppIcon(app.packageName),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = app.packageName.split(".").lastOrNull() ?: app.packageName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = if(app.isSystemApp) "SYS" else "USR",
                style = MaterialTheme.typography.labelSmall,
                color = if(app.isSystemApp) Color(0xFFFF7168) else Color(0xFF8EFF71),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ServiceGridCard(service: ServiceInfo) {
    Surface(
        modifier = Modifier.aspectRatio(1f),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = androidx.compose.ui.graphics.RectangleShape
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Default.SettingsSuggest, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                text = service.serviceName.split(".").lastOrNull() ?: service.serviceName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = "ACTIVE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ServiceRow(service: ServiceInfo, onStop: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium),
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.SettingsSuggest, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(service.serviceName, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(service.packageName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onStop) {
                Icon(Icons.Default.StopCircle, contentDescription = "Stop", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun AppRow(
    app: AppInfo,
    onForceStop: () -> Unit,
    onDisable: () -> Unit,
    onEnable: () -> Unit,
    onClear: () -> Unit,
    onLaunch: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { isExpanded = !isExpanded },
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
        border = BorderStroke(0.5.dp, if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = getAppIcon(app.packageName),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.packageName, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(if (app.isSystemApp) "SYSTEM CORE" else "USER APPLICATION", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
                Icon(
                    if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

        AnimatedVisibility(visible = isExpanded) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ActionBtn(Icons.Default.PlayArrow, "Open", onLaunch)
                    ActionBtn(Icons.Default.Stop, "Force Stop", onForceStop)
                    ActionBtn(Icons.Default.DeleteSweep, "Clear Data", onClear)
                    if (!app.isEnabled) {
                        ActionBtn(Icons.Default.Visibility, "Enable", onEnable)
                    } else {
                        ActionBtn(Icons.Default.VisibilityOff, "Disable", onDisable)
                    }
                }
            }
        }
        } // close Column(padding(12.dp))
    } // close Surface
} // close AppRow

@Composable
fun ActionBtn(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}

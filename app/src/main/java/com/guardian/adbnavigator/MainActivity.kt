// ============================================================
// MainActivity.kt  +  NavGraph
// ============================================================
package com.guardian.adbnavigator

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.guardian.adbnavigator.core.AdbConnectionManager
import com.guardian.adbnavigator.core.MdnsDiscovery
import com.guardian.adbnavigator.mirror.ScreenMirrorScreen
import com.guardian.adbnavigator.antigravity.AntiGravityScreen
import com.guardian.adbnavigator.antigravity.AntiGravityViewModel
import com.guardian.adbnavigator.appmanager.AppManagerScreen
import com.guardian.adbnavigator.files.FileBrowserScreen
import com.guardian.adbnavigator.files.FileBrowserViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.guardian.adbnavigator.voice.VoiceCommandEngine
import com.guardian.adbnavigator.voice.VoiceCommandScreen
import com.guardian.adbnavigator.settings.SettingsScreen
import com.guardian.adbnavigator.settings.SettingsViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AdbConnectionManager.initKeys(filesDir)
        setContent { AdbNavigatorApp() }
    }
}

// ── Destination routes ────────────────────────────────────────
object Routes {
    const val CONNECT      = "connect"
    const val MIRROR       = "mirror"
    const val ANTIGRAVITY  = "antigravity"
    const val APPS         = "apps"
    const val FILES        = "files"
    const val VOICE        = "voice"
    const val SETTINGS     = "settings"
}

// ── Root composable ───────────────────────────────────────────
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun AdbNavigatorApp() {
    val navController = rememberNavController()
    val currentRoute by navController.currentBackStackEntryAsState()
    val route = currentRoute?.destination?.route

    // Request mic permission up front
    val perms = rememberMultiplePermissionsState(
        listOf(Manifest.permission.RECORD_AUDIO)
    )
    LaunchedEffect(Unit) { perms.launchMultiplePermissionRequest() }

    Scaffold(
        containerColor = Color(0xFF121212),
        bottomBar = {
            if (route != Routes.CONNECT) {
                NavigationBar(containerColor = Color(0xFF1E1E1E)) {
                    navItems.forEach { item ->
                        NavigationBarItem(
                            selected = route == item.route,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(Routes.CONNECT) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color(0xFF00E5FF),
                                selectedTextColor = Color(0xFF00E5FF),
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color(0xFF2A2A2A)
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.CONNECT,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.CONNECT)  { ConnectScreen(navController) }
            composable(Routes.MIRROR)   { ScreenMirrorScreen() }
            composable(Routes.ANTIGRAVITY) {
                val vm: AntiGravityViewModel = viewModel()
                AntiGravityScreen(vm)
            }
            composable(Routes.APPS)     { AppManagerScreen() }
            composable(Routes.FILES)    { 
                val vm: FileBrowserViewModel = viewModel()
                FileBrowserScreen(vm) 
            }
            composable(Routes.VOICE)    { 
                val voiceVm: VoiceCommandEngine = viewModel()
                VoiceCommandScreen(voiceVm) 
            }
            composable(Routes.SETTINGS) { 
                val settingsVm: SettingsViewModel = viewModel()
                SettingsScreen(settingsVm) 
            }
        }
    }
}

// ── Connect Screen ────────────────────────────────────────────
@Composable
fun ConnectScreen(nav: NavHostController) {
    var host by remember { mutableStateOf("192.168.0.113") }
    var port by remember { mutableStateOf("5555") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var isHunting by remember { mutableStateOf(false) }
    val connState by AdbConnectionManager.state.collectAsState()

    val discovery = remember { 
        MdnsDiscovery(context) { ip, p ->
            host = ip
            port = p.toString()
            isHunting = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
    ) {
        Text("ADB Navigator", style = MaterialTheme.typography.headlineMedium, color = Color(0xFF00E5FF))
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("Device IP", color = Color.Gray) },
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = port,
            onValueChange = { port = it },
            label = { Text("Port", color = Color.Gray) },
            singleLine = true
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                scope.launch {
                    val ok = AdbConnectionManager.connect(host, port.toIntOrNull() ?: 5555)
                    if (ok) nav.navigate(Routes.MIRROR)
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Connect to Bridge", color = Color.Black, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = { 
                isHunting = true
                discovery.start() 
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            enabled = !isHunting,
            border = BorderStroke(1.dp, Color(0xFF00E5FF)),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (isHunting) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color(0xFF00E5FF))
                Spacer(Modifier.width(12.dp))
                Text("Hunting Target...", color = Color(0xFF00E5FF))
            } else {
                Text("Nitro Hunt (Scan Wi-Fi)", color = Color(0xFF00E5FF))
            }
        }

        Spacer(Modifier.height(24.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1F1F1F))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("REBOOT TIPS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Android resets the ADB bridge on every reboot. If you cannot connect:",
                color = Color.Gray,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "• Enable 'Wireless Debugging' in Developer Options (Permanent)\n" +
                "• Or Re-run 'adb tcpip 5555' via USB cable.",
                color = Color(0xFF00E5FF),
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = when (connState) {
                is AdbConnectionManager.State.Connecting -> "Authenticating Identity…"
                is AdbConnectionManager.State.Connected  -> "Bridge Established ✓"
                is AdbConnectionManager.State.Error      -> "Bridge Refused: ${(connState as AdbConnectionManager.State.Error).message}"
                else -> ""
            },
            color = when (connState) {
                is AdbConnectionManager.State.Connected -> Color(0xFF4CAF50)
                is AdbConnectionManager.State.Error     -> Color(0xFFFF5252)
                else -> Color.Gray
            },
            fontSize = 12.sp
        )
    }
}

// ── Destination routes & nav items ──────────────────────────
private data class NavItem(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private val navItems = listOf(
    NavItem(Routes.MIRROR,      "Mirror",  Icons.Default.Tv),
    NavItem(Routes.ANTIGRAVITY, "Pad",     Icons.Default.Gamepad),
    NavItem(Routes.APPS,        "Apps",    Icons.Default.Apps),
    NavItem(Routes.FILES,       "Files",   Icons.Default.Folder),
    NavItem(Routes.VOICE,       "Voice",   Icons.Default.Mic),
    NavItem(Routes.SETTINGS,    "Settings",Icons.Default.Settings)
)

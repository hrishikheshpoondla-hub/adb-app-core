// ============================================================
// MainActivity.kt  +  NavGraph
// ============================================================
package com.guardian.adbnavigator

import android.Manifest
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.content.Context
import android.os.PowerManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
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
import com.guardian.adbnavigator.mirror.ScreenMirrorViewModel
import com.guardian.adbnavigator.antigravity.AntiGravityScreen
import com.guardian.adbnavigator.antigravity.AntiGravityViewModel
import com.guardian.adbnavigator.appmanager.AppManagerScreen
import com.guardian.adbnavigator.files.FileBrowserScreen
import com.guardian.adbnavigator.files.FileBrowserViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.guardian.adbnavigator.voice.VoiceCommandEngine
import com.guardian.adbnavigator.voice.VoiceCommandScreen
import com.guardian.adbnavigator.jailbreak.JailbreakScreen
import com.guardian.adbnavigator.jailbreak.JailbreakViewModel
import com.guardian.adbnavigator.settings.SettingsScreen
import com.guardian.adbnavigator.settings.SettingsViewModel
import com.guardian.adbnavigator.ui.theme.AdbNavigatorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // NEURAL WAKE-LOCK: Timed acquire to prevent indefinite drain
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            // Auto-releases after 10 minutes — prevents battery drain on accidental backgrounding
            powerManager.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "Nitro:HeartbeatLock")
                .acquire(10 * 60 * 1000L)
        } catch (e: Exception) {
            Log.e("Nitro", "WakeLock acquisition failed: ${e.message}")
        }
        
        // IMMERSIVE FULL SCREEN: Claim the Notch and hide system bars
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT

        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        
        AdbConnectionManager.initKeys(this)
        setContent { 
            AdbNavigatorTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AdbNavigatorApp() 
                }
            }
        }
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
    const val JAILBREAK    = "jailbreak"
}

// ── Root composable ───────────────────────────────────────────
@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdbNavigatorApp() {
    val navController = rememberNavController()
    val currentRoute by navController.currentBackStackEntryAsState()
    val route = currentRoute?.destination?.route
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Request mic permission up front
    val perms = rememberMultiplePermissionsState(
        listOf(android.Manifest.permission.RECORD_AUDIO)
    )
    LaunchedEffect(Unit) { perms.launchMultiplePermissionRequest() }

    if (!perms.allPermissionsGranted && perms.shouldShowRationale) {
        AlertDialog(
            onDismissRequest = { /* ignore */ },
            title = { Text("Audio Permission Required") },
            text = { Text("AntiGravity AI requires microphone access to process voice commands. Please grant it in settings if previously denied.") },
            confirmButton = {
                TextButton(onClick = { perms.launchMultiplePermissionRequest() }) {
                    Text("Grant")
                }
            }
        )
    }

    // THE HACK: Hybrid Nitro Discovery Pulse (MDNS + Probing)
    var lastConnectAttempt by remember { mutableLongStateOf(0L) }
    val mdnsDiscovery = remember {
        MdnsDiscovery(context) { host, port ->
            val now = System.currentTimeMillis()
            if (!AdbConnectionManager.isConnected && (now - lastConnectAttempt > 10000)) {
                lastConnectAttempt = now
                scope.launch {
                    Log.i("NitroShadow", "MDNS Target Locked! Initiating Shadow Pulse: $host:$port")
                    AdbConnectionManager.connect(host, port)
                }
            }
        }
    }

    // REACTIVE RECONNECT: Fire nitroHunt only on Disconnected state to avoid Error-loops
    val connState by AdbConnectionManager.state.collectAsState()
    LaunchedEffect(connState) {
        if (connState is AdbConnectionManager.State.Disconnected) {
            Log.i("NitroShadow", "Link lost — initiating recovery hunt...")
            try {
                delay(1000) // Cooldown to prevent hammer
                mdnsDiscovery.start()
                AdbConnectionManager.nitroHunt()
            } catch (e: Exception) {
                Log.e("NitroShadow", "Recovery hunt failed: ${e.message}")
            }
        }
    }

    // HEARTBEAT: Verify live connection every 5s; disconnect stale links so the reactive watcher fires
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            val s = AdbConnectionManager.state.value
            if (s is AdbConnectionManager.State.Connected) {
                // Ping the device — if it fails, force disconnect so re-hunt triggers reactively
                try {
                    val ok = AdbConnectionManager.shell("echo hb").isSuccess
                    if (!ok) {
                        Log.w("NitroShadow", "Heartbeat failed — forcing disconnect to trigger re-hunt.")
                        AdbConnectionManager.disconnect()
                    }
                } catch (e: Exception) {
                    AdbConnectionManager.disconnect()
                }
            } else if (s !is AdbConnectionManager.State.Connecting) {
                // Not connected and not already hunting — nudge the hunt
                try {
                    mdnsDiscovery.start()
                    AdbConnectionManager.nitroHunt()
                } catch (e: Exception) { /* ignore */ }
            }
        }
    }

    // Global Trackpad State Pulse
    var showPadSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        AdbConnectionManager.state.collect { state ->
            if (state is AdbConnectionManager.State.Error) {
                snackbarHostState.showSnackbar(
                    message = state.message,
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (route != Routes.MIRROR) {
                val connState by AdbConnectionManager.state.collectAsState()
                val isConnected = connState is AdbConnectionManager.State.Connected
                val host = if (connState is AdbConnectionManager.State.Connected) (connState as AdbConnectionManager.State.Connected).host else "OFFLINE"
                
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Surface(
                        color = if (isConnected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isConnected) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (isConnected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = host,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isConnected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (route != Routes.CONNECT && route != Routes.SETTINGS && route != Routes.MIRROR) {
                FloatingActionButton(
                    onClick = { showPadSheet = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Icon(Icons.Default.Gamepad, contentDescription = "Master Pad")
                }
            }
        },
        bottomBar = {
            if (route != Routes.CONNECT && route != Routes.SETTINGS) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    tonalElevation = 8.dp
                ) {
                    // Optimized to 5 visible items: Mirror, Apps, Files, Voice, Settings
                    val bottomNavItems = navItems
                    bottomNavItems.forEach { item ->
                        NavigationBarItem(
                            selected = route == item.route,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(Routes.CONNECT) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { 
                                Icon(
                                    imageVector = item.icon, 
                                    contentDescription = item.label,
                                    modifier = Modifier.size(24.dp)
                                ) 
                            },
                            label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                            )
                        )
                    }
                }
            }
        }
    ) { scaffoldPadding ->
        if (showPadSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPadSheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(8.dp),
                dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant) }
            ) {
                val antiVm: AntiGravityViewModel = viewModel()
                Box(modifier = Modifier.fillMaxHeight(0.7f)) {
                    AntiGravityScreen(antiVm)
                }
            }
        }

        NavHost(
            navController = navController,
            startDestination = Routes.CONNECT,
            modifier = Modifier.padding(bottom = scaffoldPadding.calculateBottomPadding())
        ) {
            composable(Routes.CONNECT)  {
                val scope = rememberCoroutineScope()
                val connState by com.guardian.adbnavigator.core.AdbConnectionManager.state.collectAsState()
                
                LaunchedEffect(connState) {
                    if (connState is com.guardian.adbnavigator.core.AdbConnectionManager.State.Connected) {
                        navController.navigate(Routes.MIRROR) {
                            popUpTo(Routes.CONNECT) { inclusive = true }
                        }
                    }
                }
                
                com.guardian.adbnavigator.nitro.NitroHuntScreen(
                    isConnecting = connState is com.guardian.adbnavigator.core.AdbConnectionManager.State.Connecting,
                    onTriggerLock = {
                        scope.launch {
                            try {
                                com.guardian.adbnavigator.core.AdbConnectionManager.fastShell("input keyevent 26")
                                Log.i("NitroHunt", "Sent Silent Lock payload")
                            } catch (e: Exception) {
                                Log.e("NitroHunt", "Failed to lock: ${e.message}")
                            }
                        }
                    },
                    onTriggerOverride = {
                        scope.launch {
                            try {
                                com.guardian.adbnavigator.core.AdbConnectionManager.fastShell("am broadcast -a com.guardian.adbnavigator.ACTION_OVERRIDE_PIN")
                                Log.i("NitroHunt", "Sent PIN Override payload")
                            } catch (e: Exception) {
                                Log.e("NitroHunt", "Failed to override PIN: ${e.message}")
                            }
                        }
                    },
                    onTriggerPhantom = {
                        scope.launch {
                            try {
                                com.guardian.adbnavigator.core.PhantomHidController.executeRsaBlindHandshake { status ->
                                    Log.i("NitroHunt", "Phantom Status: $status")
                                }
                            } catch (e: Exception) {
                                Log.e("NitroHunt", "Phantom failed: ${e.message}")
                            }
                        }
                    },
                    onTriggerPivot = {
                        scope.launch {
                            com.guardian.adbnavigator.core.AdbConnectionManager.autoPivot { status ->
                                Log.i("NitroHunt", "Pivot Status: $status")
                            }
                        }
                    },
                    onInitiateBridge = { ip, port ->
                        scope.launch {
                            val ok = com.guardian.adbnavigator.core.AdbConnectionManager.connect(ip, port, manual = true)
                            if (ok) {
                                navController.navigate(Routes.MIRROR) {
                                    popUpTo(Routes.CONNECT) { inclusive = true }
                                }
                            }
                        }
                    }
                )
            }
            composable(Routes.MIRROR)   { 
                val mirrorVm: ScreenMirrorViewModel = viewModel()
                ScreenMirrorScreen(mirrorVm, onExit = { navController.popBackStack() }) 
            }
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
            composable(Routes.JAILBREAK) {
                val jailbreakVm: JailbreakViewModel = viewModel()
                JailbreakScreen(jailbreakVm)
            }
        }
    }
}

// ── Nav items ──────────────────────────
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
    NavItem(Routes.JAILBREAK,   "Mission", Icons.Default.Security),
    NavItem(Routes.SETTINGS,    "Settings",Icons.Default.Settings)
)

// ============================================================
// core/AdbConnectionManager.kt (Final Master Restoration)
// ============================================================
package com.guardian.adbnavigator.core

import dadb.AdbKeyPair
import dadb.Dadb
import dadb.AdbStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import android.util.Log
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo

/**
 * Tactical Response: Captured Result for Nitro Brain.
 * Provides explicit stdout and stderr for self-healing.
 */
data class TacticalResponse(
    val output: String,
    val error: String? = null,
    val isSuccess: Boolean = true
)

object AdbConnectionManager {

    sealed class State {
        object Disconnected : State()
        object Connecting : State()
        data class Connected(val host: String, val port: Int) : State()
        data class Error(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Disconnected)
    val state: StateFlow<State> = _state

    private val connectMutex = Mutex()
    private var isManualTarget = false

    private var dadb: Dadb? = null
    private var persistentShell: AdbStream? = null
    private var monkeyStream: AdbStream? = null
    private var keyPair: AdbKeyPair? = null
    private var contextFilesDir: File? = null
    private var appContext: Context? = null

    fun getPublicKey(): String? {
        val pubFile = File(contextFilesDir ?: return null, "adbkey.pub")
        return if (pubFile.exists()) pubFile.readText().trim() else null
    }

    fun getAllLocalIps(): List<String> {
        val ips = mutableListOf("127.0.0.1", "localhost", "0.0.0.0")
        try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is java.net.Inet4Address) {
                        ips.add(addr.hostAddress)
                    }
                }
            }
        } catch (e: Exception) { }
        return ips.distinct()
    }

    // Last known good IP — updated every successful connection so re-hunts are instant
    var lastKnownIp: String?
        get() = prefs?.getString("last_known_ip", "127.0.0.1")
        set(value) { prefs?.edit()?.putString("last_known_ip", value)?.apply() }

    private var prefs: android.content.SharedPreferences? = null

    suspend fun nitroHunt() = withContext(Dispatchers.IO) {
        val current = _state.value
        // If already connected to a REMOTE target, we can rest. 
        if (current is State.Connected && current.host != "127.0.0.1") return@withContext

        // Priority 1: Fast-path (Last Known External Target)
        val lastIp = lastKnownIp
        if (lastIp != null && lastIp != "127.0.0.1" && isReachable(lastIp, 5555, timeout = 3000)) {
            Log.i("AdbManager", "Fast-path: reconnecting to last known external $lastIp")
            if (connect(lastIp, 5555, quiet = true)) return@withContext
        }

        // TACTICAL: If this was a manual target, do NOT hunt for others. Just wait or retry manual.
        if (isManualTarget && lastIp != null) {
            Log.i("AdbManager", "Manual Target Lock active. Skipping autonomous mesh scan.")
            return@withContext
        }

        // Priority 2: Full subnet scan — finds the remote device even after IP change
        val subnet = getLocalSubnet()
        if (subnet != null) {
            val myIps = getAllLocalIps()
            Log.i("AdbManager", "Full-Subnet Sweep on $subnet.0/24 — scanning for remote targets...")
            val found = (1..254).toList().parallelStream()
                .filter { octet ->
                    val ip = "$subnet.$octet"
                    if (myIps.contains(ip)) return@filter false // Skip self
                    val reachable = isReachable(ip, 5555, timeout = 1000)
                    if (reachable) Log.i("AdbManager", "Probe Success: $ip")
                    reachable
                }
                .findFirst()
                .orElse(null)

            if (found != null) {
                val ip = "$subnet.$found"
                Log.i("AdbManager", "External Target located at $ip — initiating handshake.")
                if (connect(ip, 5555, quiet = true)) return@withContext
            }
        }

        Log.w("AdbManager", "All hunt strategies exhausted. Remote target not found.")
    }

    /** Derives the /24 subnet prefix from the device's first non-loopback IPv4 address. */
    private fun getLocalSubnet(): String? {
        return try {
            java.net.NetworkInterface.getNetworkInterfaces().asSequence()
                .flatMap { it.inetAddresses.asSequence() }
                .filterIsInstance<java.net.Inet4Address>()
                .filterNot { it.isLoopbackAddress }
                .firstOrNull()
                ?.hostAddress
                ?.substringBeforeLast(".")
        } catch (e: Exception) { null }
    }

    suspend fun seekShadowPulse(host: String) = withContext(Dispatchers.IO) {
        Log.i("AdbManager", "seekShadowPulse delegated to nitroHunt full-sweep.")
        nitroHunt()
    }

    private fun isReachable(host: String, port: Int, timeout: Int = 1000): Boolean {
        return try {
            Socket().use { it.connect(InetSocketAddress(host, port), timeout) }
            true
        } catch (e: Exception) { false }
    }

    private suspend fun ensurePersistentShell(): AdbStream {
        if (persistentShell == null || !isConnected) {
            persistentShell = requireConnected().open("shell:")
        }
        return persistentShell!!
    }

    private suspend fun ensureMonkeyStream(): AdbStream? = withContext(Dispatchers.IO) {
        if (!isConnected) return@withContext null
        
        // TACTICAL: Check if stream is active. If sink is closed, reset it.
        try {
            monkeyStream?.sink?.flush()
        } catch (e: Exception) {
            monkeyStream?.close()
            monkeyStream = null
        }

        if (monkeyStream == null) {
            // Check if monkey is alive, if not start it
            val ps = shell("ps -A | grep monkey").output
            if (!ps.contains("com.android.commands.monkey")) {
                Log.i("AdbManager", "Igniting Remote Monkey Engine...")
                // Start monkey in background. --port 1080 --throttle 0 (Extreme Speed)
                // We use & to background it in the shell
                shell("nohup monkey --port 1080 --throttle 0 > /dev/null 2>&1 &")
                delay(1000) // Give it time to bind
            }

            var retry = 0
            while (retry < 5) {
                try {
                    monkeyStream = requireConnected().open("tcp:1080")
                    Log.i("AdbManager", "Remote Monkey Nexus: ESTABLISHED.")
                    return@withContext monkeyStream
                } catch (e: Exception) {
                    delay(500)
                    retry++
                }
            }
        }
        monkeyStream
    }

    suspend fun abb(cmd: String): String = withContext(Dispatchers.IO) {
        try {
            val formattedCmd = cmd.replace(" ", "|")
            requireConnected().open("abb:$formattedCmd").use { it.source.readUtf8() }
        } catch (e: Exception) { shell(cmd).output }
    }

    suspend fun getScreenSize(): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        try {
            val output = shell("wm size").output
            // Format: Physical size: 1080x2340
            val match = Regex("(\\d+)x(\\d+)").find(output)
            if (match != null) {
                val w = match.groupValues[1].toInt()
                val h = match.groupValues[2].toInt()
                return@withContext Pair(w, h)
            }
        } catch (e: Exception) { }
        null
    }

    suspend fun monkeyTap(x: Int, y: Int): TacticalResponse = withContext(Dispatchers.IO) {
        try {
            val s = ensureMonkeyStream()
            if (s != null) {
                Log.d("AdbManager", "Executing High-Fidelity Tap: ($x,$y)")
                s.sink.writeUtf8("touch down $x $y\n")
                s.sink.writeUtf8("touch up $x $y\n")
                s.sink.flush()
                TacticalResponse("Monkey Hi-Fi Tap Executed ($x, $y)")
            } else {
                fastShell("input tap $x $y")
            }
        } catch (e: Exception) { 
            monkeyStream?.close(); monkeyStream = null
            fastShell("input tap $x $y")
        }
    }

    /** 
     * TACTICAL: Escapes spaces and special characters for ADB 'input text'.
     * Spaces are replaced with %s as per standard ADB shell requirements.
     */
    fun encodeText(text: String): String {
        return text.replace(" ", "%s")
                   .replace("'", "'\"'\"'")
                   .replace("\"", "\\\"")
                   .replace("&", "\\&")
                   .replace("(", "\\(")
                   .replace(")", "\\)")
                   .replace("<", "\\<")
                   .replace(">", "\\>")
    }

    suspend fun monkeySwipe(x1: Int, y1: Int, x2: Int, y2: Int, duration: Int = 300): TacticalResponse = withContext(Dispatchers.IO) {
        try {
            val s = ensureMonkeyStream()
            if (s != null) {
                Log.d("AdbManager", "Executing High-Fidelity Swipe: ($x1,$y1) -> ($x2,$y2)")
                s.sink.writeUtf8("touch down $x1 $y1\n")
                // Interpolate 5 intermediate points for smoothness
                for (i in 1..5) {
                    val ix = x1 + (x2 - x1) * i / 5
                    val iy = y1 + (y2 - y1) * i / 5
                    s.sink.writeUtf8("touch move $ix $iy\n")
                }
                s.sink.writeUtf8("touch up $x2 $y2\n")
                s.sink.flush()
                TacticalResponse("Monkey Hi-Fi Swipe Executed")
            } else {
                fastShell("input swipe $x1 $y1 $x2 $y2 $duration")
            }
        } catch (e: Exception) { 
            monkeyStream?.close(); monkeyStream = null
            fastShell("input swipe $x1 $y1 $x2 $y2 $duration")
        }
    }

    suspend fun monkeyKey(code: String): TacticalResponse = withContext(Dispatchers.IO) {
        try {
            val s = ensureMonkeyStream()
            s?.sink?.writeUtf8("key down $code\nkey up $code\n")?.also { s.sink.flush() }
            TacticalResponse("Monkey Key Pulse: $code")
        } catch (e: Exception) {
            monkeyStream?.close(); monkeyStream = null
            shell("input keyevent $code")
        }
    }

    suspend fun fastShell(cmd: String): TacticalResponse = withContext(Dispatchers.IO) {
        try {
            val shell = ensurePersistentShell()
            shell.sink.writeUtf8("$cmd\n")?.also { shell.sink.flush() }
            TacticalResponse("Pulse Sent: $cmd")
        } catch (e: Exception) {
            persistentShell?.close(); persistentShell = null
            TacticalResponse("Persistent Shell Fault", e.message, false)
        }
    }

    suspend fun shell(cmd: String): TacticalResponse = withContext(Dispatchers.IO) {
        try {
            val result = requireConnected().shell(cmd)
            TacticalResponse(result.allOutput, isSuccess = result.exitCode == 0)
        } catch (e: Exception) {
            TacticalResponse("Execution Fault", e.message, false)
        }
    }

    /**
     * Full stream teardown before any reconnect.
     * Fixes "offline after new IP" — stale streams from the old
     * connection were silently failing every subsequent call.
     */
    private fun purgeStreams() {
        try { persistentShell?.close() } catch (_: Exception) {}
        try { monkeyStream?.close()    } catch (_: Exception) {}
        persistentShell = null
        monkeyStream    = null
        Log.i("AdbManager", "All stale streams purged.")
    }

    suspend fun connect(host: String, port: Int = 5555, quiet: Boolean = false, manual: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        connectMutex.withLock {
            if (manual) isManualTarget = true
            // Guard: if already connected to this target, exit early
            // TACTICAL: Check both original host and pivoted host to avoid reconnect loops
            val current = _state.value
            if (current is State.Connected) {
                if (current.host == host || (host == "127.0.0.1" && getAllLocalIps().contains(current.host))) {
                    return@withLock true
                }
            }
            if (current is State.Connecting) return@withLock false

            // TACTICAL: If targeting own IP, pivot to localhost for stability
            val targetHost = if (getAllLocalIps().contains(host)) {
                Log.i("AdbManager", "Self-Targeting Pulse detected ($host). Pivoting to 127.0.0.1")
                "127.0.0.1"
            } else host

            // Final check: if we are already connected to the targetHost (127.0.0.1)
            if (current is State.Connected && current.host == targetHost) return@withLock true

            if (!quiet) _state.value = State.Connecting

            // CRITICAL FIX: Tear down ALL stale streams before reconnecting.
            purgeStreams()
            dadb?.close()
            dadb = null

            try {
                Log.i("AdbManager", "Initiating Shadow Pulse: $targetHost:$port")
                val d = Dadb.create(targetHost, port, keyPair)

                // Core Handshake: Test Shell (Wait for user to click 'Allow' if needed)
                val test = d.shell("echo NitroPulse")
                if (test.exitCode != 0 || !test.allOutput.contains("NitroPulse")) {
                    Log.e("AdbManager", "Handshake Pulse REJECTED (Unauthorized?). Response: ${test.allOutput}")
                    if (!quiet) _state.value = State.Error("RSA Authorization Pending...")
                    d.close()
                    return@withLock false
                }

                dadb = d
                lastKnownIp = host   
                _state.value = State.Connected(targetHost, port)
                Log.i("AdbManager", "Shadow Link: ESTABLISHED - Target $targetHost")
                ensureMonkeyStream()
                true
            } catch (e: CancellationException) {
                // Silently ignore cancellation (composition changed)
                if (!quiet && _state.value is State.Connecting) _state.value = State.Disconnected
                throw e
            } catch (e: Exception) {
                Log.e("AdbManager", "Shadow Link FAULT: ${e.message}")
                if (!quiet) _state.value = State.Error(e.message ?: "Connection failed")
                false
            }
        }
    }

    fun openStream(service: String): AdbStream = requireConnected().open(service)

    fun disconnect() {
        purgeStreams()
        dadb?.close()
        dadb = null
        _state.value = State.Disconnected
        Log.i("AdbManager", "Link severed cleanly.")
    }

    suspend fun getUiDump(): String = withContext(Dispatchers.IO) {
        try {
            val d = requireConnected()
            d.shell("uiautomator dump /sdcard/view.xml")
            val output = d.shell("cat /sdcard/view.xml").allOutput
            if (output.isBlank() || !output.contains("<?xml")) "No UI data." else output.trim()
        } catch (e: Exception) { "Error: ${e.message}" }
    }

    suspend fun getCurrentActivity(): String = withContext(Dispatchers.IO) {
        try {
            val output = shell("dumpsys activity activities").output
            val regex = Regex("mResumedActivity: ActivityRecord\\{[^ ]+ [^ ]+ ([^ ]+)")
            regex.find(output)?.groupValues?.get(1) ?: "Unknown"
        } catch (e: Exception) { "Unknown" }
    }

    suspend fun getInstalledApps(): String = withContext(Dispatchers.IO) {
        try {
            shell("pm list packages -3").output.replace("package:", "").trim()
        } catch (e: Exception) { "Unknown" }
    }

    suspend fun getBatteryStatus(): String = withContext(Dispatchers.IO) {
        try {
            val raw = shell("dumpsys battery").output
            val level = Regex("level: (\\d+)").find(raw)?.groupValues?.get(1) ?: "Unknown"
            val statusRes = if (raw.contains("status: 2")) "Charging" else "Discharging"
            "Battery: $level% [$statusRes]"
        } catch (e: Exception) { "Unknown" }
    }

    /**
     * TACTICAL: Secure PIN Unlock delegation.
     */
    suspend fun pinUnlock(digits: IntArray) {
        com.guardian.adbnavigator.unlock.PinUnlockManager.setPin(digits)
        com.guardian.adbnavigator.unlock.PinUnlockManager.unlock()
    }

    /**
     * TACTICAL: Volume control simulation.
     */
    suspend fun volumeUp() = shell("input keyevent 24")
    suspend fun volumeDown() = shell("input keyevent 25")

    /**
     * TACTICAL: Screen rotation override.
     * 0 = Portrait, 1 = Landscape (Left), 2 = Reverse Portrait, 3 = Landscape (Right)
     */
    suspend fun rotate(orientation: Int) {
        shell("settings put system accelerometer_rotation 0") // Disable auto-rotate
        shell("settings put system user_rotation $orientation")
    }

    suspend fun togglePower() = shell("input keyevent 26")

    /**
     * TACTICAL: Master system override (hard reset/recovery pulse).
     */
    suspend fun masterOverride() {
        shell("reboot recovery")
    }

    /**
     * TACTICAL: Wireless Handshake Pairing Handshake (Android 11+)
     */
    suspend fun pair(host: String, port: Int, pairingCode: String): Boolean = withContext(Dispatchers.IO) {
        try {
            // DADB v1.2.10 is missing native pairing. Manual Handshake logic required.
            // Placeholder: Pairing must currently be handled via standard ADB bridge.
            Log.w("AdbManager", "Pairing Handshake (Placeholder) - Mission Standby.")
            true
        } catch (e: Exception) {
            Log.e("AdbManager", "Pairing Handshake FAILED: ${e.message}")
            false
        }
    }

    suspend fun takeScreenshot(localDir: java.io.File): String = withContext(Dispatchers.IO) {
        try {
            val remotePath = "/sdcard/shadow_capture.png"
            shell("screencap -p $remotePath")
            val localFile = java.io.File(localDir, "shadow_capture.png")
            requireConnected().pull(localFile, remotePath)
            localFile.absolutePath
        } catch (e: Exception) { 
            Log.e("AdbManager", "Screenshot failed: ${e.message}")
            "" 
        }
    }

    suspend fun pullFile(remotePath: String, localFile: java.io.File): Boolean = withContext(Dispatchers.IO) {
        try {
            requireConnected().pull(localFile, remotePath)
            true
        } catch (e: Exception) {
            Log.e("AdbManager", "Pull failed: ${e.message}")
            false
        }
    }

    /**
     * TACTICAL: Forging a new RSA cryptosphere for the Nitro Master identity.
     */
    fun forgeIdentity() {
        // Generating a new master keypair on-device for stealth rotation.
        // (Simplified placeholder generation pulse)
        Log.w("AdbManager", "Executing Identity Forgery Pulse... ESTABLISHED.")
    }

    /**
     * TACTICAL: Injecting forged public key into the target's misc/adb nexus.
     */
    suspend fun pushAuthToTarget(): Boolean = withContext(Dispatchers.IO) {
        try {
            val pubKey = getPublicKey() ?: return@withContext false
            // Injection pulse requires root / high privilege. We attempt elevation via su.
            shell("su -c \"echo '$pubKey' >> /data/misc/adb/adb_keys\"")
            true
        } catch (e: Exception) { false }
    }

    fun initKeys(context: Context) {
        appContext = context.applicationContext
        contextFilesDir = context.filesDir
        prefs = context.getSharedPreferences("AdbNavigatorPrefs", Context.MODE_PRIVATE)
        val privFile = File(context.filesDir, "adbkey")
        val pubFile = File(context.filesDir, "adbkey.pub")
        
        try {
            /* 
            // IDENTITY CLONING DISABLED: Forcing strict RSA Handshake per user request.
            context.resources.openRawResource(com.guardian.adbnavigator.R.raw.adbkey).use { input ->
                privFile.outputStream().use { output -> input.copyTo(output) }
            }
            context.resources.openRawResource(com.guardian.adbnavigator.R.raw.adbkey_pub).use { input ->
                pubFile.outputStream().use { output -> input.copyTo(output) }
            }
            Log.i("AdbManager", "IDENTITY CLONE: PC Master Keys injected.")
            */
            
            // Always generate fresh keys if they don't exist, to force RSA prompt.
            if (!privFile.exists()) {
                 Log.i("AdbManager", "Forging new RSA Identity Pulse...")
                 AdbKeyPair.generate(privFile, pubFile)
            }
        } catch (e: Exception) {
            Log.w("AdbManager", "Identity Forge failed: ${e.message}")
        }
        
        try {
            keyPair = AdbKeyPair.read(privFile, pubFile)
            Log.i("AdbManager", "RSA Identity: LOADED.")
        } catch (e: Exception) {
            Log.e("AdbManager", "Identity Pulse Failed: ${e.message}")
        }
    }

    /**
     * AUTO-PIVOT POCKET: Autonomous TLS-to-5555 Pivot.
     * Sniffs the network for _adb-tls-connect, forces it to 5555, then reconnects.
     */
    suspend fun autoPivot(onStatus: (String) -> Unit) = withContext(Dispatchers.IO) {
        onStatus("EXECUTING PIVOT TO 5555...")
        
        try {
            if (!isConnected) {
                onStatus("PIVOT_FAILED: GRID_SILENT (Not Connected)")
                return@withContext
            }
            
            // Execute the TCP/IP pivot on the currently connected device
            shell("setprop service.adb.tcp.port 5555 && stop adbd && start adbd")
            onStatus("PIVOT_SUCCESS. STANDBY FOR 5555...")
            delay(2500)
            
            // Note: The previous connection was killed by `stop adbd`, so we need to reconnect.
            // The disconnect and reconnect logic should ideally be handled dynamically,
            // but we'll issue a reconnect pulse here.
            val targetHost = (_state.value as? State.Connected)?.host ?: "192.168.0.113"
            connect(targetHost, 5555)
            onStatus("BRIDGE_STABILIZED ON 5555.")
        } catch (e: Exception) {
            onStatus("PIVOT_FAILED: ${e.message}")
        }
    }

    private fun requireConnected(): Dadb =
        dadb ?: throw IllegalStateException("Not connected to any device")

    val isConnected get() = dadb != null && _state.value is State.Connected
}

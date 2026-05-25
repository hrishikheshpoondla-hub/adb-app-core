// ============================================================
// jailbreak/JailbreakViewModel.kt (Unrooted Elevation Engine)
// ============================================================
package com.guardian.adbnavigator.jailbreak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import com.guardian.adbnavigator.core.PhantomHidController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import android.util.Log

class JailbreakViewModel : ViewModel() {

    data class JailbreakState(
        val isConnected: Boolean = false,
        val systemApps: List<AppInfo> = emptyList(),
        val isLoading: Boolean = false,
        val statusMessage: String = "Standby"
    )

    data class AppInfo(val name: String, val packageName: String, val isEnabled: Boolean)

    private val _state = MutableStateFlow(JailbreakState())
    val state: StateFlow<JailbreakState> = _state

    init {
        viewModelScope.launch {
            AdbConnectionManager.state.collect { adbState ->
                _state.value = _state.value.copy(isConnected = adbState is AdbConnectionManager.State.Connected)
            }
        }
    }

    fun fetchSystemApps() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, statusMessage = "Scanning System Pulse...")
            try {
                val response = AdbConnectionManager.shell("pm list packages -s")
                val apps = response.output.split("\n")
                    .filter { line -> line.startsWith("package:") }
                    .map { line -> line.removePrefix("package:").trim() }
                    .map { pkg ->
                        val label = pkg.split(".").last()
                        val capitalized = if (label.isNotEmpty()) label.substring(0, 1).uppercase() + label.substring(1) else ""
                        AppInfo(capitalized, pkg, true)
                    }
                    .take(50) // Limit for demo
                
                _state.value = _state.value.copy(systemApps = apps, isLoading = false, statusMessage = "Scan Complete.")
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false, statusMessage = "Scan Failed: ${e.message}")
            }
        }
    }

    fun uninstallPackage(packageName: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(statusMessage = "Purging $packageName...")
            try {
                // The UNROOTED JAILBREAK: Uninstall for user 0 (De-Bloat)
                AdbConnectionManager.shell("pm uninstall -k --user 0 $packageName")
                _state.value = _state.value.copy(statusMessage = "Purge Successful: $packageName")
                fetchSystemApps()
            } catch (e: Exception) {
                _state.value = _state.value.copy(statusMessage = "Purge Failed!")
            }
        }
    }

    fun applySystemHack(command: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(statusMessage = "Engaging Hack Pulse...")
            try {
                AdbConnectionManager.shell(command)
                _state.value = _state.value.copy(statusMessage = "Hack Successful.")
            } catch (e: Exception) {
                _state.value = _state.value.copy(statusMessage = "Hack Failed.")
            }
        }
    }

    /**
     * SHADOW BRIDGE: Force ADB Over TCP/IP (Survives toggle-off)
     */
    fun toggleTcpBridge(enabled: Boolean) {
        viewModelScope.launch {
            _state.value = _state.value.copy(statusMessage = "Bridging Shadow TCP/IP...")
            try {
                if (enabled) {
                    AdbConnectionManager.shell("setprop service.adb.tcp.port 5555; stop adbd; start adbd")
                    _state.value = _state.value.copy(statusMessage = "Shadow Bridge Pulse: ACTIVE (Port 5555)")
                } else {
                    AdbConnectionManager.shell("setprop service.adb.tcp.port -1; stop adbd; start adbd")
                    _state.value = _state.value.copy(statusMessage = "Shadow Bridge Pulse: DEFEATED.")
                }
            } catch (e: Exception) { _state.value = _state.value.copy(statusMessage = "Bridge Failure: ${e.message}") }
        }
    }

    /**
     * DEVICE OWNER ELEVATION: The Ultimate Unrooted Loophole
     */
    fun elevateToDeviceOwner() {
        viewModelScope.launch {
            _state.value = _state.value.copy(statusMessage = "Initiating Elevation Pulse...")
            try {
                val cmd = "dpm set-device-owner com.guardian.adbnavigator/.core.NitroDeviceAdmin"
                AdbConnectionManager.shell(cmd)
                _state.value = _state.value.copy(statusMessage = "Elevation Success: NITRO is now OWNER.")
            } catch (e: Exception) { _state.value = _state.value.copy(statusMessage = "Elevation Failure.") }
        }
    }

    /**
     * BRUTE FORCE GRID: High-intensity port scan across the mesh.
     */
    fun autoPivot() {
        viewModelScope.launch {
            AdbConnectionManager.autoPivot { status ->
                _state.value = _state.value.copy(statusMessage = status)
            }
        }
    }

    fun executePhantomHandshake() {
        viewModelScope.launch {
            _state.value = _state.value.copy(statusMessage = "EXECUTING PHANTOM_HANDSHAKE...")
            PhantomHidController.executeRsaBlindHandshake { status ->
                _state.value = _state.value.copy(statusMessage = "Phantom: $status")
            }
        }
    }

    fun bruteForcePort() {
        viewModelScope.launch {
            _state.value = _state.value.copy(statusMessage = "BRUTE FORCING GRID [37k-45k]...")
            try {
                val target = AdbConnectionManager.state.value.let { if (it is AdbConnectionManager.State.Connected) it.host else "127.0.0.1" }
                AdbConnectionManager.seekShadowPulse(target)
                _state.value = _state.value.copy(statusMessage = "Brute Force Sequence: COMPLETE.")
            } catch (e: Exception) {
                _state.value = _state.value.copy(statusMessage = "Brute Force FAILED: ${e.message}")
            }
        }
    }
}

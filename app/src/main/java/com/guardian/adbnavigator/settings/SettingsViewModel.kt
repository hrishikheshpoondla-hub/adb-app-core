// ============================================================
// settings/SettingsViewModel.kt (PC-Less Evolution - RESTORED)
// ============================================================
package com.guardian.adbnavigator.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import com.guardian.adbnavigator.unlock.PinUnlockManager
import com.guardian.adbnavigator.voice.CommandResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.util.Log

class SettingsViewModel : ViewModel() {

    data class SettingsState(
        val pin: IntArray = intArrayOf(),
        val coords: Map<Int, PinUnlockManager.Point> = emptyMap(),
        val isConnected: Boolean = false,
        val isRefreshingApps: Boolean = false,
        val pairResult: String = "",
        val publicKey: String = "No Identity Forged",
        val authPushStatus: String = "Idle"
    )

    private val _isRefreshingApps = MutableStateFlow(false)
    private val _pairResult = MutableStateFlow("Ready for Bridge Pulse")
    private val _authPushStatus = MutableStateFlow("Idle")

    val state: StateFlow<SettingsState> = combine(
        PinUnlockManager.pin,
        PinUnlockManager.coords,
        AdbConnectionManager.state,
        _isRefreshingApps,
        _pairResult
    ) { pin, coords, adbState, refreshing, pairRes ->
        SettingsState(
            pin = pin,
            coords = coords,
            isConnected = adbState is AdbConnectionManager.State.Connected,
            isRefreshingApps = refreshing,
            pairResult = pairRes,
            publicKey = AdbConnectionManager.getPublicKey() ?: "Identity Missing",
            authPushStatus = _authPushStatus.value
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsState())

    init {
        refreshStats()
    }

    /** 
     * THE NITRO PAIR PULSE:
     * (Placeholder for future Wireless Pairing Bridge)
     */
    /** 
     * THE NITRO PAIR PULSE (Android 11+ Handshake)
     */
    fun pairDevice(host: String, port: Int, code: String) {
        viewModelScope.launch {
            _pairResult.value = "Engaging Pulse Handshake... Standby."
            val success = AdbConnectionManager.pair(host, port, code)
            _pairResult.value = if (success) "Pairing SUCCESS. Sir/Ma'am." else "Pairing FAILED (Check code/port). Sir/Ma'am."
        }
    }

    fun refreshStats() {
        viewModelScope.launch {
            if (AdbConnectionManager.isConnected) {
                _isRefreshingApps.value = true
                CommandResolver.refreshAppCache()
                _isRefreshingApps.value = false
            }
        }
    }

    fun resetToDefaults() {
        PinUnlockManager.loadDefaults()
    }

    fun forgeNewIdentity() {
        viewModelScope.launch {
            _authPushStatus.value = "Forging..."
            AdbConnectionManager.forgeIdentity()
            _authPushStatus.value = "Identity Forged. Sir/Ma'am."
        }
    }

    fun pushIdentityToTarget() {
        viewModelScope.launch {
            _authPushStatus.value = "Injecting..."
            val success = AdbConnectionManager.pushAuthToTarget()
            _authPushStatus.value = if (success) "Auth Injected!" else "Push Failed (Root Required?)"
        }
    }
}

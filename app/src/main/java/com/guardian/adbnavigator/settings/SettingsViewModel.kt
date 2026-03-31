// ============================================================
// settings/SettingsViewModel.kt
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

class SettingsViewModel : ViewModel() {

    data class SettingsState(
        val pin: IntArray = intArrayOf(0, 0, 0, 0),
        val coords: Map<Int, PinUnlockManager.Point> = emptyMap(),
        val isConnected: Boolean = false,
        val batteryLevel: String = "Unknown",
        val isRefreshingApps: Boolean = false
    )

    private val _isRefreshingApps = MutableStateFlow(false)

    // Bridge state from manager to UI
    val state: StateFlow<SettingsState> = combine(
        PinUnlockManager.pin,
        PinUnlockManager.coords,
        AdbConnectionManager.state,
        _isRefreshingApps
    ) { pin, coords, adbState, refreshing ->
        SettingsState(
            pin = pin,
            coords = coords,
            isConnected = adbState is AdbConnectionManager.State.Connected,
            isRefreshingApps = refreshing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsState())

    init {
        refreshStats()
    }

    fun refreshStats() {
        viewModelScope.launch {
            if (AdbConnectionManager.isConnected) {
                // Background refresh of apps for voice resolver
                _isRefreshingApps.value = true
                CommandResolver.refreshAppCache()
                _isRefreshingApps.value = false
            }
        }
    }

    fun updatePin(newPin: IntArray) {
        PinUnlockManager.setPin(newPin)
    }

    fun calibrateDigit(digit: Int, x: Int, y: Int) {
        PinUnlockManager.calibrateDigit(digit, x, y)
    }

    fun resetToDefaults() {
        PinUnlockManager.loadDefaults()
    }
}

// ============================================================
// antigravity/AntiGravityViewModel.kt
// ============================================================
package com.guardian.adbnavigator.antigravity

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * ViewModel for the AntiGravity gesture pad.
 * Owns config, engine, and all ADB dispatch logic.
 */
class AntiGravityViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "AntiGravityVM"
    }

    data class State(
        val isActive: Boolean = true,
        val lastGesture: String = "Ready",
        val lastGestureIcon: String = "👆",
        val config: AntiGravityConfig = AntiGravityConfig(),
        val isConnected: Boolean = false,
        val errorMessage: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var config = AntiGravityConfig.load(application)

    val engine: GesturePadEngine = GesturePadEngine(
        config = config,
        density = application.resources.displayMetrics.density
    )

    // Per-key throttle map: tracks last-fire timestamps
    private val throttleMap = ConcurrentHashMap<String, Long>()

    // Pending single-tap job (for double-tap disambiguation)
    private var pendingSingleTapJob: Job? = null
    private var lastTapMs: Long = 0L

    init {
        // Monitor ADB connection state
        viewModelScope.launch {
            AdbConnectionManager.state.collect { adbState ->
                _state.update {
                    it.copy(isConnected = adbState is AdbConnectionManager.State.Connected)
                }
            }
        }
    }

    fun updateConfig(newConfig: AntiGravityConfig) {
        config = newConfig
        _state.update { it.copy(config = newConfig) }
    }

    fun setActive(active: Boolean) {
        _state.update { it.copy(isActive = active) }
    }

    // ── Called by the UI on gesture events ────────────────────

    fun onSingleTap() {
        val now = System.currentTimeMillis()
        if (now - lastTapMs <= config.doubleTapIntervalMs) {
            // Double tap detected — cancel pending single tap, fire double tap
            pendingSingleTapJob?.cancel()
            pendingSingleTapJob = null
            lastTapMs = 0L
            onDoubleTap()
            return
        }
        lastTapMs = now
        // Delay single tap dispatch to allow double-tap detection
        pendingSingleTapJob = viewModelScope.launch {
            delay(config.doubleTapIntervalMs)
            val centerX = config.targetScreenWidth / 2
            val centerY = config.targetScreenHeight / 2
            dispatch("input tap $centerX $centerY", "Tap", "👆")
        }
    }

    fun onDoubleTap() {
        val centerX = config.targetScreenWidth / 2
        val centerY = config.targetScreenHeight / 2
        viewModelScope.launch {
            dispatch("input tap $centerX $centerY", "Double Tap", "👆👆")
            delay(50) // small gap between taps
            dispatch("input tap $centerX $centerY", "Double Tap", "👆👆")
        }
    }

    fun onLongPress() {
        val centerX = config.targetScreenWidth / 2
        val centerY = config.targetScreenHeight / 2
        val cmd = engine.buildLongPressCommand(centerX, centerY)
        viewModelScope.launch {
            dispatch(cmd, "Long Press", "👇")
        }
    }

    fun onDragScroll(direction: SwipeDirection, speed: SwipeSpeed) {
        if (direction == SwipeDirection.NONE) return
        val key = "scroll_${direction.name.lowercase()}"
        throttled(key, config.continuousScrollIntervalMs) {
            val cmd = engine.buildScrollCommand(direction, speed)
            if (cmd.isNotEmpty()) {
                val speedLabel = speed.name.lowercase()
                val capitalizedSpeed = if (speedLabel.isNotEmpty()) speedLabel.substring(0, 1).uppercase() + speedLabel.substring(1) else ""
                dispatch(cmd, "$capitalizedSpeed Scroll ${direction.name}", directionIcon(direction))
            }
        }
    }

    fun onTwoFingerSwipe(direction: SwipeDirection) {
        viewModelScope.launch {
            when (direction) {
                SwipeDirection.UP -> dispatch("input keyevent 4", "Back", "◀")
                SwipeDirection.DOWN -> dispatch("input keyevent 3", "Home", "⌂")
                else -> { /* two-finger left/right not mapped */ }
            }
        }
    }

    fun onTwoFingerTap() {
        viewModelScope.launch {
            dispatch("input keyevent 187", "Recents", "⊞")
        }
    }

    fun onThreeFingerTap() {
        viewModelScope.launch {
            dispatch("screencap -p /sdcard/ag_snap.png", "Screenshot", "📸")
        }
    }

    fun onEdgeSwipe(edge: EdgeZone) {
        viewModelScope.launch {
            when (edge) {
                EdgeZone.LEFT -> dispatch("input keyevent 4", "Edge Back", "◀")
                EdgeZone.BOTTOM -> dispatch("input keyevent 3", "Edge Home", "⌂")
                EdgeZone.NONE -> { /* no-op */ }
            }
        }
    }

    // Quick key helpers (for bottom bar buttons)
    fun onBackKey() {
        viewModelScope.launch { dispatch("input keyevent 4", "Back", "◀") }
    }

    fun onHomeKey() {
        viewModelScope.launch { dispatch("input keyevent 3", "Home", "⌂") }
    }

    fun onRecentsKey() {
        viewModelScope.launch { dispatch("input keyevent 187", "Recents", "⊞") }
    }

    fun onVolumeUp() {
        viewModelScope.launch { dispatch("input keyevent 24", "Vol+", "🔊") }
    }

    fun onVolumeDown() {
        viewModelScope.launch { dispatch("input keyevent 25", "Vol−", "🔉") }
    }

    fun onPowerKey() {
        viewModelScope.launch { dispatch("input keyevent 26", "Power", "⏻") }
    }

    fun onScreenshot() {
        onThreeFingerTap()
    }

    fun onUnlockKey() {
        viewModelScope.launch(Dispatchers.IO) {
            // Use the user-configured PIN from Settings instead of a hardcoded value
            val pin = com.guardian.adbnavigator.unlock.PinUnlockManager.pin.value
            AdbConnectionManager.pinUnlock(pin)
        }
    }

    // ── ADB helpers (private) ─────────────────────────────────

    private fun dispatch(cmd: String, gestureName: String, icon: String) {
        if (!_state.value.isActive) return
        if (!AdbConnectionManager.isConnected) {
            _state.update { it.copy(errorMessage = "Not connected", lastGesture = "⚠ Not connected", lastGestureIcon = "⚠") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (cmd.startsWith("input keyevent ")) {
                    val code = cmd.substringAfter("input keyevent ").trim()
                    AdbConnectionManager.monkeyKey(code)
                } else {
                    AdbConnectionManager.shell(cmd)
                }
                
                _state.update {
                    it.copy(
                        lastGesture = gestureName,
                        lastGestureIcon = icon,
                        errorMessage = null
                    )
                }
                Log.d(TAG, "Dispatched: $cmd ($gestureName)")
            } catch (e: Exception) {
                val msg = e.message ?: "ADB command failed"
                _state.update { it.copy(errorMessage = msg, lastGesture = "⚠ Error", lastGestureIcon = "⚠") }
                Log.e(TAG, "ADB error: $msg", e)
            }
        }
    }

    private fun throttled(key: String, intervalMs: Long, block: suspend () -> Unit) {
        val now = System.currentTimeMillis()
        val lastFire = throttleMap[key] ?: 0L
        if (now - lastFire < intervalMs) return
        throttleMap[key] = now
        viewModelScope.launch(Dispatchers.IO) {
            block()
        }
    }

    private fun directionIcon(direction: SwipeDirection): String = when (direction) {
        SwipeDirection.UP -> "⬆"
        SwipeDirection.DOWN -> "⬇"
        SwipeDirection.LEFT -> "⬅"
        SwipeDirection.RIGHT -> "➡"
        SwipeDirection.NONE -> "•"
    }
}

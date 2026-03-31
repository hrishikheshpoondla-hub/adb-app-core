// ============================================================
// unlock/PinUnlockManager.kt (Thread-Safe & Calibratable)
// ============================================================
package com.guardian.adbnavigator.unlock

import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Nitro PIN Unlock Manager.
 * Stores PIN + per-digit tap coordinates (from your calibration).
 */
object PinUnlockManager {

    data class Point(val x: Int, val y: Int)

    // ── PIN config ────────────────────────────────────────────
    private val _pin = MutableStateFlow(intArrayOf(1, 3, 0, 9, 0, 6))
    val pin: StateFlow<IntArray> = _pin.asStateFlow()

    // ── Coordinate map (digit → tap position) ─────────────────
    private val _coords = MutableStateFlow(mutableMapOf(
        0 to Point(536, 1785),
        1 to Point(284, 1096),
        2 to Point(536, 1096),
        3 to Point(791, 1134),
        4 to Point(284, 1343),
        5 to Point(536, 1343),
        6 to Point(785, 1343),
        7 to Point(284, 1582),
        8 to Point(536, 1582),
        9 to Point(797, 1582)
    ))
    val coords: StateFlow<Map<Int, Point>> = _coords.asStateFlow()

    // ── Public API ────────────────────────────────────────────

    /** Update the PIN from UI settings */
    fun setPin(digits: IntArray) {
        _pin.value = digits
    }

    /** Update a single digit coordinate (from visual calibration) */
    fun calibrateDigit(digit: Int, x: Int, y: Int) {
        val current = _coords.value.toMutableMap()
        current[digit] = Point(x, y)
        _coords.value = current
    }

    /**
     * Reset coordinates to target Samsung defaults
     */
    fun loadDefaults() {
        _coords.value = mutableMapOf(
            0 to Point(536, 1785),
            1 to Point(284, 1096),
            2 to Point(536, 1096),
            3 to Point(791, 1134),
            4 to Point(284, 1343),
            5 to Point(536, 1343),
            6 to Point(785, 1343),
            7 to Point(284, 1582),
            8 to Point(536, 1582),
            9 to Point(797, 1582)
        )
    }

    /**
     * Full unlock sequence using current PIN pulse
     */
    suspend fun unlock() = withContext(Dispatchers.IO) {
        AdbConnectionManager.pinUnlock(_pin.value)
    }

    /**
     * Get the current calibration map as a point list
     */
    fun getCalibrationMap(): Map<Int, Point> = _coords.value
}

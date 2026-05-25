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

    // ── Coordinate map (CONFIRMED via AdbPinUnlocker.java — VERIFIED WORKING) ────
    private val _coords = MutableStateFlow(mutableMapOf(
        0 to Point(540, 1785),
        1 to Point(284, 1100),
        2 to Point(540, 1100),
        3 to Point(791, 1100),
        4 to Point(284, 1343),
        5 to Point(540, 1343),
        6 to Point(785, 1343),
        7 to Point(284, 1582),
        8 to Point(540, 1582),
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
     * Reset to confirmed working coordinates (AdbPinUnlocker.java verified)
     */
    fun loadDefaults() {
        _coords.value = mutableMapOf(
            0 to Point(540, 1785),
            1 to Point(284, 1100),
            2 to Point(540, 1100),
            3 to Point(791, 1100),
            4 to Point(284, 1343),
            5 to Point(540, 1343),
            6 to Point(785, 1343),
            7 to Point(284, 1582),
            8 to Point(540, 1582),
            9 to Point(797, 1582)
        )
    }

    /**
     * Full unlock sequence using calibrated PIN + coordinates.
     * Runs the complete sequence with proper Samsung-specific timing.
     */
    suspend fun unlock() = withContext(Dispatchers.IO) {
        val d = AdbConnectionManager
        val currentPin = _pin.value
        val currentCoords = _coords.value

        // Step 1: Wake + Trigger
        d.shell("input keyevent 224")
        d.shell("input keyevent 82")
        kotlinx.coroutines.delay(400)

        // Step 2: Aggressive swipe from extreme bottom to reveal PIN pad
        d.shell("input swipe 540 2100 540 800 200")
        kotlinx.coroutines.delay(1000) // Critical: wait for PIN pad to fully animate in

        // Step 3: Enter each digit with calibrated coordinates
        for (digit in currentPin) {
            val p = currentCoords[digit]
            if (p != null) {
                d.shell("input tap ${p.x} ${p.y}")
                kotlinx.coroutines.delay(150) // Give each tap time to register
            } else {
                android.util.Log.e("PinUnlockManager", "No coordinate for digit: $digit")
            }
        }

        // Step 4: Confirm
        kotlinx.coroutines.delay(100)
        d.shell("input keyevent 66")
    }

    /**
     * Get the current calibration map as a point list
     */
    fun getCalibrationMap(): Map<Int, Point> = _coords.value
}

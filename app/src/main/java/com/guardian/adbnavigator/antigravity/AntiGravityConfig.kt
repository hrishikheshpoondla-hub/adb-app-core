// ============================================================
// antigravity/AntiGravityConfig.kt
// ============================================================
package com.guardian.adbnavigator.antigravity

import android.content.Context
import android.content.SharedPreferences

/**
 * Configuration for the AntiGravity gesture pad.
 * All thresholds, distances, and timing values are stored here.
 */
data class AntiGravityConfig(
    // Scroll
    val slowScrollSwipePx: Int = 400,
    val fastScrollSwipePx: Int = 900,
    val scrollSwipeDurationMs: Int = 180,
    val flingVelocityThresholdDp: Float = 600f,

    // Gesture detection
    val tapMaxMovementDp: Float = 8f,
    val tapMaxDurationMs: Long = 200L,
    val longPressThresholdMs: Long = 600L,
    val doubleTapIntervalMs: Long = 300L,
    val edgeSwipeZoneLeftDp: Float = 40f,
    val edgeSwipeZoneBottomDp: Float = 60f,
    val twoFingerTapMaxMs: Long = 250L,

    // Throttle
    val continuousScrollIntervalMs: Long = 80L,

    // Target screen dimensions (used to map tap positions)
    val targetScreenWidth: Int = 1080,
    val targetScreenHeight: Int = 2400,

    // Pad appearance
    val showRippleOnGesture: Boolean = true,
    val showGestureLabel: Boolean = true,
    val padOpacity: Float = 1.0f
) {
    companion object {
        private const val PREFS_NAME = "antigravity_config"

        fun load(context: Context): AntiGravityConfig {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return AntiGravityConfig(
                slowScrollSwipePx = prefs.getInt("slowScrollSwipePx", 400),
                fastScrollSwipePx = prefs.getInt("fastScrollSwipePx", 900),
                scrollSwipeDurationMs = prefs.getInt("scrollSwipeDurationMs", 180),
                flingVelocityThresholdDp = prefs.getFloat("flingVelocityThresholdDp", 600f),
                tapMaxMovementDp = prefs.getFloat("tapMaxMovementDp", 8f),
                tapMaxDurationMs = prefs.getLong("tapMaxDurationMs", 200L),
                longPressThresholdMs = prefs.getLong("longPressThresholdMs", 600L),
                doubleTapIntervalMs = prefs.getLong("doubleTapIntervalMs", 300L),
                edgeSwipeZoneLeftDp = prefs.getFloat("edgeSwipeZoneLeftDp", 40f),
                edgeSwipeZoneBottomDp = prefs.getFloat("edgeSwipeZoneBottomDp", 60f),
                twoFingerTapMaxMs = prefs.getLong("twoFingerTapMaxMs", 250L),
                continuousScrollIntervalMs = prefs.getLong("continuousScrollIntervalMs", 80L),
                targetScreenWidth = prefs.getInt("targetScreenWidth", 1080),
                targetScreenHeight = prefs.getInt("targetScreenHeight", 2400),
                showRippleOnGesture = prefs.getBoolean("showRippleOnGesture", true),
                showGestureLabel = prefs.getBoolean("showGestureLabel", true),
                padOpacity = prefs.getFloat("padOpacity", 1.0f)
            )
        }

        fun AntiGravityConfig.save(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().apply {
                putInt("slowScrollSwipePx", slowScrollSwipePx)
                putInt("fastScrollSwipePx", fastScrollSwipePx)
                putInt("scrollSwipeDurationMs", scrollSwipeDurationMs)
                putFloat("flingVelocityThresholdDp", flingVelocityThresholdDp)
                putFloat("tapMaxMovementDp", tapMaxMovementDp)
                putLong("tapMaxDurationMs", tapMaxDurationMs)
                putLong("longPressThresholdMs", longPressThresholdMs)
                putLong("doubleTapIntervalMs", doubleTapIntervalMs)
                putFloat("edgeSwipeZoneLeftDp", edgeSwipeZoneLeftDp)
                putFloat("edgeSwipeZoneBottomDp", edgeSwipeZoneBottomDp)
                putLong("twoFingerTapMaxMs", twoFingerTapMaxMs)
                putLong("continuousScrollIntervalMs", continuousScrollIntervalMs)
                putInt("targetScreenWidth", targetScreenWidth)
                putInt("targetScreenHeight", targetScreenHeight)
                putBoolean("showRippleOnGesture", showRippleOnGesture)
                putBoolean("showGestureLabel", showGestureLabel)
                putFloat("padOpacity", padOpacity)
                apply()
            }
        }
    }
}

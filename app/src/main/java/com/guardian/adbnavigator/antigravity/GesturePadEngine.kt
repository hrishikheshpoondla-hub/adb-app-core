// ============================================================
// antigravity/GesturePadEngine.kt
// ============================================================
package com.guardian.adbnavigator.antigravity

import kotlin.math.abs

/**
 * Pure gesture math engine. No Android UI or ADB dependencies.
 * Fully unit-testable. Converts raw touch data into classified gestures
 * and builds ADB commands.
 */
class GesturePadEngine(val config: AntiGravityConfig, private val density: Float) {

    // ── Converts dp threshold to pixels using screen density ───
    fun dpToPx(dp: Float): Float = dp * density

    // ── Direction from a drag delta ────────────────────────────
    fun detectDirection(dx: Float, dy: Float): SwipeDirection {
        val absDx = abs(dx)
        val absDy = abs(dy)
        // Minimum movement threshold to avoid spurious classification
        val minMove = dpToPx(config.tapMaxMovementDp)
        if (absDx < minMove && absDy < minMove) return SwipeDirection.NONE

        return if (absDy >= absDx) {
            // Vertical dominant
            if (dy < 0) SwipeDirection.UP else SwipeDirection.DOWN
        } else {
            // Horizontal dominant
            if (dx < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT
        }
    }

    // ── Velocity classification ────────────────────────────────
    fun classifyVelocity(velocityDpPerSec: Float): SwipeSpeed {
        return if (abs(velocityDpPerSec) >= config.flingVelocityThresholdDp) {
            SwipeSpeed.FAST
        } else {
            SwipeSpeed.SLOW
        }
    }

    // ── Tap vs long press vs drag classification ───────────────
    fun classifyGesture(totalMovementPx: Float, durationMs: Long): GestureClass {
        val tapMaxPx = dpToPx(config.tapMaxMovementDp)
        return when {
            totalMovementPx <= tapMaxPx && durationMs <= config.tapMaxDurationMs -> GestureClass.TAP
            totalMovementPx <= tapMaxPx && durationMs >= config.longPressThresholdMs -> GestureClass.LONG_PRESS
            else -> GestureClass.DRAG
        }
    }

    // ── Edge zone detection ────────────────────────────────────
    fun detectEdgeZone(downX: Float, downY: Float, viewW: Float, viewH: Float): EdgeZone {
        val leftEdgePx = dpToPx(config.edgeSwipeZoneLeftDp)
        val bottomEdgePx = dpToPx(config.edgeSwipeZoneBottomDp)
        return when {
            downX <= leftEdgePx -> EdgeZone.LEFT
            downY >= viewH - bottomEdgePx -> EdgeZone.BOTTOM
            else -> EdgeZone.NONE
        }
    }

    // ── ADB swipe command builder ──────────────────────────────
    fun buildScrollCommand(
        direction: SwipeDirection,
        speed: SwipeSpeed,
        targetW: Int = config.targetScreenWidth,
        targetH: Int = config.targetScreenHeight
    ): String {
        val centerX = targetW / 2
        val centerY = targetH / 2
        val distance = if (speed == SwipeSpeed.FAST) config.fastScrollSwipePx else config.slowScrollSwipePx
        val duration = config.scrollSwipeDurationMs

        return when (direction) {
            SwipeDirection.UP -> {
                val startY = centerY + distance / 2
                val endY = centerY - distance / 2
                "input swipe $centerX $startY $centerX $endY $duration"
            }
            SwipeDirection.DOWN -> {
                val startY = centerY - distance / 2
                val endY = centerY + distance / 2
                "input swipe $centerX $startY $centerX $endY $duration"
            }
            SwipeDirection.LEFT -> {
                val startX = centerX + distance / 2
                val endX = centerX - distance / 2
                "input swipe $startX $centerY $endX $centerY $duration"
            }
            SwipeDirection.RIGHT -> {
                val startX = centerX - distance / 2
                val endX = centerX + distance / 2
                "input swipe $startX $centerY $endX $centerY $duration"
            }
            SwipeDirection.NONE -> ""
        }
    }

    // ── ADB long press command ─────────────────────────────────
    fun buildLongPressCommand(targetX: Int, targetY: Int): String {
        return "input swipe $targetX $targetY $targetX $targetY 800"
    }
}

// ── Enums ──────────────────────────────────────────────────────
enum class SwipeDirection { UP, DOWN, LEFT, RIGHT, NONE }
enum class SwipeSpeed { SLOW, FAST }
enum class GestureClass { TAP, LONG_PRESS, DRAG }
enum class EdgeZone { LEFT, BOTTOM, NONE }

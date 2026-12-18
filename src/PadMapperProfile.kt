package com.zyz4.gkme

import kotlin.math.hypot

/** Eight independent 8-second tap cycles; hold emits only the key selected on the press edge. */
internal class DirectionCycle {
    private val firstAt = LongArray(8) { -1 }
    private val activeKey = IntArray(8)

    fun key(index: Int, down: Boolean, nowMs: Long): Int {
        if (!down) {
            activeKey[index] = 0
            return 0
        }
        if (activeKey[index] == 0) {
            val age = nowMs - firstAt[index]
            val isSecond = firstAt[index] >= 0 && age in 0L..8000L
            activeKey[index] = if (isSecond) 0x2c else when(index) { 4, 6 -> 0x14; 5, 7 -> 0x08; else -> 0x1e + index }
            firstAt[index] = if (isSecond) -1 else nowMs
        }
        return activeKey[index]
    }

    fun reset() {
        firstAt.fill(-1)
        activeKey.fill(0)
    }
}

internal class StickRamp {
    private var horizontal = 0
    fun leftKey(x: Float, y: Float): Int {
        val ax = kotlin.math.abs(x)
        val ay = kotlin.math.abs(y)
        val key = if (x < 0f) 0x0d else 0x0e
        horizontal = when {
            horizontal == key && ax >= 0.32f && ax > ay -> key
            ax >= 0.55f && ax > 1.2f * ay -> key
            else -> 0
        }
        return horizontal
    }
    fun resetLeft() { horizontal = 0 }
    fun vertical(x: Float, y: Float): Float =
        if (horizontal == 0 && kotlin.math.abs(y) >= kotlin.math.abs(x)) y else 0f

    // Protocol uses 120 units per wheel detent. Speed depends only on deflection.
    fun scroll(y: Float, dt: Float): Float {
        val magnitude = kotlin.math.abs(y)
        if (magnitude <= 0.20f) return 0f
        val x = ((magnitude - 0.20f) / 0.80f).coerceAtMost(1f)
        val rate = 1f + 44f * x * x
        return (if (y > 0f) -1f else 1f) * (120f * rate * dt).coerceIn(0f, 240f)
    }
    private var held = 0f
    private var prevX = 0f
    private var prevY = 0f

    @Synchronized fun reset() {
        held = 0f
        prevX = 0f
        prevY = 0f
    }

    @Synchronized fun delta(x: Float, y: Float, seconds: Float, sensitivity: Float): Pair<Float, Float> {
        val dt = seconds.coerceIn(0f, 0.05f)
        val length = hypot(x, y)
        if (length <= 0.168f) {
            reset()
            return 0f to 0f
        }
        val ux = x / length
        val uy = y / length
        val atEdge = length >= 0.96f
        val continues = (prevX * ux + prevY * uy) >= 0.5f
        held = if (atEdge && continues) (held + dt).coerceAtMost(0.8f) else 0f
        prevX = if (atEdge) ux else 0f
        prevY = if (atEdge) uy else 0f
        val t = ((held - 0.25f) / 0.55f).coerceIn(0f, 1f)
        val smooth = t * t * t * (10f + t * (-15f + 6f * t))
        val r = ((length.coerceAtMost(1f) - 0.168f) / 0.832f).coerceIn(0f, 1f)
        val distance = r * r * r * (540f + 1160f * smooth) * sensitivity * dt
        return ux * distance to uy * distance
    }
}


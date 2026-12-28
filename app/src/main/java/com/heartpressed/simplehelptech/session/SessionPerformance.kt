package com.heartpressed.simplehelptech.session

enum class SessionStatBand {
    NEUTRAL,
    GOOD,
    FAIR,
    POOR,
}

/**
 * Display-only quality bands for the session statistics pill.
 * These values never change grab quality, retries, or connection behaviour.
 */
object SessionStatThresholds {
    const val LATENCY_GOOD_UNDER_MS = 100
    const val LATENCY_FAIR_THROUGH_MS = 250
    const val FPS_GOOD_AT_LEAST = 8.0
    const val FPS_FAIR_AT_LEAST = 3.0
    const val FPS_POOR_AT_MOST = 2.0
    const val ACTIVE_USE_WINDOW_MS = 2_000L
    const val FRAME_WINDOW_MS = 1_000L

    fun latencyBand(latencyMs: Int?): SessionStatBand {
        if (latencyMs == null || latencyMs <= 0) return SessionStatBand.NEUTRAL
        if (latencyMs < LATENCY_GOOD_UNDER_MS) return SessionStatBand.GOOD
        if (latencyMs <= LATENCY_FAIR_THROUGH_MS) return SessionStatBand.FAIR
        return SessionStatBand.POOR
    }

    fun frameRateBand(framesPerSecond: Double?, activeUse: Boolean): SessionStatBand {
        if (framesPerSecond == null) return SessionStatBand.NEUTRAL
        if (framesPerSecond >= FPS_GOOD_AT_LEAST) return SessionStatBand.GOOD
        if (framesPerSecond >= FPS_FAIR_AT_LEAST) return SessionStatBand.FAIR
        // 2 fps and below is poor while the technician is driving the remote screen.
        // The same reading stays neutral when the session is idle, because a still desktop
        // often produces few frames even on a healthy link.
        return if (activeUse) SessionStatBand.POOR else SessionStatBand.NEUTRAL
    }
}

data class SessionPerformance(
    val framesPerSecond: Double? = null,
    val latencyMs: Int? = null,
    val activeUse: Boolean = false,
) {
    val latencyText: String
        get() = latencyMs?.let { "$it ms" } ?: "— ms"

    val frameRateText: String
        get() = framesPerSecond?.let { "${it.toInt()} fps" } ?: "— fps"

    val pillTitle: String
        get() = "$latencyText · $frameRateText"

    val latencyBand: SessionStatBand
        get() = SessionStatThresholds.latencyBand(latencyMs)

    val frameRateBand: SessionStatBand
        get() = SessionStatThresholds.frameRateBand(framesPerSecond, activeUse)
}

/**
 * Counts frames and input-to-frame latency from events the session already receives.
 * There is no timer and no extra network request.
 */
class SessionPerformanceTracker {
    private val frameTimes = ArrayDeque<Long>()
    private var pendingInputAtMs: Long? = null
    private var lastInputAtMs: Long? = null
    private var latencyMs: Int? = null
    private var framesPerSecond: Double? = null
    private var sawFrame = false

    fun reset() {
        frameTimes.clear()
        pendingInputAtMs = null
        lastInputAtMs = null
        latencyMs = null
        framesPerSecond = null
        sawFrame = false
    }

    fun noteInput(nowMs: Long = System.currentTimeMillis()): SessionPerformance {
        pendingInputAtMs = nowMs
        lastInputAtMs = nowMs
        return snapshot(nowMs)
    }

    fun noteFrame(nowMs: Long = System.currentTimeMillis()): SessionPerformance {
        sawFrame = true
        frameTimes.addLast(nowMs)
        while (frameTimes.isNotEmpty() && nowMs - frameTimes.first() > SessionStatThresholds.FRAME_WINDOW_MS) {
            frameTimes.removeFirst()
        }
        framesPerSecond = frameTimes.size.toDouble()
        pendingInputAtMs?.let { inputAt ->
            latencyMs = maxOf((nowMs - inputAt).toInt(), 1)
            pendingInputAtMs = null
        }
        return snapshot(nowMs)
    }

    fun snapshot(nowMs: Long = System.currentTimeMillis()): SessionPerformance {
        val lastInput = lastInputAtMs
        val activeUse = lastInput != null && nowMs - lastInput <= SessionStatThresholds.ACTIVE_USE_WINDOW_MS
        return SessionPerformance(
            framesPerSecond = if (sawFrame) framesPerSecond else null,
            latencyMs = latencyMs,
            activeUse = activeUse,
        )
    }
}

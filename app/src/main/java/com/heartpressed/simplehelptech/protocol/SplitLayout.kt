package com.heartpressed.simplehelptech.protocol

object SplitLayout {
    const val MIN_FRACTION = 0.22f
    const val MAX_FRACTION = 0.78f
    const val DEFAULT_FRACTION = 0.58f

    fun clamp(fraction: Float): Float = fraction.coerceIn(MIN_FRACTION, MAX_FRACTION)

    fun desktopFraction(current: Float, deltaPx: Float, totalPx: Float): Float {
        if (totalPx <= 1f) return clamp(current)
        return clamp(current + deltaPx / totalPx)
    }
}

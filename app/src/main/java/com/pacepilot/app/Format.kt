package com.pacepilot.app

import kotlin.math.roundToInt

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

fun formatKm(meters: Double): String = "%.2f".format(meters / 1000.0)

/** Average pace in min/km, or "--:--" when there isn't enough distance yet. */
fun formatPace(durationMs: Long, meters: Double): String {
    if (meters < 10) return "--:--"
    val secPerKm = (durationMs / 1000.0) / (meters / 1000.0)
    val total = secPerKm.roundToInt()
    return "%d:%02d".format(total / 60, total % 60)
}

fun formatSpeedKmh(durationMs: Long, meters: Double): String {
    if (durationMs <= 0) return "0.0"
    return "%.1f".format((meters / 1000.0) / (durationMs / 3600000.0))
}

/** Current pace in min/km from a speed in m/s. */
fun paceFromSpeed(speedMs: Float): String {
    if (speedMs < 0.5f) return "--:--"
    val total = (1000f / speedMs).roundToInt()
    if (total > 3599) return "--:--"
    return "%d:%02d".format(total / 60, total % 60)
}

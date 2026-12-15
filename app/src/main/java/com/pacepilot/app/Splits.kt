package com.pacepilot.app

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Split(val index: Int, val meters: Double, val ms: Long)

fun haversineM(a: RunPoint, b: RunPoint): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}

/**
 * Per-kilometre splits from the GPS points. Gaps longer than 10 s (pauses, GPS loss)
 * count for neither time nor distance. A last partial split is kept if it is 50 m or more.
 */
fun computeSplits(points: List<RunPoint>): List<Split> {
    val out = mutableListOf<Split>()
    var cumM = 0.0
    var movingMs = 0L
    var splitStartMs = 0L
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val dt = b.time - a.time
        if (dt <= 0 || dt > 10_000) continue
        val d = haversineM(a, b)
        if (d <= 0.0) {
            movingMs += dt
            continue
        }
        val prevCum = cumM
        val prevMs = movingMs
        cumM += d
        movingMs += dt
        while (cumM >= (out.size + 1) * 1000.0) {
            val boundary = (out.size + 1) * 1000.0
            val frac = (boundary - prevCum) / d
            val msAtBoundary = prevMs + (dt * frac).toLong()
            out.add(Split(out.size + 1, 1000.0, msAtBoundary - splitStartMs))
            splitStartMs = msAtBoundary
        }
    }
    val tail = cumM - out.size * 1000.0
    if (tail >= 50.0) out.add(Split(out.size + 1, tail, movingMs - splitStartMs))
    return out
}

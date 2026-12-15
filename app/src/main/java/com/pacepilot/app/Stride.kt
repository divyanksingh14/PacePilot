package com.pacepilot.app

enum class Gait { WALK, RUN }

const val RUN_CADENCE_SPM = 140.0

fun cadenceSpm(steps: Int, durationMs: Long): Double =
    if (durationMs <= 0) 0.0 else steps / (durationMs / 60000.0)

fun gaitOf(steps: Int, durationMs: Long): Gait =
    if (cadenceSpm(steps, durationMs) >= RUN_CADENCE_SPM) Gait.RUN else Gait.WALK

data class StrideModel(val walkM: Double?, val runM: Double?, val walkRuns: Int, val runRuns: Int)

data class Estimate(val meters: Double, val gait: Gait, val strideM: Double)

/** Stride = total GPS distance / total steps, per gait, over runs with enough data. */
fun buildStrideModel(workouts: List<Workout>): StrideModel {
    val good = workouts.filter { it.steps >= 100 && it.distanceM >= 200 }
    fun calc(g: Gait): Pair<Double?, Int> {
        val list = good.filter { gaitOf(it.steps, it.durationMs) == g }
        val steps = list.sumOf { it.steps }
        return if (steps == 0) Pair(null, 0) else Pair(list.sumOf { it.distanceM } / steps, list.size)
    }
    val (w, wn) = calc(Gait.WALK)
    val (r, rn) = calc(Gait.RUN)
    return StrideModel(w, r, wn, rn)
}

/** Returns null when no stride has been learned for that gait yet (never guesses). */
fun estimateDistance(steps: Int, durationMs: Long, model: StrideModel): Estimate? {
    val g = gaitOf(steps, durationMs)
    val stride = (if (g == Gait.RUN) model.runM else model.walkM) ?: return null
    return Estimate(steps * stride, g, stride)
}

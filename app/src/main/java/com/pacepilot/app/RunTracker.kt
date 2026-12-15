package com.pacepilot.app

import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class RunStatus { IDLE, RUNNING, PAUSED }

data class RunState(
    val status: RunStatus = RunStatus.IDLE,
    val distanceM: Double = 0.0,
    val accumulatedMs: Long = 0,
    val segmentStart: Long = 0,
    val points: List<RunPoint> = emptyList(),
    val accuracy: Float? = null,
    val steps: Int = 0,
    val speedMs: Float = 0f,
    val lastFixAt: Long = 0L
) {
    fun elapsedMs(now: Long): Long =
        accumulatedMs + if (status == RunStatus.RUNNING) now - segmentStart else 0
}

/** Holds the live run. The UI observes [state]; RunService feeds it GPS fixes. */
object RunTracker {
    private const val MAX_ACCURACY_M = 30f   // ignore poor fixes
    private const val MAX_SPEED_MS = 12f     // ignore GPS jumps (>43 km/h)
    private const val MIN_STEP_M = 3.0       // ignore standing-still jitter

    private val _state = MutableStateFlow(RunState())
    val state: StateFlow<RunState> = _state

    private var lastValid: RunPoint? = null
    private var startedAt = 0L
    private var lastStepTotal = -1f

    fun start() {
        val now = System.currentTimeMillis()
        startedAt = now
        lastValid = null
        lastStepTotal = -1f
        _state.value = RunState(status = RunStatus.RUNNING, segmentStart = now)
    }

    fun pause() {
        val s = _state.value
        if (s.status != RunStatus.RUNNING) return
        val now = System.currentTimeMillis()
        _state.value = s.copy(status = RunStatus.PAUSED, accumulatedMs = s.accumulatedMs + now - s.segmentStart, speedMs = 0f)
    }

    fun resume() {
        val s = _state.value
        if (s.status != RunStatus.PAUSED) return
        lastValid = null // don't count distance travelled while paused
        _state.value = s.copy(status = RunStatus.RUNNING, segmentStart = System.currentTimeMillis(), speedMs = 0f)
    }

    fun finish(): Workout? {
        val s = _state.value
        if (s.status == RunStatus.IDLE) return null
        val w = Workout(startedAt, startedAt, s.elapsedMs(System.currentTimeMillis()), s.distanceM, s.points, s.steps)
        _state.value = RunState()
        lastValid = null
        return w
    }

    fun onLocation(loc: Location) {
        _state.update { it.copy(accuracy = loc.accuracy, lastFixAt = System.currentTimeMillis()) }
        if (_state.value.status != RunStatus.RUNNING) return
        if (!loc.hasAccuracy() || loc.accuracy > MAX_ACCURACY_M) return

        val p = RunPoint(loc.latitude, loc.longitude, loc.time, loc.accuracy)
        val prev = lastValid
        var add = 0.0
        if (prev != null) {
            val res = FloatArray(1)
            Location.distanceBetween(prev.lat, prev.lon, p.lat, p.lon, res)
            val d = res[0].toDouble()
            val dt = (p.time - prev.time) / 1000.0
            if (dt <= 0) return
            if (d / dt > MAX_SPEED_MS) return
            if (d < MIN_STEP_M) return
            add = d
        }
        lastValid = p
        val inst = if (loc.hasSpeed()) loc.speed else 0f
        _state.update {
            val smooth = if (it.speedMs == 0f) inst else 0.7f * it.speedMs + 0.3f * inst
            it.copy(distanceM = it.distanceM + add, points = it.points + p, speedMs = smooth)
        }
    }

    /** A copy of the run so far (for periodic saving), or null when idle. */
    fun snapshot(): Workout? {
        val s = _state.value
        if (s.status == RunStatus.IDLE) return null
        return Workout(startedAt, startedAt, s.elapsedMs(System.currentTimeMillis()), s.distanceM, s.points, s.steps)
    }

    /** Brings back an unfinished run as PAUSED; the user taps Resume to continue. */
    fun restore(w: Workout) {
        startedAt = w.startedAt
        lastValid = null
        lastStepTotal = -1f
        _state.value = RunState(
            status = RunStatus.PAUSED,
            distanceM = w.distanceM,
            accumulatedMs = w.durationMs,
            points = w.points,
            steps = w.steps
        )
    }

    /** Called with the phone's cumulative step counter; counts only steps taken while RUNNING. */
    fun onStepCounter(total: Float) {
        val prev = lastStepTotal
        lastStepTotal = total
        if (prev < 0f || total < prev) return
        if (_state.value.status != RunStatus.RUNNING) return
        val d = (total - prev).toInt()
        if (d > 0) _state.update { it.copy(steps = it.steps + d) }
    }
}

package com.pacepilot.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

data class RunPoint(val lat: Double, val lon: Double, val time: Long, val accuracy: Float)

data class Workout(
    val id: Long,
    val startedAt: Long,
    val durationMs: Long,
    val distanceM: Double,
    val points: List<RunPoint>,
    val steps: Int = 0
)

/**
 * Simple JSON-file storage in the app's private folder.
 * Phase 3 can swap this for Room without touching the UI (same 4 functions).
 */
object WorkoutStore {
    fun toJson(w: Workout): JSONObject {
        val pts = JSONArray()
        w.points.forEach { p ->
            pts.put(JSONArray().put(p.lat).put(p.lon).put(p.time).put(p.accuracy.toDouble()))
        }
        return JSONObject().put("id", w.id).put("startedAt", w.startedAt)
            .put("durationMs", w.durationMs).put("distanceM", w.distanceM)
            .put("steps", w.steps).put("points", pts)
    }

    fun fromJson(o: JSONObject): Workout {
        val pts = o.getJSONArray("points")
        return Workout(
            id = o.getLong("id"),
            startedAt = o.getLong("startedAt"),
            durationMs = o.getLong("durationMs"),
            distanceM = o.getDouble("distanceM"),
            points = (0 until pts.length()).map { j ->
                val p = pts.getJSONArray(j)
                RunPoint(p.getDouble(0), p.getDouble(1), p.getLong(2), p.getDouble(3).toFloat())
            },
            steps = o.optInt("steps", 0)
        )
    }

    private fun file(ctx: Context) = File(ctx.filesDir, "workouts.json")

    fun load(ctx: Context): List<Workout> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }.sortedByDescending { it.startedAt }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun write(ctx: Context, list: List<Workout>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        file(ctx).writeText(arr.toString())
    }

    fun save(ctx: Context, w: Workout) = write(ctx, load(ctx).filter { it.id != w.id } + w)
    fun delete(ctx: Context, id: Long) = write(ctx, load(ctx).filter { it.id != id })
}

/**
 * Saves the run in progress every few seconds, so a killed app or crash does not lose it.
 * All file work runs on one background thread, in order, so a late save can never
 * bring back a run that was just finished.
 */
object RunSnapshot {
    private val exec = Executors.newSingleThreadExecutor()
    private fun file(ctx: Context) = File(ctx.filesDir, "run_in_progress.json")

    fun save(ctx: Context, w: Workout) {
        val app = ctx.applicationContext
        exec.execute {
            try {
                val tmp = File(app.filesDir, "run_in_progress.tmp")
                tmp.writeText(WorkoutStore.toJson(w).toString())
                tmp.renameTo(file(app))
            } catch (e: Exception) {
            }
        }
    }

    fun clear(ctx: Context) {
        val app = ctx.applicationContext
        exec.execute { file(app).delete() }
    }

    /** Returns an unfinished run, or null. Waits for any queued save/clear first. */
    fun load(ctx: Context): Workout? {
        val app = ctx.applicationContext
        return try {
            exec.submit(Callable<Workout?> {
                val f = file(app)
                if (!f.exists()) return@Callable null
                val w = WorkoutStore.fromJson(JSONObject(f.readText()))
                if (w.durationMs < 10_000 && w.distanceM < 20) {
                    f.delete()
                    null
                } else w
            }).get()
        } catch (e: Exception) {
            null
        }
    }
}

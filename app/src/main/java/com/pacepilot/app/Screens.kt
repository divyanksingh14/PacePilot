package com.pacepilot.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos

@Composable
fun PacePilotApp() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var workouts by remember { mutableStateOf(WorkoutStore.load(ctx)) }
    val selected = workouts.firstOrNull { it.id == selectedId }

    BackHandler(enabled = selected != null) { selectedId = null }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0 && selected == null,
                    onClick = { tab = 0; selectedId = null },
                    icon = { Text("▶") }, label = { Text("Run") }
                )
                NavigationBarItem(
                    selected = tab == 1 || selected != null,
                    onClick = { tab = 1; selectedId = null },
                    icon = { Text("≡") }, label = { Text("History") }
                )
                NavigationBarItem(
                    selected = tab == 2 && selected == null,
                    onClick = { tab = 2; selectedId = null },
                    icon = { Text("↔") }, label = { Text("Stride") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                selected != null -> DetailScreen(
                    w = selected,
                    onBack = { selectedId = null },
                    onDelete = {
                        WorkoutStore.delete(ctx, it.id)
                        workouts = WorkoutStore.load(ctx)
                        selectedId = null
                    }
                )
                tab == 0 -> HomeScreen(onFinished = { w ->
                    WorkoutStore.save(ctx, w)
                    workouts = WorkoutStore.load(ctx)
                    tab = 1
                    selectedId = w.id
                })
                tab == 2 -> StrideScreen(workouts)
                else -> HistoryScreen(workouts) { selectedId = it.id }
            }
        }
    }
}

private fun hasFineLocation(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun startRun(ctx: Context) {
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
        Toast.makeText(ctx, "Turn on Location in your phone settings", Toast.LENGTH_LONG).show()
        return
    }
    RunTracker.start()
    ContextCompat.startForegroundService(ctx, Intent(ctx, RunService::class.java))
}

@Composable
fun HomeScreen(onFinished: (Workout) -> Unit) {
    val ctx = LocalContext.current
    val state by RunTracker.state.collectAsState()
    var recovered by remember {
        mutableStateOf<Workout?>(
            if (RunTracker.state.value.status == RunStatus.IDLE) RunSnapshot.load(ctx) else null
        )
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasFineLocation(ctx)) startRun(ctx)
        else Toast.makeText(ctx, "Location permission is needed to record a run", Toast.LENGTH_LONG).show()
    }

    val r = recovered
    if (r != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Unfinished run found") },
            text = {
                Text(formatKm(r.distanceM) + " km in " + formatDuration(r.durationMs) +
                    " was recorded before the app closed.")
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        RunTracker.restore(r)
                        ContextCompat.startForegroundService(ctx, Intent(ctx, RunService::class.java))
                        recovered = null
                    }) { Text("Resume") }
                    TextButton(onClick = {
                        RunSnapshot.clear(ctx)
                        recovered = null
                        onFinished(r)
                    }) { Text("Save") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    RunSnapshot.clear(ctx)
                    recovered = null
                }) { Text("Discard") }
            }
        )
    }

    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("PacePilot", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

        if (state.status == RunStatus.IDLE) {
            Spacer(Modifier.weight(1f))
            Text(
                "Your phone's GPS records the route and distance. " +
                    "Watch data isn't connected yet.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    fun missing(p: String) =
                        ContextCompat.checkSelfPermission(ctx, p) != PackageManager.PERMISSION_GRANTED
                    val perms = mutableListOf<String>()
                    if (missing(Manifest.permission.ACCESS_FINE_LOCATION)) {
                        perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
                        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                    if (Build.VERSION.SDK_INT >= 29 && missing(Manifest.permission.ACTIVITY_RECOGNITION))
                        perms.add(Manifest.permission.ACTIVITY_RECOGNITION)
                    if (Build.VERSION.SDK_INT >= 33 && missing(Manifest.permission.POST_NOTIFICATIONS))
                        perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    if (perms.isEmpty()) startRun(ctx) else launcher.launch(perms.toTypedArray())
                },
                modifier = Modifier.fillMaxWidth().height(64.dp)
            ) { Text("Start Run", fontSize = 20.sp) }
            Spacer(Modifier.weight(1f))
        } else {
            val elapsed = state.elapsedMs(now)
            val fresh = state.status == RunStatus.RUNNING && now - state.lastFixAt <= 5000
            Text(formatDuration(elapsed), fontSize = 64.sp, fontWeight = FontWeight.Bold)
            Text(if (state.status == RunStatus.PAUSED) "PAUSED" else "RUNNING")
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat("km", formatKm(state.distanceM))
                Stat("pace /km", paceFromSpeed(if (fresh) state.speedMs else 0f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat("avg pace /km", formatPace(elapsed, state.distanceM))
                Stat("steps", state.steps.toString())
            }
            Spacer(Modifier.height(8.dp))
            Text(
                run {
                    val acc = state.accuracy
                    when {
                        acc == null -> "Searching for GPS…"
                        now - state.lastFixAt > 5000 -> "GPS signal lost"
                        else -> "GPS accuracy ±" + acc.toInt() + " m"
                    }
                },
                style = MaterialTheme.typography.bodySmall
            )
            RouteView(state.points, Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.status == RunStatus.RUNNING) {
                    OutlinedButton(onClick = { RunTracker.pause() }, Modifier.weight(1f).height(56.dp)) { Text("Pause") }
                } else {
                    Button(onClick = { RunTracker.resume() }, Modifier.weight(1f).height(56.dp)) { Text("Resume") }
                }
                Button(
                    onClick = {
                        val w = RunTracker.finish()
                        RunSnapshot.clear(ctx)
                        ctx.stopService(Intent(ctx, RunService::class.java))
                        if (w != null) onFinished(w)
                    },
                    Modifier.weight(1f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Finish") }
            }
        }
    }
}

@Composable
fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

private val dateFmt = SimpleDateFormat("EEE d MMM yyyy, HH:mm", Locale.getDefault())

@Composable
fun HistoryScreen(workouts: List<Workout>, onOpen: (Workout) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("History", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (workouts.isEmpty()) {
            Text("No runs yet. Record your first one!")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(workouts, key = { it.id }) { w ->
                    Card(Modifier.fillMaxWidth().clickable { onOpen(w) }) {
                        Column(Modifier.padding(16.dp)) {
                            Text(dateFmt.format(Date(w.startedAt)), style = MaterialTheme.typography.labelMedium)
                            Text("${formatKm(w.distanceM)} km", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("${formatDuration(w.durationMs)}  •  ${formatPace(w.durationMs, w.distanceM)} /km")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetailScreen(w: Workout, onBack: () -> Unit, onDelete: (Workout) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        TextButton(onClick = onBack) { Text("← Back") }
        Text(dateFmt.format(Date(w.startedAt)), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        RouteView(w.points, Modifier.fillMaxWidth().height(280.dp))
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("km", formatKm(w.distanceM))
            Stat("time", formatDuration(w.durationMs))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("avg pace /km", formatPace(w.durationMs, w.distanceM))
            Stat("avg km/h", formatSpeedKmh(w.durationMs, w.distanceM))
        }
        Spacer(Modifier.height(16.dp))
        val splits = remember(w) { computeSplits(w.points) }
        if (splits.isNotEmpty()) {
            Text("Splits", style = MaterialTheme.typography.titleMedium)
            splits.forEach { sp ->
                val label = if (sp.meters >= 999.0) "Km " + sp.index else formatKm(sp.meters) + " km"
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label)
                    Text(formatPace(sp.ms, sp.meters) + " /km")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Text("Distance and route: measured by phone GPS (an estimate).", style = MaterialTheme.typography.bodySmall)
        Text("Heart rate: no watch data for this run.", style = MaterialTheme.typography.bodySmall)
        if (w.steps > 0) {
            val stride = "%.2f".format(w.distanceM / w.steps)
            Text("Steps: ${w.steps} (phone sensor), stride $stride m", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = { confirm = true }) { Text("Delete run", color = MaterialTheme.colorScheme.error) }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete this run?") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete(w) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun RouteView(points: List<RunPoint>, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val start = MaterialTheme.colorScheme.tertiary
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val k = cos(Math.toRadians(points.map { it.lat }.average()))
        val xs = points.map { it.lon * k }
        val ys = points.map { it.lat }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val wd = (maxX - minX).coerceAtLeast(1e-9)
        val hd = (maxY - minY).coerceAtLeast(1e-9)
        val pad = 24f
        val scale = minOf((size.width - 2 * pad) / wd, (size.height - 2 * pad) / hd)
        val ox = (size.width - wd * scale).toFloat() / 2f
        val oy = (size.height - hd * scale).toFloat() / 2f
        fun pt(i: Int) = Offset(
            ox + ((xs[i] - minX) * scale).toFloat(),
            oy + ((maxY - ys[i]) * scale).toFloat()
        )
        val path = Path()
        points.indices.forEach { i -> pt(i).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
        drawPath(path, line, style = Stroke(width = 8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(start, 12f, pt(0))
        drawCircle(line, 12f, pt(points.lastIndex))
    }
}


private fun strideLine(stride: Double?, runs: Int): String =
    if (stride == null) "not learned yet" else "%.2f m (from %d runs)".format(stride, runs)

@Composable
fun StrideScreen(workouts: List<Workout>) {
    val model = remember(workouts) { buildStrideModel(workouts) }
    var stepsText by rememberSaveable { mutableStateOf("") }
    var minutesText by rememberSaveable { mutableStateOf("") }
    val steps = stepsText.toIntOrNull()
    val minutes = minutesText.toDoubleOrNull()

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Stride", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "PacePilot learns your stride from runs where you carry the phone: GPS distance divided by steps counted.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Learned stride", style = MaterialTheme.typography.labelMedium)
                Text("Walking: " + strideLine(model.walkM, model.walkRuns))
                Text("Running: " + strideLine(model.runM, model.runRuns))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Estimate a phone-free run", style = MaterialTheme.typography.titleMedium)
        Text(
            "Enter steps and time from your watch. The result is an estimate, not GPS.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = stepsText,
            onValueChange = { v -> stepsText = v.filter { it.isDigit() } },
            label = { Text("Steps") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = minutesText,
            onValueChange = { v -> minutesText = v.filter { it.isDigit() || it == '.' } },
            label = { Text("Minutes") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        if (steps != null && minutes != null && minutes > 0) {
            val durationMs = (minutes * 60000).toLong()
            val est = estimateDistance(steps, durationMs, model)
            if (est != null) {
                val gaitName = if (est.gait == Gait.RUN) "Running" else "Walking"
                Text("≈ " + formatKm(est.meters) + " km (estimated)", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(
                    gaitName + " stride " + "%.2f".format(est.strideM) + " m, cadence " +
                        cadenceSpm(steps, durationMs).toInt() + " steps/min, avg pace " +
                        formatPace(durationMs, est.meters) + " /km"
                )
            } else {
                val g = if (gaitOf(steps, durationMs) == Gait.RUN) "running" else "walking"
                Text("No $g stride learned yet. Record a $g run with the phone first (at least 200 m).")
            }
        }
    }
}

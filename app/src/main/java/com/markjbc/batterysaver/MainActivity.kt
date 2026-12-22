package com.markjbc.batterysaver

import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private var ready by mutableStateOf(false)
    private var status by mutableStateOf("Shizuku is not running")
    private val received = Shizuku.OnBinderReceivedListener { check() }
    private val dead = Shizuku.OnBinderDeadListener { check() }
    private val result = Shizuku.OnRequestPermissionResultListener { _, _ -> check() }

    private fun check() {
        val running = Shizuku.pingBinder()
        ready = running && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        status = if (ready) "Shizuku is running and allowed" else if (running) "Tap to grant permission" else "Open Shizuku and tap Start"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(result)
        check()
        setContent { AppTheme { App(ready, status) { if (Shizuku.pingBinder() && !ready) Shizuku.requestPermission(1) } } }
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(received)
        Shizuku.removeBinderDeadListener(dead)
        Shizuku.removeRequestPermissionResultListener(result)
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(ready: Boolean, status: String, grant: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("saved", 0) }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    var apps by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var limited by remember { mutableStateOf(prefs.getStringSet("limited", emptySet())!!.toSet()) }
    var frozen by remember { mutableStateOf(prefs.getStringSet("frozen", emptySet())!!.toSet()) }
    val on = remember { mutableStateMapOf<String, Boolean>() }
    var level by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf("Reading battery") }
    var temps by remember { mutableStateOf(listOf<Float>()) }

    fun work(block: suspend () -> Unit) {
        if (!ready) { output = "Start Shizuku and grant permission first."; return }
        if (busy) return
        busy = true
        scope.launch { try { block() } finally { busy = false } }
    }
    fun run(cmd: String) = work { val r = sh(cmd); output = r.second.ifEmpty { if (r.first == 0) "Done" else "Failed (${r.first})" }.take(6000) }
    fun save(l: Set<String>, f: Set<String>) {
        limited = l; frozen = f
        prefs.edit().putStringSet("limited", l).putStringSet("frozen", f).apply()
    }
    suspend fun limit(p: String, yes: Boolean): Boolean {
        val r = sh("am set-standby-bucket $p ${if (yes) "restricted" else "active"} && cmd appops set $p RUN_ANY_IN_BACKGROUND ${if (yes) "ignore" else "allow"}")
        if (r.first == 0) save(if (yes) limited + p else limited - p, frozen) else output = r.second
        return r.first == 0
    }
    suspend fun resolution(low: Boolean): Boolean {
        var cmd = "wm size reset && wm density reset"
        if (low) {
            val s = Regex("Physical size: (\\d+)x(\\d+)").find(sh("wm size").second) ?: return false
            val d = Regex("Physical density: (\\d+)").find(sh("wm density").second) ?: return false
            val (w, h) = s.destructured
            cmd = "wm size ${w.toInt() * 3 / 4}x${h.toInt() * 3 / 4} && wm density ${d.groupValues[1].toInt() * 3 / 4}"
        }
        val ok = sh(cmd).first == 0
        if (ok) prefs.edit().putBoolean("lowres", low).apply()
        return ok
    }
    suspend fun refresh() { tweaks.forEach { on[it.title] = it.isOn() } }

    LaunchedEffect(ready) { if (ready) refresh() }
    LaunchedEffect(Unit) {
        val pm = ctx.packageManager
        apps = pm.getInstalledApplications(0)
            .filter { it.packageName != ctx.packageName && it.packageName != "moe.shizuku.privileged.api" && pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { it.packageName to it.loadLabel(pm).toString() }
            .sortedBy { it.second.lowercase() }
    }
    LaunchedEffect(Unit) {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        while (true) {
            val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (i != null) {
                level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
                temps = (temps + t).takeLast(60)
                detail = "$t °C, ${i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)} mV, raw current ${bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)}"
            }
            delay(3000)
        }
    }

    val names = listOf("Home", "Tweaks", "Apps", "Tools")
    val icons = listOf(Icons.Default.Home, Icons.Default.Settings, Icons.Default.List, Icons.Default.Build)
    Scaffold(
        topBar = { TopAppBar(title = { Text(if (tab == 0) "Battery Saver" else names[tab]) }) },
        bottomBar = { NavigationBar { names.forEachIndexed { n, name -> NavigationBarItem(tab == n, { tab = n }, { Icon(icons[n], name) }, label = { Text(name) }) } } }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> item {
                        Gauge(level, detail, temps)
                        Item(if (ready) "Ready" else "Not ready", status, grant) { Icon(if (ready) Icons.Default.CheckCircle else Icons.Default.Warning, null) }
                        Item("One-tap boost", "Applies the recommended tweaks", { work {
                            val failed = tweaks.filter { it.boost && !it.set(true, prefs) }
                            refresh()
                            output = if (failed.isEmpty()) "Boost applied" else "Failed: " + failed.joinToString { it.title }
                        } }) { Icon(Icons.Default.PlayArrow, null) }
                        Item("Restore everything", "Undoes tweaks, limits, freezes and resolution", { work {
                            var ok = true
                            tweaks.forEach { t -> if (t.keys.any { prefs.contains("${t.ns}:$it") }) ok = t.set(false, prefs) && ok }
                            limited.toList().forEach { ok = limit(it, false) && ok }
                            frozen.toList().forEach { if (sh("pm enable $it").first == 0) save(limited, frozen - it) else ok = false }
                            if (prefs.getBoolean("lowres", false)) ok = resolution(false) && ok
                            refresh()
                            output = if (ok) "Restored" else "Some items could not be restored"
                        } }) { Icon(Icons.Default.Refresh, null) }
                    }
                    1 -> itemsIndexed(tweaks) { n, t ->
                        if (n == 0) Header("Screen and power")
                        if (n == 4) Header("Radios")
                        if (n == 7) Header("Display and feel")
                        Item(t.title, t.desc) {
                            Switch(on[t.title] == true, { v -> work { if (!t.set(v, prefs)) output = "Your phone rejected this change"; on[t.title] = t.isOn() } })
                        }
                    }
                    2 -> {
                        item { OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(16.dp), label = { Text("Search apps") }) }
                        items(apps.filter { it.second.contains(query, true) }) { (p, label) ->
                            Item(label, if (p in frozen) "Frozen" else if (p in limited) "Background limited" else p, { selected = p })
                        }
                    }
                    else -> item {
                        Header("Save power now")
                        Item("Sleep now", "Screen off and force deep doze", { run("input keyevent 223; sleep 2; dumpsys deviceidle force-idle") })
                        Item("Stop limited apps", "Force-stops every app you limited", { if (limited.isNotEmpty()) run(limited.joinToString("; ") { "am force-stop $it" }) })
                        Item("Clear background processes", "Frees cached processes", { run("am kill-all") })
                        Item("Battery saver on", "Works when unplugged", { run("cmd power set-mode 1") })
                        Item("Battery saver off", "Back to normal power mode", { run("cmd power set-mode 0") })
                        Header("Screen resolution")
                        Item("Lower to 75%", "Less work for the graphics chip; text may look softer", { work { output = if (resolution(true)) "Lowered" else "Could not change resolution" } })
                        Item("Back to full", "Resets size and density", { work { output = if (resolution(false)) "Reset" else "Could not reset" } })
                        Header("Find the drain")
                        Item("Power usage", "Estimated use since last charge", { run("dumpsys batterystats --charged | grep -A 25 'Estimated power use'") })
                        Item("Wake locks", "What is keeping the phone awake", { run("dumpsys power | grep -A 20 'Wake Locks:'") })
                        Item("Alarms", "Apps that wake the phone most", { run("dumpsys alarm | grep -A 15 'Top Alarms'") })
                        Item("Memory use", "Biggest processes right now", { run("dumpsys meminfo | grep -A 15 'Total PSS by process'") })
                        Item("Battery details", "What Android reports about the cell", { run("dumpsys battery") })
                        Header("Maintenance")
                        Item("Trim app caches", "Frees storage", { run("pm trim-caches 999G") })
                        Item("Optimize apps", "Slow; do it while charging", { run("cmd package bg-dexopt-job") })
                        OutlinedTextField(command, { command = it }, Modifier.fillMaxWidth().padding(16.dp), label = { Text("Shell command") })
                        Button({ if (command.isNotBlank()) run(command) }, Modifier.padding(horizontal = 16.dp)) { Text("Run") }
                    }
                }
            }
        }
    }

    selected?.let { p ->
        fun act(block: suspend () -> Unit) { selected = null; work(block) }
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(apps.firstOrNull { it.first == p }?.second ?: p) },
            text = { Column {
                Text("Limiting or freezing messengers, keyboard or phone apps can break them.")
                TextButton({ act { limit(p, p !in limited) } }) { Text(if (p in limited) "Allow background" else "Limit background") }
                TextButton({ act { output = sh("am force-stop $p").second.ifEmpty { "Stopped" } } }) { Text("Force stop") }
                TextButton({ act {
                    val freeze = p !in frozen
                    val r = sh(if (freeze) "pm disable-user --user 0 $p" else "pm enable $p")
                    if (r.first == 0) save(limited, if (freeze) frozen + p else frozen - p) else output = r.second
                } }) { Text(if (p in frozen) "Unfreeze" else "Freeze") }
                TextButton({ act { output = sh("dumpsys deviceidle whitelist -$p").second.ifEmpty { "Not on the doze exemption list" } } }) { Text("Remove doze exemption") }
                TextButton({ act { output = "Standby bucket: " + sh("am get-standby-bucket $p").second + "\n" + sh("cmd appops get $p RUN_ANY_IN_BACKGROUND").second } }) { Text("Check current limits") }
            } },
            confirmButton = { TextButton({ selected = null }) { Text("Close") } }
        )
    }
    output?.let { text ->
        AlertDialog(
            onDismissRequest = { output = null },
            text = { LazyColumn { item { Text(text) } } },
            confirmButton = { TextButton({ output = null }) { Text("OK") } }
        )
    }
}

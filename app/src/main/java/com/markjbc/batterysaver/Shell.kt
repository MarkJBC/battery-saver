package com.markjbc.batterysaver

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

suspend fun sh(cmd: String): Pair<Int, String> = withContext(Dispatchers.IO) {
    try {
        val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("sh", "-c", "($cmd) 2>&1"), null, null) as Process
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor() to out
    } catch (e: Exception) {
        -1 to (e.cause?.message ?: e.message ?: "Shizuku error")
    }
}

class Tweak(val title: String, val desc: String, val ns: String, val keys: List<String>, val value: String, val boost: Boolean = true) {
    suspend fun isOn() = keys.all { sh("settings get $ns $it").second == value }

    // Saves the original value once, so turning a tweak off restores your own setting.
    suspend fun set(on: Boolean, prefs: SharedPreferences): Boolean = keys.map { key ->
        val id = "$ns:$key"
        if (on) {
            val old = sh("settings get $ns $key")
            if (old.first != 0) return@map false
            if (!prefs.contains(id)) prefs.edit().putString(id, old.second).apply()
            sh("settings put $ns $key $value").first == 0
        } else {
            val old = prefs.getString(id, null) ?: "null"
            val ok = sh(if (old == "null") "settings delete $ns $key" else "settings put $ns $key '$old'").first == 0
            if (ok) prefs.edit().remove(id).apply()
            ok
        }
    }.all { it }
}

// Battery saver options, after tytydraco/Buoy. Both old and newer key spellings are sent; Android skips names it does not know.
private val saver = listOf(
    "advertise_is_enabled=true",
    "disable_launch_boost=true", "launch_boost_disabled=true",
    "disable_vibration=true", "vibration_disabled=true",
    "disable_animation=true", "animation_disabled=true",
    "disable_optional_sensors=true", "optional_sensors_disabled=true",
    "disable_aod=true", "aod_disabled=true",
    "enable_quick_doze=true", "quick_doze_enabled=true",
    "force_all_apps_standby=true",
    "enable_brightness_adjustment=true", "adjust_brightness_disabled=false", "adjust_brightness_factor=0.6"
).joinToString(",")

val tweaks = listOf(
    Tweak("Lock 60 Hz", "Stops the screen running at 90 Hz", "system", listOf("peak_refresh_rate", "min_refresh_rate"), "60.0"),
    Tweak("30 s screen timeout", "Screen turns off sooner", "system", listOf("screen_off_timeout"), "30000"),
    Tweak("Saver at 30%", "Turns Android battery saver on automatically", "global", listOf("low_power_trigger_level"), "30"),
    Tweak("Adaptive battery", "Android limits rarely used apps", "global", listOf("adaptive_battery_management_enabled"), "1"),
    Tweak("No Wi-Fi scanning", "Stops scans while Wi-Fi is off", "global", listOf("wifi_scan_always_enabled"), "0"),
    Tweak("No Bluetooth scanning", "Stops scans while Bluetooth is off", "global", listOf("ble_scan_always_enabled"), "0"),
    Tweak("Mobile data off on Wi-Fi", "Lets the cellular data link sleep", "global", listOf("mobile_data_always_on"), "0"),
    Tweak("No ambient display", "Screen stays off for notifications", "secure", listOf("doze_enabled"), "0"),
    Tweak("No touch vibration", "Turns off haptic feedback", "system", listOf("haptic_feedback_enabled"), "0"),
    Tweak("No auto-rotate", "Lets the rotation sensor rest", "system", listOf("accelerometer_rotation"), "0", false),
    Tweak("Faster animations", "Feels quicker; little battery effect", "global", listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale"), "0.5", false),
    Tweak("Strong battery saver", "While saver is on: dimmer, quicker doze, apps held back. Notifications may be late", "global", listOf("battery_saver_constants"), saver, false),
    Tweak("Sticky battery saver", "Keeps saver on after you charge and unplug", "global", listOf("low_power_sticky"), "1", false)
)

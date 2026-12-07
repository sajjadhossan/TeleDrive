package com.teledrive.app.storage

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import java.util.Calendar

object NightOwlScheduler {
    private const val PREFS_NAME = "teledrive_night_owl_prefs"
    private const val KEY_ENABLED = "night_owl_enabled"
    private const val KEY_START_HOUR = "schedule_start_hour"
    private const val KEY_END_HOUR = "schedule_end_hour"

    fun isNightOwlEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, false)
    }

    fun setNightOwlEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getScheduleStartHour(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_START_HOUR, 0)

    fun getScheduleEndHour(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_END_HOUR, 6)

    fun setScheduleWindow(context: Context, startHour: Int, endHour: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_START_HOUR, startHour.coerceIn(0, 23))
            .putInt(KEY_END_HOUR, endHour.coerceIn(0, 23))
            .apply()
    }

    fun shouldRunBackupNow(context: Context): Boolean {
        if (!isNightOwlEnabled(context)) return true // Standard sync runs anytime

        // Check Custom Schedule Window (default 12:00 AM - 06:00 AM)
        val start = getScheduleStartHour(context)
        val end = getScheduleEndHour(context)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val inWindow = if (start <= end) hour in start until end else (hour >= start || hour < end)
        if (!inWindow) return false

        // Check if Charging
        val batteryStatus: Intent? = IntentFilter(Intent.ACTION_BATTERY_CHANGED).let { filter ->
            context.registerReceiver(null, filter)
        }
        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        // Check WiFi
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
        val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        return inWindow && isCharging && isWifi
    }
}

package com.retro.launcher.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.TempUnit
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Fetches current temperature from Open-Meteo on resume if stale (> 90 min) and enabled.
 * Uses fixed coordinates from Prefs (no location permission, no GPS).
 */
class Weather(
    private val context: Context,
    private val prefs: Prefs,
) {
    companion object {
        private const val REFRESH_INTERVAL_MS = 90L * 60L * 1000L
        private const val TIMEOUT_MS = 5000
    }

    @Volatile
    private var inFlight = false

    fun refreshIfStale(force: Boolean = false, onUpdated: () -> Unit) {
        if (!prefs.weatherEnabled) return
        if (inFlight) return
        val now = System.currentTimeMillis()
        if (!force && !prefs.weatherTempC.isNaN() && (now - prefs.weatherTimestampMs) < REFRESH_INTERVAL_MS) {
            return
        }
        if (!isNetworkConnected()) return

        inFlight = true
        val lat = prefs.weatherLat
        val lon = prefs.weatherLon
        BgExecutor.execute {
            try {
                val urlStr = String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto",
                    lat,
                    lon,
                )
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                        val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                        val root = JSONObject(body)
                        val current = root.optJSONObject("current")
                        if (current != null && current.has("temperature_2m")) {
                            prefs.weatherTempC = current.getDouble("temperature_2m").toFloat()
                            if (current.has("relative_humidity_2m")) {
                                prefs.weatherHumidity = current.optDouble("relative_humidity_2m", -1.0).roundToInt()
                            }
                            if (current.has("wind_speed_10m")) {
                                prefs.weatherWindKmh = current.optDouble("wind_speed_10m", Double.NaN).toFloat()
                            }
                            if (current.has("weather_code")) {
                                prefs.weatherCode = current.optInt("weather_code", -1)
                            }
                            val daily = root.optJSONObject("daily")
                            val hiArr = daily?.optJSONArray("temperature_2m_max")
                            val loArr = daily?.optJSONArray("temperature_2m_min")
                            if (hiArr != null && hiArr.length() > 0) {
                                prefs.weatherHighC = hiArr.optDouble(0, Double.NaN).toFloat()
                            }
                            if (loArr != null && loArr.length() > 0) {
                                prefs.weatherLowC = loArr.optDouble(0, Double.NaN).toFloat()
                            }
                            prefs.weatherTimestampMs = System.currentTimeMillis()
                            BgExecutor.postMain(onUpdated)
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
            } finally {
                inFlight = false
            }
        }
    }

    fun formattedTemperature(tempC: Float = prefs.weatherTempC): String =
        WeatherFormat.formatTemp(tempC, prefs.tempUnit, enabled = prefs.weatherEnabled)

    fun formattedShortTemp(tempC: Float): String =
        WeatherFormat.formatShortTemp(tempC, prefs.tempUnit, enabled = prefs.weatherEnabled)

    fun conditionLabel(): String = WeatherCondition.labelForWmo(prefs.weatherCode)

    private fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

/** Pure WMO weather-code label mapping. */
object WeatherCondition {
    fun labelForWmo(code: Int): String = when (code) {
        0 -> "CLEAR"
        1, 2, 3 -> "CLOUDY"
        45, 48 -> "FOG"
        in 51..67 -> "RAIN"
        in 71..77 -> "SNOW"
        in 80..82 -> "SHOWERS"
        85, 86 -> "SNOW"
        in 95..99 -> "STORM"
        else -> "SKY"
    }
}

/** Pure temperature formatting and battery sensor conversion (unit-testable). */
object WeatherFormat {
    fun formatTemp(tempC: Float, unit: TempUnit, enabled: Boolean = true): String {
        if (!enabled) return ""
        if (tempC.isNaN()) return "--"
        val cInt = tempC.roundToInt()
        val fInt = (tempC * 9.0 / 5.0 + 32.0).roundToInt()
        return when (unit) {
            TempUnit.BOTH -> "${cInt}°C / ${fInt}°F"
            TempUnit.C -> "${cInt}°C"
            TempUnit.F -> "${fInt}°F"
        }
    }

    fun formatShortTemp(tempC: Float, unit: TempUnit, enabled: Boolean = true): String {
        if (!enabled || tempC.isNaN()) return "--"
        val cInt = tempC.roundToInt()
        val fInt = (tempC * 9.0 / 5.0 + 32.0).roundToInt()
        return when (unit) {
            TempUnit.F -> "${fInt}°F"
            else -> "${cInt}°C"
        }
    }

    fun batteryTempFromTenths(tenthsC: Int): Float {
        if (tenthsC == Int.MIN_VALUE || tenthsC <= -500 || tenthsC >= 2000) return Float.NaN
        return tenthsC / 10f
    }
}

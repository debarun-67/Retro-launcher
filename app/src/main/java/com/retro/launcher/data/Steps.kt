package com.retro.launcher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.retro.launcher.core.Prefs
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

/**
 * Step counter combining Android Health Connect full-day step totals (when permitted)
 * with the live hardware TYPE_STEP_COUNTER while Home is visible.
 */
class Steps(
    private val context: Context,
    private val prefs: Prefs,
    private val healthData: HealthData? = null,
) {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private var activeListener: SensorEventListener? = null
    private var lastHcBaseline: Long = -1L

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun hasAnyStepAccess(): Boolean =
        hasPermission() || (healthData?.hasStepsPermission() == true)

    fun hasSensor(): Boolean =
        sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    /**
     * Registers TYPE_STEP_COUNTER only while Home is foregrounded so live steps increment immediately,
     * and cancels immediately in onPause/onHide for zero background battery draw.
     */
    fun sampleOnResume(onUpdated: () -> Unit) {
        healthData?.refreshIfNeeded {
            syncHealthStepsWithSensor()
            onUpdated()
        }
        if (!hasPermission()) return
        val sm = sensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        if (activeListener != null) return

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val raw = event.values.firstOrNull()?.toLong() ?: return
                updateDailySteps(raw)
                onUpdated()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        activeListener = listener
        val ok = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        if (!ok) activeListener = null
    }

    fun cancel() {
        val listener = activeListener ?: return
        activeListener = null
        try {
            sensorManager?.unregisterListener(listener)
        } catch (_: Exception) {
        }
    }

    private fun syncHealthStepsWithSensor(nowMillis: Long = System.currentTimeMillis()) {
        val hc = healthData ?: return
        if (!hc.hasStepsPermission() || hc.todaySteps < 0L) return
        val today = dayKey(nowMillis)
        if (prefs.hcStepsDate != today || hc.todaySteps != lastHcBaseline) {
            lastHcBaseline = hc.todaySteps
            prefs.hcStepsDate = today
            prefs.hcStepsValue = hc.todaySteps
            val sensorSteps = if (prefs.stepsDate == today) prefs.stepsToday.coerceAtLeast(0L) else 0L
            prefs.hcStepsSensorMark = sensorSteps
        }
    }

    internal fun updateDailySteps(sensorTotal: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        val today = dayKey(nowMillis)
        var baseline = prefs.stepsBaseline
        val last = prefs.stepsLastSensor
        var offset = prefs.stepsOffset

        if (prefs.stepsDate != today || baseline < 0L) {
            prefs.stepsDate = today
            baseline = sensorTotal
            offset = 0L
            prefs.stepsBaseline = baseline
            prefs.stepsOffset = offset
        } else if (last >= 0L && sensorTotal < last) {
            // Device rebooted today since last reading
            offset += (last - baseline).coerceAtLeast(0L)
            baseline = 0L
            prefs.stepsOffset = offset
            prefs.stepsBaseline = baseline
        }

        prefs.stepsLastSensor = sensorTotal
        val todaySteps = ((sensorTotal - baseline).coerceAtLeast(0L) + offset).coerceAtLeast(0L)
        prefs.stepsToday = todaySteps
        return todaySteps
    }

    fun effectiveTodaySteps(nowMillis: Long = System.currentTimeMillis()): Long {
        val today = dayKey(nowMillis)
        val hc = healthData
        if (hc != null && hc.hasStepsPermission() && hc.todaySteps >= 0L) {
            syncHealthStepsWithSensor(nowMillis)
            val sensorToday = if (hasPermission() && prefs.stepsDate == today && prefs.stepsToday >= 0L) {
                prefs.stepsToday
            } else {
                0L
            }
            val sensorMark = if (prefs.hcStepsDate == today && prefs.hcStepsSensorMark >= 0L) {
                prefs.hcStepsSensorMark
            } else {
                sensorToday
            }
            val extraSinceSync = (sensorToday - sensorMark).coerceAtLeast(0L)
            return max(hc.todaySteps, hc.todaySteps + extraSinceSync)
        }
        if (hasPermission() && hasSensor()) {
            return if (prefs.stepsDate == today && prefs.stepsToday >= 0L) prefs.stepsToday else 0L
        }
        return -1L
    }

    fun formatted(): String {
        val v = effectiveTodaySteps()
        if (v < 0L) return "--"
        return NumberFormat.getIntegerInstance(Locale.US).format(v)
    }

    private fun dayKey(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }
}

package com.retro.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.HealthPermissions
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.ActiveCaloriesBurnedRecord
import android.health.connect.datatypes.SleepSessionRecord
import android.health.connect.datatypes.StepsRecord
import android.health.connect.datatypes.TotalCaloriesBurnedRecord
import android.health.connect.datatypes.units.Energy
import android.os.OutcomeReceiver
import com.retro.launcher.core.BgExecutor
import java.text.NumberFormat
import java.time.Instant
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

/**
 * Reads today's Steps, Active/Total Calories, and last night's Sleep from Android Health Connect.
 * Zero third-party dependencies; uses framework android.health.connect (API 34+).
 */
class HealthData(private val context: Context) {

    companion object {
        private const val THROTTLE_MS = 45_000L

        val PERMISSIONS: Array<String> = arrayOf(
            HealthPermissions.READ_STEPS,
            HealthPermissions.READ_ACTIVE_CALORIES_BURNED,
            HealthPermissions.READ_TOTAL_CALORIES_BURNED,
            HealthPermissions.READ_SLEEP,
        )

        private val HEALTH_PACKAGES = listOf(
            "com.sec.android.app.shealth",
            "com.google.android.apps.fitness",
            "com.fitbit.FitbitMobile",
            "com.garmin.android.apps.connectmobile",
            "com.huawei.health",
            "com.mi.health",
            "com.oneplus.health",
        )

        fun formatKcal(kcal: Long): String =
            if (kcal < 0L) "--" else "${NumberFormat.getIntegerInstance(Locale.US).format(kcal)} kcal"

        fun formatSleepMinutes(minutes: Long): String {
            if (minutes < 0L) return "--"
            val h = minutes / 60L
            val m = minutes % 60L
            return when {
                h > 0L -> "${h}h ${m}m"
                else -> "${m}m"
            }
        }
    }

    private val manager: HealthConnectManager? =
        context.getSystemService(HealthConnectManager::class.java)

    @Volatile
    var todaySteps: Long = -1L
        private set

    @Volatile
    var activeKcal: Long = -1L
        private set

    @Volatile
    var totalKcal: Long = -1L
        private set

    @Volatile
    var sleepMinutes: Long = -1L
        private set

    private var lastQueryMs: Long = 0L

    @Volatile
    private var inFlight = false

    fun hasStepsPermission(): Boolean =
        context.checkSelfPermission(HealthPermissions.READ_STEPS) == PackageManager.PERMISSION_GRANTED

    fun hasCaloriesPermission(): Boolean =
        context.checkSelfPermission(HealthPermissions.READ_ACTIVE_CALORIES_BURNED) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(HealthPermissions.READ_TOTAL_CALORIES_BURNED) == PackageManager.PERMISSION_GRANTED

    fun hasSleepPermission(): Boolean =
        context.checkSelfPermission(HealthPermissions.READ_SLEEP) == PackageManager.PERMISSION_GRANTED

    fun hasAnyPermission(): Boolean =
        PERMISSIONS.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun hasAllMainPermissions(): Boolean =
        hasStepsPermission() && hasCaloriesPermission() && hasSleepPermission()

    fun missingPermissions(): Array<String> =
        PERMISSIONS.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()

    fun invalidateCache() {
        lastQueryMs = 0L
    }

    fun refreshIfNeeded(force: Boolean = false, onUpdated: () -> Unit) {
        val mgr = manager ?: return
        if (!hasAnyPermission()) {
            todaySteps = -1L
            activeKcal = -1L
            totalKcal = -1L
            sleepMinutes = -1L
            return
        }
        val now = System.currentTimeMillis()
        if (inFlight || (!force && now - lastQueryMs < THROTTLE_MS)) return

        inFlight = true
        BgExecutor.execute {
            try {
                val startOfDayMs = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                val todayFilter = TimeInstantRangeFilter.Builder()
                    .setStartTime(Instant.ofEpochMilli(startOfDayMs))
                    .setEndTime(Instant.ofEpochMilli(now))
                    .build()

                val sleepStartMs = Calendar.getInstance().apply {
                    timeInMillis = startOfDayMs
                    add(Calendar.HOUR_OF_DAY, -6) // 18:00 yesterday -> captures last night's sleep
                }.timeInMillis
                val sleepFilter = TimeInstantRangeFilter.Builder()
                    .setStartTime(Instant.ofEpochMilli(sleepStartMs))
                    .setEndTime(Instant.ofEpochMilli(now))
                    .build()

                if (hasStepsPermission()) {
                    val req = AggregateRecordsRequest.Builder<Long>(todayFilter)
                        .addAggregationType(StepsRecord.STEPS_COUNT_TOTAL)
                        .build()
                    val res = awaitAggregate(mgr, req)
                    todaySteps = (res?.get(StepsRecord.STEPS_COUNT_TOTAL) ?: 0L).coerceAtLeast(0L)
                } else {
                    todaySteps = -1L
                }

                if (context.checkSelfPermission(HealthPermissions.READ_ACTIVE_CALORIES_BURNED) == PackageManager.PERMISSION_GRANTED) {
                    val req = AggregateRecordsRequest.Builder<Energy>(todayFilter)
                        .addAggregationType(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                        .build()
                    val res = awaitAggregate(mgr, req)
                    val energy = res?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                    activeKcal = energy?.let { (it.inCalories / 1000.0).roundToLong().coerceAtLeast(0L) } ?: 0L
                } else {
                    activeKcal = -1L
                }

                if (context.checkSelfPermission(HealthPermissions.READ_TOTAL_CALORIES_BURNED) == PackageManager.PERMISSION_GRANTED) {
                    val req = AggregateRecordsRequest.Builder<Energy>(todayFilter)
                        .addAggregationType(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
                        .build()
                    val res = awaitAggregate(mgr, req)
                    val energy = res?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
                    totalKcal = energy?.let { (it.inCalories / 1000.0).roundToLong().coerceAtLeast(0L) } ?: 0L
                } else {
                    totalKcal = -1L
                }

                if (hasSleepPermission()) {
                    val req = AggregateRecordsRequest.Builder<Long>(sleepFilter)
                        .addAggregationType(SleepSessionRecord.SLEEP_DURATION_TOTAL)
                        .build()
                    val res = awaitAggregate(mgr, req)
                    val durMs = res?.get(SleepSessionRecord.SLEEP_DURATION_TOTAL) ?: 0L
                    sleepMinutes = (durMs / 60_000L).coerceAtLeast(0L)
                } else {
                    sleepMinutes = -1L
                }

                lastQueryMs = System.currentTimeMillis()
                BgExecutor.postMain(onUpdated)
            } catch (_: Exception) {
            } finally {
                inFlight = false
            }
        }
    }

    private fun <T> awaitAggregate(
        mgr: HealthConnectManager,
        req: AggregateRecordsRequest<T>,
    ): AggregateRecordsResponse<T>? {
        val latch = CountDownLatch(1)
        var result: AggregateRecordsResponse<T>? = null
        mgr.aggregate(
            req,
            Executor { it.run() },
            object : OutcomeReceiver<AggregateRecordsResponse<T>, HealthConnectException> {
                override fun onResult(res: AggregateRecordsResponse<T>) {
                    result = res
                    latch.countDown()
                }

                override fun onError(error: HealthConnectException) {
                    latch.countDown()
                }
            },
        )
        try {
            latch.await(1500L, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        }
        return result
    }

    fun formattedCalories(): String {
        if (!hasCaloriesPermission()) return "--"
        if (activeKcal > 0L) return formatKcal(activeKcal)
        if (totalKcal >= 0L) return formatKcal(totalKcal)
        if (activeKcal >= 0L) return formatKcal(activeKcal)
        return "--"
    }

    fun formattedSleep(): String {
        if (!hasSleepPermission()) return "--"
        return formatSleepMinutes(sleepMinutes)
    }

    fun buildLaunchHealthIntent(allApps: List<AppEntry>): Intent? {
        val pm = context.packageManager
        for (pkg in HEALTH_PACKAGES) {
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) return intent
        }
        val dynamicMatch = allApps.firstOrNull { app ->
            val pkg = app.packageName.lowercase(Locale.US)
            val lbl = app.rawLabel.lowercase(Locale.US)
            (lbl == "samsung health" || lbl == "health" || "health" in lbl || "fitness" in lbl) &&
                "healthconnect" !in pkg
        }
        if (dynamicMatch != null) {
            val intent = pm.getLaunchIntentForPackage(dynamicMatch.packageName)
            if (intent != null) return intent
        }
        return Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS).apply {
            putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

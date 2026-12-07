package com.retro.launcher.data

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.EventStats
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import com.retro.launcher.core.BgExecutor
import com.retro.launcher.core.Prefs
import com.retro.launcher.ui.pager.PagerListener
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class InsightPeriod(val label: String) {
    TODAY("TODAY"),
    WEEK("WEEK"),
    MONTH("MONTH"),
    YEAR("YEAR"),
}

data class AppUsageItem(
    val packageName: String,
    val label: String,
    val durationMs: Long,
    val launches: Int,
    val isEssential: Boolean,
    val category: String = "Other",
    val pctShare: Int = 0,
    val bgServiceMs: Long = 0L,
)

data class CategoryUsageItem(
    val label: String,
    val durationMs: Long,
    val pctShare: Int,
)

data class AppBatteryItem(
    val packageName: String,
    val label: String,
    val pctShare: Int,
    val fgMs: Long,
    val bgServiceMs: Long,
    val netBytes: Long,
    val category: String,
    val estMah: Int,
)

data class BatterySubsystemItem(
    val label: String,
    val pctShare: Int,
    val detailText: String,
)

data class BatteryPeriodSummary(
    val todayDrainedPct: Int,
    val todayScreenDrainPct: Int,
    val todayStandbyDrainPct: Int,
    val todayChargedPct: Int,
    val weekAvgPct: Int,
    val weekTrackedDays: Int,
    val periodDrainedPct: Int,
    val periodDailyAvgPct: Int,
    val periodTrackedDays: Int,
    val periodChargedPct: Int,
    val peakDrainLabel: String,
    val peakDrainPct: Int,
    val drainBars: List<Int>,
    val drainAxisLabels: List<Pair<Int, String>>,
    val estFullCapacityMah: Int,
    val estUsableCapacityMah: Int,
    val healthPct: Int,
    val batteryAgeLabel: String,
    val batteryAgeDays: Int,
    val batteryStartDate: String,
    val estDrainedTodayMah: Int,
    val estHoursLeft: Float,
    val subsystems: List<BatterySubsystemItem>,
)

data class DeviceBatteryInfo(
    val levelPct: Int,
    val charging: Boolean,
    val fullCharged: Boolean,
    val pluggedLabel: String,
    val tempC: Float,
    val voltageMv: Int,
    val currentMa: Int,
    val chargeCounterMah: Int,
    val designCapacityMah: Int,
    val energyWh: Float,
    val chargeTimeRemainingMs: Long,
    val healthLabel: String,
    val powerSave: Boolean,
)

data class AppDataUsageItem(
    val packageName: String,
    val label: String,
    val wifiBytes: Long,
    val mobileBytes: Long,
) {
    val totalBytes: Long get() = wifiBytes + mobileBytes
}

data class NotifAppItem(
    val packageName: String,
    val label: String,
    val count: Int,
)

data class SystemHealthInfo(
    val ramFreeBytes: Long,
    val ramTotalBytes: Long,
    val storageFreeBytes: Long,
    val storageTotalBytes: Long,
)

data class InsightsSnapshot(
    val period: InsightPeriod,
    val hasUsageAccess: Boolean,
    val hasNotificationAccess: Boolean,
    val screenTimeMs: Long,
    val usualScreenTimeMs: Long,
    val screenBars: List<Long>,
    val screenAxisLabels: List<Pair<Int, String>>,
    val essentialsMs: Long,
    val nonEssentialMs: Long,
    val topApps: List<AppUsageItem>,
    val appLaunchCount: Int,
    val longestSessionMs: Long,
    val dailyAvgMs: Long,
    val peakLabel: String,
    val peakDurationMs: Long,
    val unlocks: Int,
    val usualUnlocks: Int,
    val unlockBars: List<Int>,
    val wakeups: Int,
    val notificationsCount: Int,
    val notificationBars: List<Int>,
    val stepsFormatted: String,
    val caloriesFormatted: String,
    val sleepFormatted: String,
    val hasHealthAccess: Boolean,
    // Expanded insights
    val categories: List<CategoryUsageItem> = emptyList(),
    val batteryInfo: DeviceBatteryInfo? = null,
    val batterySummary: BatteryPeriodSummary? = null,
    val appBattery: List<AppBatteryItem> = emptyList(),
    val hasNetworkData: Boolean = false,
    val totalWifiBytes: Long = 0L,
    val totalMobileBytes: Long = 0L,
    val topDataApps: List<AppDataUsageItem> = emptyList(),
    val systemHealth: SystemHealthInfo? = null,
    val firstUseMs: Long = 0L,
    val nightUseMs: Long = 0L,
    val distinctAppsCount: Int = 0,
    val activeDaysCount: Int = 0,
    val topNotifApps: List<NotifAppItem> = emptyList(),
    val stepsCount: Long = -1L,
    val stepsGoalPct: Int = 0,
)

object InsightsMath {

    fun formatDuration(totalMinutes: Long): String {
        if (totalMinutes < 0L) return "--"
        val h = totalMinutes / 60L
        val m = totalMinutes % 60L
        return if (h > 0L) "${h}h ${m}m" else "${m}m"
    }

    fun formatDurationMs(ms: Long): String =
        formatDuration((ms / 60_000L).coerceAtLeast(0L))

    fun formatMinutesSeconds(ms: Long): String {
        if (ms <= 0L) return "0s"
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return when {
            h > 0L -> "${h}h ${m}m"
            m > 0L -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "--"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${kb.roundToInt()} KB"
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    /** Normalizes OEM BatteryManager.BATTERY_PROPERTY_CURRENT_NOW (uA or mA) to mA; returns Int.MIN_VALUE when invalid. */
    fun normalizeCurrentMa(raw: Int): Int {
        if (raw == Int.MIN_VALUE || raw == 0) return Int.MIN_VALUE
        val mag = abs(raw)
        val ma = if (mag >= 20_000) raw / 1000 else raw
        return if (abs(ma) in 1..25_000) ma else Int.MIN_VALUE
    }

    fun formatPowerWatts(currentMa: Int, voltageMv: Int, charging: Boolean, fullCharged: Boolean = false): String {
        if (currentMa == Int.MIN_VALUE || voltageMv <= 0) return if (fullCharged) "FULL" else "--"
        val watts = abs(currentMa) * voltageMv / 1_000_000f
        val prefix = if (charging) "+" else "-"
        if (watts < 0.2f) {
            return if (fullCharged && abs(currentMa) < 80) "FULL" else "${prefix}${abs(currentMa)} mA"
        }
        return String.format(Locale.US, "%s%.1fW", prefix, watts)
    }

    fun categoryWeight(pmCategory: Int): Float = when (pmCategory) {
        ApplicationInfo.CATEGORY_GAME -> 2.0f
        ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_MAPS -> 1.6f
        ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_IMAGE, ApplicationInfo.CATEGORY_NEWS -> 1.3f
        ApplicationInfo.CATEGORY_AUDIO -> 1.15f
        else -> 1.0f
    }

    fun categoryLabel(pmCategory: Int, pkgName: String, appLabel: String): String = when (pmCategory) {
        ApplicationInfo.CATEGORY_GAME -> "Games"
        ApplicationInfo.CATEGORY_VIDEO -> "Video"
        ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        ApplicationInfo.CATEGORY_AUDIO -> "Audio"
        ApplicationInfo.CATEGORY_MAPS -> "Maps"
        ApplicationInfo.CATEGORY_NEWS -> "News"
        ApplicationInfo.CATEGORY_IMAGE -> "Photo"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Work"
        else -> AppFolders.categorize(pkgName, appLabel, pmCategory).let { cat ->
            if (cat == "Utilities") "Tools" else cat
        }
    }

    /** Computes normalized integer percentage share (summing ~100%) from weighted scores. */
    fun computeWeightedShares(entries: List<Pair<String, Float>>): Map<String, Int> {
        val total = entries.sumOf { it.second.toDouble() }.toFloat()
        if (total <= 0f) return emptyMap()
        val out = HashMap<String, Int>(entries.size)
        for ((pkg, score) in entries) {
            if (score > 0f) {
                out[pkg] = ((score * 100f) / total).roundToInt().coerceIn(1, 100)
            }
        }
        return out
    }

    /** Multi-signal per-app battery impact score combining foreground load, BG services, mobile/Wi-Fi data, and launches. */
    fun appPowerScore(
        fgMs: Long,
        bgServiceMs: Long,
        pmCategory: Int,
        mobileBytes: Long,
        wifiBytes: Long,
        launches: Int,
    ): Float {
        val fgScore = (fgMs / 60_000f) * categoryWeight(pmCategory)
        val bgScore = (bgServiceMs / 60_000f) * 0.08f
        val radioScore = (mobileBytes / 1_048_576f) * 0.25f + (wifiBytes / 1_048_576f) * 0.06f
        val launchScore = launches.coerceAtLeast(0) * 0.15f
        return fgScore + bgScore + radioScore + launchScore
    }

    /** Returns (sign [-1, 0, +1], message) comparing current duration vs baseline. */
    fun formatDeltaDuration(currentMs: Long, baselineMs: Long, suffix: String): Pair<Int, String> {
        if (baselineMs < 0L) return 0 to "No prior baseline yet"
        val curMin = currentMs / 60_000L
        val baseMin = baselineMs / 60_000L
        val diff = curMin - baseMin
        return when {
            diff > 0L -> 1 to "${formatDuration(diff)} more than $suffix"
            diff < 0L -> -1 to "${formatDuration(-diff)} less than $suffix"
            else -> 0 to "Same as $suffix"
        }
    }

    fun formatDeltaCount(current: Int, baseline: Int, suffix: String): Pair<Int, String> {
        if (baseline < 0 || current < 0) return 0 to "No prior baseline yet"
        val diff = current - baseline
        return when {
            diff > 0 -> 1 to "$diff more than $suffix"
            diff < 0 -> -1 to "${-diff} less than $suffix"
            else -> 0 to "Same as $suffix"
        }
    }

    fun startOfLocalDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun addMsAcrossHourlyBuckets(
        startMs: Long,
        endMs: Long,
        dayStartMs: Long,
        buckets: LongArray,
    ) {
        if (endMs <= startMs) return
        val hourMs = 3_600_000L
        var cur = max(startMs, dayStartMs)
        val cap = min(endMs, dayStartMs + 24L * hourMs)
        while (cur < cap) {
            val h = ((cur - dayStartMs) / hourMs).toInt().coerceIn(0, 23)
            val nextBoundary = min(cap, dayStartMs + (h + 1) * hourMs)
            buckets[h] += (nextBoundary - cur).coerceAtLeast(0L)
            cur = nextBoundary
        }
    }
}

class UsageInsights(
    private val context: Context,
    private val appRepo: AppRepo,
    private val prefs: Prefs,
    private val steps: Steps,
    private val healthData: HealthData,
) {

    @Suppress("DEPRECATION")
    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun loadAsync(period: InsightPeriod, onLoaded: (InsightsSnapshot) -> Unit) {
        BgExecutor.execute {
            val snap = compute(period)
            BgExecutor.postMain { onLoaded(snap) }
        }
    }

    fun compute(period: InsightPeriod): InsightsSnapshot {
        val now = System.currentTimeMillis()
        BatteryTracker.sampleSticky(context, prefs)
        val hasNotifAccess = PagerListener.instance != null
        val stepsStr = steps.formatted()
        val calStr = healthData.formattedCalories()
        val sleepStr = healthData.formattedSleep()
        val hasHealth = healthData.hasAnyPermission()
        val batInfo = readDeviceBatteryInfo()
        val sysHealth = readSystemHealth()
        val effSteps = steps.effectiveTodaySteps()
        val stepsPct = if (effSteps >= 0L) ((effSteps * 100L) / 10_000L).toInt().coerceIn(0, 100) else 0
        val topNotifApps = if (hasNotifAccess) resolveTopNotifApps(now) else emptyList()

        if (!hasUsageAccess()) {
            val baseBatSum = buildBatterySummary(
                period = period,
                now = now,
                batInfo = batInfo,
                screenTimeMs = 0L,
                bgServiceTotalMs = 0L,
                wakeups = -1,
                hasNetworkData = false,
                wifiBytes = 0L,
                mobileBytes = 0L,
            )
            return InsightsSnapshot(
                period = period,
                hasUsageAccess = false,
                hasNotificationAccess = hasNotifAccess,
                screenTimeMs = 0L,
                usualScreenTimeMs = -1L,
                screenBars = emptyList(),
                screenAxisLabels = emptyList(),
                essentialsMs = 0L,
                nonEssentialMs = 0L,
                topApps = emptyList(),
                appLaunchCount = 0,
                longestSessionMs = 0L,
                dailyAvgMs = 0L,
                peakLabel = "--",
                peakDurationMs = 0L,
                unlocks = -1,
                usualUnlocks = -1,
                unlockBars = emptyList(),
                wakeups = -1,
                notificationsCount = -1,
                notificationBars = emptyList(),
                stepsFormatted = stepsStr,
                caloriesFormatted = calStr,
                sleepFormatted = sleepStr,
                hasHealthAccess = hasHealth,
                batteryInfo = batInfo,
                batterySummary = baseBatSum,
                systemHealth = sysHealth,
                topNotifApps = topNotifApps,
                stepsCount = effSteps,
                stepsGoalPct = stepsPct,
            )
        }

        val usm = context.getSystemService(UsageStatsManager::class.java)
            ?: return emptySnapshot(period, hasNotifAccess, stepsStr, calStr, sleepStr, hasHealth).copy(
                batteryInfo = batInfo,
                batterySummary = buildBatterySummary(period, now, batInfo, 0L, 0L, -1, false, 0L, 0L),
                systemHealth = sysHealth,
                topNotifApps = topNotifApps,
                stepsCount = effSteps,
                stepsGoalPct = stepsPct,
            )

        val base = when (period) {
            InsightPeriod.TODAY -> computeToday(usm, now, hasNotifAccess, stepsStr, calStr, sleepStr, hasHealth, batInfo)
            InsightPeriod.WEEK -> computeWeek(usm, now, hasNotifAccess, stepsStr, calStr, sleepStr, hasHealth, batInfo)
            InsightPeriod.MONTH -> computeMonth(usm, now, hasNotifAccess, stepsStr, calStr, sleepStr, hasHealth, batInfo)
            InsightPeriod.YEAR -> computeYear(usm, now, hasNotifAccess, stepsStr, calStr, sleepStr, hasHealth, batInfo)
        }
        return base.copy(
            batteryInfo = batInfo,
            systemHealth = sysHealth,
            topNotifApps = topNotifApps,
            stepsCount = effSteps,
            stepsGoalPct = stepsPct,
        )
    }

    private fun computeToday(
        usm: UsageStatsManager,
        now: Long,
        hasNotifAccess: Boolean,
        stepsStr: String,
        calStr: String,
        sleepStr: String,
        hasHealth: Boolean,
        batInfo: DeviceBatteryInfo?,
    ): InsightsSnapshot {
        val dayStart = InsightsMath.startOfLocalDay(now)
        val today = scanDayEvents(usm, dayStart, now, isLiveToday = true)
        val fgServiceByApp = queryFgServiceStats(usm, dayStart, now)

        val elapsedMs = (now - dayStart).coerceAtLeast(60_000L)
        var baseScreenSum = 0L
        var baseUnlockSum = 0
        var baseDays = 0
        for (d in 1..7) {
            val prevStart = dayStart - d * 86_400_000L
            val prevEnd = min(prevStart + elapsedMs, prevStart + 86_400_000L)
            val prev = scanDayEvents(usm, prevStart, prevEnd, isLiveToday = false)
            if (prev.totalMs > 0L || prev.unlocks > 0) {
                baseScreenSum += prev.totalMs
                baseUnlockSum += prev.unlocks
                baseDays++
            }
        }
        val usualScreen = if (baseDays > 0) baseScreenSum / baseDays else -1L
        val usualUnlocks = if (baseDays > 0) (baseUnlockSum.toFloat() / baseDays).roundToInt() else -1

        var peakIdx = 0
        var peakMs = 0L
        var nightMs = 0L
        for (i in 0 until 24) {
            if (today.hourlyMs[i] > peakMs) {
                peakMs = today.hourlyMs[i]
                peakIdx = i
            }
            if (i >= 22 || i < 5) {
                nightMs += today.hourlyMs[i]
            }
        }
        val peakLabel = if (peakMs > 0L) "${hourShort(peakIdx)}–${hourShort((peakIdx + 1) % 24)}" else "--"

        val notifHours = if (hasNotifAccess) PagerListener.readTodayNotificationHours(prefs, now) else IntArray(0)
        val notifTotal = if (hasNotifAccess) max(notifHours.sum(), PagerListener.readNotificationCount(context)) else -1

        val axis = listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p", 23 to "12a")
        val net = queryNetworkUsage(dayStart, now)
        val batSummary = buildBatterySummary(
            period = InsightPeriod.TODAY,
            now = now,
            batInfo = batInfo,
            screenTimeMs = today.totalMs,
            bgServiceTotalMs = fgServiceByApp.values.sum(),
            wakeups = today.wakeups,
            hasNetworkData = net.hasData,
            wifiBytes = net.wifiBytes,
            mobileBytes = net.mobileBytes,
        )
        val resolved = resolveDetailedAppsAndPower(
            today.perAppMs,
            today.launchesByApp,
            fgServiceByApp,
            net.wifiByPkg,
            net.mobileByPkg,
            today.totalMs,
            batSummary.estDrainedTodayMah,
        )

        return InsightsSnapshot(
            period = InsightPeriod.TODAY,
            hasUsageAccess = true,
            hasNotificationAccess = hasNotifAccess,
            screenTimeMs = today.totalMs,
            usualScreenTimeMs = usualScreen,
            screenBars = today.hourlyMs.toList(),
            screenAxisLabels = axis,
            essentialsMs = resolved.essMs,
            nonEssentialMs = resolved.nonEssMs,
            topApps = resolved.topApps,
            appLaunchCount = today.totalLaunches,
            longestSessionMs = today.longestSessionMs,
            dailyAvgMs = today.totalMs,
            peakLabel = peakLabel,
            peakDurationMs = peakMs,
            unlocks = today.unlocks,
            usualUnlocks = usualUnlocks,
            unlockBars = today.hourlyUnlocks.toList(),
            wakeups = today.wakeups,
            notificationsCount = notifTotal,
            notificationBars = notifHours.toList(),
            stepsFormatted = stepsStr,
            caloriesFormatted = calStr,
            sleepFormatted = sleepStr,
            hasHealthAccess = hasHealth,
            categories = resolved.categories,
            batterySummary = batSummary,
            appBattery = resolved.appBattery,
            hasNetworkData = net.hasData,
            totalWifiBytes = net.wifiBytes,
            totalMobileBytes = net.mobileBytes,
            topDataApps = net.topApps,
            firstUseMs = today.firstUseMs,
            nightUseMs = nightMs,
            distinctAppsCount = resolved.distinctAppsCount,
            activeDaysCount = if (today.totalMs > 0L) 1 else 0,
        )
    }

    private fun computeWeek(
        usm: UsageStatsManager,
        now: Long,
        hasNotifAccess: Boolean,
        stepsStr: String,
        calStr: String,
        sleepStr: String,
        hasHealth: Boolean,
        batInfo: DeviceBatteryInfo?,
    ): InsightsSnapshot {
        val todayStart = InsightsMath.startOfLocalDay(now)
        val weekStart = todayStart - 6L * 86_400_000L
        val dailyMs = LongArray(7)
        val dailyUnlocks = IntArray(7)
        val perApp = HashMap<String, Long>()
        val launches = HashMap<String, Int>()
        var totalLaunches = 0
        var longest = 0L
        var totalWakeups = 0
        var totalUnlocks = 0
        var daysWithEvents = 0
        var activeDays = 0
        var nightMs = 0L

        val labels = ArrayList<Pair<Int, String>>(7)
        val dayFmt = SimpleDateFormat("EEEEE", Locale.US)

        for (idx in 0 until 7) {
            val offsetDays = 6 - idx
            val dStart = todayStart - offsetDays * 86_400_000L
            val dEnd = if (offsetDays == 0) now else dStart + 86_400_000L
            labels.add(idx to dayFmt.format(Date(dStart)))

            val ev = scanDayEvents(usm, dStart, dEnd, isLiveToday = (offsetDays == 0))
            if (ev.hasAnyEvents) {
                daysWithEvents++
                dailyMs[idx] = ev.totalMs
                if (ev.totalMs > 0L) activeDays++
                dailyUnlocks[idx] = ev.unlocks
                totalUnlocks += ev.unlocks
                totalWakeups += ev.wakeups
                totalLaunches += ev.totalLaunches
                if (ev.longestSessionMs > longest) longest = ev.longestSessionMs
                for (h in 0 until 24) {
                    if (h >= 22 || h < 5) nightMs += ev.hourlyMs[h]
                }
                for ((pkg, ms) in ev.perAppMs) {
                    perApp[pkg] = (perApp[pkg] ?: 0L) + ms
                }
                for ((pkg, cnt) in ev.launchesByApp) {
                    launches[pkg] = (launches[pkg] ?: 0) + cnt
                }
            } else {
                val statsTotal = queryDailyStatsRange(usm, dStart, dEnd, perApp)
                dailyMs[idx] = statsTotal
                if (statsTotal > 0L) activeDays++
            }
        }

        val totalMs = dailyMs.sum()
        val prevStart = todayStart - 13L * 86_400_000L
        val prevEnd = todayStart - 6L * 86_400_000L
        val prevTotalMs = queryTotalTimeStats(usm, prevStart, prevEnd)
        val prevUnlocks = queryEventCount(usm, UsageStatsManager.INTERVAL_DAILY, prevStart, prevEnd, UsageEvents.Event.KEYGUARD_HIDDEN)

        var peakIdx = 0
        var peakMs = 0L
        val fullDayFmt = SimpleDateFormat("EEE", Locale.US)
        for (i in 0 until 7) {
            if (dailyMs[i] > peakMs) {
                peakMs = dailyMs[i]
                peakIdx = i
            }
        }
        val peakDate = todayStart - (6 - peakIdx) * 86_400_000L
        val peakLabel = if (peakMs > 0L) fullDayFmt.format(Date(peakDate)) else "--"

        val notifCounts = if (hasNotifAccess) readDailyNotifications(todayStart, 7) else emptyList()
        val notifTotal = if (hasNotifAccess) notifCounts.sum() else -1

        val fgServiceByApp = queryFgServiceStats(usm, weekStart, now)
        val net = queryNetworkUsage(weekStart, now)
        val finalUnlocks = if (daysWithEvents > 0) totalUnlocks else queryEventCount(usm, UsageStatsManager.INTERVAL_DAILY, weekStart, now, UsageEvents.Event.KEYGUARD_HIDDEN)
        val finalWakeups = if (daysWithEvents > 0) totalWakeups else queryEventCount(usm, UsageStatsManager.INTERVAL_DAILY, weekStart, now, UsageEvents.Event.SCREEN_INTERACTIVE)
        val batSummary = buildBatterySummary(
            period = InsightPeriod.WEEK,
            now = now,
            batInfo = batInfo,
            screenTimeMs = totalMs,
            bgServiceTotalMs = fgServiceByApp.values.sum(),
            wakeups = finalWakeups,
            hasNetworkData = net.hasData,
            wifiBytes = net.wifiBytes,
            mobileBytes = net.mobileBytes,
        )
        val totalDrainMah = if (batSummary.estFullCapacityMah > 0 && batSummary.periodDrainedPct > 0) {
            ((batSummary.estFullCapacityMah * batSummary.periodDrainedPct) / 100f).roundToInt()
        } else 0
        val resolved = resolveDetailedAppsAndPower(perApp, launches, fgServiceByApp, net.wifiByPkg, net.mobileByPkg, totalMs, totalDrainMah)

        return InsightsSnapshot(
            period = InsightPeriod.WEEK,
            hasUsageAccess = true,
            hasNotificationAccess = hasNotifAccess,
            screenTimeMs = totalMs,
            usualScreenTimeMs = if (prevTotalMs > 0L) prevTotalMs else -1L,
            screenBars = dailyMs.toList(),
            screenAxisLabels = labels,
            essentialsMs = resolved.essMs,
            nonEssentialMs = resolved.nonEssMs,
            topApps = resolved.topApps,
            appLaunchCount = totalLaunches,
            longestSessionMs = longest,
            dailyAvgMs = totalMs / 7L,
            peakLabel = peakLabel,
            peakDurationMs = peakMs,
            unlocks = finalUnlocks,
            usualUnlocks = if (prevUnlocks > 0) prevUnlocks else -1,
            unlockBars = if (daysWithEvents == 7) dailyUnlocks.toList() else emptyList(),
            wakeups = finalWakeups,
            notificationsCount = notifTotal,
            notificationBars = notifCounts,
            stepsFormatted = stepsStr,
            caloriesFormatted = calStr,
            sleepFormatted = sleepStr,
            hasHealthAccess = hasHealth,
            categories = resolved.categories,
            batterySummary = batSummary,
            appBattery = resolved.appBattery,
            hasNetworkData = net.hasData,
            totalWifiBytes = net.wifiBytes,
            totalMobileBytes = net.mobileBytes,
            topDataApps = net.topApps,
            nightUseMs = nightMs,
            distinctAppsCount = resolved.distinctAppsCount,
            activeDaysCount = activeDays,
        )
    }

    private fun computeMonth(
        usm: UsageStatsManager,
        now: Long,
        hasNotifAccess: Boolean,
        stepsStr: String,
        calStr: String,
        sleepStr: String,
        hasHealth: Boolean,
        batInfo: DeviceBatteryInfo?,
    ): InsightsSnapshot {
        val todayStart = InsightsMath.startOfLocalDay(now)
        val rangeStart = todayStart - 29L * 86_400_000L
        val dailyMs = LongArray(30)
        val perApp = HashMap<String, Long>()
        val fgServiceByApp = HashMap<String, Long>()
        val ownPkg = context.packageName

        val statsList = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, rangeStart, now) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val activeDaysSet = HashSet<Int>()
        for (st in statsList) {
            val pkg = st.packageName ?: continue
            if (pkg == ownPkg) continue
            val mid = (st.firstTimeStamp + st.lastTimeStamp) / 2L
            val dayIdx = ((InsightsMath.startOfLocalDay(mid) - rangeStart) / 86_400_000L).toInt()
            if (dayIdx in 0..29) {
                val fg = st.totalTimeInForeground
                if (fg > 0L) {
                    dailyMs[dayIdx] += fg
                    activeDaysSet.add(dayIdx)
                    perApp[pkg] = (perApp[pkg] ?: 0L) + fg
                }
                val fgs = st.totalTimeForegroundServiceUsed
                if (fgs > 0L) {
                    fgServiceByApp[pkg] = (fgServiceByApp[pkg] ?: 0L) + fgs
                }
            }
        }
        val todayExact = scanDayEvents(usm, todayStart, now, isLiveToday = true)
        if (todayExact.hasAnyEvents) {
            dailyMs[29] = todayExact.totalMs
            if (todayExact.totalMs > 0L) activeDaysSet.add(29)
        }

        val totalMs = dailyMs.sum()
        val prevTotalMs = queryTotalTimeStats(usm, rangeStart - 30L * 86_400_000L, rangeStart)

        var peakIdx = 0
        var peakMs = 0L
        for (i in 0 until 30) {
            if (dailyMs[i] > peakMs) {
                peakMs = dailyMs[i]
                peakIdx = i
            }
        }
        val dateFmt = SimpleDateFormat("d MMM", Locale.US)
        val peakLabel = if (peakMs > 0L) dateFmt.format(Date(rangeStart + peakIdx * 86_400_000L)) else "--"

        val unlocks = queryEventCount(usm, UsageStatsManager.INTERVAL_DAILY, rangeStart, now, UsageEvents.Event.KEYGUARD_HIDDEN)
        val wakeups = queryEventCount(usm, UsageStatsManager.INTERVAL_DAILY, rangeStart, now, UsageEvents.Event.SCREEN_INTERACTIVE)
        val prevUnlocks = queryEventCount(usm, UsageStatsManager.INTERVAL_DAILY, rangeStart - 30L * 86_400_000L, rangeStart, UsageEvents.Event.KEYGUARD_HIDDEN)

        val axis = listOf(0 to "-29d", 10 to "-20d", 20 to "-10d", 29 to "Today")
        val denomDays = max(1, activeDaysSet.size)
        val notifCounts = if (hasNotifAccess) readDailyNotifications(todayStart, 30) else emptyList()
        val notifTotal = if (hasNotifAccess) notifCounts.sum() else -1
        val net = queryNetworkUsage(rangeStart, now)
        val batSummary = buildBatterySummary(
            period = InsightPeriod.MONTH,
            now = now,
            batInfo = batInfo,
            screenTimeMs = totalMs,
            bgServiceTotalMs = fgServiceByApp.values.sum(),
            wakeups = wakeups,
            hasNetworkData = net.hasData,
            wifiBytes = net.wifiBytes,
            mobileBytes = net.mobileBytes,
        )
        val totalDrainMah = if (batSummary.estFullCapacityMah > 0 && batSummary.periodDrainedPct > 0) {
            ((batSummary.estFullCapacityMah * batSummary.periodDrainedPct) / 100f).roundToInt()
        } else 0
        val resolved = resolveDetailedAppsAndPower(perApp, emptyMap(), fgServiceByApp, net.wifiByPkg, net.mobileByPkg, totalMs, totalDrainMah)

        return InsightsSnapshot(
            period = InsightPeriod.MONTH,
            hasUsageAccess = true,
            hasNotificationAccess = hasNotifAccess,
            screenTimeMs = totalMs,
            usualScreenTimeMs = if (prevTotalMs > 0L) prevTotalMs else -1L,
            screenBars = dailyMs.toList(),
            screenAxisLabels = axis,
            essentialsMs = resolved.essMs,
            nonEssentialMs = resolved.nonEssMs,
            topApps = resolved.topApps,
            appLaunchCount = -1,
            longestSessionMs = todayExact.longestSessionMs,
            dailyAvgMs = totalMs / denomDays,
            peakLabel = peakLabel,
            peakDurationMs = peakMs,
            unlocks = unlocks,
            usualUnlocks = if (prevUnlocks > 0) prevUnlocks else -1,
            unlockBars = emptyList(),
            wakeups = wakeups,
            notificationsCount = notifTotal,
            notificationBars = notifCounts,
            stepsFormatted = stepsStr,
            caloriesFormatted = calStr,
            sleepFormatted = sleepStr,
            hasHealthAccess = hasHealth,
            categories = resolved.categories,
            batterySummary = batSummary,
            appBattery = resolved.appBattery,
            hasNetworkData = net.hasData,
            totalWifiBytes = net.wifiBytes,
            totalMobileBytes = net.mobileBytes,
            topDataApps = net.topApps,
            distinctAppsCount = resolved.distinctAppsCount,
            activeDaysCount = activeDaysSet.size,
        )
    }

    private fun computeYear(
        usm: UsageStatsManager,
        now: Long,
        hasNotifAccess: Boolean,
        stepsStr: String,
        calStr: String,
        sleepStr: String,
        hasHealth: Boolean,
        batInfo: DeviceBatteryInfo?,
    ): InsightsSnapshot {
        val calNow = Calendar.getInstance().apply { timeInMillis = now }
        val curYear = calNow.get(Calendar.YEAR)
        val curMonth = calNow.get(Calendar.MONTH)

        val startCal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -11)
        }
        val rangeStart = startCal.timeInMillis
        val monthlyMs = LongArray(12)
        val perApp = HashMap<String, Long>()
        val fgServiceByApp = HashMap<String, Long>()
        val ownPkg = context.packageName

        val labels = ArrayList<Pair<Int, String>>(12)
        val mFmt = SimpleDateFormat("MMMMM", Locale.US)
        val fullMFmt = SimpleDateFormat("MMM", Locale.US)
        val iter = startCal.clone() as Calendar
        for (i in 0 until 12) {
            labels.add(i to mFmt.format(iter.time))
            iter.add(Calendar.MONTH, 1)
        }

        val statsList = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_MONTHLY, rangeStart, now) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val activeMonths = HashSet<Int>()
        for (st in statsList) {
            val pkg = st.packageName ?: continue
            if (pkg == ownPkg) continue
            val mid = (st.firstTimeStamp + st.lastTimeStamp) / 2L
            val mc = Calendar.getInstance().apply { timeInMillis = mid }
            val monthDiff = (curYear - mc.get(Calendar.YEAR)) * 12 + (curMonth - mc.get(Calendar.MONTH))
            val idx = 11 - monthDiff
            if (idx in 0..11) {
                val fg = st.totalTimeInForeground
                if (fg > 0L) {
                    monthlyMs[idx] += fg
                    activeMonths.add(idx)
                    perApp[pkg] = (perApp[pkg] ?: 0L) + fg
                }
                val fgs = st.totalTimeForegroundServiceUsed
                if (fgs > 0L) {
                    fgServiceByApp[pkg] = (fgServiceByApp[pkg] ?: 0L) + fgs
                }
            }
        }

        val totalMs = monthlyMs.sum()
        var peakIdx = 0
        var peakMs = 0L
        for (i in 0 until 12) {
            if (monthlyMs[i] > peakMs) {
                peakMs = monthlyMs[i]
                peakIdx = i
            }
        }
        val pCal = (startCal.clone() as Calendar).apply { add(Calendar.MONTH, peakIdx) }
        val peakLabel = if (peakMs > 0L) fullMFmt.format(pCal.time) else "--"

        val unlocks = queryEventCount(usm, UsageStatsManager.INTERVAL_MONTHLY, rangeStart, now, UsageEvents.Event.KEYGUARD_HIDDEN)
        val wakeups = queryEventCount(usm, UsageStatsManager.INTERVAL_MONTHLY, rangeStart, now, UsageEvents.Event.SCREEN_INTERACTIVE)
        val totalDaysInRange = max(1L, (now - rangeStart) / 86_400_000L + 1L)
        val approxActiveDays = if (activeMonths.size <= 1) max(1L, calNow.get(Calendar.DAY_OF_MONTH).toLong()) else max(1L, (activeMonths.size - 1) * 30L + calNow.get(Calendar.DAY_OF_MONTH))
        val notifTotal = if (hasNotifAccess) readAllStoredNotifications() else -1
        val net = queryNetworkUsage(rangeStart, now)
        val batSummary = buildBatterySummary(
            period = InsightPeriod.YEAR,
            now = now,
            batInfo = batInfo,
            screenTimeMs = totalMs,
            bgServiceTotalMs = fgServiceByApp.values.sum(),
            wakeups = wakeups,
            hasNetworkData = net.hasData,
            wifiBytes = net.wifiBytes,
            mobileBytes = net.mobileBytes,
        )
        val totalDrainMah = if (batSummary.estFullCapacityMah > 0 && batSummary.periodDrainedPct > 0) {
            ((batSummary.estFullCapacityMah * batSummary.periodDrainedPct) / 100f).roundToInt()
        } else 0
        val resolved = resolveDetailedAppsAndPower(perApp, emptyMap(), fgServiceByApp, net.wifiByPkg, net.mobileByPkg, totalMs, totalDrainMah)

        return InsightsSnapshot(
            period = InsightPeriod.YEAR,
            hasUsageAccess = true,
            hasNotificationAccess = hasNotifAccess,
            screenTimeMs = totalMs,
            usualScreenTimeMs = -1L,
            screenBars = monthlyMs.toList(),
            screenAxisLabels = labels,
            essentialsMs = resolved.essMs,
            nonEssentialMs = resolved.nonEssMs,
            topApps = resolved.topApps,
            appLaunchCount = -1,
            longestSessionMs = 0L,
            dailyAvgMs = totalMs / min(totalDaysInRange, approxActiveDays),
            peakLabel = peakLabel,
            peakDurationMs = peakMs,
            unlocks = unlocks,
            usualUnlocks = -1,
            unlockBars = emptyList(),
            wakeups = wakeups,
            notificationsCount = notifTotal,
            notificationBars = emptyList(),
            stepsFormatted = stepsStr,
            caloriesFormatted = calStr,
            sleepFormatted = sleepStr,
            hasHealthAccess = hasHealth,
            categories = resolved.categories,
            batterySummary = batSummary,
            appBattery = resolved.appBattery,
            hasNetworkData = net.hasData,
            totalWifiBytes = net.wifiBytes,
            totalMobileBytes = net.mobileBytes,
            topDataApps = net.topApps,
            distinctAppsCount = resolved.distinctAppsCount,
            activeDaysCount = activeMonths.size,
        )
    }

    private fun buildBatterySummary(
        period: InsightPeriod,
        now: Long,
        batInfo: DeviceBatteryInfo?,
        screenTimeMs: Long,
        bgServiceTotalMs: Long,
        wakeups: Int,
        hasNetworkData: Boolean,
        wifiBytes: Long,
        mobileBytes: Long,
    ): BatteryPeriodSummary {
        val todayStart = InsightsMath.startOfLocalDay(now)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        val drainMap = prefs.batDailyDrainMap
        val screenDrainMap = prefs.batDailyScreenDrainMap
        val chargeMap = prefs.batDailyChargeMap

        val todayDrained = drainMap[todayKey]?.toIntOrNull() ?: 0
        val todayScrDrain = (screenDrainMap[todayKey]?.toIntOrNull() ?: 0).coerceAtMost(todayDrained)
        val todayStandbyDrain = (todayDrained - todayScrDrain).coerceAtLeast(0)
        val todayCharged = chargeMap[todayKey]?.toIntOrNull() ?: 0

        val weekKeys = BatteryTracker.dayKeysBack(todayStart, 7)
        val (weekAvg, weekTracked) = BatteryHistoryMath.averageObservedDrain(weekKeys, drainMap)

        val dayFmt = SimpleDateFormat("EEEEE", Locale.US)
        val fullDayFmt = SimpleDateFormat("EEE", Locale.US)
        val dateFmt = SimpleDateFormat("d MMM", Locale.US)

        val targetKeys: List<String>
        val bars: List<Int>
        val axis: List<Pair<Int, String>>
        var peakLbl = "--"
        var peakPct = 0

        when (period) {
            InsightPeriod.TODAY, InsightPeriod.WEEK -> {
                targetKeys = weekKeys
                bars = weekKeys.map { drainMap[it]?.toIntOrNull() ?: 0 }
                axis = ArrayList<Pair<Int, String>>(7).apply {
                    for (i in 0 until 7) {
                        add(i to dayFmt.format(Date(todayStart - (6 - i) * 86_400_000L)))
                    }
                }
                for (i in bars.indices) {
                    if (bars[i] > peakPct) {
                        peakPct = bars[i]
                        peakLbl = fullDayFmt.format(Date(todayStart - (6 - i) * 86_400_000L))
                    }
                }
            }
            InsightPeriod.MONTH -> {
                targetKeys = BatteryTracker.dayKeysBack(todayStart, 30)
                bars = targetKeys.map { drainMap[it]?.toIntOrNull() ?: 0 }
                axis = listOf(0 to "-29d", 10 to "-20d", 20 to "-10d", 29 to "Today")
                for (i in bars.indices) {
                    if (bars[i] > peakPct) {
                        peakPct = bars[i]
                        peakLbl = dateFmt.format(Date(todayStart - (29 - i) * 86_400_000L))
                    }
                }
            }
            InsightPeriod.YEAR -> {
                val sortedKeys = drainMap.keys.sorted()
                targetKeys = sortedKeys
                bars = emptyList()
                axis = emptyList()
                for (k in sortedKeys) {
                    val v = drainMap[k]?.toIntOrNull() ?: 0
                    if (v > peakPct) {
                        peakPct = v
                        peakLbl = k.substring(5)
                    }
                }
            }
        }

        val periodDrained = targetKeys.sumOf { drainMap[it]?.toIntOrNull() ?: 0 }
        val periodCharged = targetKeys.sumOf { chargeMap[it]?.toIntOrNull() ?: 0 }
        val (periodAvg, periodTracked) = BatteryHistoryMath.averageObservedDrain(targetKeys, drainMap)

        val estUsableCap = if (batInfo != null) {
            BatteryHistoryMath.estimateFullCapacityMah(batInfo.chargeCounterMah, batInfo.levelPct)
        } else -1
        val estFullCap = if (batInfo != null && batInfo.designCapacityMah > 0) {
            batInfo.designCapacityMah
        } else {
            estUsableCap
        }
        val healthPct = if (batInfo != null && batInfo.designCapacityMah > 0) {
            val usableOrNow = if (estUsableCap > 0) estUsableCap else -1
            BatteryHistoryMath.calculateHealthPct(usableOrNow, batInfo.designCapacityMah)
        } else -1
        val startDate = prefs.batteryStartDate
        val startMs = BatteryHistoryMath.parseDateMillis(startDate)
        val ageLabel = BatteryHistoryMath.formatAge(startMs, now)
        val ageDays = BatteryHistoryMath.ageDays(startMs, now)
        val estDrainedTodayMah = if (estFullCap > 0 && todayDrained > 0) {
            ((estFullCap * todayDrained) / 100f).roundToInt()
        } else 0
        val estHoursLeft = if (batInfo != null) {
            BatteryHistoryMath.estimateHoursRemaining(batInfo.chargeCounterMah, batInfo.currentMa, batInfo.charging)
        } else -1f

        val subsystems = buildSubsystems(
            period = period,
            now = now,
            todayStart = todayStart,
            screenTimeMs = screenTimeMs,
            bgServiceTotalMs = bgServiceTotalMs,
            wakeups = wakeups,
            hasNetworkData = hasNetworkData,
            wifiBytes = wifiBytes,
            mobileBytes = mobileBytes,
        )

        return BatteryPeriodSummary(
            todayDrainedPct = todayDrained,
            todayScreenDrainPct = todayScrDrain,
            todayStandbyDrainPct = todayStandbyDrain,
            todayChargedPct = todayCharged,
            weekAvgPct = weekAvg,
            weekTrackedDays = weekTracked,
            periodDrainedPct = periodDrained,
            periodDailyAvgPct = periodAvg,
            periodTrackedDays = periodTracked,
            periodChargedPct = periodCharged,
            peakDrainLabel = peakLbl,
            peakDrainPct = peakPct,
            drainBars = bars,
            drainAxisLabels = axis,
            estFullCapacityMah = estFullCap,
            estUsableCapacityMah = estUsableCap,
            healthPct = healthPct,
            batteryAgeLabel = ageLabel,
            batteryAgeDays = ageDays,
            batteryStartDate = startDate,
            estDrainedTodayMah = estDrainedTodayMah,
            estHoursLeft = estHoursLeft,
            subsystems = subsystems,
        )
    }

    private fun buildSubsystems(
        period: InsightPeriod,
        now: Long,
        todayStart: Long,
        screenTimeMs: Long,
        bgServiceTotalMs: Long,
        wakeups: Int,
        hasNetworkData: Boolean,
        wifiBytes: Long,
        mobileBytes: Long,
    ): List<BatterySubsystemItem> {
        val elapsedMs = when (period) {
            InsightPeriod.TODAY -> (now - todayStart).coerceAtLeast(60_000L)
            InsightPeriod.WEEK -> (now - (todayStart - 6L * 86_400_000L)).coerceAtLeast(60_000L)
            InsightPeriod.MONTH -> (now - (todayStart - 29L * 86_400_000L)).coerceAtLeast(60_000L)
            InsightPeriod.YEAR -> 365L * 86_400_000L
        }
        val standbyMs = (elapsedMs - screenTimeMs).coerceAtLeast(0L)

        val scores = ArrayList<Pair<String, Float>>(4)
        val details = HashMap<String, String>(4)

        val screenScore = (screenTimeMs / 60_000f) * 1.6f
        if (screenScore > 0f) {
            scores.add("Display & Active" to screenScore)
            details["Display & Active"] = InsightsMath.formatDurationMs(screenTimeMs)
        }

        if (hasNetworkData && (mobileBytes + wifiBytes) > 0L) {
            val radioScore = (mobileBytes / 1_048_576f) * 0.35f + (wifiBytes / 1_048_576f) * 0.08f
            if (radioScore > 0.1f) {
                scores.add("Mobile & Wi-Fi" to radioScore)
                details["Mobile & Wi-Fi"] = "${InsightsMath.formatBytes(mobileBytes)} Cell · ${InsightsMath.formatBytes(wifiBytes)} Wi-Fi"
            }
        }

        if (bgServiceTotalMs > 60_000L) {
            val bgScore = (bgServiceTotalMs / 60_000f) * 0.08f
            scores.add("BG Services" to bgScore)
            details["BG Services"] = "${InsightsMath.formatDurationMs(bgServiceTotalMs)} runtime"
        }

        val standbyScore = (standbyMs / 3_600_000f) * 1.2f + (wakeups.coerceAtLeast(0) * 0.2f)
        if (standbyScore > 0f) {
            scores.add("Standby & Wakeups" to standbyScore)
            val wakePart = if (wakeups >= 0) " · ${wakeups}w" else ""
            details["Standby & Wakeups"] = "${InsightsMath.formatDurationMs(standbyMs)}$wakePart"
        }

        val shares = InsightsMath.computeWeightedShares(scores)
        return scores
            .sortedByDescending { shares[it.first] ?: 0 }
            .mapNotNull { (key, _) ->
                val pct = shares[key] ?: return@mapNotNull null
                BatterySubsystemItem(key, pct, details[key].orEmpty())
            }
    }

    private class ResolvedAppsBundle(
        val essMs: Long,
        val nonEssMs: Long,
        val topApps: List<AppUsageItem>,
        val categories: List<CategoryUsageItem>,
        val appBattery: List<AppBatteryItem>,
        val distinctAppsCount: Int,
    )

    private fun resolveDetailedAppsAndPower(
        perAppMs: Map<String, Long>,
        launchesByApp: Map<String, Int>,
        fgServiceByApp: Map<String, Long>,
        wifiByPkg: Map<String, Long>,
        mobileByPkg: Map<String, Long>,
        totalForegroundMs: Long,
        totalDrainedMah: Int,
    ): ResolvedAppsBundle {
        val essentialPkgs = appRepo.essentialsApps().map { it.packageName }.toHashSet()
        val labelByPkg = HashMap<String, String>()
        for (app in appRepo.allAppsSorted()) {
            labelByPkg.putIfAbsent(app.packageName, app.displayLabel)
        }
        val pm = context.packageManager

        val allPkgs = HashSet<String>(perAppMs.keys)
        allPkgs.addAll(fgServiceByApp.keys)
        allPkgs.addAll(wifiByPkg.keys)
        allPkgs.addAll(mobileByPkg.keys)
        allPkgs.remove(context.packageName)

        var essMs = 0L
        var nonEssMs = 0L
        var distinctApps = 0
        val catMs = HashMap<String, Long>()
        val rawItems = ArrayList<AppUsageItem>(perAppMs.size)
        val powerScores = ArrayList<Pair<String, Float>>(allPkgs.size)
        val metaMap = HashMap<String, AppPowerMeta>(allPkgs.size)

        for (pkg in allPkgs) {
            val fgMs = perAppMs[pkg] ?: 0L
            val bgMs = fgServiceByApp[pkg] ?: 0L
            val wBytes = wifiByPkg[pkg] ?: 0L
            val mBytes = mobileByPkg[pkg] ?: 0L
            val netBytes = wBytes + mBytes
            if (fgMs <= 0L && bgMs < 60_000L && netBytes < 1_048_576L) continue

            val ai = try {
                pm.getApplicationInfo(pkg, 0)
            } catch (_: Exception) {
                null
            }
            val lbl = labelByPkg[pkg] ?: (ai?.let {
                try {
                    pm.getApplicationLabel(it).toString().trim().ifEmpty { null }
                } catch (_: Exception) {
                    null
                }
            } ?: pkg.substringAfterLast('.'))
            val pmCat = ai?.category ?: ApplicationInfo.CATEGORY_UNDEFINED
            val catLabel = InsightsMath.categoryLabel(pmCat, pkg, lbl)
            val launchCount = launchesByApp[pkg] ?: 0

            if (fgMs > 0L) {
                distinctApps++
                val isEss = pkg in essentialPkgs
                if (isEss) essMs += fgMs else nonEssMs += fgMs
                catMs[catLabel] = (catMs[catLabel] ?: 0L) + fgMs
                val pct = if (totalForegroundMs > 0L) ((fgMs * 100f) / totalForegroundMs).roundToInt().coerceIn(0, 100) else 0
                rawItems.add(
                    AppUsageItem(
                        packageName = pkg,
                        label = lbl,
                        durationMs = fgMs,
                        launches = launchCount,
                        isEssential = isEss,
                        category = catLabel,
                        pctShare = pct,
                        bgServiceMs = bgMs,
                    ),
                )
            }

            val score = InsightsMath.appPowerScore(fgMs, bgMs, pmCat, mBytes, wBytes, launchCount)
            if (score > 0.2f) {
                powerScores.add(pkg to score)
                metaMap[pkg] = AppPowerMeta(lbl, fgMs, bgMs, netBytes, catLabel)
            }
        }

        rawItems.sortByDescending { it.durationMs }

        val denomCat = (essMs + nonEssMs).coerceAtLeast(1L)
        val categories = catMs.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (cName, cMs) ->
                CategoryUsageItem(
                    label = cName,
                    durationMs = cMs,
                    pctShare = ((cMs * 100f) / denomCat).roundToInt().coerceIn(0, 100),
                )
            }

        val shareMap = InsightsMath.computeWeightedShares(powerScores)
        val batItems = shareMap.entries
            .sortedByDescending { it.value }
            .take(10)
            .mapNotNull { (pkg, pct) ->
                val meta = metaMap[pkg] ?: return@mapNotNull null
                val estMah = if (totalDrainedMah > 0) ((totalDrainedMah * pct) / 100f).roundToInt() else 0
                AppBatteryItem(
                    packageName = pkg,
                    label = meta.label,
                    pctShare = pct,
                    fgMs = meta.fgMs,
                    bgServiceMs = meta.bgMs,
                    netBytes = meta.netBytes,
                    category = meta.category,
                    estMah = estMah,
                )
            }

        return ResolvedAppsBundle(
            essMs = essMs,
            nonEssMs = nonEssMs,
            topApps = rawItems.take(12),
            categories = categories,
            appBattery = batItems,
            distinctAppsCount = distinctApps,
        )
    }

    private class AppPowerMeta(
        val label: String,
        val fgMs: Long,
        val bgMs: Long,
        val netBytes: Long,
        val category: String,
    )

    private fun queryFgServiceStats(usm: UsageStatsManager, startMs: Long, endMs: Long): Map<String, Long> {
        val ownPkg = context.packageName
        val stats = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs) ?: return emptyMap()
        } catch (_: Exception) {
            return emptyMap()
        }
        val out = HashMap<String, Long>()
        for (st in stats) {
            val pkg = st.packageName ?: continue
            if (pkg == ownPkg) continue
            val mid = (st.firstTimeStamp + st.lastTimeStamp) / 2L
            if (mid !in startMs..endMs) continue
            val fgs = st.totalTimeForegroundServiceUsed
            if (fgs > 0L) {
                out[pkg] = (out[pkg] ?: 0L) + fgs
            }
        }
        return out
    }

    private class NetworkSummary(
        val hasData: Boolean,
        val wifiBytes: Long,
        val mobileBytes: Long,
        val topApps: List<AppDataUsageItem>,
        val wifiByPkg: Map<String, Long>,
        val mobileByPkg: Map<String, Long>,
    )

    @Suppress("DEPRECATION")
    private fun queryNetworkUsage(startMs: Long, endMs: Long): NetworkSummary {
        val nsm = context.getSystemService(NetworkStatsManager::class.java)
            ?: return NetworkSummary(false, 0L, 0L, emptyList(), emptyMap(), emptyMap())
        val pm = context.packageManager
        val wifiByUid = HashMap<Int, Long>()
        val mobileByUid = HashMap<Int, Long>()
        var totalWifi = 0L
        var totalMobile = 0L
        var anyRead = false

        fun readType(netType: Int, map: MutableMap<Int, Long>): Long {
            var sum = 0L
            try {
                val stats = nsm.querySummary(netType, null, startMs, endMs) ?: return 0L
                val bucket = NetworkStats.Bucket()
                stats.use { s ->
                    anyRead = true
                    while (s.hasNextBucket()) {
                        s.getNextBucket(bucket)
                        val bytes = (bucket.rxBytes + bucket.txBytes).coerceAtLeast(0L)
                        if (bytes > 0L) {
                            sum += bytes
                            val uid = bucket.uid
                            if (uid >= Process.FIRST_APPLICATION_UID) {
                                map[uid] = (map[uid] ?: 0L) + bytes
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            }
            return sum
        }

        totalWifi = readType(ConnectivityManager.TYPE_WIFI, wifiByUid)
        totalMobile = readType(ConnectivityManager.TYPE_MOBILE, mobileByUid)

        if (!anyRead && totalWifi == 0L && totalMobile == 0L) {
            return NetworkSummary(false, 0L, 0L, emptyList(), emptyMap(), emptyMap())
        }

        val uids = HashSet<Int>(wifiByUid.keys)
        uids.addAll(mobileByUid.keys)
        val labelByPkg = HashMap<String, String>()
        for (app in appRepo.allAppsSorted()) {
            labelByPkg.putIfAbsent(app.packageName, app.displayLabel)
        }

        val apps = ArrayList<AppDataUsageItem>(uids.size)
        val wifiByPkg = HashMap<String, Long>(uids.size)
        val mobileByPkg = HashMap<String, Long>(uids.size)
        for (uid in uids) {
            val wBytes = wifiByUid[uid] ?: 0L
            val mBytes = mobileByUid[uid] ?: 0L
            val pkg = try {
                pm.getPackagesForUid(uid)?.firstOrNull()
            } catch (_: Exception) {
                null
            } ?: continue
            if (pkg == context.packageName) continue
            if (wBytes > 0L) wifiByPkg[pkg] = (wifiByPkg[pkg] ?: 0L) + wBytes
            if (mBytes > 0L) mobileByPkg[pkg] = (mobileByPkg[pkg] ?: 0L) + mBytes
            if (wBytes + mBytes < 1024L) continue
            val lbl = labelByPkg[pkg] ?: resolvePackageLabel(pm, pkg)
            apps.add(AppDataUsageItem(pkg, lbl, wBytes, mBytes))
        }
        apps.sortByDescending { it.totalBytes }
        return NetworkSummary(true, totalWifi, totalMobile, apps.take(6), wifiByPkg, mobileByPkg)
    }

    private fun readBatteryLevelFraction(): Float {
        return try {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return 0.7f
            val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level >= 0 && scale > 0) (level.toFloat() / scale).coerceIn(0f, 1f) else 0.7f
        } catch (_: Exception) {
            0.7f
        }
    }

    private fun readDeviceBatteryInfo(): DeviceBatteryInfo? {
        val sticky = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        } ?: return null

        val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 0
        val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val fullCharged = status == BatteryManager.BATTERY_STATUS_FULL || pct == 100
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val pluggedLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> if (status == BatteryManager.BATTERY_STATUS_FULL) "FULL (AC)" else "CHG AC"
            BatteryManager.BATTERY_PLUGGED_USB -> if (status == BatteryManager.BATTERY_STATUS_FULL) "FULL (USB)" else "CHG USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> if (status == BatteryManager.BATTERY_STATUS_FULL) "FULL (WLS)" else "CHG WLS"
            BatteryManager.BATTERY_PLUGGED_DOCK -> "DOCK"
            else -> if (charging) "CHARGING" else "DISCHARGING"
        }
        val tempC = WeatherFormat.batteryTempFromTenths(sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE))
        val voltageMv = sticky.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val healthCode = sticky.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "GOOD"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "HOT"
            BatteryManager.BATTERY_HEALTH_COLD -> "COLD"
            BatteryManager.BATTERY_HEALTH_DEAD -> "POOR"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "HIGH V"
            else -> "--"
        }
        val bm = context.getSystemService(BatteryManager::class.java)
        val rawCurrent = try {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: Int.MIN_VALUE
        } catch (_: Exception) {
            Int.MIN_VALUE
        }
        val currentMa = InsightsMath.normalizeCurrentMa(rawCurrent)
        val rawCharge = try {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: Int.MIN_VALUE
        } catch (_: Exception) {
            Int.MIN_VALUE
        }
        val chargeMah = if (rawCharge != Int.MIN_VALUE && rawCharge > 0) rawCharge / 1000 else -1
        val rawEnergyNwh = try {
            bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER) ?: -1L
        } catch (_: Exception) {
            -1L
        }
        val energyWh = when {
            rawEnergyNwh in 1_000_000L..200_000_000_000L -> (rawEnergyNwh / 1_000_000_000.0).toFloat()
            chargeMah > 0 && voltageMv > 0 -> (chargeMah * voltageMv) / 1_000_000f
            else -> -1f
        }
        val chargeTimeRemMs = if (charging && status != BatteryManager.BATTERY_STATUS_FULL) {
            try {
                bm?.computeChargeTimeRemaining()?.takeIf { it > 0L } ?: -1L
            } catch (_: Exception) {
                -1L
            }
        } else {
            -1L
        }
        val designMah = if (prefs.batteryRatedCapMah > 0) {
            prefs.batteryRatedCapMah
        } else {
            BatteryTracker.readDesignCapacityMah(context)
        }
        val pm = context.getSystemService(PowerManager::class.java)
        val powerSave = pm?.isPowerSaveMode == true

        return DeviceBatteryInfo(
            levelPct = pct,
            charging = charging,
            fullCharged = fullCharged,
            pluggedLabel = pluggedLabel,
            tempC = tempC,
            voltageMv = voltageMv,
            currentMa = currentMa,
            chargeCounterMah = chargeMah,
            designCapacityMah = designMah,
            energyWh = energyWh,
            chargeTimeRemainingMs = chargeTimeRemMs,
            healthLabel = healthLabel,
            powerSave = powerSave,
        )
    }

    private fun readSystemHealth(): SystemHealthInfo? {
        return try {
            val am = context.getSystemService(ActivityManager::class.java)
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)

            val stat = StatFs(Environment.getDataDirectory().path)
            val freeStorage = stat.availableBytes
            val totalStorage = stat.totalBytes

            SystemHealthInfo(
                ramFreeBytes = memInfo.availMem.coerceAtLeast(0L),
                ramTotalBytes = memInfo.totalMem.coerceAtLeast(0L),
                storageFreeBytes = freeStorage.coerceAtLeast(0L),
                storageTotalBytes = totalStorage.coerceAtLeast(0L),
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveTopNotifApps(now: Long): List<NotifAppItem> {
        val raw = PagerListener.readTodayAppNotificationCounts(prefs, now)
        if (raw.isEmpty()) return emptyList()
        val pm = context.packageManager
        val labelByPkg = HashMap<String, String>()
        for (app in appRepo.allAppsSorted()) {
            labelByPkg.putIfAbsent(app.packageName, app.displayLabel)
        }
        return raw.take(6).map { (pkg, cnt) ->
            val lbl = labelByPkg[pkg] ?: resolvePackageLabel(pm, pkg)
            NotifAppItem(pkg, lbl, cnt)
        }
    }

    private fun resolvePackageLabel(pm: PackageManager, pkg: String): String = try {
        val ai = pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(ai).toString().trim().ifEmpty { pkg }
    } catch (_: Exception) {
        pkg.substringAfterLast('.')
    }

    private fun readDailyNotifications(todayStart: Long, days: Int): List<Int> {
        val hist = prefs.notifDailyHistory
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = ArrayList<Int>(days)
        for (i in 0 until days) {
            val offset = days - 1 - i
            val dMs = todayStart - offset * 86_400_000L
            val key = fmt.format(Date(dMs))
            out.add(hist[key]?.toIntOrNull() ?: 0)
        }
        return out
    }

    private fun readAllStoredNotifications(): Int =
        prefs.notifDailyHistory.values.sumOf { it.toIntOrNull() ?: 0 }

    private fun queryDailyStatsRange(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long,
        perAppOut: MutableMap<String, Long>,
    ): Long {
        val ownPkg = context.packageName
        val stats = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs) ?: return 0L
        } catch (_: Exception) {
            return 0L
        }
        var sum = 0L
        for (st in stats) {
            val pkg = st.packageName ?: continue
            if (pkg == ownPkg) continue
            val fg = st.totalTimeInForeground
            if (fg <= 0L) continue
            val mid = (st.firstTimeStamp + st.lastTimeStamp) / 2L
            if (mid in startMs..endMs) {
                sum += fg
                perAppOut[pkg] = (perAppOut[pkg] ?: 0L) + fg
            }
        }
        return sum
    }

    private fun queryTotalTimeStats(usm: UsageStatsManager, startMs: Long, endMs: Long): Long {
        val ownPkg = context.packageName
        val stats = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs) ?: return 0L
        } catch (_: Exception) {
            return 0L
        }
        var sum = 0L
        for (st in stats) {
            val pkg = st.packageName ?: continue
            if (pkg == ownPkg) continue
            val mid = (st.firstTimeStamp + st.lastTimeStamp) / 2L
            if (mid in startMs..endMs) {
                sum += st.totalTimeInForeground
            }
        }
        return sum
    }

    private fun queryEventCount(
        usm: UsageStatsManager,
        interval: Int,
        startMs: Long,
        endMs: Long,
        eventType: Int,
    ): Int {
        val list: List<EventStats> = try {
            usm.queryEventStats(interval, startMs, endMs) ?: return -1
        } catch (_: Exception) {
            return -1
        }
        var sum = 0
        var seenType = false
        for (es in list) {
            if (es.eventType == eventType) {
                seenType = true
                sum += es.count
            }
        }
        return if (seenType) sum else -1
    }

    private fun emptySnapshot(
        period: InsightPeriod,
        hasNotifAccess: Boolean,
        stepsStr: String,
        calStr: String,
        sleepStr: String,
        hasHealth: Boolean,
    ) = InsightsSnapshot(
        period = period,
        hasUsageAccess = false,
        hasNotificationAccess = hasNotifAccess,
        screenTimeMs = 0L,
        usualScreenTimeMs = -1L,
        screenBars = emptyList(),
        screenAxisLabels = emptyList(),
        essentialsMs = 0L,
        nonEssentialMs = 0L,
        topApps = emptyList(),
        appLaunchCount = 0,
        longestSessionMs = 0L,
        dailyAvgMs = 0L,
        peakLabel = "--",
        peakDurationMs = 0L,
        unlocks = -1,
        usualUnlocks = -1,
        unlockBars = emptyList(),
        wakeups = -1,
        notificationsCount = -1,
        notificationBars = emptyList(),
        stepsFormatted = stepsStr,
        caloriesFormatted = calStr,
        sleepFormatted = sleepStr,
        hasHealthAccess = hasHealth,
    )

    private class DayEventScan(
        val hasAnyEvents: Boolean,
        val totalMs: Long,
        val hourlyMs: LongArray,
        val perAppMs: Map<String, Long>,
        val launchesByApp: Map<String, Int>,
        val totalLaunches: Int,
        val longestSessionMs: Long,
        val unlocks: Int,
        val hourlyUnlocks: IntArray,
        val wakeups: Int,
        val firstUseMs: Long,
    )

    private fun scanDayEvents(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long,
        isLiveToday: Boolean,
    ): DayEventScan {
        val ownPkg = context.packageName
        val pm = if (isLiveToday) context.getSystemService(PowerManager::class.java) else null
        val events = try {
            usm.queryEvents(startMs, endMs)
        } catch (_: Exception) {
            null
        } ?: return DayEventScan(false, 0L, LongArray(24), emptyMap(), emptyMap(), 0, 0L, 0, IntArray(24), 0, 0L)

        val hourlyMs = LongArray(24)
        val hourlyUnlocks = IntArray(24)
        val perAppMs = HashMap<String, Long>()
        val launchesByApp = HashMap<String, Int>()
        val event = UsageEvents.Event()

        var hasEvents = false
        var activePkg: String? = null
        var activeStart = 0L
        var lastLaunchedPkg: String? = null
        var totalMs = 0L
        var longestSession = 0L
        var totalLaunches = 0
        var unlocks = 0
        var wakeups = 0
        var firstUse = 0L

        fun closeActive(atTs: Long) {
            val pkg = activePkg ?: return
            if (atTs > activeStart) {
                val dur = atTs - activeStart
                totalMs += dur
                perAppMs[pkg] = (perAppMs[pkg] ?: 0L) + dur
                if (dur > longestSession) longestSession = dur
                InsightsMath.addMsAcrossHourlyBuckets(activeStart, atTs, startMs, hourlyMs)
            }
            activePkg = null
            activeStart = 0L
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            hasEvents = true
            val ts = event.timeStamp
            if (ts < startMs || ts > endMs) continue
            val pkg = event.packageName ?: continue

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (pkg != activePkg) {
                        closeActive(ts)
                        if (pkg != ownPkg) {
                            if (firstUse == 0L) firstUse = ts
                            activePkg = pkg
                            activeStart = ts
                            if (pkg != lastLaunchedPkg) {
                                launchesByApp[pkg] = (launchesByApp[pkg] ?: 0) + 1
                                totalLaunches++
                                lastLaunchedPkg = pkg
                            }
                        } else {
                            lastLaunchedPkg = null
                        }
                    }
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (pkg == activePkg) {
                        closeActive(ts)
                    }
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    closeActive(ts)
                    lastLaunchedPkg = null
                }

                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    unlocks++
                    val h = ((ts - startMs) / 3_600_000L).toInt().coerceIn(0, 23)
                    hourlyUnlocks[h]++
                }

                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    wakeups++
                }
            }
        }

        if (activePkg != null && (!isLiveToday || pm?.isInteractive == true)) {
            closeActive(endMs)
        }

        return DayEventScan(
            hasAnyEvents = hasEvents,
            totalMs = totalMs,
            hourlyMs = hourlyMs,
            perAppMs = perAppMs,
            launchesByApp = launchesByApp,
            totalLaunches = totalLaunches,
            longestSessionMs = longestSession,
            unlocks = unlocks,
            hourlyUnlocks = hourlyUnlocks,
            wakeups = wakeups,
            firstUseMs = firstUse,
        )
    }

    private fun hourShort(h24: Int): String = when {
        h24 == 0 -> "12a"
        h24 < 12 -> "${h24}a"
        h24 == 12 -> "12p"
        else -> "${h24 - 12}p"
    }

    companion object {
        fun computeTodayForegroundMs(context: Context, usm: UsageStatsManager, now: Long): Long {
            val dayStart = InsightsMath.startOfLocalDay(now)
            val ownPkg = context.packageName
            val pm = context.getSystemService(PowerManager::class.java)
            val events = usm.queryEvents(dayStart, now) ?: return 0L
            val event = UsageEvents.Event()
            var activePkg: String? = null
            var activeStart = 0L
            var totalMs = 0L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val ts = event.timeStamp
                val pkg = event.packageName ?: continue
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        if (pkg != activePkg) {
                            if (activePkg != null && ts > activeStart) {
                                totalMs += (ts - activeStart)
                            }
                            if (pkg != ownPkg) {
                                activePkg = pkg
                                activeStart = ts
                            } else {
                                activePkg = null
                                activeStart = 0L
                            }
                        }
                    }

                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        if (pkg == activePkg && ts > activeStart) {
                            totalMs += (ts - activeStart)
                            activePkg = null
                            activeStart = 0L
                        }
                    }

                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.KEYGUARD_SHOWN,
                    UsageEvents.Event.DEVICE_SHUTDOWN -> {
                        if (activePkg != null && ts > activeStart) {
                            totalMs += (ts - activeStart)
                        }
                        activePkg = null
                        activeStart = 0L
                    }
                }
            }
            if (activePkg != null && now > activeStart && pm?.isInteractive == true) {
                totalMs += (now - activeStart)
            }
            return totalMs.coerceAtLeast(0L)
        }
    }
}

package com.retro.launcher.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.retro.launcher.core.BgExecutor

/**
 * Computes today's foreground screen time from UsageStatsManager.queryEvents,
 * sharing exact session attribution with UsageInsights so Home and Insights always match.
 */
class ScreenTime(private val context: Context) {
    companion object {
        private const val THROTTLE_MS = 60_000L
    }

    private var cachedMinutes: Long = -1L
    private var lastQueryMs: Long = 0L

    @Volatile
    private var inFlight = false

    @Suppress("DEPRECATION")
    fun hasAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun refreshIfNeeded(onUpdated: () -> Unit) {
        if (!hasAccess()) {
            cachedMinutes = -1L
            return
        }
        val now = System.currentTimeMillis()
        if (inFlight || (cachedMinutes >= 0L && now - lastQueryMs < THROTTLE_MS)) return

        inFlight = true
        val usm = context.getSystemService(UsageStatsManager::class.java)
        BgExecutor.execute {
            try {
                if (usm == null) return@execute
                val totalMs = UsageInsights.computeTodayForegroundMs(context, usm, now)
                cachedMinutes = (totalMs / 60_000L).coerceAtLeast(0L)
                lastQueryMs = System.currentTimeMillis()
                BgExecutor.postMain(onUpdated)
            } catch (_: Exception) {
            } finally {
                inFlight = false
            }
        }
    }

    fun formatted(): String {
        if (!hasAccess()) return "--"
        return InsightsMath.formatDuration(cachedMinutes)
    }
}

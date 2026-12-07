package com.retro.launcher.ui.home

import com.retro.launcher.core.Prefs
import com.retro.launcher.data.HealthData
import com.retro.launcher.data.ScreenTime
import com.retro.launcher.data.Steps
import com.retro.launcher.data.ZonePage
import com.retro.launcher.data.Zones
import com.retro.launcher.ui.LauncherHost

/**
 * Extension point for Home info-box cells (2-4 cells supported automatically).
 * Add a new cell by implementing this interface and adding one entry in InfoCellRegistry.
 */
interface InfoCell {
    val id: String
    fun bind(nowMillis: Long)
    fun pageCount(): Int = 1
    fun currentPage(): Int = 0
    fun onTap(host: LauncherHost): Boolean = false
    fun onLongPress(host: LauncherHost): Boolean = false
    fun caption(): String
    fun value(): String
}

class WorldClockCell(private val prefs: Prefs) : InfoCell {
    override val id: String = "world_clock"
    private var pages: List<ZonePage> = emptyList()
    private var pageIdx: Int = 0

    override fun bind(nowMillis: Long) {
        pages = Zones.buildPages(prefs, nowMillis)
        if (pageIdx >= pages.size) pageIdx = 0
    }

    override fun pageCount(): Int = pages.size.coerceAtLeast(1)
    override fun currentPage(): Int = pageIdx

    override fun onTap(host: LauncherHost): Boolean {
        if (pages.size <= 1) return false
        pageIdx = (pageIdx + 1) % pages.size
        return true
    }

    override fun caption(): String = pages.getOrNull(pageIdx)?.cityCaps ?: "LOCAL"
    override fun value(): String = pages.getOrNull(pageIdx)?.timeText ?: "--:--"
}

/**
 * Multi-page Health cell: Steps -> Calories -> Sleep.
 * Tap cycles pages; hold opens Samsung Health (or installed Health app).
 */
class HealthCell(
    private val prefs: Prefs,
    private val steps: Steps,
    private val healthData: HealthData,
) : InfoCell {
    override val id: String = "health"
    private var stepsValue: String = "--"
    private var caloriesValue: String = "--"
    private var sleepValue: String = "--"

    override fun bind(nowMillis: Long) {
        stepsValue = steps.formatted()
        caloriesValue = healthData.formattedCalories()
        sleepValue = healthData.formattedSleep()
    }

    override fun pageCount(): Int = 3
    override fun currentPage(): Int = prefs.healthPageIdx

    override fun onTap(host: LauncherHost): Boolean {
        if (!steps.hasAnyStepAccess() && prefs.healthPageIdx == 0) {
            host.requestHealthPermissions()
        }
        prefs.healthPageIdx = (prefs.healthPageIdx + 1) % 3
        return true
    }

    override fun onLongPress(host: LauncherHost): Boolean {
        host.openHealthApp()
        return true
    }

    override fun caption(): String = when (prefs.healthPageIdx) {
        1 -> "CALORIES"
        2 -> "SLEEP"
        else -> "STEPS"
    }

    override fun value(): String = when (prefs.healthPageIdx) {
        1 -> caloriesValue
        2 -> sleepValue
        else -> stepsValue
    }
}

class ScreenTimeCell(private val screenTime: ScreenTime) : InfoCell {
    override val id: String = "screen_time"
    private var cachedValue: String = "--"

    override fun bind(nowMillis: Long) {
        cachedValue = screenTime.formatted()
    }

    override fun onTap(host: LauncherHost): Boolean {
        host.openInsights()
        return false
    }

    override fun caption(): String = "SCREEN TIME"
    override fun value(): String = cachedValue
}

object InfoCellRegistry {
    fun buildDefault(
        prefs: Prefs,
        steps: Steps,
        healthData: HealthData,
        screenTime: ScreenTime,
    ): List<InfoCell> = listOf(
        WorldClockCell(prefs),
        HealthCell(prefs, steps, healthData),
        ScreenTimeCell(screenTime),
    )
}

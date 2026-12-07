package com.retro.launcher.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.os.BatteryManager
import android.os.PowerManager
import com.retro.launcher.core.Prefs
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Pure battery delta & average math (unit-testable). */
object BatteryHistoryMath {
    data class DeltaOutcome(
        val drainedDelta: Int,
        val screenDrainedDelta: Int,
        val chargedDelta: Int,
    )

    fun computeDelta(
        prevLevel: Int,
        currLevel: Int,
        isCharging: Boolean,
        isInteractive: Boolean,
    ): DeltaOutcome {
        if (prevLevel !in 0..100 || currLevel !in 0..100 || prevLevel == currLevel) {
            return DeltaOutcome(0, 0, 0)
        }
        return if (!isCharging && currLevel < prevLevel) {
            val drop = (prevLevel - currLevel).coerceAtMost(100)
            DeltaOutcome(
                drainedDelta = drop,
                screenDrainedDelta = if (isInteractive) drop else 0,
                chargedDelta = 0,
            )
        } else if (isCharging && currLevel > prevLevel) {
            val gain = (currLevel - prevLevel).coerceAtMost(100)
            DeltaOutcome(0, 0, chargedDelta = gain)
        } else {
            DeltaOutcome(0, 0, 0)
        }
    }

    /** Estimates full battery capacity (mAh) when both charge counter and level are healthy. */
    fun estimateFullCapacityMah(chargeCounterMah: Int, levelPct: Int): Int {
        if (chargeCounterMah <= 0 || levelPct < 10 || levelPct > 100) return -1
        val est = ((chargeCounterMah * 100f) / levelPct).roundToInt()
        return if (est in 1000..15000) est else -1
    }

    /** Estimates hours remaining when discharging with meaningful instantaneous current. */
    fun estimateHoursRemaining(chargeCounterMah: Int, currentMa: Int, charging: Boolean): Float {
        if (charging || chargeCounterMah <= 0 || currentMa == Int.MIN_VALUE) return -1f
        val drawMa = abs(currentMa)
        if (drawMa < 30) return -1f
        return (chargeCounterMah.toFloat() / drawMa).coerceIn(0.1f, 99f)
    }

    fun averageObservedDrain(dayKeys: List<String>, drainMap: Map<String, String>): Pair<Int, Int> {
        var sum = 0
        var count = 0
        for (k in dayKeys) {
            val v = drainMap[k]?.toIntOrNull()
            if (v != null && v >= 0) {
                sum += v
                count++
            }
        }
        if (count == 0) return -1 to 0
        return (sum.toFloat() / count).roundToInt() to count
    }

    /** Calculates Battery Health % by comparing usable full charge against factory rated capacity. */
    fun calculateHealthPct(usableFullMah: Int, ratedCapacityMah: Int): Int {
        if (usableFullMah <= 0 || ratedCapacityMah <= 0) return -1
        return ((usableFullMah * 100f) / ratedCapacityMah).roundToInt().coerceIn(1, 100)
    }

    /** Parses user-entered date (yyyy-MM-dd, dd-MM-yyyy, dd/MM/yyyy, yyyy/MM/dd) into canonical yyyy-MM-dd. */
    fun normalizeDateInput(raw: String, nowMs: Long = System.currentTimeMillis()): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val patterns = arrayOf("yyyy-MM-dd", "yyyy/MM/dd", "dd-MM-yyyy", "dd/MM/yyyy")
        for (pat in patterns) {
            try {
                val fmt = SimpleDateFormat(pat, Locale.US).apply { isLenient = false }
                val date = fmt.parse(trimmed) ?: continue
                val cal = Calendar.getInstance().apply { time = date }
                val yr = cal.get(Calendar.YEAR)
                if (yr in 2005..2100 && date.time <= nowMs) {
                    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun parseDateMillis(normalized: String): Long {
        if (normalized.isBlank()) return -1L
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            fmt.parse(normalized.trim())?.time ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    fun ageDays(startMs: Long, nowMs: Long = System.currentTimeMillis()): Int {
        if (startMs <= 0L || nowMs < startMs) return -1
        return ((nowMs - startMs) / 86_400_000L).toInt().coerceAtLeast(0)
    }

    fun formatAge(startMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (startMs <= 0L || nowMs < startMs) return "--"
        val start = Calendar.getInstance().apply { timeInMillis = startMs }
        val now = Calendar.getInstance().apply { timeInMillis = nowMs }
        var years = now.get(Calendar.YEAR) - start.get(Calendar.YEAR)
        var months = now.get(Calendar.MONTH) - start.get(Calendar.MONTH)
        var days = now.get(Calendar.DAY_OF_MONTH) - start.get(Calendar.DAY_OF_MONTH)
        if (days < 0) {
            months--
            val prevMonth = (now.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            days += prevMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        if (months < 0) {
            years--
            months += 12
        }
        return when {
            years > 0 -> "${years}y ${months}mo"
            months > 0 -> "${months}mo ${days}d"
            else -> "${max(0, days)}d"
        }
    }
}

/**
 * Passively tracks battery % discharged (screen-on vs standby) and charged across days
 * whenever StatusInfo, PagerListener, or UsageInsights observes ACTION_BATTERY_CHANGED.
 */
object BatteryTracker {
    private val lock = Any()

    @Volatile
    private var cachedDesignMah: Int? = null

    /**
     * Reads the factory/design battery capacity (mAh) from Android framework's power_profile.xml
     * (the same source OEM Settings uses) or power_supply sysfs when readable, returning -1 if blocked.
     */
    fun readDesignCapacityMah(context: Context): Int {
        cachedDesignMah?.let { return it }
        var found = -1

        // 1. Standard framework resource XML (no hidden-API reflection needed)
        try {
            val sysRes = Resources.getSystem()
            val id = sysRes.getIdentifier("power_profile", "xml", "android")
            if (id != 0) {
                val parser = sysRes.getXml(id)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "item") {
                        val attr = parser.getAttributeValue(null, "name")
                        if (attr == "battery.capacity") {
                            val txt = parser.nextText()?.trim()
                            val parsed = txt?.toDoubleOrNull()?.roundToInt() ?: -1
                            if (parsed in 1000..15_000) {
                                found = parsed
                                break
                            }
                        }
                    }
                    event = parser.next()
                }
                parser.close()
            }
        } catch (_: Throwable) {
        }

        // 2. Reflection fallback on internal PowerProfile (greylisted on some ROMs)
        if (found <= 0) {
            try {
                val cls = Class.forName("com.android.internal.os.PowerProfile")
                val inst = cls.getConstructor(Context::class.java).newInstance(context.applicationContext)
                val cap = (cls.getMethod("getBatteryCapacity").invoke(inst) as? Double)?.roundToInt() ?: -1
                if (cap in 1000..15_000) found = cap
            } catch (_: Throwable) {
            }
        }

        // 3. Readable kernel power_supply sysfs fallback (where permitted)
        if (found <= 0) {
            val paths = arrayOf(
                "/sys/class/power_supply/battery/charge_full_design",
                "/sys/class/power_supply/bms/charge_full_design",
                "/sys/class/power_supply/max170xx_battery/charge_full_design",
            )
            for (p in paths) {
                try {
                    val f = File(p)
                    if (f.canRead()) {
                        val raw = f.readText().trim().toLongOrNull() ?: continue
                        val mah = if (raw >= 100_000L) (raw / 1000L).toInt() else raw.toInt()
                        if (mah in 1000..15_000) {
                            found = mah
                            break
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        }

        cachedDesignMah = found
        return found
    }

    fun sampleSticky(context: Context, prefs: Prefs = Prefs(context)) {
        val sticky = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        } ?: return
        recordFromIntent(context, prefs, sticky)
    }

    fun recordFromIntent(context: Context, prefs: Prefs, intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val pct = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            (plugged != 0 && status != BatteryManager.BATTERY_STATUS_DISCHARGING)
        val pm = context.getSystemService(PowerManager::class.java)
        val isInteractive = pm?.isInteractive == true
        val dayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis()))

        synchronized(lock) {
            val prev = prefs.batLastLevel
            if (prev !in 0..100) {
                prefs.batLastLevel = pct
                prefs.batLastDate = dayKey
                return
            }
            if (prev == pct) return

            val outcome = BatteryHistoryMath.computeDelta(prev, pct, isCharging, isInteractive)
            if (outcome.drainedDelta > 0) {
                addDayValue(prefs.batDailyDrainMap, dayKey, outcome.drainedDelta) { prefs.batDailyDrainMap = it }
                if (outcome.screenDrainedDelta > 0) {
                    addDayValue(prefs.batDailyScreenDrainMap, dayKey, outcome.screenDrainedDelta) {
                        prefs.batDailyScreenDrainMap = it
                    }
                }
            }
            if (outcome.chargedDelta > 0) {
                addDayValue(prefs.batDailyChargeMap, dayKey, outcome.chargedDelta) { prefs.batDailyChargeMap = it }
            }
            prefs.batLastLevel = pct
            prefs.batLastDate = dayKey
        }
    }

    private fun addDayValue(
        currentMap: Map<String, String>,
        dayKey: String,
        delta: Int,
        save: (Map<String, String>) -> Unit,
    ) {
        val next = currentMap.toMutableMap()
        val prevVal = next[dayKey]?.toIntOrNull() ?: 0
        next[dayKey] = (prevVal + delta).toString()
        if (next.size > 35) {
            val keep = next.keys.sorted().takeLast(35).toHashSet()
            next.keys.retainAll(keep)
        }
        save(next)
    }

    fun dayKeysBack(todayStartMs: Long, days: Int): List<String> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = ArrayList<String>(days)
        for (i in 0 until days) {
            val offset = days - 1 - i
            out.add(fmt.format(Date(todayStartMs - offset * 86_400_000L)))
        }
        return out
    }
}

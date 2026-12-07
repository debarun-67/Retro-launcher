package com.retro.launcher.data

import com.retro.launcher.core.Prefs
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class ZoneChoice(val id: String, val cityCaps: String)
data class ZonePage(val cityCaps: String, val timeText: String)

/**
 * World clock formatting for the Home info box.
 * Page 0 is always the device's local time zone; extra selected zones append pages.
 */
object Zones {
    val PRESETS: List<ZoneChoice> = listOf(
        ZoneChoice("UTC", "UTC"),
        ZoneChoice("Europe/London", "LONDON"),
        ZoneChoice("Europe/Paris", "PARIS"),
        ZoneChoice("Europe/Berlin", "BERLIN"),
        ZoneChoice("Asia/Dubai", "DUBAI"),
        ZoneChoice("Asia/Kolkata", "KOLKATA"),
        ZoneChoice("Asia/Singapore", "SINGAPORE"),
        ZoneChoice("Asia/Tokyo", "TOKYO"),
        ZoneChoice("Asia/Seoul", "SEOUL"),
        ZoneChoice("Australia/Sydney", "SYDNEY"),
        ZoneChoice("America/New_York", "NEW YORK"),
        ZoneChoice("America/Chicago", "CHICAGO"),
        ZoneChoice("America/Denver", "DENVER"),
        ZoneChoice("America/Los_Angeles", "LOS ANGELES"),
        ZoneChoice("America/Toronto", "TORONTO"),
        ZoneChoice("America/Sao_Paulo", "SAO PAULO"),
    )

    fun cityFromZoneId(zoneId: String): String {
        if (zoneId.equals("Asia/Calcutta", ignoreCase = true)) return "KOLKATA"
        val slash = zoneId.lastIndexOf('/')
        val raw = if (slash >= 0) zoneId.substring(slash + 1) else zoneId
        return raw.replace('_', ' ').uppercase(Locale.US)
    }

    fun formatTime(tz: TimeZone, nowMillis: Long): String {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun buildPages(prefs: Prefs, nowMillis: Long = System.currentTimeMillis()): List<ZonePage> {
        val localTz = TimeZone.getDefault()
        val pages = ArrayList<ZonePage>(1 + prefs.extraZones.size)
        pages.add(ZonePage(cityFromZoneId(localTz.id), formatTime(localTz, nowMillis)))
        for (zId in prefs.extraZones) {
            if (zId == localTz.id) continue
            val tz = TimeZone.getTimeZone(zId)
            pages.add(ZonePage(cityFromZoneId(zId), formatTime(tz, nowMillis)))
        }
        return pages
    }

    fun summary(prefs: Prefs): String {
        val count = prefs.extraZones.size
        return if (count == 0) "Just here" else "+$count zone" + if (count == 1) "" else "s"
    }
}

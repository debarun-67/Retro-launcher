package com.retro.launcher.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Local NOAA solar sunrise/sunset evaluator (zero network, zero location permission).
 */
object SunCalc {
    private const val ZENITH_COS = -0.0145386 // cos(90.833 deg)

    /**
     * Returns true when the sun is above the horizon at [millis] for [latDeg], [lonDeg].
     */
    fun isDaylight(latDeg: Double, lonDeg: Double, millis: Long, tz: TimeZone = TimeZone.getDefault()): Boolean {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = millis }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val yearDays = if (cal.getActualMaximum(Calendar.DAY_OF_YEAR) == 366) 366.0 else 365.0

        // Evaluate at local solar noon (~12:00) for day's declination & equation of time
        val gamma = 2.0 * PI / yearDays * (dayOfYear - 1)
        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )
        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val latRad = Math.toRadians(latDeg.coerceIn(-89.9, 89.9))
        val cosHa = (ZENITH_COS / (cos(latRad) * cos(decl))) - (tan(latRad) * tan(decl))
        if (cosHa >= 1.0) return false // Polar night
        if (cosHa <= -1.0) return true // Midnight sun

        val haDeg = Math.toDegrees(acos(cosHa))
        val sunriseUtcMin = 720.0 - 4.0 * (lonDeg + haDeg) - eqTime
        val sunsetUtcMin = 720.0 - 4.0 * (lonDeg - haDeg) - eqTime

        val nowUtcMin = ((millis % 86_400_000L) + 86_400_000L) % 86_400_000L / 60_000.0
        val daySpan = positiveMod(sunsetUtcMin - sunriseUtcMin, 1440.0)
        val sinceSunrise = positiveMod(nowUtcMin - sunriseUtcMin, 1440.0)
        return sinceSunrise < daySpan
    }

    private fun positiveMod(value: Double, mod: Double): Double {
        val r = value % mod
        return if (r < 0.0) r + mod else r
    }
}

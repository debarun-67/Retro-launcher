package com.retro.launcher.ui.home

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Theme
import com.retro.launcher.core.WidgetSize
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

internal object ClockFaces {
    private val cities = linkedMapOf(
        "London" to "Europe/London", "New York" to "America/New_York",
        "Tokyo" to "Asia/Tokyo", "Delhi" to "Asia/Kolkata",
        "Sydney" to "Australia/Sydney", "Paris" to "Europe/Paris",
        "Dubai" to "Asia/Dubai", "Los Angeles" to "America/Los_Angeles"
    )
    private val names = listOf("Flip tiles", "Punch card", "Night shift", "Signal bars",
        "Split minute", "Command line", "Rail ticket", "Binary",
        "Station dial", "Orbit", "Daylight ring", "Twin dials",
        "Week strip", "Day meter", "Year count", "Midnight") + cities.keys
    val specs = names.mapIndexed { i, name ->
        WidgetSpec("face_$i", name, when (i) {
            in 0..7 -> "Digital clock"
            in 8..11 -> "Dial clock"
            12 -> "Today in the week"
            13 -> "Day progress"
            14 -> "Day of the year"
            15 -> "Time until midnight"
            else -> "City time and local time"
        }, listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE))
    }
    private val date = DateTimeFormatter.ofPattern("EEE  dd MMM", Locale.ENGLISH)
    private val time = DateTimeFormatter.ofPattern("HH:mm")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(c: Canvas, r: RectF, type: String, now: Long) {
        val id = type.removePrefix("face_").toIntOrNull()?.takeIf { it in names.indices } ?: return
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val city = cities[names[id]]
        val t = if (city == null) local else local.withZoneSameInstant(ZoneId.of(city))
        val clock = time.format(t)
        val digits = clock.replace(":", "")
        val stamp = date.format(t).uppercase(Locale.ENGLISH)
        val day = (t.hour * 60 + t.minute) / 1440f
        val fg = Theme.fg
        val dim = Theme.dim
        val bg = Theme.bg
        val p = paint
        c.save()
        c.clipRect(r)
        val scale = min(r.width() / 150f, r.height() / 80f)
        c.translate(r.centerX(), r.centerY())
        c.scale(scale, scale)
        fun text(s: String, x: Float, y: Float, size: Float, color: Int = fg, width: Float = 136f) {
            p.style = Paint.Style.FILL
            Fonts.applyMono(p, size, color)
            p.textAlign = Paint.Align.CENTER
            p.textSize *= min(1f, width / p.measureText(s).coerceAtLeast(1f))
            c.drawText(s, x, y - (p.ascent() + p.descent()) / 2, p)
        }
        fun box(x: Float, y: Float, w: Float, h: Float, color: Int = fg) {
            p.style = Paint.Style.FILL
            p.color = color
            c.drawRect(x, y, x + w, y + h, p)
        }
        fun dial(x: Float, fraction: Float, radius: Float, ring: Boolean = false) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = dim
            c.drawCircle(x, 0f, radius, p)
            p.color = fg
            if (ring) {
                p.strokeWidth = 4f
                c.drawArc(x-radius, -radius, x+radius, radius, -90f, fraction*360f, false, p)
            } else {
                repeat(12) {
                    c.drawLine(x, -radius, x, -radius + if (it%3 == 0) 6f else 3f, p)
                    c.rotate(30f, x, 0f)
                }
                c.save()
                c.rotate(fraction * 360f, x, 0f)
                c.drawLine(x, 0f, x, -radius * 0.7f, p)
                c.restore()
            }
        }
        when (id) {
            0, 1 -> {
                digits.forEachIndexed { i, digit ->
                    val x = -50f + i*32f + if (i >= 2) 4f else 0f
                    box(x-14, -30f, 28f, 42f)
                    text("$digit", x, -9f, 33f, bg)
                    if (id == 0) box(x-14, -10f, 28f, 1.5f, bg)
                    else repeat(4) { box(x-11+it*6, -28f, 3f, 3f, bg) }
                }
                text(if (id == 0) stamp else "NO. " + t.dayOfYear + " / " + t.year, 0f, 24f, 12f)
            }
            2 -> {
                box(-68f,-32f,136f,64f)
                text(clock,0f,-8f,39f,bg)
                text(stamp,0f,21f,12f,bg)
            }
            3 -> {
                text(clock,0f,-10f,34f)
                repeat(24) { box(-65f+it*5.5f, 24f-it%6*2, 4f, 6f+it%6*2, if(it<=t.hour) fg else dim) }
            }
            4 -> {
                text(clock.take(2),-34f,0f,44f)
                box(-1f,-26f,2f,52f,dim)
                text(clock.takeLast(2),34f,0f,44f,dim)
            }
            5 -> {
                text("> LOCAL.TIME",0f,-21f,12f,dim)
                text(clock + "_",0f,10f,31f)
            }
            6 -> {
                box(-66f,-29f,38f,58f)
                text(stamp.take(3),-47f,-13f,13f,bg)
                text(stamp.substring(5,7),-47f,10f,22f,bg)
                repeat(9) { box(-22f,-29f+it*7,2f,3f) }
                text(clock,24f,0f,26f)
            }
            7 -> digits.forEachIndexed { i, digit ->
                val x = -45f+i*30
                repeat(4) { bit -> box(x-5,-32f+bit*12,10f,9f,if (digit.digitToInt() and (8 shr bit) != 0) fg else dim) }
                text("$digit",x,24f,16f)
            }
            in 8..11 -> {
                val hour = (t.hour%12 + t.minute/60f)/12f
                val minute = t.minute/60f
                dial(-36f, if (id == 10) day else hour, 28f, id == 9 || id == 10)
                if (id == 8) {
                    c.save()
                    c.rotate(minute*360f,-36f,0f)
                    box(-37f,-24f,2f,24f)
                    c.restore()
                }
                if (id == 9) dial(-36f,minute,19f,true)
                if (id == 10) text("${(day*100).toInt()}%",-36f,0f,13f)
                if (id == 11) dial(36f,minute,28f)
                else {
                    text(clock,33f,-7f,21f)
                    text(stamp.take(7),33f,13f,11f,dim)
                }
            }
            12 -> {
                text(clock,0f,-14f,28f)
                "MTWTFSS".forEachIndexed { i, d ->
                    val x = -57f + i*19
                    val today = i+1 == t.dayOfWeek.value
                    if (today) box(x-8,7f,16f,22f)
                    text("$d",x,18f,14f,if(today) bg else fg)
                }
            }
            13,14 -> {
                val year = id == 14
                text(clock,0f,-17f,26f)
                val progress = if(year) t.dayOfYear.toFloat()/t.toLocalDate().lengthOfYear() else day
                box(-62f,3f,124f,6f,dim)
                box(-62f,3f,124f*progress,6f)
                text(if(year) "DAY ${t.dayOfYear} / ${t.toLocalDate().lengthOfYear()}" else "${(progress*100).toInt()}% OF TODAY",0f,23f,12f)
            }
            15 -> {
                val left = java.time.Duration.between(t.withSecond(0).withNano(0), t.toLocalDate().plusDays(1).atStartOfDay(t.zone)).toMinutes()
                text("TO MIDNIGHT",0f,-22f,12f,dim)
                text("${left/60}h ${left%60}m",0f,0f,24f)
                text(clock,0f,24f,14f)
            }
            else -> {
                text(names[id].uppercase(Locale.ENGLISH),0f,-25f,13f)
                text(clock,0f,0f,30f)
                text(stamp.take(3)+" / HOME "+time.format(local),0f,25f,12f,dim)
            }
        }
        c.restore()
    }
}

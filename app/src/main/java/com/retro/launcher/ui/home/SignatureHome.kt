package com.retro.launcher.ui.home

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.Theme
import java.util.Calendar
import java.util.Locale
import kotlin.math.min

/** Shared by the home screen and the full-size layout preview. */
object SignatureHome {
    private val heavy = Typeface.create("sans-serif-black", Typeface.NORMAL)
    private val serif = Typeface.create("serif", Typeface.NORMAL)
    private val italic = Typeface.create("serif", Typeface.ITALIC)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clock = Calendar.getInstance()
    private var lastMinute = -1L
    private var time = ""
    private var day = ""
    private var weekday = ""
    private var month = ""

    private fun updateTime() {
        val now = System.currentTimeMillis()
        if (now / 60000 == lastMinute) return
        lastMinute = now / 60000
        clock.timeZone = java.util.TimeZone.getDefault()
        clock.timeInMillis = now
        time = String.format(Locale.US, "%02d:%02d", clock[Calendar.HOUR_OF_DAY], clock[Calendar.MINUTE])
        day = clock[Calendar.DAY_OF_MONTH].toString()
        weekday = clock.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.US).orEmpty()
        month = clock.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US).orEmpty()
    }

    private fun text(canvas: Canvas, value: String, x: Float, baseline: Float, size: Float,
                     width: Float, face: Typeface, color: Int, spacing: Float = 0f) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.typeface = face
        paint.textSize = size
        paint.letterSpacing = spacing
        paint.textAlign = Paint.Align.LEFT
        val measured = paint.measureText(value)
        if (measured > width) paint.textSize *= width / measured
        canvas.drawText(value, x, baseline, paint)
    }

    private fun studioHeader(c: Canvas, design: HomeDesign, left: Float, top: Float, width: Float): Float {
        val u = min(width / 350f, Theme.dp(1.2f))
        val fg = Theme.fg
        val accent = Theme.dim
        val mono = Typeface.MONOSPACE
        val date = weekday.take(3).uppercase() + "  " + day + "  " + month.take(3).uppercase()
        c.save()
        c.translate(left + (width - 350 * u) / 2, top)
        c.scale(u, u)
        fun type(value: String, x: Float, y: Float, size: Float, max: Float, face: Typeface = mono, color: Int = fg) =
            text(c, value, x, y, size, max, face, color)
        fun ring(x: Float, y: Float, r: Float, color: Int, weight: Float) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = weight
            paint.color = color
            c.drawCircle(x, y, r, paint)
        }
        val height = when (design) {
            HomeDesign.CINEMA -> {
                for ((i, digit) in time.replace(":", "").withIndex()) {
                    val x = i * 68f + if (i >= 2) 14f else 0f
                    c.drawRoundRect(x, 6f, x + 63, 85f, 6f, 6f, Theme.fgPaint)
                    type(digit.toString(), x + 11, 69f, 66f, 48f, heavy, Theme.bg)
                    c.drawRect(x, 44f, x + 63, 46f, Theme.bgPaint)
                }
                for (y in listOf(33f, 57f)) c.drawCircle(140f, y, 4f, Theme.dimPaint)
                type(date, 1f, 108f, 13f, 250f, mono, accent)
                for (i in 0..10) c.drawRect(197f + i * 14, 99f, 205f + i * 14, 106f, Theme.dimPaint)
                116f
            }
            HomeDesign.SAIL -> {
                c.drawCircle(60f, 48f, 38f, Theme.dimPaint)
                c.drawRect(0f, 50f, 106f, 92f, Theme.bgPaint)
                for (i in 0..3) c.drawRoundRect(6f + i * 7, 55f + i * 8, 114f - i * 7, 58f + i * 8, 2f, 2f, Theme.fgPaint)
                type(time, 132f, 55f, 55f, 158f, italic)
                type(date, 136f, 82f, 13f, 187f, mono, accent)
                94f
            }
            HomeDesign.GROOVE -> {
                c.drawCircle(62f, 65f, 60f, Theme.inkPaint)
                for (i in 0..7) ring(62f, 65f, 25f + i * 5, if (i == 7) fg else accent, 0.8f)
                c.drawCircle(62f, 65f, 19f, Theme.fgPaint)
                c.drawCircle(62f, 65f, 4f, Theme.bgPaint)
                c.drawCircle(133f, 18f, 8f, Theme.dimPaint)
                paint.color = fg
                paint.strokeWidth = 4f
                c.drawLine(133f, 18f, 130f, 64f, paint)
                c.drawLine(130f, 64f, 96f, 95f, paint)
                type(weekday, 158f, 37f, 23f, 135f, italic, accent)
                type(time, 155f, 87f, 58f, 188f, heavy)
                type(month.uppercase() + "  " + day, 159f, 111f, 12f, 182f)
                132f
            }
            HomeDesign.PAPERFOLD -> {
                type(time.take(2), 0f, 54f, 62f, 92f, heavy)
                type(time.takeLast(2), 0f, 110f, 62f, 92f, heavy, accent)
                c.drawRect(101f, 11f, 103f, 109f, Theme.dimPaint)
                type(weekday, 121f, 71f, 34f, 224f, serif)
                type("$day  " + month.uppercase(), 123f, 100f, 14f, 222f, mono, accent)
                120f
            }
            HomeDesign.PRISM -> {
                type(date, 0f, 20f, 13f, 220f, mono, accent)
                for (i in 0..4) {
                    val x = 27f + i * 66f
                    c.save()
                    c.rotate(45f, x, 68f)
                    c.drawRect(x - 21, 47f, x + 21, 89f, if (i == 2) Theme.dimPaint else Theme.fgPaint)
                    c.restore()
                    type(time[i].toString(), x - 9, 79f, 30f, 20f, heavy, Theme.bg)
                }
                106f
            }
            HomeDesign.VERSE -> {
                val hour = clock[Calendar.HOUR]
                val words = arrayOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven")
                val minute = clock[Calendar.MINUTE]
                val tens = arrayOf("", "", "twenty", "thirty", "forty", "fifty")
                val teens = arrayOf("ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
                val phrase = when (minute) {
                    0 -> "o’clock"
                    in 1..9 -> "oh " + words[minute]
                    in 10..19 -> teens[minute - 10]
                    else -> tens[minute / 10] + if (minute % 10 == 0) "" else " " + words[minute % 10]
                }
                type(words[hour], 0f, 53f, 60f, 277f, serif)
                type(phrase, 0f, 104f, 53f, 343f, italic, accent)
                type(date + if (clock[Calendar.AM_PM] == Calendar.AM) "   /   AM" else "   /   PM", 3f, 136f, 12f, 330f)
                142f
            }
            HomeDesign.GARDEN -> {
                type(weekday, 0f, 58f, 52f, 278f, italic)
                type("$day " + month, 3f, 88f, 16f, 182f, serif, accent)
                type(time, 220f, 91f, 32f, 129f, mono)
                for (i in 0..3) {
                    c.save()
                    c.rotate(-33f, 170f + i * 10, 83f)
                    c.drawOval(165f + i * 10, 80f, 175f + i * 10, 86f, Theme.dimPaint)
                    c.restore()
                }
                98f
            }
            HomeDesign.LUNAR -> {
                c.drawCircle(175f, 42f, 35f, Theme.dimPaint)
                c.drawCircle(188f, 31f, 31f, Theme.bgPaint)
                for (i in 0..4) {
                    val x = 18f + i * 24f
                    c.drawCircle(x, 45f, 1f + i, Theme.fgPaint)
                    c.drawCircle(350f - x, 45f, 1f + i, Theme.fgPaint)
                }
                type(time, 110f, 117f, 43f, 136f)
                type(date, 175f - date.length * 3.6f, 139f, 12f, 160f, mono, accent)
                141f
            }
            HomeDesign.TRAIL -> {
                type(date, 0f, 22f, 12f, 225f, mono, accent)
                type(time, 0f, 81f, 64f, 181f, heavy)
                paint.color = accent
                paint.strokeWidth = 3f
                paint.style = Paint.Style.STROKE
                c.drawPath(android.graphics.Path().apply {
                    moveTo(197f, 82f); lineTo(243f, 20f); lineTo(290f, 82f); close()
                    moveTo(265f, 49f); lineTo(283f, 29f); lineTo(336f, 82f); lineTo(290f, 82f)
                    moveTo(226f, 44f); lineTo(242f, 51f); lineTo(259f, 42f)
                }, paint)
                93f
            }
            HomeDesign.PULSE -> {
                val masks = intArrayOf(63, 6, 91, 79, 102, 109, 125, 7, 127, 111)
                val segments = arrayOf(floatArrayOf(4f,0f,31f,5f),floatArrayOf(31f,4f,36f,29f),
                    floatArrayOf(31f,33f,36f,58f),floatArrayOf(4f,57f,31f,62f),
                    floatArrayOf(0f,33f,5f,58f),floatArrayOf(0f,4f,5f,29f),floatArrayOf(4f,28f,31f,34f))
                time.replace(":", "").forEachIndexed { i, ch ->
                    val x = i * 44f + if (i > 1) 12f else 0f
                    segments.forEachIndexed { j, s ->
                        if (masks[ch.digitToInt()] and (1 shl j) != 0)
                            c.drawRect(x + s[0], 11f + s[1], x + s[2], 11f + s[3], Theme.fgPaint)
                    }
                }
                for (y in listOf(30f, 54f)) c.drawCircle(90f, y, 3f, Theme.dimPaint)
                type(date, 200f, 68f, 14f, 145f, mono, accent)
                for (i in 0..34) c.drawRect(i * 10f, 89f, i * 10f + 6, 94f, if (i % 4 == 0) Theme.dimPaint else Theme.fgPaint)
                103f
            }
            else -> error("Unexpected studio design")
        }
        c.restore()
        return top + height * u
    }

    fun header(canvas: Canvas, design: HomeDesign, margin: Float, top: Float, width: Float,
               settings: RectF?): Float {
        updateTime()
        val dp = Theme.dp(1f)
        val right = margin + width
        val gearX = right - 14 * dp
        val gearY = top + 20 * dp
        settings?.set(gearX - 23 * dp, gearY - 22 * dp, gearX + 23 * dp, gearY + 22 * dp)
        paint.color = Theme.fg
        Fonts.drawSettingsGear(canvas, gearX, gearY, 8 * dp, paint)
        if (design.isStudio) return studioHeader(canvas, design, margin, top, width)
        val space = width - 44 * dp
        val title = weekday.take(3).uppercase() + "   /   " + month.take(3).uppercase() + " " + day
        return when (design) {
            HomeDesign.POSTER -> {
                val u = min(width / 350f, dp * 1.15f)
                text(canvas, title, margin, top + 25 * dp, 13 * dp, space, heavy, Theme.dim, 0.13f)
                val baseline = top + 38 * dp + 85 * u
                text(canvas, time, margin - 4 * u, baseline, 111 * u, width * 0.79f, heavy, Theme.fg, -0.065f)
                val cx = right - 34 * u
                val cy = baseline - 38 * u
                canvas.save()
                repeat(12) {
                    canvas.drawRect(cx - 3 * u, cy - 34 * u, cx + 3 * u, cy - 8 * u, Theme.dimPaint)
                    canvas.rotate(30f, cx, cy)
                }
                canvas.restore()
                canvas.drawRect(margin, baseline + 14 * u, right, baseline + 18 * u, Theme.dimPaint)
                baseline + 22 * u
            }
            HomeDesign.ALMANAC -> {
                val u = min(width / 350f, dp * 1.1f)
                text(canvas, month + "  " + clock[Calendar.YEAR], margin, top + 26 * dp,
                    18 * dp, space, italic, Theme.dim)
                val y = top + 42 * dp
                text(canvas, day, margin, y + 78 * u, 102 * u, width * 0.41f, serif, Theme.fg, -0.05f)
                text(canvas, weekday, margin, y + 112 * u, 23 * u, width * 0.42f, italic, Theme.fg)
                val step = width * 0.54f / 7
                val start = right - step * 6.5f
                val offset = (clock[Calendar.DAY_OF_WEEK] - 2 - (clock[Calendar.DAY_OF_MONTH] - 1)).mod(7)
                paint.typeface = Typeface.DEFAULT
                paint.textAlign = Paint.Align.CENTER
                paint.letterSpacing = 0f
                paint.textSize = 11 * u
                for (i in 0..6) {
                    paint.color = Theme.dim
                    canvas.drawText("MTWTFSS", i, i + 1, start + i * step, y + 6 * u, paint)
                }
                for (n in 1..clock.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                    val i = n - 1 + offset
                    val x = start + i % 7 * step
                    val base = y + (25 + i / 7 * 19) * u
                    val today = n == clock[Calendar.DAY_OF_MONTH]
                    if (today) canvas.drawCircle(x, base - 4 * u, 10 * u, Theme.dimPaint)
                    paint.color = if (today) Theme.bg else Theme.fg
                    canvas.drawText(n.toString(), x, base, paint)
                }
                y + 129 * u
            }
            HomeDesign.DIAL -> {
                text(canvas, title, margin, top + 25 * dp, 13 * dp, space, Typeface.MONOSPACE, Theme.dim, 0.12f)
                top + 36 * dp
            }
            else -> {
                text(canvas, time, margin, top + 34 * dp, 36 * dp, space * 0.44f, heavy, Theme.fg, -0.04f)
                text(canvas, title, margin + space * 0.48f, top + 29 * dp,
                    11 * dp, space * 0.52f, Typeface.MONOSPACE, Theme.dim)
                top + 45 * dp
            }
        }
    }

    fun dial(canvas: Canvas, cx: Float, cy: Float, width: Float) {
        updateTime()
        val radius = min(width * 0.215f, Theme.dp(75f))
        canvas.save()
        canvas.translate(cx, cy)
        canvas.drawCircle(0f, 0f, radius, Theme.bgPaint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.dp(1f)
        paint.color = Theme.dim
        canvas.drawCircle(0f, 0f, radius, paint)
        for (i in 0 until 60) {
            val major = i % 5 == 0
            paint.color = if (major) Theme.fg else Theme.dim
            paint.strokeWidth = Theme.dp(if (major) 2.5f else 1f)
            canvas.drawLine(0f, -radius * 0.94f, 0f, -radius * (if (major) 0.81f else 0.89f), paint)
            canvas.rotate(6f)
        }
        fun hand(angle: Float, length: Float, weight: Float, color: Int) {
            canvas.save()
            canvas.rotate(angle)
            paint.color = color
            paint.strokeWidth = Theme.dp(weight)
            canvas.drawLine(0f, radius * 0.1f, 0f, -radius * length, paint)
            canvas.restore()
        }
        val minute = clock[Calendar.MINUTE]
        hand(clock[Calendar.HOUR] * 30f + minute / 2f, 0.53f, 5f, Theme.fg)
        hand(minute * 6f, 0.77f, 3f, Theme.dim)
        canvas.drawCircle(0f, 0f, Theme.dp(4f), Theme.fgPaint)
        canvas.restore()
    }
}

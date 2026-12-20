package com.retro.launcher.ui.home

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.SunCalc
import com.retro.launcher.core.Theme
import com.retro.launcher.core.WidgetPlacement
import com.retro.launcher.core.WidgetSize
import com.retro.launcher.data.BtBatteryDevice
import com.retro.launcher.data.HealthData
import com.retro.launcher.data.ScreenTime
import com.retro.launcher.data.StatusInfo
import com.retro.launcher.data.Steps
import com.retro.launcher.data.Weather
import com.retro.launcher.data.Zones
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class WidgetSpec(
    val type: String,
    val title: String,
    val subtitle: String,
    val supportedSizes: List<WidgetSize>,
)

private val faceTypes = ClockFaces.specs.map { it.type }.toSet()

object WidgetCatalog {
    val clocks = ClockFaces.specs
    private val legacy = listOf(
        WidgetSpec("clock_digital", "Digital Clock", "Framed HH:mm & date readout", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("clock_minimal", "Minimal Clock", "Inverted date chip & clean time", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("clock_analog", "Analog Clock", "Precision dial with 60 ticks", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("clock_world", "World Clocks", "Local + extra time zones", listOf(WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("earphones", "Earphones Battery", "Shows connected buds/headset (auto-hides)", listOf(WidgetSize.COMPACT, WidgetSize.WIDE)),
        WidgetSpec("battery", "Device Power", "Phone + Bluetooth accessories", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("health", "Health Metrics", "Steps, calories & sleep bars", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("screen_time", "Screen Time", "Usage summary (tap for Insights)", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("weather", "Weather", "Temp, sky condition & Hi/Lo", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("weather_detailed", "Weather Forecast", "Temp, humidity, wind & sky condition", listOf(WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("alarm", "Next Alarm", "Upcoming clock alarm badge", listOf(WidgetSize.COMPACT, WidgetSize.WIDE)),
        WidgetSpec("calendar", "Date & Calendar", "Flip calendar & month progress", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("storage", "Storage & RAM", "Internal storage & memory bars", listOf(WidgetSize.COMPACT, WidgetSize.WIDE, WidgetSize.LARGE)),
        WidgetSpec("network", "Network & Audio", "Wi-Fi, SIM, ringer & DND readout", listOf(WidgetSize.COMPACT, WidgetSize.WIDE)),
        WidgetSpec("focus_timer", "Focus Timer", "25m retro session countdown", listOf(WidgetSize.COMPACT, WidgetSize.WIDE)),
        WidgetSpec("note", "Quick Note", "Ruled retro memo pad", listOf(WidgetSize.WIDE, WidgetSize.LARGE)),
    )

    val daily = listOf(
        legacy.first { it.type == "weather" },
        legacy.first { it.type == "battery" },
        WidgetSpec("music", "Now playing", "Tap for player controls", WidgetSize.entries.toList()),
        legacy.first { it.type == "calendar" },
        WidgetSpec("month_grid", "Month grid", "Monday first · today highlighted", listOf(WidgetSize.LARGE))
    ) + legacy.filterNot { it.type.startsWith("clock_") || it.type in setOf("weather", "battery", "calendar") }
    val ALL = daily + clocks

    fun find(type: String): WidgetSpec? = ALL.firstOrNull { it.type == type } ?: legacy.firstOrNull { it.type == type }
}

data class ResolvedWidgetBox(
    val widget: WidgetPlacement,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** Pure geometry solver keeping Home widgets strictly inside open empty space. */
object HomeLayoutMath {

    fun appsTop(
        zoneTop: Float,
        zoneBot: Float,
        appsHeight: Float,
        alignBottom: Boolean,
    ): Float {
        val availH = (zoneBot - zoneTop).coerceAtLeast(0f)
        return if (alignBottom && appsHeight > 0f && appsHeight <= availH) {
            (zoneBot - appsHeight).coerceAtLeast(zoneTop)
        } else {
            zoneTop
        }
    }

    /**
     * Pure placement solver for Split Deck mode (side-by-side left metrics stack + right app panel).
     * Returns (deckTop, appsTop, emptyTop, emptyBot).
     */
    fun splitDeckLayout(
        zoneTop: Float,
        zoneBot: Float,
        metricsHeight: Float,
        appsHeight: Float,
        alignBottom: Boolean,
        gap: Float,
    ): FloatArray {
        val availH = (zoneBot - zoneTop).coerceAtLeast(0f)
        val blockH = max(metricsHeight, appsHeight)
        return if (alignBottom && blockH <= availH) {
            val deckTop = (zoneBot - blockH).coerceAtLeast(zoneTop)
            val appsTop = if (appsHeight > 0f) (zoneBot - appsHeight).coerceAtLeast(zoneTop) else deckTop
            val eBot = (deckTop - gap).coerceAtLeast(zoneTop)
            floatArrayOf(deckTop, appsTop, zoneTop, eBot)
        } else {
            val eTop = (zoneTop + blockH + gap).coerceAtMost(zoneBot)
            floatArrayOf(zoneTop, zoneTop, eTop, zoneBot)
        }
    }

    /**
     * Pure placement solver for Bottom HUD (flipped layout where date header + info cells dock
     * cleanly at the bottom above the search bar, leaving the upper zone open for apps/widgets).
     * Returns [appsTop, emptyTop, emptyBot, hudTop].
     */
    fun bottomHudLayout(
        upperTop: Float,
        zoneBot: Float,
        hudHeight: Float,
        appsHeight: Float,
        alignBottom: Boolean,
        gap: Float,
    ): FloatArray {
        val clampedBot = max(upperTop, zoneBot)
        val hudTop = (clampedBot - hudHeight).coerceAtLeast(upperTop)
        val upperBot = (hudTop - gap).coerceAtLeast(upperTop)
        val appsTop = appsTop(upperTop, upperBot, appsHeight, alignBottom)
        val (emptyTop, emptyBot) = emptyZone(upperTop, upperBot, appsHeight, alignBottom, gap)
        return floatArrayOf(appsTop, emptyTop, emptyBot, hudTop)
    }

    fun emptyZone(
        zoneTop: Float,
        zoneBot: Float,
        appsHeight: Float,
        alignBottom: Boolean,
        gap: Float,
    ): Pair<Float, Float> {
        val bot = max(zoneTop, zoneBot)
        if (appsHeight <= 0.5f) return zoneTop to bot
        return if (alignBottom) {
            val emptyBot = (bot - appsHeight - gap).coerceAtLeast(zoneTop)
            zoneTop to emptyBot
        } else {
            val emptyTop = (zoneTop + appsHeight + gap).coerceAtMost(bot)
            emptyTop to bot
        }
    }

    fun resolvePlacements(
        widgets: List<WidgetPlacement>,
        leftBound: Float,
        contentW: Float,
        emptyTop: Float,
        emptyBot: Float,
        gap: Float,
        dims: (WidgetSize) -> Pair<Float, Float>,
    ): List<ResolvedWidgetBox> = resolvePlacementsByWidget(
        widgets = widgets,
        leftBound = leftBound,
        contentW = contentW,
        emptyTop = emptyTop,
        emptyBot = emptyBot,
        gap = gap,
        dims = { w -> dims(w.size) },
    )

    fun resolvePlacementsByWidget(
        widgets: List<WidgetPlacement>,
        leftBound: Float,
        contentW: Float,
        emptyTop: Float,
        emptyBot: Float,
        gap: Float,
        dims: (WidgetPlacement) -> Pair<Float, Float>,
    ): List<ResolvedWidgetBox> {
        val availH = emptyBot - emptyTop
        if (widgets.isEmpty() || contentW <= 20f || availH <= 20f) return emptyList()

        val placed = ArrayList<ResolvedWidgetBox>(widgets.size)
        val unpositioned = ArrayList<WidgetPlacement>()

        for (w in widgets) {
            if (w.normX in 0f..1f && w.normY in 0f..1f) {
                val (ww, wh) = dims(w)
                if (wh <= availH + 0.5f && ww <= contentW + 0.5f) {
                    val slackX = (contentW - ww).coerceAtLeast(0f)
                    val slackY = (availH - wh).coerceAtLeast(0f)
                    val l = leftBound + slackX * w.normX
                    val t = emptyTop + slackY * w.normY
                    if (placed.any { l < it.right - 1 && l + ww > it.left + 1 && t < it.bottom - 1 && t + wh > it.top + 1 }) {
                        unpositioned.add(w)
                    } else placed.add(ResolvedWidgetBox(w, l, t, l + ww, t + wh))
                }
            } else {
                unpositioned.add(w)
            }
        }

        for (w in unpositioned) {
            val (ww, wh) = dims(w)
            if (wh > availH + 0.5f || ww > contentW + 0.5f) continue

            val yCandidates = ArrayList<Float>(placed.size + 1)
            yCandidates.add(emptyTop)
            for (b in placed) {
                yCandidates.add(b.bottom + gap)
            }
            yCandidates.sort()

            val xCandidates = when {
                ww <= contentW * 0.40f -> listOf(
                    leftBound,
                    leftBound + (contentW - ww) * 0.5f,
                    leftBound + (contentW - ww),
                )
                w.size == WidgetSize.COMPACT -> listOf(leftBound, leftBound + (contentW - gap) * 0.5f + gap)
                else -> listOf(leftBound)
            }

            var foundBox: ResolvedWidgetBox? = null
            outer@ for (cy in yCandidates) {
                if (cy < emptyTop - 0.5f || cy + wh > emptyBot + 0.5f) continue
                for (cx in xCandidates) {
                    if (cx + ww > leftBound + contentW + 0.5f) continue
                    val cand = ResolvedWidgetBox(w, cx, cy, cx + ww, cy + wh)
                    val overlaps = placed.any { other ->
                        cand.left < other.right - 1f &&
                            cand.right > other.left + 1f &&
                            cand.top < other.bottom - 1f &&
                            cand.bottom > other.top + 1f
                    }
                    if (!overlaps) {
                        foundBox = cand
                        break@outer
                    }
                }
            }
            if (foundBox != null) {
                placed.add(foundBox)
            }
        }

        return placed
    }
}

/**
 * Retro hardware-chassis Canvas renderer & hit-box recorder for Home screen widgets.
 * Supports per-widget background, border, visibility styling, auto-hiding earphones widget,
 * and identical live preview rendering inside WidgetPreviewScreen.
 */
class HomeWidgetsRenderer(
    private val media: com.retro.launcher.data.MediaState,
    private val openMedia: () -> Unit,
    private val context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val weather: Weather,
    private val steps: Steps,
    private val healthData: HealthData,
    private val screenTime: ScreenTime,
    private val statusInfo: StatusInfo,
    private val onRequestInvalidate: () -> Unit,
) {
    class PlacedHit(
        val rect: RectF,
        val widget: WidgetPlacement,
        val emptyLeft: Float,
        val emptyTop: Float,
        val emptyRight: Float,
        val emptyBot: Float,
    )

    private val textPaint = TextPaint()
    private val paint = Paint().apply { isAntiAlias = true }
    private val tmpRect = RectF()
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    private val dayDateFmt = SimpleDateFormat("EEE, MMM d", Locale.US)
    private val shortDateFmt = SimpleDateFormat("dd.MM EEE", Locale.US)
    private val alarmFmt = SimpleDateFormat("EEE HH:mm", Locale.US)
    private val monthFmt = SimpleDateFormat("MMMM yyyy", Locale.US)
    private val weekdayFmt = SimpleDateFormat("EEEE", Locale.US)

    private var activeVisAlpha = 255

    fun widgetDimensions(w: WidgetPlacement, contentW: Float, gap: Float): Pair<Float, Float> = when (w.size) {
        WidgetSize.COMPACT -> ((contentW - gap) * 0.5f) to Theme.dp(92f)
        WidgetSize.WIDE -> contentW to Theme.dp(76f)
        WidgetSize.LARGE -> contentW to Theme.dp(140f)
    }

    fun isWidgetVisibleOnHome(w: WidgetPlacement): Boolean =
        when (w.type) {
            "earphones" -> statusInfo.btDevices.isNotEmpty()
            else -> true
        }

    fun drawPageWidgetsInEmptySpace(
        canvas: Canvas,
        widgets: List<WidgetPlacement>,
        margin: Float,
        contentW: Float,
        emptyTop: Float,
        emptyBot: Float,
        nowMillis: Long,
        editMode: Boolean,
        draggingWidgetId: String?,
        dragRect: RectF,
        hitsOut: MutableList<PlacedHit>,
    ) {
        val visibleWidgets = widgets.filter { editMode || isWidgetVisibleOnHome(it) }
        if (visibleWidgets.isEmpty()) return
        val gap = Theme.dp(10f)
        val resolved = HomeLayoutMath.resolvePlacementsByWidget(
            widgets = visibleWidgets,
            leftBound = margin,
            contentW = contentW,
            emptyTop = emptyTop,
            emptyBot = emptyBot,
            gap = gap,
            dims = { item -> widgetDimensions(item, contentW, gap) },
        )

        for (item in resolved) {
            if (item.widget.id == draggingWidgetId) continue
            val r = RectF(item.left, item.top, item.right, item.bottom)
            drawSingleWidget(canvas, item.widget, r, nowMillis, editMode, isDragged = false, isPreview = false)
            hitsOut.add(PlacedHit(r, item.widget, margin, emptyTop, margin + contentW, emptyBot))
        }
        val dragged = resolved.firstOrNull { it.widget.id == draggingWidgetId }
        if (dragged != null) {
            val r = RectF(dragRect)
            drawSingleWidget(canvas, dragged.widget, r, nowMillis, editMode, isDragged = true, isPreview = false)
            hitsOut.add(PlacedHit(r, dragged.widget, margin, emptyTop, margin + contentW, emptyBot))
        }
    }

    fun drawPreviewWidget(canvas: Canvas, widget: WidgetPlacement, rect: RectF, nowMillis: Long) {
        drawSingleWidget(canvas, widget, rect, nowMillis, editMode = false, isDragged = false, isPreview = true)
    }

    private fun drawSingleWidget(
        canvas: Canvas,
        w: WidgetPlacement,
        r: RectF,
        now: Long,
        editMode: Boolean,
        isDragged: Boolean,
        isPreview: Boolean,
    ) {
        activeVisAlpha = when (w.visibilityMode) {
            0 -> 145
            else -> 255
        }
        drawWidgetFrame(canvas, w, r, editMode, isDragged)
        val savedLayer = if (activeVisAlpha < 255) {
            @Suppress("DEPRECATION")
            canvas.saveLayerAlpha(
                r.left - Theme.dp(4f),
                r.top - Theme.dp(4f),
                r.right + Theme.dp(6f),
                r.bottom + Theme.dp(6f),
                activeVisAlpha,
            )
        } else {
            -1
        }
        if (w.design != 0 && WidgetCatalog.daily.any { it.type == w.type }) {
            drawDailyDesign(canvas, w, r, now)
        } else when (w.type) {
            "music" -> drawMusic(canvas, r)
            "month_grid" -> drawMonth(canvas, r, now)
            in faceTypes -> ClockFaces.draw(canvas, r, w.type, now)
            "clock_digital" -> drawDigitalClock(canvas, r, w.size, now)
            "clock_minimal" -> drawMinimalClock(canvas, r, w.size, now)
            "clock_analog" -> drawAnalogClock(canvas, r, w.size, now)
            "clock_world" -> drawWorldClock(canvas, r, w.size, now)
            "earphones" -> drawEarphonesWidget(canvas, r, w.size, isPreview)
            "battery" -> drawBatteryWidget(canvas, r, w.size)
            "health" -> drawHealthWidget(canvas, r, w.size)
            "screen_time" -> drawScreenTimeWidget(canvas, r, w.size)
            "weather" -> drawWeatherWidget(canvas, r, w.size, now)
            "weather_detailed" -> drawWeatherDetailedWidget(canvas, r, w.size, now)
            "alarm" -> drawAlarmWidget(canvas, r, w.size)
            "calendar" -> drawCalendarWidget(canvas, r, w.size, now)
            "storage" -> drawStorageWidget(canvas, r, w.size)
            "network" -> drawNetworkWidget(canvas, r, w.size)
            "focus_timer" -> drawFocusTimerWidget(canvas, r, w.size, now)
            "note" -> drawNoteWidget(canvas, r, w.size)
        }
        if (savedLayer >= 0) {
            canvas.restoreToCount(savedLayer)
        }
    }

    private fun drawWidgetFrame(canvas: Canvas, w: WidgetPlacement, r: RectF, editMode: Boolean, isDragged: Boolean) {
        // Border mode: 0 = CRISP, 1 = SHADOW, 2 = NONE
        val drawShadow = w.borderMode == 1 || isDragged
        if (drawShadow) {
            val shOff = if (isDragged) Theme.dp(4f) else Theme.dp(2.5f)
            paint.style = Paint.Style.FILL
            paint.color = if (isDragged) Theme.fg else Theme.dim
            paint.alpha = ((if (isDragged) 150 else 100) * (activeVisAlpha / 255f)).roundToInt()
            canvas.drawRect(r.left + shOff, r.top + shOff, r.right + shOff, r.bottom + shOff, paint)
            paint.alpha = 255
        }

        // Background mode: 0 = SOLID, 1 = SOFT, 2 = CLEAR
        when (w.bgMode) {
            0 -> canvas.drawRect(r, Theme.bgPaint)
            1 -> {
                paint.style = Paint.Style.FILL
                paint.color = Theme.bg
                paint.alpha = 165
                canvas.drawRect(r, paint)
                paint.alpha = 255
            }
            // 2 = CLEAR (no background fill)
        }

        val strokePx = when {
            isDragged -> Theme.borderPx * 1.5f
            w.visibilityMode == 2 -> Theme.borderPx * 1.35f
            else -> Theme.borderPx
        }
        if (w.borderMode != 2) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = strokePx
            paint.color = Theme.fg
            paint.alpha = activeVisAlpha
            DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, strokePx, paint)
            paint.alpha = 255
        } else if (editMode) {
            // In borderless mode during edit, draw faint dotted edges so drag hit zone is obvious
            DrawKit.drawDottedHLine(canvas, r.left, r.right, r.top, Theme.dottedStep, Theme.dimPaint)
            DrawKit.drawDottedHLine(canvas, r.left, r.right, r.bottom, Theme.dottedStep, Theme.dimPaint)
        }

        if (editMode) {
            val tick = Theme.dp(6f)
            paint.style = Paint.Style.FILL
            paint.color = Theme.fg
            canvas.drawRect(r.left, r.top, r.left + tick, r.top + Theme.borderPx * 1.5f, paint)
            canvas.drawRect(r.right - tick, r.bottom - Theme.borderPx * 1.5f, r.right, r.bottom, paint)
            val gx = r.right - Theme.dp(10f)
            val gy = r.top + Theme.dp(6f)
            val ds = Theme.dp(1.8f)
            for (row in 0..1) {
                for (col in 0..2) {
                    canvas.drawRect(
                        gx + col * ds * 1.7f,
                        gy + row * ds * 1.7f,
                        gx + col * ds * 1.7f + ds,
                        gy + row * ds * 1.7f + ds,
                        paint,
                    )
                }
            }
        }
    }

    private data class Readout(val tag: String, val value: String, val detail: String, val level: Float? = null)

    private fun drawDailyDesign(c: Canvas, w: WidgetPlacement, r: RectF, now: Long) {
        val data = when (w.type) {
            "weather", "weather_detailed" -> Readout("SKY", weather.formattedTemperature().ifBlank { "--" },
                weather.conditionLabel() + "  " + weather.formattedShortTemp(prefs.weatherHighC) + "/" + weather.formattedShortTemp(prefs.weatherLowC))
            "battery" -> Readout("PWR", "${statusInfo.batteryPct}%", if (statusInfo.batteryCharging) "CHARGING" else "BATTERY", statusInfo.batteryPct / 100f)
            "music" -> Readout(if (media.playing) "PLAY" else "TAPE", media.title.ifBlank { "Music" },
                media.artist.ifBlank { "Tap for player" }, if (media.durationMs > 0) media.currentPositionMs().toFloat()/media.durationMs else null)
            "calendar", "month_grid" -> {
                val date = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                Readout(date.dayOfWeek.name.take(3), "${date.dayOfMonth} ${date.month.name.take(3)}", monthFmt.format(Date(now)), date.dayOfMonth.toFloat()/date.lengthOfMonth())
            }
            "earphones" -> {
                val device = statusInfo.btDevices.firstOrNull()
                val pct = device?.batteryPct?.takeIf { it >= 0 }
                Readout("BT", pct?.let { "$it%" } ?: "--", device?.name ?: "Earphones", pct?.div(100f))
            }
            "health" -> Readout("WALK", steps.formatted(), "STEPS TODAY", steps.effectiveTodaySteps()/10000f)
            "screen_time" -> Readout("USE", screenTime.formatted(), "SCREEN TIME")
            "alarm" -> Readout("BELL", if (statusInfo.alarmSet) alarmFmt.format(Date(statusInfo.nextAlarmTriggerMs)) else "Off", "NEXT ALARM")
            "storage" -> {
                val (used, label) = readStorageSummary()
                Readout("DISK", label, "RAM " + readRamSummary().second, used)
            }
            "network" -> Readout("NET", if (statusInfo.wifiConnected) "Wi-Fi" else statusInfo.simNetworkLabel.ifBlank { "Offline" }, if (statusInfo.dndActive) "DND ON" else "DND OFF")
            "focus_timer" -> {
                val running = prefs.focusTimerEndMs > now
                val seconds = ((if (running) prefs.focusTimerEndMs - now else prefs.focusTimerRemainingMs) + 999)/1000
                Readout("POMO", String.format(Locale.US, "%02d:%02d", seconds/60, seconds%60), if (running) "RUNNING" else "PAUSED", seconds/1500f)
            }
            else -> Readout("MEMO", prefs.widgetNoteText.substringBefore('\n').ifBlank { "Tap to write" }, prefs.widgetNoteText.substringAfter('\n', "Quick note").substringBefore('\n'))
        }
        val ticket = w.design == 1
        val pad = Theme.dp(7f)
        val l = r.left + pad
        val t = r.top + pad
        val width = r.width() - 2*pad
        val height = r.height() - 2*pad
        val tagW = min(width * 0.31f, Theme.dp(62f))
        val left = if (ticket) l + tagW + pad else l
        val span = width - (left-l)
        val ink = if (ticket) Theme.fg else Theme.bg
        val size = min(height * 0.34f, Theme.dp(32f))
        fun line(label: String, x: Float, y: Float, maxW: Float, font: Float, color: Int) {
            Fonts.applyMono(textPaint, font, color)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize *= (maxW / textPaint.measureText(label).coerceAtLeast(1f)).coerceIn(0.65f,1f)
            val fit = TextUtils.ellipsize(label, textPaint, maxW, TextUtils.TruncateAt.END)
            c.drawText(fit.toString(), x, y - (textPaint.ascent()+textPaint.descent())/2, textPaint)
        }
        if (ticket) {
            c.drawRect(l,t,l+tagW,t+height,Theme.fgPaint)
            line(data.tag,l+tagW/2,r.centerY(),tagW-4,Theme.dp(14f),Theme.bg)
            repeat(5) { i ->
                c.drawCircle(l+tagW*(i+1)/6,t+height-pad,Theme.dp(1.2f),Theme.bgPaint)
            }
        } else {
            c.drawRect(l,t,l+width,t+height,Theme.fgPaint)
            line("[ ${data.tag} ]",r.centerX(),t+height*0.14f,width-pad,Theme.dp(10f),ink)
        }
        line(data.value,left+span/2,t+height*(if(ticket) 0.38f else 0.45f),span-pad,size,ink)
        line(data.detail,left+span/2,t+height*0.74f,span-pad,Theme.dp(11f),ink)
        data.level?.let { fraction ->
            val step = (span-pad)/16
            repeat(16) { i ->
                val x = left+pad/2+i*step
                val bar = if (i < (fraction*16).roundToInt()) height*0.06f else 1f
                c.drawRect(x,t+height*0.94f-bar,x+step*0.77f,t+height*0.94f,if(ticket) Theme.fgPaint else Theme.bgPaint)
            }
        }
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawMusic(canvas: Canvas, r: RectF) {
        val pad = Theme.dp(10f)
        val left = r.left + pad
        val width = r.width() - 2 * pad
        val y = r.centerY()
        val access = media.active || host.isNotificationListenerEnabled()
        fun line(label: String, offset: Float, size: Float, color: Int) {
            Fonts.applyMono(textPaint, Theme.dp(size), color)
            textPaint.textAlign = Paint.Align.LEFT
            val fit = TextUtils.ellipsize(label, textPaint, width, TextUtils.TruncateAt.END)
            canvas.drawText(fit.toString(), left, y + Theme.dp(offset), textPaint)
        }
        line(if (media.playing) ">> PLAYING" else if (media.active) "II PAUSED" else "AUDIO", -19f, 10f, Theme.dim)
        line(media.title.ifBlank { if (access) "Open music" else "Allow access" }, -1f, 14f, Theme.fg)
        line(if (!access) "Notification access" else media.artist.ifBlank { "Music player" }, 14f, 11f, Theme.dim)
        val progress = if (media.durationMs > 0) media.currentPositionMs().toFloat() / media.durationMs else 0f
        drawSegmentedBar(canvas, left, y + Theme.dp(24f), width, progress.coerceIn(0f, 1f), 16)
    }

    private fun drawMonth(canvas: Canvas, r: RectF, now: Long) {
        val date = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val offset = date.withDayOfMonth(1).dayOfWeek.value - 1
        val col = (r.width() - Theme.dp(16f)) / 7
        val row = (r.height() - Theme.dp(10f)) / 8
        fun label(value: String, x: Float, index: Int, color: Int) {
            Fonts.applyMono(textPaint, row * 0.75f, color)
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(value, x, r.top + Theme.dp(5f) + (index + 0.76f) * row, textPaint)
        }
        label("${date.month}  ${date.year}", r.centerX(), 0, Theme.fg)
        "MTWTFSS".forEachIndexed { i, ch -> label(ch.toString(), r.centerX() + (i-3)*col, 1, Theme.dim) }
        for (day in 1..date.lengthOfMonth()) {
            val cell = offset + day - 1
            val x = r.centerX() + (cell % 7 - 3) * col
            val index = 2 + cell / 7
            val today = date.dayOfMonth == day
            if (today) {
                val y = r.top + Theme.dp(5f) + index * row
                canvas.drawRect(x-row, y, x+row, y+row, Theme.fgPaint)
            }
            label(day.toString(), x, index, if (today) Theme.bg else Theme.fg)
        }
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawDigitalClock(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(11f)
        val tStr = timeFmt.format(Date(now))
        val dStr = dayDateFmt.format(Date(now)).uppercase(Locale.US)
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val tz = cal.timeZone.getDisplayName(false, java.util.TimeZone.SHORT, Locale.US)

        when (sz) {
            WidgetSize.COMPACT -> {
                drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "CLOCK")
                textPaint.textAlign = Paint.Align.RIGHT
                drawCaption(canvas, r.right - pad, r.top + Theme.dp(20f), tz)
                textPaint.textAlign = Paint.Align.LEFT

                Fonts.applyMono(textPaint, Theme.dp(26f), Theme.fg)
                val fm = textPaint.fontMetrics
                canvas.drawText(tStr, r.left + pad, r.centerY() + Theme.dp(7f) - (fm.ascent + fm.descent) * 0.25f, textPaint)

                DrawKit.drawDottedHLine(canvas, r.left + pad, r.right - pad, r.bottom - Theme.dp(22f), Theme.dottedStep, Theme.dimPaint)
                Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.dim)
                canvas.drawText(dStr, r.left + pad, r.bottom - Theme.dp(9f), textPaint)
            }
            WidgetSize.WIDE -> {
                Fonts.applyMono(textPaint, Theme.dp(34f), Theme.fg)
                val fm = textPaint.fontMetrics
                canvas.drawText(tStr, r.left + pad, r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)

                val divX = r.left + r.width() * 0.48f
                DrawKit.drawDottedVLine(canvas, divX, r.top + pad, r.bottom - pad, Theme.dottedStep, Theme.dimPaint)

                drawInvertedTag(canvas, r.right - pad - measureTagWidth("LOCAL · $tz"), r.top + Theme.dp(11f), "LOCAL · $tz")
                textPaint.textAlign = Paint.Align.RIGHT
                Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
                canvas.drawText(dStr, r.right - pad, r.bottom - Theme.dp(14f), textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
            WidgetSize.LARGE -> {
                drawInvertedTag(canvas, r.left + pad, r.top + pad, dStr)
                textPaint.textAlign = Paint.Align.RIGHT
                drawCaption(canvas, r.right - pad, r.top + pad + Theme.dp(11f), tz)
                textPaint.textAlign = Paint.Align.LEFT

                val ruleY = r.top + Theme.dp(34f)
                DrawKit.drawDottedHLine(canvas, r.left + pad, r.right - pad, ruleY, Theme.dottedStep, Theme.dimPaint)

                Fonts.applyMono(textPaint, Theme.dp(50f), Theme.fg)
                val fm = textPaint.fontMetrics
                canvas.drawText(tStr, r.left + pad, (ruleY + r.bottom - Theme.dp(22f)) * 0.5f - (fm.ascent + fm.descent) * 0.5f, textPaint)

                val city = Zones.buildPages(prefs, now).firstOrNull()?.cityCaps ?: "LOCAL"
                Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.12f)
                Fonts.drawPixelText(canvas, "$city · SYNCED", r.left + pad, r.bottom - pad, textPaint)
            }
        }
    }

    private fun drawMinimalClock(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(11f)
        val tStr = timeFmt.format(Date(now))
        val dStr = shortDateFmt.format(Date(now)).uppercase(Locale.US)
        val tagBot = drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(10f), dStr)
        val city = Zones.buildPages(prefs, now).firstOrNull()?.cityCaps ?: "LOCAL"

        if (sz == WidgetSize.WIDE) {
            Fonts.applyMono(textPaint, Theme.dp(32f), Theme.fg)
            textPaint.textAlign = Paint.Align.RIGHT
            val fm = textPaint.fontMetrics
            canvas.drawText(tStr, r.right - pad, r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.1f)
            Fonts.drawPixelText(canvas, city, r.left + pad, r.bottom - Theme.dp(12f), textPaint)
        } else {
            DrawKit.drawDottedHLine(canvas, r.left + pad, r.right - pad, tagBot + Theme.dp(7f), Theme.dottedStep, Theme.dimPaint)
            val sizePx = if (sz == WidgetSize.LARGE) Theme.dp(46f) else Theme.dp(25f)
            Fonts.applyMono(textPaint, sizePx, Theme.fg)
            val fm = textPaint.fontMetrics
            val bodyMid = (tagBot + Theme.dp(8f) + r.bottom - Theme.dp(6f)) * 0.5f
            canvas.drawText(tStr, r.left + pad, bodyMid - (fm.ascent + fm.descent) * 0.5f, textPaint)
            if (sz == WidgetSize.LARGE) {
                Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.12f)
                Fonts.drawPixelText(canvas, "$city TIME", r.left + pad, r.bottom - pad, textPaint)
            }
        }
    }

    private fun drawAnalogClock(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(10f)
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR)
        val min = cal.get(Calendar.MINUTE)
        val radius = when (sz) {
            WidgetSize.COMPACT -> min(r.width(), r.height()) * 0.36f
            WidgetSize.WIDE -> min(r.height() * 0.39f, Theme.dp(29f))
            WidgetSize.LARGE -> min(r.height() * 0.41f, Theme.dp(54f))
        }
        val cx = if (sz == WidgetSize.COMPACT) r.centerX() else r.left + pad + radius + Theme.dp(4f)
        val cy = r.centerY()

        paint.style = Paint.Style.STROKE
        paint.color = Theme.fg
        paint.strokeWidth = Theme.borderPx
        canvas.drawCircle(cx, cy, radius, paint)
        paint.color = Theme.dim
        paint.strokeWidth = Theme.dp(0.8f)
        canvas.drawCircle(cx, cy, radius * 0.90f, paint)

        for (i in 0 until 12) {
            val angle = Math.toRadians((i * 30 - 90).toDouble())
            val cardinal = i % 3 == 0
            val inner = if (cardinal) radius * 0.72f else radius * 0.82f
            val outer = radius * 0.89f
            paint.color = if (cardinal) Theme.fg else Theme.dim
            paint.strokeWidth = if (cardinal) Theme.borderPx * 1.1f else Theme.dp(0.9f)
            canvas.drawLine(
                cx + (cos(angle) * inner).toFloat(),
                cy + (sin(angle) * inner).toFloat(),
                cx + (cos(angle) * outer).toFloat(),
                cy + (sin(angle) * outer).toFloat(),
                paint,
            )
        }

        val hourAngle = Math.toRadians(((hour + min / 60.0) * 30.0 - 90.0))
        paint.color = Theme.fg
        paint.strokeWidth = Theme.borderPx * 1.4f
        canvas.drawLine(
            cx - (cos(hourAngle) * radius * 0.14f).toFloat(),
            cy - (sin(hourAngle) * radius * 0.14f).toFloat(),
            cx + (cos(hourAngle) * radius * 0.50f).toFloat(),
            cy + (sin(hourAngle) * radius * 0.50f).toFloat(),
            paint,
        )
        val minAngle = Math.toRadians((min * 6.0 - 90.0))
        paint.strokeWidth = Theme.borderPx * 0.95f
        canvas.drawLine(
            cx - (cos(minAngle) * radius * 0.18f).toFloat(),
            cy - (sin(minAngle) * radius * 0.18f).toFloat(),
            cx + (cos(minAngle) * radius * 0.74f).toFloat(),
            cy + (sin(minAngle) * radius * 0.74f).toFloat(),
            paint,
        )
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, Theme.dp(2.6f), paint)

        if (sz != WidgetSize.COMPACT) {
            val tx = cx + radius + Theme.dp(16f)
            val dStr = dayDateFmt.format(Date(now)).uppercase(Locale.US)
            drawInvertedTag(canvas, tx, cy - Theme.dp(24f), dStr)
            Fonts.applyMono(textPaint, if (sz == WidgetSize.LARGE) Theme.dp(30f) else Theme.dp(22f), Theme.fg)
            canvas.drawText(timeFmt.format(Date(now)), tx, cy + Theme.dp(20f), textPaint)
        }
    }

    private fun drawWorldClock(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(11f)
        val pages = Zones.buildPages(prefs, now).take(if (sz == WidgetSize.LARGE) 4 else 3)
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "WORLD CLOCKS")

        val cols = pages.size.coerceAtLeast(1)
        val colW = (r.width() - pad * 2f) / cols
        val bodyTop = r.top + Theme.dp(31f)
        for (i in pages.indices) {
            val cl = r.left + pad + i * colW
            if (i > 0) {
                DrawKit.drawDottedVLine(canvas, cl, bodyTop, r.bottom - pad, Theme.dottedStep, Theme.dimPaint)
            }
            val cx = cl + colW * 0.5f
            val page = pages[i]
            Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.1f)
            textPaint.textAlign = Paint.Align.CENTER
            Fonts.drawPixelText(
                canvas,
                TextUtils.ellipsize(page.cityCaps, textPaint, colW - Theme.dp(8f), TextUtils.TruncateAt.END).toString(),
                cx,
                bodyTop + Theme.dp(11f),
                textPaint,
            )

            Fonts.applyMono(textPaint, if (sz == WidgetSize.LARGE) Theme.dp(21f) else Theme.dp(17f), Theme.fg)
            canvas.drawText(page.timeText, cx, bodyTop + if (sz == WidgetSize.LARGE) Theme.dp(44f) else Theme.dp(32f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
    }

    private fun drawEarphonesWidget(canvas: Canvas, r: RectF, sz: WidgetSize, isPreview: Boolean) {
        val pad = Theme.dp(11f)
        val bt = statusInfo.btDevices.ifEmpty {
            if (isPreview) listOf(BtBatteryDevice("Earbuds", 85)) else emptyList()
        }
        val dev = bt.firstOrNull() ?: return
        val pct = dev.batteryPct
        val pctStr = if (pct >= 0) "$pct%" else "CONN"

        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "EARPHONES")
        drawEarphonesGlyph(canvas, r.right - pad - Theme.dp(9f), r.top + Theme.dp(17f))

        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
            canvas.drawText(TextUtils.ellipsize(dev.name, textPaint, r.width() - pad * 2f, TextUtils.TruncateAt.END).toString(), r.left + pad, r.centerY() - Theme.dp(1f), textPaint)
            if (pct >= 0) {
                drawSegmentedBar(canvas, r.left + pad, r.bottom - Theme.dp(23f), r.width() - pad * 2f - Theme.dp(42f), pct / 100f, segments = 6)
            }
            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.applyMono(textPaint, Theme.dp(14f), Theme.fg)
            canvas.drawText(pctStr, r.right - pad, r.bottom - Theme.dp(19f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            if (isPreview && statusInfo.btDevices.isEmpty()) {
                Fonts.applyPixel(textPaint, Theme.dp(7.5f), Theme.dim, 0.08f)
                Fonts.drawPixelText(canvas, "HIDES WHEN DISCONNECTED", r.left + pad, r.bottom - Theme.dp(6f), textPaint)
            }
        } else {
            val list = bt.take(2)
            var ry = r.top + Theme.dp(31f)
            val pitch = (r.bottom - pad - ry) / list.size
            for (item in list) {
                val cy = ry + pitch * 0.5f
                val s = if (item.batteryPct >= 0) "${item.batteryPct}%" else "ON"
                val barL = r.left + pad + r.width() * 0.34f
                val barR = r.right - pad - Theme.dp(44f)
                Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.fg)
                val fm = textPaint.fontMetrics
                val base = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(TextUtils.ellipsize(item.name, textPaint, barL - r.left - pad - Theme.dp(6f), TextUtils.TruncateAt.END).toString(), r.left + pad, base, textPaint)
                if (item.batteryPct >= 0 && barR > barL + Theme.dp(20f)) {
                    drawSegmentedBar(canvas, barL, cy, barR - barL, item.batteryPct / 100f, segments = 10)
                }
                textPaint.textAlign = Paint.Align.RIGHT
                Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
                canvas.drawText(s, r.right - pad, base, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
                ry += pitch
            }
        }
    }

    private fun drawBatteryWidget(canvas: Canvas, r: RectF, sz: WidgetSize) {
        val pad = Theme.dp(11f)
        val phonePct = statusInfo.batteryPct
        val charging = statusInfo.batteryCharging
        val btList = statusInfo.btDevices

        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), if (charging) "POWER · CHG" else "POWER")

        val rows = ArrayList<Pair<String, Int>>()
        rows.add("Phone" to phonePct)
        for (dev in btList) {
            rows.add(dev.name to dev.batteryPct)
        }

        val maxRows = if (sz == WidgetSize.LARGE) 4 else 2
        val visible = rows.take(maxRows)
        var ry = r.top + Theme.dp(30f)
        val availH = (r.bottom - pad - ry).coerceAtLeast(Theme.dp(20f))
        val rowPitch = availH / max(1, visible.size)

        for ((name, pct) in visible) {
            val cy = ry + rowPitch * 0.5f
            val valStr = if (pct >= 0) "$pct%" else "ON"
            drawMiniBatteryGlyph(canvas, r.left + pad, cy, pct)

            val labelLeft = r.left + pad + Theme.dp(18f)
            val barLeft = r.left + pad + (if (sz == WidgetSize.COMPACT) r.width() * 0.44f else r.width() * 0.36f)
            val barRight = r.right - pad - Theme.dp(38f)

            Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
            val fm = textPaint.fontMetrics
            val base = cy - (fm.ascent + fm.descent) * 0.5f
            val nameMaxW = (barLeft - labelLeft - Theme.dp(5f)).coerceAtLeast(Theme.dp(20f))
            canvas.drawText(TextUtils.ellipsize(name, textPaint, nameMaxW, TextUtils.TruncateAt.END).toString(), labelLeft, base, textPaint)

            if (pct >= 0 && barRight > barLeft + Theme.dp(16f)) {
                drawSegmentedBar(canvas, barLeft, cy, barRight - barLeft, pct / 100f, segments = if (sz == WidgetSize.COMPACT) 6 else 10)
            }
            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.applyMono(textPaint, Theme.dp(11.5f), if (pct in 0..15) Theme.dim else Theme.fg)
            canvas.drawText(valStr, r.right - pad, base, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            ry += rowPitch
        }

        if (sz == WidgetSize.LARGE && btList.isEmpty()) {
            Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
            val msg = if (!statusInfo.hasBluetoothPermission()) "Tap to allow Bluetooth access" else "No connected Bluetooth audio/watch"
            canvas.drawText(msg, r.left + pad, r.bottom - pad, textPaint)
        }
    }

    private fun drawHealthWidget(canvas: Canvas, r: RectF, sz: WidgetSize) {
        val pad = Theme.dp(11f)
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "HEALTH")
        val stepsStr = steps.formatted()
        val calStr = healthData.formattedCalories()
        val sleepStr = healthData.formattedSleep()
        val stepRatio = (steps.effectiveTodaySteps().coerceAtLeast(0L) / 10000f).coerceIn(0f, 1f)

        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(20f), Theme.fg)
            canvas.drawText(stepsStr, r.left + pad, r.centerY() + Theme.dp(4f), textPaint)
            drawSegmentedBar(canvas, r.left + pad, r.centerY() + Theme.dp(15f), r.width() - pad * 2f, stepRatio, segments = 8)
            Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
            canvas.drawText("$calStr · $sleepStr", r.left + pad, r.bottom - Theme.dp(8f), textPaint)
        } else if (sz == WidgetSize.WIDE) {
            val cols = 3
            val colW = (r.width() - pad * 2f) / cols
            val top = r.top + Theme.dp(29f)
            val labels = arrayOf("STEPS", "CALORIES", "SLEEP")
            val vals = arrayOf(stepsStr, calStr, sleepStr)
            for (i in 0 until cols) {
                val cl = r.left + pad + i * colW
                if (i > 0) DrawKit.drawDottedVLine(canvas, cl, top, r.bottom - pad, Theme.dottedStep, Theme.dimPaint)
                val cx = cl + colW * 0.5f
                textPaint.textAlign = Paint.Align.CENTER
                Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.1f)
                Fonts.drawPixelText(canvas, labels[i], cx, top + Theme.dp(11f), textPaint)
                Fonts.applyMono(textPaint, Theme.dp(13.5f), Theme.fg)
                canvas.drawText(TextUtils.ellipsize(vals[i], textPaint, colW - Theme.dp(8f), TextUtils.TruncateAt.END).toString(), cx, top + Theme.dp(31f), textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
        } else {
            val calRatio = if (healthData.activeKcal > 0L) (healthData.activeKcal / 600f).coerceIn(0f, 1f) else 0f
            val sleepRatio = if (healthData.sleepMinutes > 0L) (healthData.sleepMinutes / 480f).coerceIn(0f, 1f) else 0f
            val rows = listOf(
                Triple("Steps", stepsStr, stepRatio),
                Triple("Calories", calStr, calRatio),
                Triple("Sleep", sleepStr, sleepRatio),
            )
            var ry = r.top + Theme.dp(32f)
            val pitch = (r.bottom - pad - ry) / 3f
            for ((lbl, valStr, ratio) in rows) {
                val cy = ry + pitch * 0.5f
                val barL = r.left + pad + r.width() * 0.25f
                val barR = r.right - pad - Theme.dp(72f)
                Fonts.applyMono(textPaint, Theme.dp(12f), Theme.fg)
                val fm = textPaint.fontMetrics
                val base = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(lbl, r.left + pad, base, textPaint)
                if (barR > barL + Theme.dp(16f)) {
                    drawSegmentedBar(canvas, barL, cy, barR - barL, ratio, segments = 10)
                }
                textPaint.textAlign = Paint.Align.RIGHT
                Fonts.applyMono(textPaint, Theme.dp(12f), Theme.dim)
                canvas.drawText(valStr, r.right - pad, base, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
                ry += pitch
            }
        }
    }

    private fun drawScreenTimeWidget(canvas: Canvas, r: RectF, sz: WidgetSize) {
        val pad = Theme.dp(11f)
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "SCREEN TIME")
        textPaint.textAlign = Paint.Align.RIGHT
        drawCaption(canvas, r.right - pad, r.top + Theme.dp(20f), "INSIGHTS >")
        textPaint.textAlign = Paint.Align.LEFT

        val stStr = screenTime.formatted()
        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(22f), Theme.fg)
            canvas.drawText(stStr, r.left + pad, r.centerY() + Theme.dp(8f), textPaint)
            Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
            canvas.drawText("Tap for Insights", r.left + pad, r.bottom - Theme.dp(9f), textPaint)
        } else {
            Fonts.applyMono(textPaint, if (sz == WidgetSize.LARGE) Theme.dp(34f) else Theme.dp(24f), Theme.fg)
            canvas.drawText(stStr, r.left + pad, r.top + if (sz == WidgetSize.LARGE) Theme.dp(68f) else Theme.dp(56f), textPaint)
            if (sz == WidgetSize.LARGE) {
                DrawKit.drawDottedHLine(canvas, r.left + pad, r.right - pad, r.bottom - Theme.dp(36f), Theme.dottedStep, Theme.dimPaint)
                Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.dim)
                canvas.drawText("Hourly bar graph, pickups & top apps", r.left + pad, r.bottom - Theme.dp(14f), textPaint)
            }
        }
    }

    private fun drawWeatherWidget(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(11f)
        val day = SunCalc.isDaylight(prefs.weatherLat.toDouble(), prefs.weatherLon.toDouble(), now)
        val cond = weather.conditionLabel()
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), cond)
        drawSkyGlyph(canvas, r.right - pad - Theme.dp(8f), r.top + Theme.dp(18f), day)

        val tStr = weather.formattedTemperature().ifEmpty { "OFF" }
        val sizePx = when (sz) {
            WidgetSize.COMPACT -> Theme.dp(16f)
            WidgetSize.WIDE -> Theme.dp(22f)
            WidgetSize.LARGE -> Theme.dp(28f)
        }
        Fonts.applyMono(textPaint, sizePx, Theme.fg)
        canvas.drawText(
            TextUtils.ellipsize(tStr, textPaint, r.width() - pad * 2f, TextUtils.TruncateAt.END).toString(),
            r.left + pad,
            r.centerY() + Theme.dp(7f),
            textPaint,
        )
        val hiStr = weather.formattedShortTemp(prefs.weatherHighC)
        val loStr = weather.formattedShortTemp(prefs.weatherLowC)
        val sub = if (hiStr != "--" && loStr != "--") "H:$hiStr  L:$loStr" else if (day) "DAYLIGHT" else "NIGHT"
        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.dim)
            canvas.drawText(sub, r.left + pad, r.bottom - Theme.dp(8f), textPaint)
        } else {
            Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.dim)
            val coords = String.format(Locale.US, "$sub · %.2f, %.2f", prefs.weatherLat, prefs.weatherLon)
            canvas.drawText(coords, r.left + pad, r.bottom - pad, textPaint)
        }
    }

    private fun drawWeatherDetailedWidget(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(11f)
        val day = SunCalc.isDaylight(prefs.weatherLat.toDouble(), prefs.weatherLon.toDouble(), now)
        val cond = weather.conditionLabel()
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "$cond · ${if (day) "DAY" else "NIGHT"}")
        drawSkyGlyph(canvas, r.right - pad - Theme.dp(10f), r.top + Theme.dp(18f), day)

        val tempMain = weather.formattedTemperature().ifEmpty { "OFF" }
        val hiStr = weather.formattedShortTemp(prefs.weatherHighC)
        val loStr = weather.formattedShortTemp(prefs.weatherLowC)
        val humStr = if (prefs.weatherHumidity >= 0) "${prefs.weatherHumidity}%" else "--"
        val windStr = if (!prefs.weatherWindKmh.isNaN()) "${prefs.weatherWindKmh.roundToInt()} km/h" else "--"

        if (sz == WidgetSize.WIDE) {
            Fonts.applyMono(textPaint, Theme.dp(22f), Theme.fg)
            canvas.drawText(tempMain, r.left + pad, r.bottom - Theme.dp(15f), textPaint)

            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.applyMono(textPaint, Theme.dp(11f), Theme.dim)
            canvas.drawText("H:$hiStr L:$loStr · HUM $humStr · $windStr", r.right - pad, r.bottom - Theme.dp(16f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        } else {
            Fonts.applyMono(textPaint, Theme.dp(34f), Theme.fg)
            canvas.drawText(tempMain, r.left + pad, r.top + Theme.dp(66f), textPaint)
            DrawKit.drawDottedHLine(canvas, r.left + pad, r.right - pad, r.top + Theme.dp(80f), Theme.dottedStep, Theme.dimPaint)

            val cols = arrayOf("HI / LO" to "$hiStr / $loStr", "HUMIDITY" to humStr, "WIND" to windStr)
            val colW = (r.width() - pad * 2f) / 3f
            val rowTop = r.top + Theme.dp(88f)
            for (i in cols.indices) {
                val cl = r.left + pad + i * colW
                if (i > 0) DrawKit.drawDottedVLine(canvas, cl, rowTop, r.bottom - pad, Theme.dottedStep, Theme.dimPaint)
                val cx = cl + colW * 0.5f
                textPaint.textAlign = Paint.Align.CENTER
                Fonts.applyPixel(textPaint, Theme.dp(8f), Theme.dim, 0.1f)
                Fonts.drawPixelText(canvas, cols[i].first, cx, rowTop + Theme.dp(11f), textPaint)
                Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.fg)
                canvas.drawText(cols[i].second, cx, rowTop + Theme.dp(30f), textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
        }
    }

    private fun drawAlarmWidget(canvas: Canvas, r: RectF, sz: WidgetSize) {
        val pad = Theme.dp(11f)
        val isSet = statusInfo.alarmSet && statusInfo.nextAlarmTriggerMs > 0L
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), if (isSet) "ALARM · ON" else "ALARM · OFF")
        val str = if (isSet) alarmFmt.format(Date(statusInfo.nextAlarmTriggerMs)).uppercase(Locale.US) else "None set"
        Fonts.applyMono(textPaint, if (sz == WidgetSize.WIDE) Theme.dp(22f) else Theme.dp(15f), Theme.fg)
        canvas.drawText(str, r.left + pad, r.centerY() + Theme.dp(10f), textPaint)
        if (sz == WidgetSize.WIDE) {
            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.dim)
            canvas.drawText("Tap for Clock", r.right - pad, r.bottom - pad, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
    }

    private fun drawCalendarWidget(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(11f)
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val dayNum = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
        val weekNum = cal.get(Calendar.WEEK_OF_YEAR)
        val monthStr = monthFmt.format(Date(now)).uppercase(Locale.US)
        val weekDay = weekdayFmt.format(Date(now)).uppercase(Locale.US)

        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), monthStr)
        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(28f), Theme.fg)
            canvas.drawText(dayNum, r.left + pad, r.centerY() + Theme.dp(9f), textPaint)
            Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
            canvas.drawText("$weekDay · W$weekNum", r.left + pad, r.bottom - Theme.dp(8f), textPaint)
        } else {
            Fonts.applyMono(textPaint, if (sz == WidgetSize.LARGE) Theme.dp(46f) else Theme.dp(32f), Theme.fg)
            canvas.drawText(dayNum, r.left + pad, r.centerY() + if (sz == WidgetSize.LARGE) Theme.dp(10f) else Theme.dp(14f), textPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
            canvas.drawText(weekDay, r.right - pad, r.centerY() + Theme.dp(2f), textPaint)
            Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.1f)
            Fonts.drawPixelText(canvas, "WEEK $weekNum", r.right - pad, r.bottom - pad, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            if (sz == WidgetSize.LARGE) {
                drawSegmentedBar(canvas, r.left + pad, r.bottom - Theme.dp(15f), r.width() * 0.55f, cal.get(Calendar.DAY_OF_MONTH).toFloat() / maxDay, segments = 12)
            }
        }
    }

    private fun drawStorageWidget(canvas: Canvas, r: RectF, sz: WidgetSize) {
        val pad = Theme.dp(11f)
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "SYSTEM")
        val (storPct, storText) = readStorageSummary()
        val (ramPct, ramText) = readRamSummary()

        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(14f), Theme.fg)
            canvas.drawText("DISK $storText", r.left + pad, r.centerY() - Theme.dp(1f), textPaint)
            drawSegmentedBar(canvas, r.left + pad, r.centerY() + Theme.dp(10f), r.width() - pad * 2f, storPct, segments = 8)
            Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
            canvas.drawText("RAM $ramText", r.left + pad, r.bottom - Theme.dp(8f), textPaint)
        } else {
            val items = listOf("Storage" to (storPct to storText), "Memory" to (ramPct to ramText))
            var ry = r.top + Theme.dp(31f)
            val pitch = (r.bottom - pad - ry) / items.size
            for ((lbl, pair) in items) {
                val cy = ry + pitch * 0.5f
                val barL = r.left + pad + r.width() * 0.28f
                val barR = r.right - pad - Theme.dp(74f)
                Fonts.applyMono(textPaint, Theme.dp(12f), Theme.fg)
                val fm = textPaint.fontMetrics
                val base = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(lbl, r.left + pad, base, textPaint)
                if (barR > barL + Theme.dp(16f)) {
                    drawSegmentedBar(canvas, barL, cy, barR - barL, pair.first, segments = 10)
                }
                textPaint.textAlign = Paint.Align.RIGHT
                Fonts.applyMono(textPaint, Theme.dp(11f), Theme.dim)
                canvas.drawText(pair.second, r.right - pad, base, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
                ry += pitch
            }
        }
    }

    private fun drawNetworkWidget(canvas: Canvas, r: RectF, sz: WidgetSize) {
        val pad = Theme.dp(11f)
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "RADIO")
        val wifi = if (statusInfo.wifiConnected) "WIFI" else if (statusInfo.wifiEnabled) "WIFI --" else "WIFI OFF"
        val sim = statusInfo.simNetworkLabel.ifEmpty { if (statusInfo.hasSimSignal) "CELL" else "NO SIM" }
        val ringer = when (statusInfo.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "MUTE"
            AudioManager.RINGER_MODE_VIBRATE -> "VIB"
            else -> "RING"
        }
        val dnd = if (statusInfo.dndActive) "DND ON" else "DND OFF"

        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
            canvas.drawText("$wifi · $sim", r.left + pad, r.centerY() + Theme.dp(3f), textPaint)
            Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.dim)
            canvas.drawText("$ringer · $dnd", r.left + pad, r.bottom - Theme.dp(8f), textPaint)
        } else {
            val cols = arrayOf(wifi, sim, ringer, dnd)
            val colW = (r.width() - pad * 2f) / cols.size
            val rowY = r.bottom - Theme.dp(16f)
            for (i in cols.indices) {
                val cl = r.left + pad + i * colW
                if (i > 0) DrawKit.drawDottedVLine(canvas, cl, r.top + Theme.dp(30f), r.bottom - pad, Theme.dottedStep, Theme.dimPaint)
                Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(cols[i], cl + colW * 0.5f, rowY, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
        }
    }

    private fun drawFocusTimerWidget(canvas: Canvas, r: RectF, sz: WidgetSize, now: Long) {
        val pad = Theme.dp(11f)
        val endMs = prefs.focusTimerEndMs
        val running = endMs > now
        val remMs = if (running) (endMs - now).coerceAtLeast(0L) else prefs.focusTimerRemainingMs
        val totalSec = ((remMs + 999L) / 1000L).coerceAtLeast(0L)
        val mm = totalSec / 60L
        val ss = totalSec % 60L
        val timeText = String.format(Locale.US, "%02d:%02d", mm, ss)

        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), if (running) "FOCUS · RUN" else "FOCUS · PAUSE")
        if (sz == WidgetSize.COMPACT) {
            Fonts.applyMono(textPaint, Theme.dp(25f), Theme.fg)
            canvas.drawText(timeText, r.left + pad, r.centerY() + Theme.dp(8f), textPaint)
            Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.dim)
            canvas.drawText(if (running) "Tap pause · Hold reset" else "Tap start · Hold reset", r.left + pad, r.bottom - Theme.dp(8f), textPaint)
        } else {
            Fonts.applyMono(textPaint, Theme.dp(32f), Theme.fg)
            canvas.drawText(timeText, r.left + pad, r.bottom - Theme.dp(13f), textPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.applyMono(textPaint, Theme.dp(11f), Theme.dim)
            canvas.drawText(if (running) "Tap pause · Hold 25m" else "Tap start · Hold 25m", r.right - pad, r.bottom - Theme.dp(16f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
    }

    private fun drawNoteWidget(canvas: Canvas, r: RectF, sz: WidgetSize) {
        val pad = Theme.dp(11f)
        drawInvertedTag(canvas, r.left + pad, r.top + Theme.dp(9f), "NOTE")
        textPaint.textAlign = Paint.Align.RIGHT
        drawCaption(canvas, r.right - pad, r.top + Theme.dp(20f), "TAP TO EDIT")
        textPaint.textAlign = Paint.Align.LEFT

        val raw = prefs.widgetNoteText.trim()
        val body = if (raw.isEmpty()) "Tap to write a quick note..." else raw
        Fonts.applyMono(textPaint, Theme.dp(12f), if (raw.isEmpty()) Theme.dim else Theme.fg)
        val availW = (r.width() - pad * 2f).roundToInt().coerceAtLeast(10)
        val maxLines = if (sz == WidgetSize.LARGE) 5 else 2
        val textTop = r.top + Theme.dp(32f)
        DrawKit.drawDottedHLine(canvas, r.left + pad, r.right - pad, r.bottom - Theme.dp(10f), Theme.dottedStep, Theme.dimPaint)
        val layout = StaticLayout.Builder
            .obtain(body, 0, body.length, textPaint, availW)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(r.left + pad, textTop)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun readStorageSummary(): Pair<Float, String> = try {
        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.totalBytes.coerceAtLeast(1L)
        val used = (total - st.availableBytes).coerceIn(0L, total)
        val pct = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val usedGb = used / (1024f * 1024f * 1024f)
        val totGb = total / (1024f * 1024f * 1024f)
        pct to String.format(Locale.US, "%.0f/%.0fG", usedGb, totGb)
    } catch (_: Exception) {
        0f to "--"
    }

    private fun readRamSummary(): Pair<Float, String> = try {
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val total = mi.totalMem.coerceAtLeast(1L)
        val used = (total - mi.availMem).coerceIn(0L, total)
        val pct = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val usedGb = used / (1024f * 1024f * 1024f)
        val totGb = total / (1024f * 1024f * 1024f)
        pct to String.format(Locale.US, "%.1f/%.0fG", usedGb, totGb)
    } catch (_: Exception) {
        0f to "--"
    }

    private fun drawCaption(canvas: Canvas, x: Float, baselineY: Float, text: String) {
        Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.12f)
        Fonts.drawPixelText(canvas, text, x, baselineY, textPaint)
    }

    private fun measureTagWidth(text: String): Float {
        Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.ink, 0.1f)
        return textPaint.measureText(text) + Theme.dp(12f)
    }

    private fun drawInvertedTag(canvas: Canvas, x: Float, y: Float, text: String): Float {
        Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.ink, 0.1f)
        val padH = Theme.dp(6f)
        val h = Theme.dp(16f)
        val w = textPaint.measureText(text) + padH * 2f
        canvas.drawRect(x, y, x + w, y + h, Theme.fillPaint)
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, text, x + padH, y + h * 0.5f - (fm.ascent + fm.descent) * 0.5f, textPaint)
        return y + h
    }

    private fun drawSegmentedBar(canvas: Canvas, left: Float, cy: Float, width: Float, ratio: Float, segments: Int = 8) {
        val segCount = segments.coerceAtLeast(3)
        val gap = Theme.dp(2f)
        val segW = ((width - gap * (segCount - 1)) / segCount).coerceAtLeast(Theme.dp(2f))
        val h = Theme.dp(6.5f)
        val top = (cy - h * 0.5f).roundToInt().toFloat()
        val filled = (ratio.coerceIn(0f, 1f) * segCount).roundToInt()
        paint.style = Paint.Style.FILL
        for (i in 0 until segCount) {
            val sx = left + i * (segW + gap)
            paint.color = if (i < filled) Theme.fg else Theme.dim
            paint.alpha = if (i < filled) 255 else 55
            canvas.drawRect(sx, top, sx + segW, top + h, paint)
        }
        paint.alpha = 255
    }

    private fun drawMiniBatteryGlyph(canvas: Canvas, left: Float, cy: Float, pct: Int) {
        val w = Theme.dp(12f)
        val h = Theme.dp(7f)
        val top = cy - h * 0.5f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.dp(1.1f)
        paint.color = Theme.fg
        canvas.drawRect(left, top, left + w, top + h, paint)
        paint.style = Paint.Style.FILL
        canvas.drawRect(left + w, cy - h * 0.25f, left + w + Theme.dp(1.8f), cy + h * 0.25f, paint)
        if (pct > 0) {
            val fillW = ((w - Theme.dp(3f)) * (pct / 100f).coerceIn(0f, 1f)).coerceAtLeast(Theme.dp(1.5f))
            canvas.drawRect(left + Theme.dp(1.5f), top + Theme.dp(1.5f), left + Theme.dp(1.5f) + fillW, top + h - Theme.dp(1.5f), paint)
        }
    }

    private fun drawEarphonesGlyph(canvas: Canvas, cx: Float, cy: Float) {
        val r = Theme.dp(5f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.dp(1.3f)
        paint.color = Theme.fg
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 180f, 180f, false, paint)
        paint.style = Paint.Style.FILL
        canvas.drawRect(cx - r - Theme.dp(1f), cy, cx - r + Theme.dp(2f), cy + Theme.dp(5f), paint)
        canvas.drawRect(cx + r - Theme.dp(2f), cy, cx + r + Theme.dp(1f), cy + Theme.dp(5f), paint)
    }

    private fun drawSkyGlyph(canvas: Canvas, cx: Float, cy: Float, day: Boolean) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.dp(1.2f)
        paint.color = Theme.fg
        if (day) {
            val r = Theme.dp(3.5f)
            canvas.drawCircle(cx, cy, r, paint)
            for (k in 0 until 8) {
                val a = k * Math.PI / 4.0
                canvas.drawLine(
                    cx + (cos(a) * r * 1.4f).toFloat(),
                    cy + (sin(a) * r * 1.4f).toFloat(),
                    cx + (cos(a) * r * 2.0f).toFloat(),
                    cy + (sin(a) * r * 2.0f).toFloat(),
                    paint,
                )
            }
        } else {
            val r = Theme.dp(5f)
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -45f, 220f, false, paint)
        }
    }

    fun onWidgetTap(w: WidgetPlacement) {
        when (w.type) {
            "music" -> when {
                media.active -> openMedia()
                !host.isNotificationListenerEnabled() -> host.openNotificationListenerSettings()
                else -> try {
                    context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
                } catch (_: android.content.ActivityNotFoundException) {
                    android.widget.Toast.makeText(context, "Start playback in a music app", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            in faceTypes -> launchClockApp()
            "clock_digital", "clock_minimal", "clock_analog", "alarm", "clock_world" -> launchClockApp()
            "earphones", "battery" -> {
                if (!statusInfo.hasBluetoothPermission()) {
                    host.requestBluetoothPermission()
                } else {
                    try {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                    }
                }
            }
            "health" -> {
                if (!steps.hasAnyStepAccess() || !healthData.hasAllMainPermissions()) {
                    host.requestHealthPermissions()
                } else {
                    host.openHealthApp()
                }
            }
            "screen_time" -> host.openInsights()
            "weather", "weather_detailed" -> weather.refreshIfStale(force = true) { onRequestInvalidate() }
            "calendar", "month_grid" -> {
                try {
                    context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            }
            "storage" -> {
                try {
                    context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            }
            "network" -> {
                try {
                    context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            }
            "focus_timer" -> {
                val now = System.currentTimeMillis()
                val end = prefs.focusTimerEndMs
                if (end > now) {
                    prefs.focusTimerRemainingMs = (end - now).coerceAtLeast(0L)
                    prefs.focusTimerEndMs = 0L
                } else {
                    val rem = if (prefs.focusTimerRemainingMs <= 1000L) 25L * 60_000L else prefs.focusTimerRemainingMs
                    prefs.focusTimerRemainingMs = rem
                    prefs.focusTimerEndMs = now + rem
                }
                onRequestInvalidate()
            }
            "note" -> {
                host.showInputOverlay(
                    title = "Quick Note",
                    hint = "Type a short note...",
                    initial = prefs.widgetNoteText,
                    numericOnly = false,
                    allowEmpty = true,
                ) { next ->
                    prefs.widgetNoteText = next
                    onRequestInvalidate()
                }
            }
        }
    }

    fun onWidgetLongPress(w: WidgetPlacement): Boolean {
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        if (w.type == "health") actions.add("Open health app" to { host.openHealthApp() })
        if (w.type == "focus_timer") actions.add("Reset timer" to {
            prefs.focusTimerEndMs = 0L
            prefs.focusTimerRemainingMs = 25L * 60_000L
            onRequestInvalidate()
        })
        actions.add("Remove widget" to {
            prefs.widgetPlacements = prefs.widgetPlacements.filterNot { it.id == w.id }
            host.syncHomeStatusListeners()
            onRequestInvalidate()
        })
        actions.add("Cancel" to {})
        host.showActionOverlay(WidgetCatalog.find(w.type)?.title ?: "Widget", actions)
        return true
    }

    private fun launchClockApp() {
        try {
            context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    companion object {
        fun hasBatteryOrAlarm(widgets: List<WidgetPlacement>): Boolean =
            widgets.any { it.type == "battery" || it.type == "earphones" || it.type == "alarm" || it.type == "network" }
    }
}

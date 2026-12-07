package com.retro.launcher.ui.insights

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Process
import android.provider.Settings
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppEntry
import com.retro.launcher.data.BatteryHistoryMath
import com.retro.launcher.data.InsightPeriod
import com.retro.launcher.data.InsightsMath
import com.retro.launcher.data.InsightsSnapshot
import com.retro.launcher.data.UsageInsights
import com.retro.launcher.data.WeatherFormat
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Monochrome Canvas-drawn Digital, Battery, Data, System & Health Insights screen.
 * Mirrors the retro structure of GDRetro with zero third-party deps and zero idle overhead.
 */
class InsightsScreen(
    context: Context,
    private val host: LauncherHost,
    private val usageInsights: UsageInsights,
    private val prefs: Prefs,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val barPaint = Paint()
    private val trackPaint = Paint()
    private val triPath = Path()
    private val backRect = RectF()
    private val tabRects = Array(4) { RectF() }

    private class HitZone(val rect: RectF, val action: () -> Unit)
    private val hitZones = ArrayList<HitZone>()

    private var period: InsightPeriod = InsightPeriod.TODAY
    private var snapshot: InsightsSnapshot? = null
    private var loading = false

    private var topInset = 0
    private var bottomInset = 0
    private var scrollYPos = 0f
    private var totalContentH = 0f
    private var contentTopY = 0f

    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVel = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVel = ViewConfiguration.get(context).scaledMaximumFlingVelocity
    private var velocityTracker: VelocityTracker? = null
    private var dragging = false
    private var suppressTap = false
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f

    override fun onShow() {
        reloadData()
    }

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onThemeChanged() {
        invalidate()
    }

    override fun onTimeTick() {
        reloadData()
    }

    fun reloadData() {
        loading = true
        val targetPeriod = period
        invalidate()
        usageInsights.loadAsync(targetPeriod) { snap ->
            if (period == snap.period) {
                snapshot = snap
                loading = false
                invalidate()
            }
        }
    }

    private fun contentViewportHeight(): Float = (height - contentTopY).coerceAtLeast(1f)
    private fun maxScroll(): Float = max(0f, totalContentH - contentViewportHeight())

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollYPos = scroller.currY.toFloat().coerceIn(0f, maxScroll())
            postInvalidateOnAnimation()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)

        val margin = Theme.screenMarginH
        val contentW = w - margin * 2f

        // Fixed header + period selector tabs
        val headerEnd = DrawKit.drawHeader(canvas, w, topInset, "Insights", showBack = true, textPaint, barPaint, backRect)
        val tabTop = (headerEnd + Theme.dp(4f)).roundToInt().toFloat()
        val tabBot = tabTop + Theme.segHeight
        DrawKit.drawCrispBorder(canvas, margin, tabTop, w - margin, tabBot, Theme.borderPx, Theme.fgStrokePaint)

        val periods = InsightPeriod.entries
        val segW = contentW / periods.size
        for (i in periods.indices) {
            val l = margin + i * segW
            val r = l + segW
            tabRects[i].set(l, tabTop, r, tabBot)
            val selected = periods[i] == period
            if (selected) {
                canvas.drawRect(l, tabTop, r, tabBot, Theme.fillPaint)
                Fonts.applyPixel(textPaint, Theme.dp(10f), Theme.ink, 0.08f)
            } else {
                Fonts.applyPixel(textPaint, Theme.dp(10f), Theme.fg, 0.08f)
            }
            if (i > 0) {
                val divX = l.roundToInt().toFloat()
                canvas.drawRect(divX, tabTop, divX + Theme.borderPx, tabBot, Theme.fgPaint)
            }
            textPaint.textAlign = Paint.Align.CENTER
            val fm = textPaint.fontMetrics
            val base = (tabTop + tabBot) * 0.5f - (fm.ascent + fm.descent) * 0.5f
            Fonts.drawPixelText(canvas, periods[i].label, (l + r) * 0.5f, base, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        val sepY = (tabBot + Theme.dp(10f)).roundToInt().toFloat()
        contentTopY = sepY

        hitZones.clear()
        canvas.save()
        canvas.clipRect(0f, contentTopY, w, h)
        canvas.translate(0f, -scrollYPos)

        var y = contentTopY + Theme.dp(6f)
        val snap = snapshot

        if (snap == null) {
            Fonts.applyMono(textPaint, Theme.dp(13f), Theme.dim)
            canvas.drawText("Loading insights...", margin, y + Theme.dp(24f), textPaint)
            y += Theme.dp(60f)
        } else if (!snap.hasUsageAccess) {
            y = drawUsagePromptCard(canvas, margin, y, contentW)
            y += Theme.dp(16f)
            y = drawBatterySection(canvas, margin, y, contentW, snap)
            y += Theme.dp(16f)
            y = drawNetworkAndSystemSection(canvas, margin, y, contentW, snap)
            y += Theme.dp(16f)
            y = drawHealthSection(canvas, margin, y, contentW, snap)
        } else {
            // SECTION 1: PHONE TIME
            y = drawPillTag(canvas, margin, y, "PHONE TIME")
            y += Theme.dp(12f)

            y = drawMetricHeader(canvas, margin, y, contentW, "SCREEN TIME", InsightsMath.formatDurationMs(snap.screenTimeMs))
            y += Theme.dp(8f)

            val screenVals = snap.screenBars.map { it.toFloat() }
            y = drawBarChart(canvas, margin, y, contentW, screenVals, snap.screenAxisLabels)
            y += Theme.dp(8f)

            val suffix = when (snap.period) {
                InsightPeriod.TODAY -> "usual by now"
                InsightPeriod.WEEK -> "prior 7d"
                InsightPeriod.MONTH -> "prior 30d"
                InsightPeriod.YEAR -> "usual"
            }
            val (sSign, sMsg) = InsightsMath.formatDeltaDuration(snap.screenTimeMs, snap.usualScreenTimeMs, suffix)
            y = drawTrendLine(canvas, margin, y, sSign, sMsg)
            y += Theme.dp(14f)

            // Detail strip 1: PEAK | LONGEST / DAILY AVG | APP OPENS
            val col1Val = if (snap.peakDurationMs > 0L) "${snap.peakLabel} (${InsightsMath.formatDurationMs(snap.peakDurationMs)})" else "--"
            val (col2Lbl, col2Val) = if (snap.period == InsightPeriod.TODAY) {
                "LONGEST" to if (snap.longestSessionMs > 0L) InsightsMath.formatMinutesSeconds(snap.longestSessionMs) else "--"
            } else {
                "DAILY AVG" to InsightsMath.formatDurationMs(snap.dailyAvgMs)
            }
            val col3Val = if (snap.appLaunchCount >= 0) snap.appLaunchCount.toString() else "--"
            y = drawThreeCellStrip(
                canvas,
                margin,
                y,
                contentW,
                "PEAK", col1Val,
                col2Lbl, col2Val,
                "APP OPENS", col3Val,
            )
            y += Theme.dp(10f)

            // Detail strip 2: FIRST USE / ACTIVE DAYS | NIGHT USE / DAILY AVG | APPS USED
            val (r2c1Lbl, r2c1Val) = if (snap.period == InsightPeriod.TODAY) {
                val firstStr = if (snap.firstUseMs > 0L) timeShortFmt.format(Date(snap.firstUseMs)).lowercase(Locale.US) else "--"
                "FIRST USE" to firstStr
            } else {
                val unit = if (snap.period == InsightPeriod.YEAR) "MO" else "DAYS"
                "ACTIVE $unit" to if (snap.activeDaysCount > 0) snap.activeDaysCount.toString() else "--"
            }
            val (r2c2Lbl, r2c2Val) = if (snap.period == InsightPeriod.TODAY || snap.period == InsightPeriod.WEEK) {
                "NIGHT 10p-5a" to if (snap.nightUseMs > 0L) InsightsMath.formatDurationMs(snap.nightUseMs) else "0m"
            } else {
                val longestStr = if (snap.longestSessionMs > 0L) InsightsMath.formatMinutesSeconds(snap.longestSessionMs) else "--"
                "LONGEST TODAY" to longestStr
            }
            val r2c3Val = if (snap.distinctAppsCount > 0) snap.distinctAppsCount.toString() else "--"
            y = drawThreeCellStrip(
                canvas,
                margin,
                y,
                contentW,
                r2c1Lbl, r2c1Val,
                r2c2Lbl, r2c2Val,
                "APPS USED", r2c3Val,
            )
            y += Theme.dp(16f)

            // BY CATEGORY
            if (snap.categories.isNotEmpty()) {
                y = drawSubCaption(canvas, margin, y, "BY CATEGORY")
                y += Theme.dp(8f)
                val catMax = snap.categories.maxOf { it.durationMs }.coerceAtLeast(1L)
                val catRightCols = snap.categories.map { InsightsMath.formatDurationMs(it.durationMs) }
                val catRightW = measureRightColumnWidth(catRightCols, contentW)
                for (idx in snap.categories.indices) {
                    val cat = snap.categories[idx]
                    y = drawBreakdownBarRow(
                        canvas, margin, y, contentW,
                        label = "${cat.label} (${cat.pctShare}%)",
                        ratio = cat.durationMs.toFloat() / catMax,
                        rightText = catRightCols[idx],
                        fixedRightColW = catRightW,
                    )
                }
                y += Theme.dp(12f)
            }

            // WHERE IT WENT
            y = drawSubCaption(canvas, margin, y, "ESSENTIALS SPLIT")
            y += Theme.dp(8f)
            val splitTotal = (snap.essentialsMs + snap.nonEssentialMs).coerceAtLeast(1L)
            val splitMax = max(snap.essentialsMs, snap.nonEssentialMs).coerceAtLeast(1L)
            val essPct = ((snap.essentialsMs * 100f) / splitTotal).roundToInt()
            val nonEssPct = if (snap.essentialsMs + snap.nonEssentialMs > 0L) 100 - essPct else 0
            val essRightText = InsightsMath.formatDurationMs(snap.essentialsMs)
            val nonEssRightText = InsightsMath.formatDurationMs(snap.nonEssentialMs)
            val splitRightW = measureRightColumnWidth(listOf(essRightText, nonEssRightText), contentW)
            y = drawBreakdownBarRow(
                canvas, margin, y, contentW,
                label = "Essentials ($essPct%)",
                ratio = snap.essentialsMs.toFloat() / splitMax,
                rightText = essRightText,
                fixedRightColW = splitRightW,
            )
            y = drawBreakdownBarRow(
                canvas, margin, y, contentW,
                label = "Non-essential ($nonEssPct%)",
                ratio = snap.nonEssentialMs.toFloat() / splitMax,
                rightText = nonEssRightText,
                fixedRightColW = splitRightW,
            )
            y += Theme.dp(12f)

            // TOP APPS
            y = drawSubCaption(canvas, margin, y, "TOP APPS")
            y += Theme.dp(8f)
            if (snap.topApps.isEmpty()) {
                Fonts.applyMono(textPaint, Theme.dp(12f), Theme.dim)
                canvas.drawText("No foreground usage recorded", margin, y + Theme.dp(14f), textPaint)
                y += Theme.dp(24f)
            } else {
                val maxAppMs = snap.topApps.maxOf { it.durationMs }.coerceAtLeast(1L)
                val appRightTexts = snap.topApps.map { app ->
                    if (app.pctShare > 0) {
                        "${app.pctShare}% · ${InsightsMath.formatDurationMs(app.durationMs)}"
                    } else {
                        InsightsMath.formatDurationMs(app.durationMs)
                    }
                }
                val appRightW = measureRightColumnWidth(appRightTexts, contentW)
                for (idx in snap.topApps.indices) {
                    val app = snap.topApps[idx]
                    val rowTop = y
                    val launchStr = if (app.launches > 0) " · ${app.launches}x" else ""
                    val lbl = "${app.label}$launchStr"
                    y = drawBreakdownBarRow(
                        canvas, margin, y, contentW,
                        label = lbl,
                        ratio = app.durationMs.toFloat() / maxAppMs,
                        rightText = appRightTexts[idx],
                        fixedRightColW = appRightW,
                    )
                    val pkg = app.packageName
                    val appLabel = app.label
                    hitZones.add(HitZone(RectF(margin, rowTop, w - margin, y)) { openAppDetails(pkg, appLabel) })
                }
            }

            y += Theme.dp(18f)

            // SECTION 2: BATTERY & POWER
            y = drawBatterySection(canvas, margin, y, contentW, snap)
            y += Theme.dp(18f)

            // SECTION 3: DATA & SYSTEM
            y = drawNetworkAndSystemSection(canvas, margin, y, contentW, snap)
            y += Theme.dp(18f)

            // SECTION 4: PICKUPS & NOTIFICATIONS
            y = drawPillTag(canvas, margin, y, "PICKUPS & NOTIFS")
            y += Theme.dp(12f)

            val unlocksStr = if (snap.unlocks >= 0) snap.unlocks.toString() else "--"
            y = drawMetricHeader(canvas, margin, y, contentW, "UNLOCKS", unlocksStr)
            y += Theme.dp(8f)

            if (snap.unlockBars.isNotEmpty()) {
                y = drawBarChart(canvas, margin, y, contentW, snap.unlockBars.map { it.toFloat() }, snap.screenAxisLabels)
                y += Theme.dp(8f)
            }

            val uSuffix = when (snap.period) {
                InsightPeriod.TODAY -> "usual by now"
                InsightPeriod.WEEK -> "prior 7d"
                InsightPeriod.MONTH -> "prior 30d"
                InsightPeriod.YEAR -> "usual"
            }
            val (uSign, uMsg) = InsightsMath.formatDeltaCount(snap.unlocks, snap.usualUnlocks, uSuffix)
            y = drawTrendLine(canvas, margin, y, uSign, uMsg)
            y += Theme.dp(14f)

            val wakeStr = if (snap.wakeups >= 0) snap.wakeups.toString() else "--"
            val avgSessStr = if (snap.unlocks > 0 && snap.screenTimeMs > 0L) {
                InsightsMath.formatMinutesSeconds(snap.screenTimeMs / snap.unlocks)
            } else {
                "--"
            }
            val notifStr = when {
                !snap.hasNotificationAccess -> "Allow"
                snap.notificationsCount >= 0 -> snap.notificationsCount.toString()
                else -> "0"
            }
            val stripTop = y
            y = drawThreeCellStrip(
                canvas,
                margin,
                y,
                contentW,
                "WAKEUPS", wakeStr,
                "AVG SESSION", avgSessStr,
                "NOTIFS", notifStr,
            )
            if (!snap.hasNotificationAccess) {
                val thirdW = contentW / 3f
                hitZones.add(
                    HitZone(RectF(margin + thirdW * 2f, stripTop, w - margin, y)) {
                        host.openNotificationListenerSettings()
                    },
                )
            }

            if (snap.hasNotificationAccess && snap.notificationBars.isNotEmpty()) {
                y += Theme.dp(14f)
                y = drawSubCaption(canvas, margin, y, "NOTIFICATIONS")
                y += Theme.dp(6f)
                val notifLabels = if (snap.notificationBars.size == 24) snap.screenAxisLabels else emptyList()
                y = drawBarChart(canvas, margin, y, contentW, snap.notificationBars.map { it.toFloat() }, notifLabels)
            }

            if (snap.hasNotificationAccess && snap.topNotifApps.isNotEmpty()) {
                y += Theme.dp(14f)
                y = drawSubCaption(canvas, margin, y, "TOP NOTIFYING APPS (TODAY)")
                y += Theme.dp(8f)
                val maxNotifs = snap.topNotifApps.maxOf { it.count }.coerceAtLeast(1)
                val notifTexts = snap.topNotifApps.map { "${it.count}x" }
                val notifRightW = measureRightColumnWidth(notifTexts, contentW)
                for (idx in snap.topNotifApps.indices) {
                    val nApp = snap.topNotifApps[idx]
                    val rowTop = y
                    y = drawBreakdownBarRow(
                        canvas, margin, y, contentW,
                        label = nApp.label,
                        ratio = nApp.count.toFloat() / maxNotifs,
                        rightText = notifTexts[idx],
                        fixedRightColW = notifRightW,
                    )
                    val pkg = nApp.packageName
                    val lbl = nApp.label
                    hitZones.add(HitZone(RectF(margin, rowTop, w - margin, y)) { openAppDetails(pkg, lbl) })
                }
            }

            y += Theme.dp(18f)

            // SECTION 5: HEALTH SUMMARY
            y = drawHealthSection(canvas, margin, y, contentW, snap)
        }

        totalContentH = (y - contentTopY) + bottomInset + Theme.dp(28f)
        canvas.restore()

        if (loading && snapshot != null) {
            Fonts.applyPixel(textPaint, Theme.dp(8f), Theme.dim)
            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.drawPixelText(canvas, "...", w - margin, topInset + Theme.dp(24f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
    }

    private fun drawUsagePromptCard(canvas: Canvas, margin: Float, yStart: Float, contentW: Float): Float {
        val pad = Theme.cardPad
        val cardTop = yStart
        val btnH = Theme.dp(38f)
        val cardH = pad * 2f + Theme.dp(56f) + btnH
        DrawKit.drawCrispBorder(canvas, margin, cardTop, margin + contentW, cardTop + cardH, Theme.borderPx, Theme.fgStrokePaint)

        Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
        canvas.drawText("Usage Access needed", margin + pad, cardTop + pad + Theme.dp(14f), textPaint)

        Fonts.applyMono(textPaint, Theme.dp(11f), Theme.dim)
        canvas.drawText("Allow Usage Access to see Screen Time & Pickups.", margin + pad, cardTop + pad + Theme.dp(34f), textPaint)

        val btnTop = cardTop + cardH - pad - btnH
        val btnRect = RectF(margin + pad, btnTop, margin + contentW - pad, btnTop + btnH)
        canvas.drawRect(btnRect, Theme.fillPaint)
        Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.ink)
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, "GRANT USAGE ACCESS", btnRect.centerX(), btnRect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        hitZones.add(HitZone(btnRect) { host.openUsageAccessSettings() })
        return cardTop + cardH
    }

    private val timeShortFmt = SimpleDateFormat("h:mma", Locale.US)

    private fun openAppDetails(pkg: String, label: String) {
        host.openAppInfo(
            AppEntry(pkg, pkg, "", ComponentName(pkg, ""), Process.myUserHandle(), label, label),
        )
    }

    private fun promptRatedCap() {
        host.showInputOverlay(
            title = "Rated capacity (mAh)",
            hint = "e.g. 3880 (blank for auto)",
            initial = if (prefs.batteryRatedCapMah > 0) prefs.batteryRatedCapMah.toString() else "",
            numericOnly = true,
            allowEmpty = true,
        ) { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                prefs.batteryRatedCapMah = 0
            } else {
                val parsed = trimmed.toIntOrNull()
                if (parsed != null && parsed in 1000..20_000) {
                    prefs.batteryRatedCapMah = parsed
                }
            }
            reloadData()
        }
    }

    private fun promptStartDate() {
        host.showInputOverlay(
            title = "First turned on date",
            hint = "YYYY-MM-DD (e.g. 2024-06-15)",
            initial = prefs.batteryStartDate,
            numericOnly = false,
            allowEmpty = true,
        ) { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                prefs.batteryStartDate = ""
            } else {
                BatteryHistoryMath.normalizeDateInput(trimmed)?.let { norm ->
                    prefs.batteryStartDate = norm
                }
            }
            reloadData()
        }
    }

    private fun openSystemBatteryUsage() {
        try {
            context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    private fun drawBatterySection(
        canvas: Canvas,
        margin: Float,
        yStart: Float,
        contentW: Float,
        snap: InsightsSnapshot,
    ): Float {
        var y = drawPillTag(canvas, margin, yStart, "BATTERY & POWER")
        y += Theme.dp(12f)

        val bat = snap.batteryInfo
        val sum = snap.batterySummary
        val pctVal = if (bat != null) "${bat.levelPct}%" else "--"
        val statusSub = if (bat != null) "BATTERY · ${bat.pluggedLabel}" else "BATTERY"
        y = drawMetricHeader(canvas, margin, y, contentW, statusSub, pctVal)
        y += Theme.dp(4f)

        if (bat != null) {
            y = drawProgressBar(canvas, margin, y, contentW, bat.levelPct / 100f)
            y += Theme.dp(12f)
        }

        if (sum != null) {
            if (snap.period == InsightPeriod.TODAY) {
                val wkStr = if (sum.weekAvgPct >= 0) "${sum.weekAvgPct}% (${sum.weekTrackedDays}d)" else "--"
                val chgStr = "+${sum.todayChargedPct}%"
                y = drawThreeCellStrip(
                    canvas,
                    margin,
                    y,
                    contentW,
                    "USED TODAY", "${sum.todayDrainedPct}%",
                    "7D AVG / DAY", wkStr,
                    "CHARGED TODAY", chgStr,
                )
                y += Theme.dp(8f)

                if (sum.todayDrainedPct > 0) {
                    val mahPart = if (sum.estDrainedTodayMah > 0) " (~${sum.estDrainedTodayMah} mAh)" else ""
                    val splitLine = "Full day$mahPart · Scr ${sum.todayScreenDrainPct}% · Stby ${sum.todayStandbyDrainPct}%"
                    if (sum.weekAvgPct > 0 && sum.weekTrackedDays > 0) {
                        val (sign, deltaMsg) = InsightsMath.formatDeltaCount(sum.todayDrainedPct, sum.weekAvgPct, "7d avg")
                        y = drawTrendLine(canvas, margin, y, sign, "$splitLine · $deltaMsg")
                    } else {
                        y = drawTrendLine(canvas, margin, y, 0, splitLine)
                    }
                    y += Theme.dp(6f)
                } else {
                    y = drawTrendLine(canvas, margin, y, 0, "Logs full-day discharge across all charges (${sum.weekTrackedDays}d log)")
                    y += Theme.dp(6f)
                }
            } else {
                val avgStr = if (sum.periodDailyAvgPct >= 0) "${sum.periodDailyAvgPct}% (${sum.periodTrackedDays}d)" else "--"
                val peakStr = if (sum.peakDrainPct > 0) "${sum.peakDrainLabel} (${sum.peakDrainPct}%)" else "--"
                y = drawThreeCellStrip(
                    canvas,
                    margin,
                    y,
                    contentW,
                    "TOTAL USED", "${sum.periodDrainedPct}%",
                    "DAILY AVG", avgStr,
                    "PEAK DRAIN", peakStr,
                )
                y += Theme.dp(8f)
                y = drawTrendLine(canvas, margin, y, 0, "Full-day totals across charges · +${sum.periodChargedPct}% charged")
                y += Theme.dp(6f)
            }

            if (sum.drainBars.any { it > 0 }) {
                y = drawSubCaption(canvas, margin, y, if (snap.period == InsightPeriod.MONTH) "DAILY BATTERY DRAIN (% · 30D)" else "DAILY BATTERY DRAIN (% · 7D)")
                y += Theme.dp(6f)
                y = drawBarChart(canvas, margin, y, contentW, sum.drainBars.map { it.toFloat() }, sum.drainAxisLabels)
                y += Theme.dp(10f)
            }
        }

        if (bat != null) {
            val tempStr = if (!bat.tempC.isNaN()) WeatherFormat.formatShortTemp(bat.tempC, prefs.tempUnit) else "--"
            val powerStr = InsightsMath.formatPowerWatts(bat.currentMa, bat.voltageMv, bat.charging, bat.fullCharged).let { wStr ->
                if (wStr != "--") wStr else if (bat.currentMa != Int.MIN_VALUE) "${bat.currentMa} mA" else "--"
            }
            val (col3Lbl, col3Val) = when {
                bat.charging && bat.chargeTimeRemainingMs > 0L ->
                    "TO FULL" to "~${InsightsMath.formatDurationMs(bat.chargeTimeRemainingMs)}"
                sum != null && sum.estHoursLeft > 0f ->
                    "EST LEFT" to "~${InsightsMath.formatDuration((sum.estHoursLeft * 60f).roundToInt().toLong())}"
                bat.chargeCounterMah > 0 ->
                    "CHARGE NOW" to "${bat.chargeCounterMah} mAh"
                else ->
                    "CHARGE NOW" to "--"
            }
            y = drawThreeCellStrip(
                canvas,
                margin,
                y,
                contentW,
                "PHONE TEMP", tempStr,
                if (bat.charging) "CHARGE RATE" else "POWER DRAW", powerStr,
                col3Lbl, col3Val,
            )
            y += Theme.dp(10f)

            val usableCap = sum?.estUsableCapacityMah ?: -1
            val usableStr = when {
                usableCap > 0 -> "~$usableCap mAh"
                bat.chargeCounterMah > 0 -> "${bat.chargeCounterMah} mAh"
                else -> "--"
            }
            val ratedStr = if (bat.designCapacityMah > 0) "${bat.designCapacityMah} mAh" else "Set cap"
            val healthPct = sum?.healthPct ?: -1
            val healthStr = if (healthPct > 0) "$healthPct%" else bat.healthLabel

            val strip2Top = y
            y = drawThreeCellStrip(
                canvas,
                margin,
                y,
                contentW,
                "RATED CAP", ratedStr,
                "USABLE FULL", usableStr,
                "HEALTH", healthStr,
            )
            val thirdW = contentW / 3f
            hitZones.add(HitZone(RectF(margin, strip2Top, margin + thirdW, y)) { promptRatedCap() })
            y += Theme.dp(10f)

            val voltStr = if (bat.voltageMv > 0) String.format(Locale.US, "%.2f V", bat.voltageMv / 1000f) else "--"
            val ageStr = if (sum != null && sum.batteryAgeLabel != "--") sum.batteryAgeLabel else "Set date"
            val (c3Lbl, c3Val) = if (bat.energyWh > 0f) {
                "ENERGY NOW" to String.format(Locale.US, "%.1f Wh", bat.energyWh)
            } else {
                val cond = if (bat.powerSave) "${bat.healthLabel} · SAV" else bat.healthLabel
                "CONDITION" to cond
            }
            val strip3Top = y
            y = drawThreeCellStrip(
                canvas,
                margin,
                y,
                contentW,
                "BATTERY AGE", ageStr,
                "VOLTAGE", voltStr,
                c3Lbl, c3Val,
            )
            hitZones.add(HitZone(RectF(margin, strip3Top, margin + thirdW, y)) { promptStartDate() })

            val noteParts = ArrayList<String>(3)
            if (sum != null && sum.batteryStartDate.isNotEmpty() && sum.batteryAgeDays >= 0) {
                noteParts.add("Since ${sum.batteryStartDate} (${sum.batteryAgeDays}d)")
            }
            if (healthPct > 0 && usableCap > 0 && bat.designCapacityMah > 0) {
                noteParts.add("Usable $usableCap/${bat.designCapacityMah} mAh")
            }
            if (bat.healthLabel != "--") {
                noteParts.add(if (bat.powerSave) "${bat.healthLabel} · Saver" else bat.healthLabel)
            }
            if (noteParts.isNotEmpty()) {
                y += Theme.dp(8f)
                y = drawTrendLine(canvas, margin, y, 0, noteParts.joinToString(" · "))
            }
        }

        if (sum != null && sum.subsystems.isNotEmpty()) {
            y += Theme.dp(14f)
            y = drawSubCaption(canvas, margin, y, "WHAT CONSUMED BATTERY")
            y += Theme.dp(8f)
            val maxSub = sum.subsystems.maxOf { it.pctShare }.coerceAtLeast(1)
            val subRightTexts = sum.subsystems.map { "${it.pctShare}%" }
            val subRightW = measureRightColumnWidth(subRightTexts, contentW)
            for (idx in sum.subsystems.indices) {
                val s = sum.subsystems[idx]
                y = drawBreakdownBarRow(
                    canvas, margin, y, contentW,
                    label = s.label,
                    ratio = s.pctShare.toFloat() / maxSub,
                    rightText = subRightTexts[idx],
                    fixedRightColW = subRightW,
                )
                if (s.detailText.isNotEmpty()) {
                    Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
                    val ellDet = TextUtils.ellipsize(s.detailText, textPaint, contentW - Theme.dp(8f), TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ellDet, margin + Theme.dp(4f), y + Theme.dp(6f), textPaint)
                    y += Theme.dp(14f)
                }
            }
        }

        if (snap.appBattery.isNotEmpty()) {
            y += Theme.dp(14f)
            y = drawSubCaption(canvas, margin, y, "APP BATTERY CONSUMERS (EST.)")
            y += Theme.dp(8f)
            val maxShare = snap.appBattery.maxOf { it.pctShare }.coerceAtLeast(1)
            val rightTexts = snap.appBattery.map { b ->
                if (b.estMah > 0) "${b.pctShare}% · ${b.estMah}mAh" else "${b.pctShare}%"
            }
            val batRightW = measureRightColumnWidth(rightTexts, contentW)
            for (idx in snap.appBattery.indices) {
                val b = snap.appBattery[idx]
                val rowTop = y
                y = drawBreakdownBarRow(
                    canvas, margin, y, contentW,
                    label = b.label,
                    ratio = b.pctShare.toFloat() / maxShare,
                    rightText = rightTexts[idx],
                    fixedRightColW = batRightW,
                )
                val drivers = ArrayList<String>(4)
                if (b.fgMs >= 60_000L) {
                    drivers.add("Screen ${InsightsMath.formatDurationMs(b.fgMs)}")
                } else if (b.fgMs > 0L) {
                    drivers.add("Screen ${InsightsMath.formatMinutesSeconds(b.fgMs)}")
                }
                if (b.bgServiceMs >= 60_000L) {
                    drivers.add("BG ${InsightsMath.formatDurationMs(b.bgServiceMs)}")
                }
                if (b.netBytes >= 1024L * 1024L) {
                    drivers.add("${InsightsMath.formatBytes(b.netBytes)} net")
                }
                drivers.add(b.category)
                val driverLine = drivers.joinToString(" · ")
                Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
                val ellDriver = TextUtils.ellipsize(driverLine, textPaint, contentW - Theme.dp(8f), TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellDriver, margin + Theme.dp(4f), y + Theme.dp(6f), textPaint)
                y += Theme.dp(15f)

                val pkg = b.packageName
                val appLabel = b.label
                hitZones.add(HitZone(RectF(margin, rowTop, margin + contentW, y)) { openAppDetails(pkg, appLabel) })
            }
            y += Theme.dp(4f)
            Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
            canvas.drawText("Scored by screen, category load, BG service, mobile/Wi-Fi & opens", margin, y + Theme.dp(10f), textPaint)
            y += Theme.dp(16f)
        } else {
            y += Theme.dp(12f)
        }

        val btnH = Theme.dp(34f)
        val btnRect = RectF(margin, y, margin + contentW, y + btnH)
        DrawKit.drawCrispBorder(canvas, btnRect.left, btnRect.top, btnRect.right, btnRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
        Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.fg, 0.1f)
        textPaint.textAlign = Paint.Align.CENTER
        val bFm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, "OPEN SYSTEM BATTERY USAGE", btnRect.centerX(), btnRect.centerY() - (bFm.ascent + bFm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        hitZones.add(HitZone(btnRect) { openSystemBatteryUsage() })
        return btnRect.bottom
    }

    private fun drawNetworkAndSystemSection(
        canvas: Canvas,
        margin: Float,
        yStart: Float,
        contentW: Float,
        snap: InsightsSnapshot,
    ): Float {
        var y = drawPillTag(canvas, margin, yStart, "DATA & SYSTEM")
        y += Theme.dp(12f)

        if (snap.hasNetworkData) {
            val totBytes = snap.totalWifiBytes + snap.totalMobileBytes
            y = drawMetricHeader(canvas, margin, y, contentW, "NETWORK DATA", InsightsMath.formatBytes(totBytes))
            y += Theme.dp(8f)

            val maxNet = max(snap.totalWifiBytes, snap.totalMobileBytes).coerceAtLeast(1L)
            val denom = totBytes.coerceAtLeast(1L)
            val wifiPct = ((snap.totalWifiBytes * 100f) / denom).roundToInt()
            val mobPct = if (totBytes > 0L) 100 - wifiPct else 0
            val wifiText = InsightsMath.formatBytes(snap.totalWifiBytes)
            val mobText = InsightsMath.formatBytes(snap.totalMobileBytes)
            val netRightW = measureRightColumnWidth(listOf(wifiText, mobText), contentW)
            y = drawBreakdownBarRow(
                canvas, margin, y, contentW,
                label = "Wi-Fi ($wifiPct%)",
                ratio = snap.totalWifiBytes.toFloat() / maxNet,
                rightText = wifiText,
                fixedRightColW = netRightW,
            )
            y = drawBreakdownBarRow(
                canvas, margin, y, contentW,
                label = "Mobile ($mobPct%)",
                ratio = snap.totalMobileBytes.toFloat() / maxNet,
                rightText = mobText,
                fixedRightColW = netRightW,
            )

            if (snap.topDataApps.isNotEmpty()) {
                y += Theme.dp(12f)
                y = drawSubCaption(canvas, margin, y, "TOP DATA APPS")
                y += Theme.dp(8f)
                val maxAppBytes = snap.topDataApps.maxOf { it.totalBytes }.coerceAtLeast(1L)
                val dataTexts = snap.topDataApps.map { InsightsMath.formatBytes(it.totalBytes) }
                val dataRightW = measureRightColumnWidth(dataTexts, contentW)
                for (idx in snap.topDataApps.indices) {
                    val d = snap.topDataApps[idx]
                    val rowTop = y
                    y = drawBreakdownBarRow(
                        canvas, margin, y, contentW,
                        label = d.label,
                        ratio = d.totalBytes.toFloat() / maxAppBytes,
                        rightText = dataTexts[idx],
                        fixedRightColW = dataRightW,
                    )
                    val pkg = d.packageName
                    val lbl = d.label
                    hitZones.add(HitZone(RectF(margin, rowTop, margin + contentW, y)) { openAppDetails(pkg, lbl) })
                }
            }
            y += Theme.dp(12f)
        }

        val sys = snap.systemHealth
        if (sys != null) {
            y = drawSubCaption(canvas, margin, y, "MEMORY & STORAGE")
            y += Theme.dp(8f)
            val ramStr = if (sys.ramTotalBytes > 0L) {
                "${InsightsMath.formatBytes(sys.ramFreeBytes)} / ${InsightsMath.formatBytes(sys.ramTotalBytes)}"
            } else "--"
            val storFree = InsightsMath.formatBytes(sys.storageFreeBytes)
            val storTotal = InsightsMath.formatBytes(sys.storageTotalBytes)
            val usedRamPct = if (sys.ramTotalBytes > 0L) {
                (((sys.ramTotalBytes - sys.ramFreeBytes) * 100f) / sys.ramTotalBytes).roundToInt()
            } else 0
            y = drawThreeCellStrip(
                canvas,
                margin,
                y,
                contentW,
                "RAM USED", "$usedRamPct%",
                "RAM FREE", InsightsMath.formatBytes(sys.ramFreeBytes),
                "STORAGE FREE", storFree,
            )
            y += Theme.dp(6f)
            Fonts.applyMono(textPaint, Theme.dp(10f), Theme.dim)
            canvas.drawText("RAM free: $ramStr  ·  Storage total: $storTotal", margin, y + Theme.dp(10f), textPaint)
            y += Theme.dp(14f)
        }
        return y
    }

    private fun drawProgressBar(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        ratio: Float,
    ): Float {
        val barH = Theme.dp(7f)
        trackPaint.style = Paint.Style.FILL
        trackPaint.color = Theme.dim
        trackPaint.alpha = 55
        canvas.drawRect(x, y, x + width, y + barH, trackPaint)
        trackPaint.alpha = 255
        val clamped = ratio.coerceIn(0f, 1f)
        if (clamped > 0f) {
            val fillW = (width * clamped).coerceAtLeast(Theme.dp(3f))
            canvas.drawRect(x, y, x + fillW, y + barH, Theme.fgPaint)
        }
        return y + barH
    }

    private fun drawHealthSection(
        canvas: Canvas,
        margin: Float,
        yStart: Float,
        contentW: Float,
        snap: InsightsSnapshot,
    ): Float {
        var y = drawPillTag(canvas, margin, yStart, "HEALTH & WELLNESS")
        y += Theme.dp(10f)
        val boxTop = y
        y = drawThreeCellStrip(
            canvas,
            margin,
            y,
            contentW,
            "STEPS", snap.stepsFormatted,
            "CALORIES", snap.caloriesFormatted,
            "SLEEP", snap.sleepFormatted,
        )
        hitZones.add(
            HitZone(RectF(margin, boxTop, margin + contentW, y)) {
                if (!snap.hasHealthAccess) {
                    host.requestHealthPermissions()
                } else {
                    host.openHealthApp()
                }
            },
        )
        if (snap.stepsCount >= 0L) {
            y += Theme.dp(10f)
            y = drawBreakdownBarRow(
                canvas, margin, y, contentW,
                label = "Daily goal 10,000 (${snap.stepsGoalPct}%)",
                ratio = snap.stepsGoalPct / 100f,
                rightText = snap.stepsFormatted,
            )
        }
        y += Theme.dp(8f)
        Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.dim)
        val hint = if (snap.hasHealthAccess) "Tap above to open Health app" else "Tap above to connect Health Connect"
        val hBase = y + Theme.dp(12f)
        canvas.drawText(hint, margin, hBase, textPaint)
        return hBase + Theme.dp(6f)
    }

    private fun drawPillTag(canvas: Canvas, x: Float, y: Float, text: String): Float {
        Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.ink, 0.12f)
        val padH = Theme.dp(8f)
        val tagH = Theme.dp(19f)
        val tagW = textPaint.measureText(text) + padH * 2f
        canvas.drawRect(x, y, x + tagW, y + tagH, Theme.fillPaint)
        val fm = textPaint.fontMetrics
        val base = y + tagH * 0.5f - (fm.ascent + fm.descent) * 0.5f
        Fonts.drawPixelText(canvas, text, x + padH, base, textPaint)
        return y + tagH
    }

    private fun drawSubCaption(canvas: Canvas, x: Float, y: Float, text: String): Float {
        Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.14f)
        val base = y + Theme.dp(10f)
        Fonts.drawPixelText(canvas, text, x, base, textPaint)
        return base + Theme.dp(4f)
    }

    private fun drawMetricHeader(
        canvas: Canvas,
        x: Float,
        y: Float,
        contentW: Float,
        caption: String,
        valueText: String,
    ): Float {
        Fonts.applyMono(textPaint, Theme.dp(23f), Theme.fg)
        val vFm = textPaint.fontMetrics
        val vBase = y + Theme.dp(22f)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(valueText, x + contentW, vBase, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.dim, 0.14f)
        Fonts.drawPixelText(canvas, caption, x, vBase - Theme.dp(2f), textPaint)
        return y + (vFm.descent - vFm.ascent) + Theme.dp(4f)
    }

    private fun drawBarChart(
        canvas: Canvas,
        x: Float,
        y: Float,
        contentW: Float,
        values: List<Float>,
        axisLabels: List<Pair<Int, String>>,
    ): Float {
        val chartH = Theme.dp(72f)
        val baseY = (y + chartH).roundToInt().toFloat()
        val n = values.size.coerceAtLeast(1)
        val maxVal = values.maxOrNull()?.coerceAtLeast(1f) ?: 1f

        val slotW = contentW / n
        val gap = max(Theme.dp(1.5f), slotW * 0.22f)
        val barW = (slotW - gap).coerceAtLeast(Theme.dp(2f))

        barPaint.style = Paint.Style.FILL
        trackPaint.style = Paint.Style.FILL
        trackPaint.color = Theme.dim

        for (i in 0 until n) {
            val v = values[i]
            val bx = x + i * slotW + (slotW - barW) * 0.5f
            if (v > 0f) {
                val bh = ((v / maxVal) * (chartH - Theme.dp(6f))).coerceAtLeast(Theme.dp(3f))
                barPaint.color = Theme.fg
                canvas.drawRect(bx, baseY - bh, bx + barW, baseY, barPaint)
            } else {
                val tickH = Theme.dp(2f)
                canvas.drawRect(bx, baseY - tickH, bx + barW, baseY, trackPaint)
            }
        }

        // Axis rule
        canvas.drawRect(x, baseY, x + contentW, baseY + Theme.borderPx * 0.85f, Theme.fgPaint)

        // Axis labels
        var labelBottom = baseY + Theme.dp(4f)
        if (axisLabels.isNotEmpty()) {
            Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.dim)
            val lBase = baseY + Theme.dp(14f)
            for ((idx, label) in axisLabels) {
                val safeIdx = idx.coerceIn(0, n - 1)
                val cx = x + (safeIdx + 0.5f) * slotW
                textPaint.textAlign = when {
                    safeIdx == 0 -> Paint.Align.LEFT
                    safeIdx == n - 1 -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                val lx = when {
                    safeIdx == 0 -> x
                    safeIdx == n - 1 -> x + contentW
                    else -> cx
                }
                canvas.drawText(label, lx, lBase, textPaint)
            }
            textPaint.textAlign = Paint.Align.LEFT
            labelBottom = lBase + Theme.dp(4f)
        }
        return labelBottom
    }

    private fun drawTrendLine(
        canvas: Canvas,
        x: Float,
        y: Float,
        sign: Int,
        text: String,
    ): Float {
        val base = y + Theme.dp(12f)
        val cy = base - Theme.dp(4f)
        val r = Theme.dp(3.5f)
        barPaint.style = Paint.Style.FILL
        barPaint.color = if (sign == 0) Theme.dim else Theme.fg
        if (sign != 0) {
            triPath.reset()
            if (sign > 0) {
                triPath.moveTo(x + r, cy - r)
                triPath.lineTo(x + r * 2f, cy + r)
                triPath.lineTo(x, cy + r)
            } else {
                triPath.moveTo(x + r, cy + r)
                triPath.lineTo(x + r * 2f, cy - r)
                triPath.lineTo(x, cy - r)
            }
            triPath.close()
            canvas.drawPath(triPath, barPaint)
        } else {
            canvas.drawRect(x, cy - Theme.dp(1f), x + r * 1.8f, cy + Theme.dp(1f), barPaint)
        }
        Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.dim)
        canvas.drawText(text, x + Theme.dp(14f), base, textPaint)
        return base + Theme.dp(4f)
    }

    private fun drawThreeCellStrip(
        canvas: Canvas,
        margin: Float,
        y: Float,
        contentW: Float,
        c1Label: String,
        c1Value: String,
        c2Label: String,
        c2Value: String,
        c3Label: String,
        c3Value: String,
    ): Float {
        val boxH = Theme.dp(48f)
        val boxBot = y + boxH
        DrawKit.drawCrispBorder(canvas, margin, y, margin + contentW, boxBot, Theme.borderPx, Theme.fgStrokePaint)

        val colW = contentW / 3f
        val labels = arrayOf(c1Label, c2Label, c3Label)
        val values = arrayOf(c1Value, c2Value, c3Value)
        for (i in 0 until 3) {
            val cl = margin + i * colW
            val cx = cl + colW * 0.5f
            if (i > 0) {
                DrawKit.drawDottedVLine(canvas, cl, y + Theme.dp(4f), boxBot - Theme.dp(4f), Theme.dottedStep, Theme.fgPaint)
            }
            Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.12f)
            textPaint.textAlign = Paint.Align.CENTER
            Fonts.drawPixelText(canvas, labels[i], cx, y + Theme.dp(16f), textPaint)

            Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.fg)
            val ell = TextUtils.ellipsize(values[i], textPaint, colW - Theme.dp(10f), TextUtils.TruncateAt.END).toString()
            canvas.drawText(ell, cx, y + Theme.dp(36f), textPaint)
        }
        textPaint.textAlign = Paint.Align.LEFT
        return boxBot
    }

    private fun measureRightColumnWidth(texts: List<String>, contentW: Float): Float {
        if (texts.isEmpty()) return Theme.dp(56f)
        Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.dim)
        var maxW = 0f
        for (t in texts) {
            val tw = textPaint.measureText(t)
            if (tw > maxW) maxW = tw
        }
        return max(Theme.dp(56f), maxW + Theme.dp(4f)).coerceAtMost(contentW * 0.42f)
    }

    private fun drawBreakdownBarRow(
        canvas: Canvas,
        margin: Float,
        y: Float,
        contentW: Float,
        label: String,
        ratio: Float,
        rightText: String,
        fixedRightColW: Float = 0f,
    ): Float {
        val rowH = Theme.dp(26f)
        val cy = y + rowH * 0.5f
        Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.dim)
        val measuredRight = textPaint.measureText(rightText)
        val rightColW = if (fixedRightColW > 0f) {
            fixedRightColW
        } else {
            max(Theme.dp(56f), measuredRight + Theme.dp(4f)).coerceAtMost(contentW * 0.42f)
        }
        val minBarAndGaps = Theme.dp(48f)
        val labelColW = min(contentW * 0.38f, (contentW - rightColW - minBarAndGaps).coerceAtLeast(Theme.dp(60f)))
        val barLeft = margin + labelColW + Theme.dp(8f)
        val barRight = margin + contentW - rightColW - Theme.dp(8f)
        val barMaxW = (barRight - barLeft).coerceAtLeast(Theme.dp(20f))

        Fonts.applyMono(textPaint, Theme.dp(12f), Theme.fg)
        val fm = textPaint.fontMetrics
        val base = cy - (fm.ascent + fm.descent) * 0.5f
        val ellLabel = TextUtils.ellipsize(label, textPaint, labelColW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellLabel, margin, base, textPaint)

        // Bar track + proportional fill
        val barH = Theme.dp(6.5f)
        val barTop = (cy - barH * 0.5f).roundToInt().toFloat()
        val barBot = barTop + barH
        trackPaint.style = Paint.Style.FILL
        trackPaint.color = Theme.dim
        trackPaint.alpha = 55
        canvas.drawRect(barLeft, barTop, barLeft + barMaxW, barBot, trackPaint)
        trackPaint.alpha = 255

        val clamped = ratio.coerceIn(0f, 1f)
        if (clamped > 0f) {
            val fillW = (barMaxW * clamped).coerceAtLeast(Theme.dp(3f))
            canvas.drawRect(barLeft, barTop, barLeft + fillW, barBot, Theme.fgPaint)
        }

        Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.dim)
        val ellRight = TextUtils.ellipsize(rightText, textPaint, rightColW, TextUtils.TruncateAt.END).toString()
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(ellRight, margin + contentW, base, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        return y + rowH
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val wasFlinging = !scroller.isFinished
                scroller.abortAnimation()
                downX = x
                downY = y
                lastY = y
                dragging = false
                suppressTap = wasFlinging
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                if (!suppressTap && (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop)) {
                    suppressTap = true
                }
                if (!dragging && abs(y - downY) > touchSlop) {
                    dragging = true
                }
                if (dragging) {
                    val dy = lastY - y
                    scrollYPos = (scrollYPos + dy).coerceIn(0f, maxScroll())
                    lastY = y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                dragging = false
                suppressTap = false
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    velocityTracker?.let { vt ->
                        vt.computeCurrentVelocity(1000, maxFlingVel.toFloat())
                        val vy = -vt.yVelocity.toInt()
                        if (abs(vy) > minFlingVel) {
                            scroller.fling(0, scrollYPos.roundToInt(), 0, vy, 0, 0, 0, maxScroll().roundToInt())
                            postInvalidateOnAnimation()
                        }
                    }
                    velocityTracker?.recycle()
                    velocityTracker = null
                    dragging = false
                    suppressTap = false
                    return true
                }
                velocityTracker?.recycle()
                velocityTracker = null
                val canTap = !suppressTap
                suppressTap = false
                if (canTap && abs(x - downX) <= touchSlop && abs(y - downY) <= touchSlop) {
                    if (backRect.contains(x, y)) {
                        host.pop()
                        return true
                    }
                    val periods = InsightPeriod.entries
                    for (i in tabRects.indices) {
                        if (tabRects[i].contains(x, y)) {
                            if (period != periods[i]) {
                                period = periods[i]
                                scroller.abortAnimation()
                                scrollYPos = 0f
                                reloadData()
                            }
                            return true
                        }
                    }
                    if (y >= contentTopY) {
                        val contentY = y + scrollYPos
                        for (i in hitZones.indices.reversed()) {
                            if (hitZones[i].rect.contains(x, contentY)) {
                                hitZones[i].action()
                                return true
                            }
                        }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

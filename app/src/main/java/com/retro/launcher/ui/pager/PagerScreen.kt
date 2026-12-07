package com.retro.launcher.ui.pager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * LCD-style Pager shown instead of Home when Pager is ON and Do Not Disturb is active.
 * Static at rest: redraws clock only on ACTION_TIME_TICK and pages on listener callback while visible.
 */
class PagerScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
) : View(context), Screen {

    override val view: View get() = this

    private val paint = Paint()
    private val textPaint = TextPaint()

    private var topInset = 0
    private var bottomInset = 0
    private var batteryPct = 100
    private var dateStr = ""
    private var timeStr = ""
    private var pages: List<PagerPage> = emptyList()
    private var pageIndex = 0

    private val prevRect = RectF()
    private val callRect = RectF()
    private val nextRect = RectF()
    private val leaveRect = RectF()
    private val lcdRect = RectF()

    private var batteryRegistered = false
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val pct = extractBatteryPct(intent)
            if (pct != batteryPct) {
                batteryPct = pct
                invalidate()
            }
        }
    }

    // Hold-to-leave state (timers run ONLY while user's finger holds HOLD TO LEAVE)
    private var holdingLeave = false
    private var countdownLeft = 0
    private val shortLeaveRunnable = Runnable {
        if (holdingLeave) {
            completeLeave()
        }
    }
    private val countdownTickRunnable = object : Runnable {
        override fun run() {
            if (!holdingLeave) return
            countdownLeft--
            if (countdownLeft <= 0) {
                completeLeave()
            } else {
                invalidate()
                postDelayed(this, 1000L)
            }
        }
    }

    override fun onShow() {
        registerBattery()
        PagerListener.activeCallback = {
            refreshPages()
        }
        refreshClockAndDate()
        refreshPages()
    }

    override fun onHide() {
        cancelLeaveHold()
        PagerListener.activeCallback = null
        unregisterBattery()
    }

    override fun onBack(): Boolean = true // Cannot exit Pager with Back

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onTimeTick() {
        refreshClockAndDate()
        invalidate()
    }

    override fun onThemeChanged() {
        invalidate()
    }

    fun refreshPages() {
        pages = PagerListener.readAllowedPages(context, prefs)
        if (pageIndex >= pages.size) pageIndex = 0
        invalidate()
    }

    private fun refreshClockAndDate() {
        val now = Date()
        dateStr = SimpleDateFormat("EEE d MMM", Locale.US).format(now).uppercase(Locale.US)
        timeStr = SimpleDateFormat("HH:mm", Locale.US).format(now)
    }

    private fun registerBattery() {
        if (batteryRegistered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = context.registerReceiver(batteryReceiver, filter)
        batteryPct = extractBatteryPct(sticky)
        batteryRegistered = true
    }

    private fun unregisterBattery() {
        if (!batteryRegistered) return
        try {
            context.unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        batteryRegistered = false
    }

    private fun extractBatteryPct(intent: Intent?): Int {
        if (intent == null) return batteryPct
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return batteryPct
        return ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Pager background
        paint.style = Paint.Style.FILL
        paint.color = Theme.pagerBg
        canvas.drawRect(0f, 0f, w, h, paint)

        val marginH = Theme.dp(24f)
        val frameW = w - marginH * 2f
        val frameH = Theme.dp(376f)
        val leaveH = Theme.dp(54f)
        val leaveBot = h - max(bottomInset.toFloat() + Theme.dp(18f), Theme.dp(36f))
        val leaveTop = leaveBot - leaveH

        // Center housing in area above caption + leave button
        val availTop = topInset.toFloat() + Theme.dp(20f)
        val availBot = leaveTop - Theme.dp(92f)
        val frameTop = (availTop + (availBot - availTop - frameH) * 0.45f).coerceAtLeast(availTop).roundToInt().toFloat()
        val frameBot = frameTop + frameH

        // Housing fill & border
        paint.style = Paint.Style.FILL
        paint.color = Theme.pagerFrame
        canvas.drawRect(marginH, frameTop, w - marginH, frameBot, paint)
        paint.color = Theme.pagerFrameBorder
        DrawKit.drawCrispBorder(canvas, marginH, frameTop, w - marginH, frameBot, Theme.borderPx, paint)

        // Housing top bar: "PAGER" + small square
        val padH = Theme.dp(20f)
        Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.25f)
        Fonts.drawPixelText(canvas, "PAGER", marginH + padH, frameTop + Theme.dp(30f), textPaint)
        val sqSz = Theme.dp(9f)
        paint.style = Paint.Style.FILL
        paint.color = Theme.pagerFrameBorder
        canvas.drawRect(
            w - marginH - padH - sqSz,
            frameTop + Theme.dp(21f),
            w - marginH - padH,
            frameTop + Theme.dp(21f) + sqSz,
            paint,
        )

        // LCD display panel
        val lcdL = (marginH + padH).roundToInt().toFloat()
        val lcdR = (w - marginH - padH).roundToInt().toFloat()
        val lcdT = (frameTop + Theme.dp(60f)).roundToInt().toFloat()
        val lcdB = (lcdT + Theme.dp(231f)).roundToInt().toFloat()
        lcdRect.set(lcdL, lcdT, lcdR, lcdB)
        canvas.drawRect(lcdRect, Theme.lcdPaint)

        // LCD top line: date (left) + battery (right) + dotted rule
        val lcdPad = Theme.dp(14f)
        Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.lcdInk, 0.08f)
        Fonts.drawPixelText(canvas, dateStr, lcdL + lcdPad, lcdT + Theme.dp(24f), textPaint)

        paint.color = Theme.lcdInk
        Fonts.drawBattery(
            canvas,
            lcdR - lcdPad,
            lcdT + Theme.dp(14f),
            Theme.dp(22f),
            Theme.dp(11f),
            batteryPct,
            Theme.borderPx * 0.75f,
            paint,
        )

        val dotRuleY = (lcdT + Theme.dp(34f)).roundToInt().toFloat()
        DrawKit.drawDottedHLine(canvas, lcdL + lcdPad, lcdR - lcdPad, dotRuleY, Theme.dottedStep, Theme.lcdInkPaint)

        // Big centered time
        Fonts.applyPixel(textPaint, Theme.pagerTimeTextPx, Theme.lcdInk, 0.04f)
        textPaint.textAlign = Paint.Align.CENTER
        val timeCenterY = if (pages.isEmpty()) lcdT + (lcdB - lcdT) * 0.56f else lcdT + (lcdB - lcdT) * 0.44f
        val tFm = textPaint.fontMetrics
        val timeBase = timeCenterY - (tFm.ascent + tFm.descent) * 0.5f
        Fonts.drawPixelText(canvas, timeStr, lcdRect.centerX(), timeBase, textPaint)

        // Page text or NO PAGES / access hint
        if (pages.isEmpty()) {
            val statusMsg = if (!host.isNotificationListenerEnabled()) "ALLOW NOTIFICATION ACCESS" else "NO PAGES"
            Fonts.applyPixel(textPaint, Theme.dp(10.5f), Theme.lcdInk, 0.1f)
            Fonts.drawPixelText(canvas, statusMsg, lcdRect.centerX(), timeBase + Theme.dp(32f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        } else {
            val page = pages[pageIndex]
            val header = if (pages.size > 1) "${pageIndex + 1}/${pages.size} · ${page.sender.uppercase()}" else page.sender.uppercase()
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.lcdInk, 0.06f)
            val maxW = (lcdR - lcdL - lcdPad * 2f).roundToInt().coerceAtLeast(10)
            val hdrBase = timeBase + Theme.dp(26f)
            textPaint.textAlign = Paint.Align.CENTER
            Fonts.drawPixelText(canvas, header.take(28), lcdRect.centerX(), hdrBase, textPaint)
            textPaint.textAlign = Paint.Align.LEFT

            val msg = page.messageText
            if (!msg.isNullOrEmpty()) {
                Fonts.applyMono(textPaint, Theme.dp(11f), Theme.lcdInk)
                val layout = StaticLayout.Builder.obtain(msg, 0, msg.length, textPaint, maxW)
                    .setMaxLines(3)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setLineSpacing(0f, 1.2f)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(lcdL + lcdPad, hdrBase + Theme.dp(10f))
                layout.draw(canvas)
                canvas.restore()
            } else if (!prefs.pagerShowMessageText) {
                Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.lcdInk)
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("(message hidden)", lcdRect.centerX(), hdrBase + Theme.dp(20f), textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
        }
        textPaint.textAlign = Paint.Align.LEFT

        // Three buttons below LCD: <, CALL, >
        val btnTop = (lcdB + Theme.dp(21f)).roundToInt().toFloat()
        val btnH = Theme.dp(44f)
        val shadowH = 4f
        val btnGap = Theme.dp(10f)
        val btnW = (lcdR - lcdL - btnGap * 2f) / 3f

        prevRect.set(lcdL, btnTop, lcdL + btnW, btnTop + btnH)
        callRect.set(lcdL + btnW + btnGap, btnTop, lcdL + btnW * 2f + btnGap, btnTop + btnH)
        nextRect.set(lcdL + (btnW + btnGap) * 2f, btnTop, lcdR, btnTop + btnH)

        val canPrev = pages.size > 1 && pageIndex > 0
        val canNext = pages.size > 1 && pageIndex < pages.lastIndex
        drawPagerButton(canvas, prevRect, "<", enabled = canPrev, shadowH = shadowH)
        drawPagerButton(canvas, callRect, "CALL", enabled = true, shadowH = shadowH)
        drawPagerButton(canvas, nextRect, ">", enabled = canNext, shadowH = shadowH)

        // Caption below housing
        val caption = "Only what your phone's Do Not Disturb allows gets\nthrough. Everything else waits."
        Fonts.applyMono(textPaint, Theme.helperTextPx, Theme.dim)
        val capW = frameW.roundToInt().coerceAtLeast(10)
        val capLayout = StaticLayout.Builder.obtain(caption, 0, caption.length, textPaint, capW)
            .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.35f)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(marginH, frameBot + Theme.dp(22f))
        capLayout.draw(canvas)
        canvas.restore()

        // HOLD TO LEAVE button at bottom
        leaveRect.set(marginH, leaveTop, w - marginH, leaveBot)
        if (holdingLeave) {
            paint.style = Paint.Style.FILL
            paint.color = Theme.pagerFrame
            canvas.drawRect(leaveRect, paint)
        }
        paint.color = if (holdingLeave) Theme.fg else Theme.pagerFrameBorder
        DrawKit.drawCrispBorder(canvas, leaveRect.left, leaveRect.top, leaveRect.right, leaveRect.bottom, Theme.borderPx, paint)

        val leaveLabel = when {
            !holdingLeave -> "HOLD TO LEAVE"
            prefs.pagerCountdown -> "LEAVE IN $countdownLeft..."
            else -> "LEAVING..."
        }
        Fonts.applyPixel(textPaint, Theme.dp(10f), if (holdingLeave) Theme.fg else Theme.pagerLeaveText, 0.15f)
        textPaint.textAlign = Paint.Align.CENTER
        val lFm = textPaint.fontMetrics
        val lBase = leaveRect.centerY() - (lFm.ascent + lFm.descent) * 0.5f
        Fonts.drawPixelText(canvas, leaveLabel, leaveRect.centerX(), lBase, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawPagerButton(canvas: Canvas, rect: RectF, label: String, enabled: Boolean, shadowH: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Theme.pagerBtn
        canvas.drawRect(rect, paint)
        paint.color = Theme.pagerBtnShadow
        canvas.drawRect(rect.left, rect.bottom, rect.right, rect.bottom + shadowH, paint)

        val col = if (enabled) Theme.fg else Theme.pagerBtnDimText
        Fonts.applyPixel(textPaint, Theme.dp(11f), col, 0.1f)
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val base = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        Fonts.drawPixelText(canvas, label, rect.centerX(), base, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (leaveRect.contains(x, y)) {
                    startLeaveHold()
                    return true
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (holdingLeave && !leaveRect.contains(x, y)) {
                    cancelLeaveHold()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelLeaveHold()
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (holdingLeave) {
                    cancelLeaveHold()
                    return true
                }
                when {
                    prevRect.contains(x, y) && pages.size > 1 && pageIndex > 0 -> {
                        pageIndex--
                        invalidate()
                    }
                    nextRect.contains(x, y) && pages.size > 1 && pageIndex < pages.lastIndex -> {
                        pageIndex++
                        invalidate()
                    }
                    callRect.contains(x, y) -> {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (_: Exception) {
                        }
                    }
                    lcdRect.contains(x, y) && !host.isNotificationListenerEnabled() -> {
                        host.openNotificationListenerSettings()
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun startLeaveHold() {
        holdingLeave = true
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (prefs.pagerCountdown) {
            countdownLeft = 3
            invalidate()
            postDelayed(countdownTickRunnable, 1000L)
        } else {
            invalidate()
            postDelayed(shortLeaveRunnable, 600L)
        }
    }

    private fun cancelLeaveHold() {
        if (!holdingLeave) return
        holdingLeave = false
        removeCallbacks(shortLeaveRunnable)
        removeCallbacks(countdownTickRunnable)
        invalidate()
    }

    private fun completeLeave() {
        holdingLeave = false
        removeCallbacks(shortLeaveRunnable)
        removeCallbacks(countdownTickRunnable)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        host.leavePagerForSession()
    }
}

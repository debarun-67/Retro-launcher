package com.retro.launcher.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppRepo
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Unlock-to-drag tab arrangement screen.
 * Starts LOCKED; tapping Unlock allows drag-and-drop via the ≡ handles, auto-saving every move
 * cleanly and automatically locking again once dropped.
 */
class HomeTabsScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val appRepo: AppRepo,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val backRect = RectF()
    private val lockToggleRect = RectF()
    private val rowRects = ArrayList<RectF>()
    private val handleRects = ArrayList<RectF>()

    private var topInset = 0
    private var bottomInset = 0
    private var unlocked = false
    private var draggingIdx = -1
    private var dragFingerY = 0f

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f

    override fun onShow() {
        unlocked = false
        draggingIdx = -1
        invalidate()
    }

    override fun onHide() {
        unlocked = false
        draggingIdx = -1
    }

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onThemeChanged() {
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)

        val margin = Theme.screenMarginH
        val contentW = w - margin * 2f
        val titleBot = DrawKit.drawHeader(canvas, w, topInset, "Arrange tabs", showBack = true, textPaint, iconPaint, backRect)

        // Lock / Unlock card
        val cardTop = titleBot + Theme.dp(10f)
        val lockH = Theme.dp(48f)
        lockToggleRect.set(margin, cardTop, w - margin, cardTop + lockH)
        DrawKit.drawCrispBorder(canvas, lockToggleRect.left, lockToggleRect.top, lockToggleRect.right, lockToggleRect.bottom, Theme.borderPx, Theme.fgStrokePaint)

        Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
        val lFm = textPaint.fontMetrics
        val lBase = lockToggleRect.centerY() - (lFm.ascent + lFm.descent) * 0.5f
        canvas.drawText("Layout lock", lockToggleRect.left + Theme.cardPad, lBase, textPaint)

        // Pill toggle on right
        val pillW = Theme.dp(92f)
        val pillH = Theme.dp(26f)
        val pillR = lockToggleRect.right - Theme.cardPad
        val pillL = pillR - pillW
        val pillT = lockToggleRect.centerY() - pillH * 0.5f
        val pillRect = RectF(pillL, pillT, pillR, pillT + pillH)
        if (unlocked) {
            canvas.drawRect(pillRect, Theme.fillPaint)
            Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.ink, 0.08f)
        } else {
            DrawKit.drawCrispBorder(canvas, pillRect.left, pillRect.top, pillRect.right, pillRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.08f)
        }
        textPaint.textAlign = Paint.Align.CENTER
        val pFm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, if (unlocked) "UNLOCKED" else "LOCKED", pillRect.centerX(), pillRect.centerY() - (pFm.ascent + pFm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        Fonts.applyMono(textPaint, Theme.helperTextPx, Theme.dim)
        val helper = if (unlocked) {
            "Drag ≡ handles to reorder tabs. Auto-saves & locks on drop."
        } else {
            "Unlock above to drag tabs. Changes save & lock automatically."
        }
        val helperY = lockToggleRect.bottom + Theme.dp(18f)
        canvas.drawText(helper, margin, helperY, textPaint)

        // Tabs list card
        val nTabs = if (prefs.multiPageEnabled) prefs.homePageCount else 1
        val widgets = prefs.widgetPlacements
        val listTop = helperY + Theme.dp(16f)
        val rowH = Theme.dp(54f)
        val pad = Theme.cardPad
        val cardBot = listTop + pad * 2f + nTabs * rowH
        DrawKit.drawCrispBorder(canvas, margin, listTop, w - margin, cardBot, Theme.borderPx, Theme.fgStrokePaint)

        rowRects.clear()
        handleRects.clear()
        for (i in 0 until nTabs) {
            val top = listTop + pad + i * rowH
            val rowRect = RectF(margin + pad, top, w - margin - pad, top + rowH)
            rowRects.add(rowRect)
            val handleRect = RectF(rowRect.right - Theme.dp(44f), top, rowRect.right, top + rowH)
            handleRects.add(handleRect)

            if (i == draggingIdx) continue
            drawTabRow(canvas, rowRect, i, appRepo.appsForPage(i).size, widgets.count { it.page == i }, i < nTabs - 1)
        }

        if (draggingIdx in 0 until nTabs) {
            val floatTop = (dragFingerY - rowH * 0.5f).coerceIn(listTop + pad, cardBot - pad - rowH)
            val floatRect = RectF(margin + pad - 2f, floatTop, w - margin - pad + 2f, floatTop + rowH)
            canvas.drawRect(floatRect, Theme.bgPaint)
            DrawKit.drawCrispBorder(canvas, floatRect.left, floatRect.top, floatRect.right, floatRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            drawTabRow(canvas, floatRect, draggingIdx, appRepo.appsForPage(draggingIdx).size, widgets.count { it.page == draggingIdx }, false)
        }
    }

    private fun drawTabRow(canvas: Canvas, r: RectF, idx: Int, appCount: Int, widgetCount: Int, divider: Boolean) {
        val cy = r.centerY()
        Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
        val fm = textPaint.fontMetrics
        val base = cy - (fm.ascent + fm.descent) * 0.5f
        val title = if (idx == 0) "Tab 1 (Main)" else "Tab ${idx + 1}"
        canvas.drawText(title, r.left + Theme.dp(4f), base, textPaint)

        val summary = "$appCount apps · $widgetCount widgets"
        Fonts.applyMono(textPaint, Theme.dp(11f), Theme.dim)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(summary, r.right - Theme.dp(38f), base, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        iconPaint.color = if (unlocked) Theme.fg else Theme.dim
        Fonts.drawDragHandle(canvas, r.right - Theme.dp(24f), cy, Theme.dp(14f), Theme.dp(10f), Theme.borderPx, iconPaint)

        if (divider) {
            DrawKit.drawDottedHLine(canvas, r.left, r.right, r.bottom, Theme.dottedStep, Theme.fgPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x
                downY = y
                draggingIdx = -1
                if (unlocked) {
                    val hIdx = handleRects.indexOfFirst { it.contains(x, y) }
                    if (hIdx >= 0 && rowRects.size > 1) {
                        draggingIdx = hIdx
                        dragFingerY = y
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        invalidate()
                        return true
                    }
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (draggingIdx >= 0) {
                    dragFingerY = y
                    val target = rowRects.indexOfFirst { y >= it.top && y <= it.bottom }
                    if (target >= 0 && target != draggingIdx) {
                        val nTabs = if (prefs.multiPageEnabled) prefs.homePageCount else 1
                        prefs.moveHomeTab(draggingIdx, target, nTabs)
                        draggingIdx = target
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (draggingIdx >= 0) {
                    draggingIdx = -1
                    unlocked = false // auto-relock
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (draggingIdx >= 0) {
                    draggingIdx = -1
                    unlocked = false // auto-save already occurred on move; auto-relock cleanly!
                    invalidate()
                    return true
                }
                if (abs(x - downX) <= touchSlop && abs(y - downY) <= touchSlop) {
                    if (backRect.contains(x, y)) {
                        host.pop()
                        return true
                    }
                    if (lockToggleRect.contains(x, y)) {
                        unlocked = !unlocked
                        invalidate()
                        return true
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

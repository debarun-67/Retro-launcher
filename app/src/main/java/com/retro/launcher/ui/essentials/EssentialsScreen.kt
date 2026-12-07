package com.retro.launcher.ui.essentials

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Icons
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppEntry
import com.retro.launcher.data.AppRepo
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Choose and order up to 32 Home screen apps.
 * Fixed header + helper text at top; scrollable ON HOME card (checkbox, icon picker, drag handle)
 * followed by EVERYTHING ELSE alphabetical checklist.
 */
class EssentialsScreen(
    context: Context,
    private val host: LauncherHost,
    private val appRepo: AppRepo,
    private val targetPage: Int = 0,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val bitmapPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVel = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVel = ViewConfiguration.get(context).scaledMaximumFlingVelocity

    private var topInset = 0
    private var bottomInset = 0
    private var selected = ArrayList<AppEntry>()
    private var others: List<AppEntry> = emptyList()

    private var scrollYPos = 0f
    private var totalContentH = 0f
    private var headerBottomY = 0f
    private var cardTopY = 0f

    private var limitMessage: String? = null
    private val backRect = RectF()
    private val aToZRect = RectF()
    private val selectedRowRects = ArrayList<RectF>()
    private val selectedIconRects = ArrayList<RectF>()
    private val selectedHandleRects = ArrayList<RectF>()
    private val otherRowRects = ArrayList<RectF>()

    private var velocityTracker: VelocityTracker? = null
    private var scrollingList = false
    private var suppressTap = false
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f

    // Drag-reorder state
    private var draggingRowIdx = -1
    private var dragFingerY = 0f

    override fun onShow() {
        limitMessage = null
        reloadLists()
    }

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onThemeChanged() {
        invalidate()
    }

    fun reloadLists() {
        selected = ArrayList(appRepo.appsForPage(targetPage))
        others = appRepo.otherAppsForPage(targetPage)
        scrollYPos = scrollYPos.coerceIn(0f, maxScroll())
        invalidate()
    }

    private fun rowH(): Float = Theme.rowHeight

    private fun maxScroll(): Float {
        val visH = (height - headerBottomY - bottomInset).coerceAtLeast(1f)
        return max(0f, totalContentH - visH)
    }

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

        // Fixed top header + 2-line helper text
        val headerTitle = if (targetPage <= 0) "Essentials" else "Page ${targetPage + 1} Apps"
        val titleBot = DrawKit.drawHeader(canvas, w, topInset, headerTitle, true, textPaint, iconPaint, backRect)
        val helper = "Up to 32 apps for your Home screen, in this order. Hold and drag to move one. Tap an icon to change it."
        Fonts.applyMono(textPaint, Theme.helperTextPx, Theme.dim)
        val helperLayout = StaticLayout.Builder.obtain(helper, 0, helper.length, textPaint, contentW.roundToInt().coerceAtLeast(10))
            .setLineSpacing(0f, 1.35f)
            .setIncludePad(false)
            .build()
        val helperTop = titleBot + Theme.dp(2f)
        headerBottomY = helperTop + helperLayout.height + Theme.dp(10f)

        // Scrollable region clipped beneath helper text
        canvas.save()
        canvas.clipRect(0f, headerBottomY, w, h)

        var y = headerBottomY + Theme.dp(12f) - scrollYPos

        // Status line ("ON HOME · 16 OF 32") + A TO Z button
        val aToZW = Theme.dp(74f)
        val aToZH = Theme.dp(36f)
        val aToZL = w - margin - aToZW
        val statusRowCenterY = y + aToZH * 0.5f

        val statusText = limitMessage ?: "ON HOME · ${selected.size} OF 32"
        val statusColor = if (limitMessage != null) Theme.fg else Theme.fg
        Fonts.applyPixel(textPaint, Theme.sectionLabelTextPx, statusColor, 0.14f)
        val stFm = textPaint.fontMetrics
        val stBase = statusRowCenterY - (stFm.ascent + stFm.descent) * 0.5f
        Fonts.drawPixelText(canvas, statusText, margin, stBase, textPaint)

        aToZRect.set(aToZL, y, w - margin, y + aToZH)
        DrawKit.drawCrispBorder(canvas, aToZRect.left, aToZRect.top, aToZRect.right, aToZRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
        Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.fg, 0.08f)
        textPaint.textAlign = Paint.Align.CENTER
        val azFm = textPaint.fontMetrics
        val azBase = aToZRect.centerY() - (azFm.ascent + azFm.descent) * 0.5f
        Fonts.drawPixelText(canvas, "A TO Z", aToZRect.centerX(), azBase, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        y += aToZH + Theme.dp(12f)

        // Bordered ON HOME card
        cardTopY = y
        val rh = rowH()
        val cardPadV = Theme.dp(6f)
        val cardInnerH = if (selected.isEmpty()) rh else selected.size * rh
        val cardBotY = cardTopY + cardPadV * 2f + cardInnerH

        DrawKit.drawCrispBorder(canvas, margin, cardTopY, w - margin, cardBotY, Theme.borderPx, Theme.fgStrokePaint)

        selectedRowRects.clear()
        selectedIconRects.clear()
        selectedHandleRects.clear()

        if (selected.isEmpty()) {
            Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.dim)
            canvas.drawText("No apps selected below", margin + Theme.cardPad, cardTopY + cardPadV + rh * 0.6f, textPaint)
        } else {
            val rowStart = cardTopY + cardPadV
            for (i in selected.indices) {
                val rTop = rowStart + i * rh
                val rBot = rTop + rh
                selectedRowRects.add(RectF(margin, rTop, w - margin, rBot))
                selectedIconRects.add(RectF(margin + Theme.dp(46f), rTop, margin + Theme.dp(88f), rBot))
                selectedHandleRects.add(RectF(w - margin - Theme.dp(56f), rTop, w - margin, rBot))
                if (i != draggingRowIdx) {
                    drawSelectedRow(canvas, selected[i], margin, w - margin, rTop, rh, highlighted = false)
                }
            }
            if (draggingRowIdx in selected.indices) {
                val floatTop = (dragFingerY - rh * 0.5f).coerceIn(rowStart, cardBotY - cardPadV - rh)
                drawSelectedRow(canvas, selected[draggingRowIdx], margin, w - margin, floatTop, rh, highlighted = true)
            }
        }

        y = cardBotY + Theme.dp(24f)

        // EVERYTHING ELSE section label
        Fonts.applyPixel(textPaint, Theme.sectionLabelTextPx, Theme.dim, 0.2f)
        Fonts.drawPixelText(canvas, "EVERYTHING ELSE", margin, y + Theme.dp(12f), textPaint)
        y += Theme.dp(24f)

        // Unchecked alphabetical list
        otherRowRects.clear()
        val cbSz = Theme.dp(17f)
        val labelX = margin + Theme.dp(34f)
        val maxNameW = w - margin - labelX
        Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
        val fm = textPaint.fontMetrics

        for (i in others.indices) {
            val rTop = y + i * rh
            val rBot = rTop + rh
            otherRowRects.add(RectF(margin, rTop, w - margin, rBot))
            if (rBot < headerBottomY || rTop > h) continue

            val cy = rTop + rh * 0.5f
            val cbTop = cy - cbSz * 0.5f
            DrawKit.drawCrispBorder(canvas, margin, cbTop, margin + cbSz, cbTop + cbSz, Theme.borderPx, Theme.fgStrokePaint)

            val base = cy - (fm.ascent + fm.descent) * 0.5f
            val name = TextUtils.ellipsize(others[i].displayLabel, textPaint, maxNameW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(name, labelX, base, textPaint)
        }

        val endContentY = y + others.size * rh + Theme.dp(20f)
        totalContentH = (endContentY + scrollYPos) - headerBottomY
        canvas.restore()

        // Re-paint sticky header background & text on top
        canvas.drawRect(0f, 0f, w, headerBottomY, Theme.bgPaint)
        DrawKit.drawHeader(canvas, w, topInset, "Essentials", true, textPaint, iconPaint, backRect)
        Fonts.applyMono(textPaint, Theme.helperTextPx, Theme.dim)
        canvas.save()
        canvas.translate(margin, helperTop)
        helperLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawSelectedRow(
        canvas: Canvas,
        app: AppEntry,
        left: Float,
        right: Float,
        top: Float,
        rh: Float,
        highlighted: Boolean,
    ) {
        if (highlighted) {
            canvas.drawRect(left + Theme.borderPx, top, right - Theme.borderPx, top + rh, Theme.bgPaint)
            DrawKit.drawCrispBorder(canvas, left + Theme.borderPx, top, right - Theme.borderPx, top + rh, Theme.borderPx, Theme.fgStrokePaint)
        }

        val cy = top + rh * 0.5f
        val cbSz = Theme.dp(17f)
        val cbL = left + Theme.dp(16f)
        val cbT = cy - cbSz * 0.5f
        DrawKit.drawCrispBorder(canvas, cbL, cbT, cbL + cbSz, cbT + cbSz, Theme.borderPx, Theme.fgStrokePaint)
        iconPaint.color = Theme.fg
        Fonts.drawCheckmark(canvas, cbL, cbT, cbSz, Theme.borderPx * 0.9f, iconPaint)

        val iconSz = Theme.essIconSize
        val iconX = (left + Theme.dp(60f)).roundToInt().toFloat()
        val iconY = (cy - iconSz * 0.5f).roundToInt().toFloat()
        val bmp = Icons.getBitmap(app.packageName, app.displayLabel, appRepo.iconOverride(app.key), iconSz)
        canvas.drawBitmap(bmp, iconX, iconY, bitmapPaint)

        val nameX = iconX + iconSz + Theme.dp(16f)
        val handleW = Theme.dp(16f)
        val handleL = right - Theme.dp(16f) - handleW
        val maxNameW = (handleL - Theme.dp(12f) - nameX).coerceAtLeast(10f)

        Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
        val fm = textPaint.fontMetrics
        val base = cy - (fm.ascent + fm.descent) * 0.5f
        val name = TextUtils.ellipsize(app.displayLabel, textPaint, maxNameW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(name, nameX, base, textPaint)

        iconPaint.color = if (highlighted) Theme.fg else Theme.dim
        Fonts.drawDragHandle(canvas, handleL, cy, handleW, Theme.dp(10f), Theme.borderPx * 0.9f, iconPaint)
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
                scrollingList = false
                suppressTap = wasFlinging

                if (!wasFlinging && y >= headerBottomY) {
                    val handleIdx = selectedHandleRects.indexOfFirst { it.contains(x, y) }
                    if (handleIdx >= 0 && selected.size > 1) {
                        draggingRowIdx = handleIdx
                        dragFingerY = y
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        invalidate()
                        return true
                    }
                }
                draggingRowIdx = -1
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (draggingRowIdx >= 0) {
                    dragFingerY = y
                    val rh = rowH()
                    val rowStart = cardTopY + Theme.dp(6f)
                    val targetIdx = ((y - rowStart) / rh).toInt().coerceIn(0, selected.lastIndex)
                    if (targetIdx != draggingRowIdx) {
                        val item = selected.removeAt(draggingRowIdx)
                        selected.add(targetIdx, item)
                        draggingRowIdx = targetIdx
                    }
                    // Gentle edge-scroll while dragging near viewport top/bottom
                    val edgeZone = Theme.dp(44f)
                    if (y < headerBottomY + edgeZone && scrollYPos > 0f) {
                        scrollYPos = (scrollYPos - Theme.dp(8f)).coerceAtLeast(0f)
                    } else if (y > height - bottomInset - edgeZone && scrollYPos < maxScroll()) {
                        scrollYPos = (scrollYPos + Theme.dp(8f)).coerceAtMost(maxScroll())
                    }
                    invalidate()
                    return true
                }

                velocityTracker?.addMovement(event)
                if (!suppressTap && (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop)) {
                    suppressTap = true
                }
                if (!scrollingList && abs(y - downY) > touchSlop) {
                    scrollingList = true
                }
                if (scrollingList) {
                    val dy = lastY - y
                    scrollYPos = (scrollYPos + dy).coerceIn(0f, maxScroll())
                    lastY = y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                finishDragIfNeeded()
                recycleTracker()
                scrollingList = false
                suppressTap = false
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (draggingRowIdx >= 0) {
                    suppressTap = false
                    finishDragIfNeeded()
                    return true
                }
                if (scrollingList) {
                    velocityTracker?.let { vt ->
                        vt.computeCurrentVelocity(1000, maxFlingVel.toFloat())
                        val vy = -vt.yVelocity.toInt()
                        if (abs(vy) > minFlingVel) {
                            scroller.fling(0, scrollYPos.roundToInt(), 0, vy, 0, 0, 0, maxScroll().roundToInt())
                            postInvalidateOnAnimation()
                        }
                    }
                    recycleTracker()
                    scrollingList = false
                    suppressTap = false
                    return true
                }
                recycleTracker()
                val canTap = !suppressTap
                suppressTap = false
                if (canTap && abs(x - downX) <= touchSlop && abs(y - downY) <= touchSlop) {
                    handleTap(x, y)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun finishDragIfNeeded() {
        if (draggingRowIdx >= 0) {
            draggingRowIdx = -1
            appRepo.setPageAppsOrder(targetPage, selected.map { it.key })
            invalidate()
        }
    }

    private fun handleTap(x: Float, y: Float) {
        if (backRect.contains(x, y)) {
            host.pop()
            return
        }
        if (y < headerBottomY) return

        if (aToZRect.contains(x, y)) {
            limitMessage = null
            appRepo.sortPageAppsAlpha(targetPage)
            reloadLists()
            return
        }

        // Check tap on selected app icon -> icon picker; otherwise uncheck
        for (i in selectedRowRects.indices) {
            if (selectedRowRects[i].contains(x, y)) {
                val app = selected[i]
                limitMessage = null
                if (selectedIconRects[i].contains(x, y)) {
                    host.push(IconPickerScreen(context, host, appRepo, app))
                } else {
                    appRepo.removeAppFromPage(targetPage, app.key)
                    reloadLists()
                }
                return
            }
        }

        // Check tap on EVERYTHING ELSE -> add to Home (max 32)
        for (i in otherRowRects.indices) {
            if (otherRowRects[i].contains(x, y)) {
                val app = others[i]
                if (!appRepo.addAppToPage(targetPage, app.key)) {
                    limitMessage = "MAX 32 APPS ON HOME"
                    invalidate()
                } else {
                    limitMessage = null
                    reloadLists()
                }
                return
            }
        }
    }

    private fun recycleTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}

/**
 * Compact grid of bundled 1-bit pixel icons + "AUTO" option for per-app icon override.
 */
class IconPickerScreen(
    context: Context,
    private val host: LauncherHost,
    private val appRepo: AppRepo,
    private val app: AppEntry,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val dimStrokePaint = Paint()
    private val bitmapPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
    }
    private val backRect = RectF()
    private val itemRects = ArrayList<Pair<String, RectF>>()
    private val allIcons = Icons.all()

    private var topInset = 0
    private var bottomInset = 0
    private var scrollYPos = 0f
    private var totalContentH = 0f
    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var suppressTap = false

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onThemeChanged() = invalidate()

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollYPos = scroller.currY.toFloat().coerceIn(0f, maxScroll())
            postInvalidateOnAnimation()
        }
    }

    private fun headerBottom(): Float = topInset + Theme.dp(54f)

    private fun maxScroll(): Float = max(0f, totalContentH - (height - headerBottom() - bottomInset))

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)
        val hdrBot = headerBottom()

        val margin = Theme.screenMarginH
        val contentW = w - margin * 2f
        val cols = 4
        val gap = Theme.dp(8f)
        val cellW = (contentW - gap * (cols - 1)) / cols
        val cellH = Theme.dp(74f)
        val currentOverride = appRepo.iconOverride(app.key) ?: "auto"

        canvas.save()
        canvas.clipRect(0f, hdrBot, w, h)

        itemRects.clear()
        var y = hdrBot + Theme.dp(8f) - scrollYPos

        // "AUTO" button across top
        val autoH = Theme.dp(42f)
        val autoRect = RectF(margin, y, w - margin, y + autoH)
        itemRects.add("auto" to autoRect)
        if (currentOverride == "auto") {
            canvas.drawRect(autoRect, Theme.fillPaint)
            Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.ink)
        } else {
            DrawKit.drawCrispBorder(canvas, autoRect.left, autoRect.top, autoRect.right, autoRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.fg)
        }
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, "AUTO (DEFAULT BY APP)", autoRect.centerX(), autoRect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        y += autoH + Theme.dp(14f)
        val iconSz = Theme.snapInt(24f)
        for (i in allIcons.indices) {
            val icon = allIcons[i]
            val r = i / cols
            val c = i % cols
            val cl = margin + c * (cellW + gap)
            val ct = y + r * (cellH + gap)
            val rect = RectF(cl, ct, cl + cellW, ct + cellH)
            itemRects.add(icon.id to rect)

            val isSel = currentOverride == icon.id
            dimStrokePaint.color = Theme.dim
            DrawKit.drawCrispBorder(
                canvas,
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
                if (isSel) Theme.borderPx * 1.5f else Theme.borderPx,
                if (isSel) Theme.fgStrokePaint else dimStrokePaint,
            )

            val bmp = Icons.getBitmap("", icon.label, icon.id, iconSz)
            canvas.drawBitmap(bmp, (rect.centerX() - iconSz * 0.5f).roundToInt().toFloat(), (rect.top + Theme.dp(14f)).roundToInt().toFloat(), bitmapPaint)

            Fonts.applyPixel(textPaint, Theme.dp(8.5f), if (isSel) Theme.fg else Theme.dim)
            textPaint.textAlign = Paint.Align.CENTER
            Fonts.drawPixelText(canvas, icon.label.uppercase(), rect.centerX(), rect.bottom - Theme.dp(12f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
        val rows = ceil(allIcons.size / cols.toFloat()).toInt()
        totalContentH = (y + rows * (cellH + gap) + scrollYPos) - hdrBot + Theme.dp(16f)
        canvas.restore()

        canvas.drawRect(0f, 0f, w, hdrBot, Theme.bgPaint)
        DrawKit.drawHeader(canvas, w, topInset, "Icon · ${app.displayLabel}", true, textPaint, iconPaint, backRect)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val wasFlinging = !scroller.isFinished
                scroller.abortAnimation()
                downX = x; downY = y; lastY = y; dragging = false; suppressTap = wasFlinging
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!suppressTap && (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop)) suppressTap = true
                if (!dragging && abs(y - downY) > touchSlop) dragging = true
                if (dragging) {
                    scrollYPos = (scrollYPos + (lastY - y)).coerceIn(0f, maxScroll())
                    lastY = y
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                suppressTap = false
                return true
            }
            MotionEvent.ACTION_UP -> {
                val canTap = !suppressTap && !dragging
                dragging = false
                suppressTap = false
                if (canTap && abs(x - downX) <= touchSlop && abs(y - downY) <= touchSlop) {
                    if (backRect.contains(x, y)) {
                        host.pop()
                        return true
                    }
                    for ((id, rect) in itemRects) {
                        if (rect.contains(x, y)) {
                            appRepo.setIconOverride(app.key, id)
                            host.pop()
                            return true
                        }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

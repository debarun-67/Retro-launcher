package com.retro.launcher.ui.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppEntry
import com.retro.launcher.data.AppFolder
import com.retro.launcher.data.AppRepo
import com.retro.launcher.ui.DrawKit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Monochrome bordered overlay showing all apps inside a tapped Category Folder,
 * drawn with forced-faded theme-tinted monochrome logos.
 */
class RetroFolderOverlay(
    context: Context,
    private val folder: AppFolder,
    private val appRepo: AppRepo,
    private val onLaunchApp: (AppEntry) -> Unit,
    private val onDismiss: () -> Unit,
) : View(context) {

    private val cardRect = RectF()
    private val gridClipRect = RectF()
    private val appRects = ArrayList<RectF>()
    private val textPaint = TextPaint()
    private val paint = Paint()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var scrollYPos = 0f
    private var totalGridH = 0f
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

    init {
        isClickable = true
    }

    private fun maxScroll(): Float = max(0f, totalGridH - gridClipRect.height())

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

        paint.style = Paint.Style.FILL
        paint.color = 0xCC000000.toInt()
        canvas.drawRect(0f, 0f, w, h, paint)

        val margin = Theme.screenMarginH
        val cardW = w - margin * 2f
        val cols = 4
        val pad = Theme.cardPad
        val headerH = Theme.dp(44f)
        val rowPitch = Theme.dp(76f)
        val rows = ceil(folder.apps.size / cols.toFloat()).toInt().coerceAtLeast(1)
        totalGridH = rows * rowPitch + pad

        val maxCardH = h * 0.72f
        val cardH = min(maxCardH, headerH + totalGridH + pad)
        val left = margin
        val top = (h - cardH) * 0.48f
        cardRect.set(left, top, left + cardW, top + cardH)
        gridClipRect.set(left + pad, top + headerH, left + cardW - pad, cardRect.bottom - pad * 0.5f)

        paint.color = Theme.bg
        canvas.drawRect(cardRect, paint)
        DrawKit.drawCrispBorder(canvas, cardRect.left, cardRect.top, cardRect.right, cardRect.bottom, Theme.borderPx, Theme.fgStrokePaint)

        // Header
        Fonts.applyPixel(textPaint, Theme.dp(12f), Theme.fg, 0.12f)
        Fonts.drawPixelText(canvas, folder.title.uppercase(), left + pad, top + Theme.dp(27f), textPaint)
        DrawKit.drawDottedHLine(canvas, left + pad, cardRect.right - pad, top + headerH - Theme.dp(4f), Theme.dottedStep, Theme.fgPaint)

        // App grid
        val gridW = gridClipRect.width()
        val colW = gridW / cols
        val iconSz = Theme.snapInt(38f)
        val labelMaxW = colW - Theme.dp(6f)
        appRects.clear()

        canvas.save()
        canvas.clipRect(gridClipRect)
        canvas.translate(0f, -scrollYPos)

        Fonts.applyMono(textPaint, Theme.homeLabelTextPx, Theme.fg)
        val fm = textPaint.fontMetrics
        for (i in folder.apps.indices) {
            val app = folder.apps[i]
            val r = i / cols
            val c = i % cols
            val cellLeft = gridClipRect.left + c * colW
            val cellTop = gridClipRect.top + Theme.dp(6f) + r * rowPitch
            val cx = cellLeft + colW * 0.5f

            val logo = MonochromeLogos.getFadedLogo(context, app, appRepo.iconOverride(app.key), iconSz, subtle = false)
            canvas.drawBitmap(logo, (cx - iconSz * 0.5f).roundToInt().toFloat(), cellTop, bitmapPaint)

            val label = TextUtils.ellipsize(app.displayLabel, textPaint, labelMaxW, TextUtils.TruncateAt.END).toString()
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(label, cx, cellTop + iconSz + Theme.dp(6f) - fm.ascent, textPaint)
            textPaint.textAlign = Paint.Align.LEFT

            appRects.add(RectF(cellLeft, cellTop, cellLeft + colW, cellTop + rowPitch))
        }
        canvas.restore()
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
                if (!dragging && abs(y - downY) > touchSlop && cardRect.contains(downX, downY)) {
                    dragging = true
                }
                if (dragging) {
                    scrollYPos = (scrollYPos + (lastY - y)).coerceIn(0f, maxScroll())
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
                    if (!cardRect.contains(x, y)) {
                        onDismiss()
                        return true
                    }
                    if (gridClipRect.contains(x, y)) {
                        val contentY = y + scrollYPos
                        for (i in appRects.indices) {
                            if (appRects[i].contains(x, contentY)) {
                                onLaunchApp(folder.apps[i])
                                return true
                            }
                        }
                    }
                }
                return true
            }
        }
        return true
    }
}

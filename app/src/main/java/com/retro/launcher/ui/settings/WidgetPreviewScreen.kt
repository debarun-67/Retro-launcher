package com.retro.launcher.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.HomeStyles
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.Theme
import com.retro.launcher.core.WidgetPlacement
import com.retro.launcher.core.WidgetSize
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import com.retro.launcher.ui.home.WidgetSpec
import kotlin.math.abs

/**
 * Interactive live preview screen before adding (or while customizing) any Home widget.
 * Displays the widget over the active Theme & Home backdrop style, with Size, Background,
 * Border, Visibility, Target Page, Save/Add, and Apply-to-All-Widgets controls.
 */
class WidgetPreviewScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val spec: WidgetSpec,
    private val existingWidget: WidgetPlacement? = null,
    initialPage: Int = 0,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val fillPaint = Paint()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var topInset = 0
    private var bottomInset = 0

    private var chosenSize: WidgetSize = existingWidget?.size
        ?.takeIf { it in spec.supportedSizes }
        ?: spec.supportedSizes[0]
    private var design = existingWidget?.design ?: 0
    private val daily = !spec.type.startsWith("face_") && !spec.type.startsWith("clock_")
    private var bgMode: Int = (existingWidget?.bgMode ?: prefs.widgetDefaultBg).coerceIn(0, 2)
    private var borderMode: Int = (existingWidget?.borderMode ?: prefs.widgetDefaultBorder).coerceIn(0, 2)
    private var visMode: Int = (existingWidget?.visibilityMode ?: prefs.widgetDefaultVis).coerceIn(0, 2)
    private var targetPage: Int = (existingWidget?.page ?: initialPage).coerceIn(0, maxPageCount() - 1)
    private var statusMessage: String? = null

    private val backRect = RectF()
    private val previewRect = RectF()
    private val hitZones = ArrayList<Pair<RectF, () -> Unit>>()

    private var downX = 0f
    private var downY = 0f
    private var moved = false

    private fun maxPageCount(): Int = if (prefs.multiPageEnabled) prefs.homePageCount else 1

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onThemeChanged() {
        invalidate()
    }

    override fun onTimeTick() {
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        hitZones.clear()

        // 1. Live Home backdrop so Background (SOLID / SOFT / CLEAR) preview is exact.
        HomeStyles.drawPreviewBackdrop(canvas, prefs.homeStyleId, w, h, prefs.homeStyleStrength)

        // 2. Top bar header.
        val hdrBottom = DrawKit.drawHeader(canvas, w, topInset, spec.title, true, textPaint, iconPaint, backRect)
        hitZones.add(RectF(backRect) to { host.pop() })

        val margin = Theme.screenMarginH
        val pad = Theme.dp(12f)
        val innerW = w - margin * 2f - pad * 2f

        // Compute dock height up front so preview centers cleanly in remaining space.
        val pageRows = if (maxPageCount() > 1) 1 else 0
        val segH = Theme.dp(28f)
        val segGap = Theme.dp(if (daily) 4f else 8f)
        val rowUnit = Theme.dp(18f) + segH + segGap
        val numSegRows = 4 + pageRows + (if (daily) 1 else 0) // Size, Background, Border, Visibility (+ Page)
        val btnH = Theme.dp(36f)
        val dockH = pad * 2f + Theme.dp(22f) + numSegRows * rowUnit + Theme.dp(6f) + btnH
        val dockB = h - bottomInset - Theme.dp(12f)
        val dockT = (dockB - dockH).coerceAtLeast(hdrBottom + Theme.dp(110f))

        // 3. Live Widget Preview centered between hdrBottom and dockT.
        val contentW = w - margin * 2f
        val gap = Theme.dp(10f)
        val (widW, widH) = when (chosenSize) {
            WidgetSize.COMPACT -> ((contentW - gap) * 0.5f) to Theme.dp(92f)
            WidgetSize.WIDE -> contentW to Theme.dp(76f)
            WidgetSize.LARGE -> contentW to Theme.dp(140f)
        }
        val availMid = (hdrBottom + dockT) * 0.5f
        val pl = (w - widW) * 0.5f
        val pt = (availMid - widH * 0.5f).coerceAtLeast(hdrBottom + Theme.dp(14f))
        previewRect.set(pl, pt, pl + widW, pt + widH)

        val draft = WidgetPlacement(
            id = existingWidget?.id ?: "preview_${spec.type}",
            type = spec.type,
            size = chosenSize,
            page = targetPage,
            normX = existingWidget?.normX ?: -1f,
            normY = existingWidget?.normY ?: -1f,
            bgMode = bgMode,
            borderMode = borderMode,
            design = design,
            visibilityMode = visMode,
        )
        val scale = minOf(1f, ((dockT - hdrBottom - Theme.dp(36f)) / widH).coerceAtLeast(0.2f))
        val center = availMid - Theme.dp(10f)
        canvas.save()
        canvas.translate(0f, center - previewRect.centerY())
        canvas.scale(scale, scale, previewRect.centerX(), previewRect.centerY())
        host.drawWidgetPreview(canvas, draft, previewRect, System.currentTimeMillis())
        canvas.restore()

        val previewNote = when {
            spec.type == "earphones" -> "Auto-hides on Home when no earphones are connected"
            else -> spec.subtitle
        }
        Fonts.applyMono(textPaint, Theme.dp(11f), Theme.dim)
        textPaint.textAlign = Paint.Align.CENTER
        val noteY = (center + widH * scale / 2 + Theme.dp(16f)).coerceAtMost(dockT - Theme.dp(10f))
        canvas.drawText(previewNote, w * 0.5f, noteY, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        // 4. Floating control dock.
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = Theme.bg
        canvas.drawRect(margin, dockT, w - margin, dockB, fillPaint)
        DrawKit.drawCrispBorder(canvas, margin, dockT, w - margin, dockB, Theme.borderPx, Theme.fgStrokePaint)

        val innerL = margin + pad
        val innerR = w - margin - pad
        var cy = dockT + pad

        Fonts.applyPixel(textPaint, Theme.sp(10f), Theme.dim, 0.1f)
        Fonts.drawPixelText(canvas, statusMessage ?: "CUSTOMIZE WIDGET", innerL, cy + Theme.dp(10f), textPaint)
        cy += Theme.dp(22f)

        if (daily) {
            cy = drawSegRow(canvas, "DESIGN", listOf("CLASSIC", "TICKET", "LCD"), design, innerL, cy, innerW, segH) {
                design = it
                statusMessage = null
                invalidate()
            } + segGap
        }
        // Size selector
        val szLabels = spec.supportedSizes.map { it.label.uppercase() }
        val szIdx = spec.supportedSizes.indexOf(chosenSize).coerceAtLeast(0)
        cy = drawSegRow(canvas, "SIZE", szLabels, szIdx, innerL, cy, innerW, segH) { i ->
            chosenSize = spec.supportedSizes[i]
            statusMessage = null
            invalidate()
        } + segGap

        // Background selector
        cy = drawSegRow(canvas, "BACKGROUND", listOf("SOLID", "SOFT", "CLEAR"), bgMode, innerL, cy, innerW, segH) { i ->
            bgMode = i
            statusMessage = null
            invalidate()
        } + segGap

        // Border selector
        cy = drawSegRow(canvas, "BORDER", listOf("CRISP", "SHADOW", "NONE"), borderMode, innerL, cy, innerW, segH) { i ->
            borderMode = i
            statusMessage = null
            invalidate()
        } + segGap

        // Visibility selector
        cy = drawSegRow(canvas, "VISIBILITY", listOf("SUBTLE", "NORMAL", "BOLD"), visMode, innerL, cy, innerW, segH) { i ->
            visMode = i
            statusMessage = null
            invalidate()
        } + segGap

        if (maxPageCount() > 1) {
            val pageOpts = (0 until maxPageCount()).map { "P${it + 1}" }
            cy = drawSegRow(canvas, "PAGE", pageOpts, targetPage, innerL, cy, innerW, segH) { i ->
                targetPage = i
                statusMessage = null
                invalidate()
            } + segGap
        }

        cy += Theme.dp(4f)
        val btnGap = Theme.dp(8f)
        val styleAllW = (innerW - btnGap) * 0.42f
        val leftLabel = if (existingWidget == null) "STYLE ALL" else "REMOVE"

        drawButton(canvas, RectF(innerL, cy, innerL + styleAllW, cy + btnH), leftLabel, filled = false) {
            if (existingWidget != null) {
                host.showActionOverlay(spec.title, listOf(
                    "Remove widget" to {
                        prefs.widgetPlacements = prefs.widgetPlacements.filterNot { it.id == existingWidget.id }
                        host.syncHomeStatusListeners()
                        host.pop()
                    },
                    "Cancel" to {},
                ))
                return@drawButton
            }
            prefs.widgetDefaultBg = bgMode
            prefs.widgetDefaultBorder = borderMode
            prefs.widgetDefaultVis = visMode
            prefs.widgetPlacements = prefs.widgetPlacements.map {
                it.copy(bgMode = bgMode, borderMode = borderMode, visibilityMode = visMode)
            }
            host.syncHomeStatusListeners()
            statusMessage = "APPLIED TO ALL WIDGETS"
            invalidate()
        }

        val saveLabel = if (existingWidget != null) "SAVE CHANGES" else "ADD TO HOME"
        drawButton(canvas, RectF(innerL + styleAllW + btnGap, cy, innerR, cy + btnH), saveLabel, filled = true) {
            if (existingWidget != null) {
                prefs.widgetPlacements = prefs.widgetPlacements.map {
                    if (it.id == existingWidget.id) {
                        it.copy(
                            size = chosenSize,
                            page = targetPage,
                            bgMode = bgMode,
                            borderMode = borderMode,
                            design = design,
                            visibilityMode = visMode,
                        )
                    } else {
                        it
                    }
                }
            } else {
                val id = "${spec.type}_${System.currentTimeMillis()}"
                val next = WidgetPlacement(
                    id = id,
                    type = spec.type,
                    size = chosenSize,
                    page = targetPage,
                    normX = -1f,
                    normY = -1f,
                    bgMode = bgMode,
                    borderMode = borderMode,
                    design = design,
                    visibilityMode = visMode,
                )
                prefs.widgetPlacements = prefs.widgetPlacements + next
            }
            host.syncHomeStatusListeners()
            host.pop()
        }
    }

    private fun drawSegRow(
        canvas: Canvas,
        title: String,
        options: List<String>,
        selectedIdx: Int,
        x: Float,
        topY: Float,
        width: Float,
        segH: Float,
        onSelect: (Int) -> Unit,
    ): Float {
        Fonts.applyPixel(textPaint, Theme.sp(9.5f), Theme.dim, 0.1f)
        Fonts.drawPixelText(canvas, title, x, topY + Theme.dp(11f), textPaint)
        val top = topY + Theme.dp(16f)
        val bot = top + segH
        DrawKit.drawCrispBorder(canvas, x, top, x + width, bot, Theme.borderPx, Theme.fgStrokePaint)

        val segW = width / options.size.coerceAtLeast(1)
        for (i in options.indices) {
            val sl = x + i * segW
            val sr = sl + segW
            val sel = i == selectedIdx
            if (sel) {
                fillPaint.color = Theme.fg
                canvas.drawRect(sl, top, sr, bot, fillPaint)
            } else if (i > 0) {
                canvas.drawLine(sl, top, sl, bot, Theme.fgStrokePaint)
            }
            Fonts.applyPixel(textPaint, Theme.sp(10f), if (sel) Theme.bg else Theme.fg, 0.06f)
            val lw = textPaint.measureText(options[i])
            val fm = textPaint.fontMetrics
            val by = (top + bot) * 0.5f - (fm.ascent + fm.descent) * 0.5f
            Fonts.drawPixelText(canvas, options[i], sl + (segW - lw) * 0.5f, by, textPaint)
            hitZones.add(RectF(sl, top - Theme.dp(3f), sr, bot + Theme.dp(3f)) to { onSelect(i) })
        }
        return bot
    }

    private fun drawButton(
        canvas: Canvas,
        rect: RectF,
        label: String,
        filled: Boolean,
        action: () -> Unit,
    ) {
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = if (filled) Theme.fg else Theme.bg
        canvas.drawRect(rect, fillPaint)
        DrawKit.drawCrispBorder(canvas, rect.left, rect.top, rect.right, rect.bottom, Theme.borderPx, Theme.fgStrokePaint)
        Fonts.applyPixel(textPaint, Theme.sp(11f), if (filled) Theme.bg else Theme.fg, 0.08f)
        val tw = textPaint.measureText(label)
        val fm = textPaint.fontMetrics
        val by = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        Fonts.drawPixelText(canvas, label, rect.centerX() - tw * 0.5f, by, textPaint)
        hitZones.add(RectF(rect) to action)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    moved = true
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    val x = event.x
                    val y = event.y
                    for ((rect, action) in hitZones) {
                        if (rect.contains(x, y)) {
                            action()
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

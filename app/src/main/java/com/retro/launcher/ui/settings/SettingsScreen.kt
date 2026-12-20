package com.retro.launcher.ui.settings

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.text.StaticLayout
import android.text.TextPaint
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import com.retro.launcher.core.ColorsMode
import com.retro.launcher.core.HandCommands
import com.retro.launcher.core.DrawGestureRecognizer
import com.retro.launcher.core.FolderLogoStyle
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.HomeStyles
import com.retro.launcher.core.IconStyle
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.TempUnit
import com.retro.launcher.core.Theme
import com.retro.launcher.core.ThemeCatalog
import com.retro.launcher.core.ThemeSpec
import com.retro.launcher.core.WidgetPlacement
import com.retro.launcher.core.WidgetSize
import com.retro.launcher.data.AppFolders
import com.retro.launcher.data.AppRepo
import com.retro.launcher.data.BatteryHistoryMath
import com.retro.launcher.data.DrawActionCatalog
import com.retro.launcher.data.FileSearchRepo
import com.retro.launcher.data.Zones
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import com.retro.launcher.ui.home.WidgetCatalog
import com.retro.launcher.ui.home.WidgetSpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reusable card-based Canvas Settings screen driven by a List<SettingSection>.
 * Used for GDRetro settings, Apps, Pager settings, Theme picker, Time zones,
 * Hidden apps, Renamed apps, and Weather/Location.
 */
open class CardSettingsScreen(
    context: Context,
    private val host: LauncherHost,
    private val screenTitle: String,
    private val lookPrefs: Prefs? = null,
    private val sectionsProvider: () -> List<SettingSection>,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val bitmapPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private var previewAlignBottom = false
    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVel = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVel = ViewConfiguration.get(context).scaledMaximumFlingVelocity

    private var topInset = 0
    private var bottomInset = 0
    private var scrollYPos = 0f
    private var totalContentH = 0f

    private var sections: List<SettingSection> = emptyList()
    private val backRect = RectF()

    private class HitZone(val rect: RectF, val action: () -> Unit)
    private val hitZones = ArrayList<HitZone>()

    private var velocityTracker: VelocityTracker? = null
    private var dragging = false
    private var suppressTap = false
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f

    open var useBottomPlacementInPreviews: () -> Boolean = { false }

    override fun onTimeTick() { if (sections.any { section -> section.rows.any { it is SettingRow.Nav && it.clockPreview != null } }) invalidate() }

    override fun onShow() {
        previewAlignBottom = useBottomPlacementInPreviews()
        reloadSections()
    }

    override fun onInsetsChanged(topPx: Int, bottomPx: Int) {
        topInset = topPx
        bottomInset = bottomPx
        invalidate()
    }

    override fun onThemeChanged() {
        if (lookPrefs != null) reloadSections() else invalidate()
    }

    fun reloadSections() {
        previewAlignBottom = useBottomPlacementInPreviews()
        val pages = sectionsProvider()
        val look = lookPrefs
        sections = if (look != null && look.hasPreviousLook) {
            listOf(SettingSection("APPEARANCE", listOf(
                SettingRow.Nav("Previous look", { "Restore" }, "Undo the last launcher appearance change.") {
                    look.restoreLook()
                    host.applyThemeAndRefresh()
                    reloadSections()
                }
            ))) + pages
        } else pages
        invalidate()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollYPos = scroller.currY.toFloat().coerceIn(0f, maxScroll())
            postInvalidateOnAnimation()
        }
    }

    private fun headerBottom(): Float = topInset.toFloat() + Theme.dp(54f)

    private fun maxScroll(): Float {
        val visibleH = (height - headerBottom() - bottomInset).coerceAtLeast(1f)
        return max(0f, totalContentH - visibleH)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (sections.isEmpty()) sections = sectionsProvider()

        canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)

        val margin = Theme.screenMarginH
        val cardW = w - margin * 2f
        val pad = Theme.cardPad
        val innerW = cardW - pad * 2f
        val hdrBottom = headerBottom()

        canvas.save()
        canvas.clipRect(0f, hdrBottom, w, h)

        hitZones.clear()
        var y = hdrBottom + Theme.dp(6f) - scrollYPos

        for (secIdx in sections.indices) {
            val sec = sections[secIdx]
            val cardTop = y
            var cy = cardTop + pad

            if (!sec.title.isNullOrEmpty()) {
                Fonts.applyPixel(textPaint, Theme.sectionLabelTextPx, Theme.dim, 0.2f)
                val fm = textPaint.fontMetrics
                val titleH = Theme.dp(24f)
                val base = cy + titleH * 0.45f - (fm.ascent + fm.descent) * 0.5f
                Fonts.drawPixelText(canvas, sec.title.uppercase(), margin + pad, base, textPaint)
                cy += titleH
            }

            for (row in sec.rows) {
                cy = drawRow(canvas, row, margin + pad, cy, innerW)
            }

            val cardBot = cy + pad * 0.6f
            DrawKit.drawCrispBorder(canvas, margin, cardTop, margin + cardW, cardBot, Theme.borderPx, Theme.fgStrokePaint)
            y = cardBot + Theme.cardGap
        }

        totalContentH = (y + scrollYPos) - hdrBottom + Theme.dp(16f)
        canvas.restore()

        // Draw fixed header on top so scrolling cards clip cleanly beneath it
        canvas.drawRect(0f, 0f, w, hdrBottom, Theme.bgPaint)
        DrawKit.drawHeader(canvas, w, topInset, screenTitle, true, textPaint, iconPaint, backRect)
    }

    private fun drawRow(
        canvas: Canvas,
        row: SettingRow,
        x: Float,
        topY: Float,
        innerW: Float,
    ): Float {
        val rowH = Theme.rowHeight
        when (row) {
            is SettingRow.Nav -> {
                if (row.clockPreview != null && row.quickAdd != null) {
                    val end = topY + Theme.dp(90f)
                    if (end < headerBottom() || topY > height) return end
                    val cy = topY + Theme.dp(44f)
                    val right = x + innerW
                    val add = RectF(right - Theme.dp(46f), cy - Theme.dp(22f), right, cy + Theme.dp(22f))
                    val boxW = minOf(innerW * 0.41f, Theme.dp(116f))
                    val boxH = boxW * 0.60f
                    val box = RectF(x, cy - boxH/2, x + boxW, cy + boxH/2)
                    val (vw, vh) = when (row.clockPreview.size) {
                        WidgetSize.COMPACT -> Theme.dp(154f) to Theme.dp(92f)
                        WidgetSize.WIDE -> Theme.dp(310f) to Theme.dp(76f)
                        WidgetSize.LARGE -> Theme.dp(310f) to Theme.dp(140f)
                    }
                    val scale = minOf(box.width()/vw, box.height()/vh)
                    canvas.save()
                    canvas.clipRect(box)
                    canvas.translate(box.centerX()-vw*scale/2, box.centerY()-vh*scale/2)
                    canvas.scale(scale, scale)
                    host.drawWidgetPreview(canvas, row.clockPreview, RectF(0f, 0f, vw, vh), System.currentTimeMillis())
                    canvas.restore()
                    val tx = box.right + Theme.dp(9f)
                    val available = (add.left - tx - Theme.dp(4f)).coerceAtLeast(1f)
                    fun caption(value: String, size: Float, offset: Float, color: Int) {
                        Fonts.applyMono(textPaint, Theme.dp(size), color)
                        textPaint.textAlign = Paint.Align.LEFT
                        textPaint.textSize *= minOf(1f, available / textPaint.measureText(value).coerceAtLeast(1f))
                        canvas.drawText(value, tx, cy + Theme.dp(offset), textPaint)
                    }
                    caption(row.label, 14f, -2f, Theme.fg)
                    caption(row.value(), 11f, 15f, Theme.dim)
                    canvas.drawRect(add, Theme.fgPaint)
                    Fonts.applyMono(textPaint, Theme.dp(24f), Theme.bg)
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(if (row.alreadyAdded) "✓" else "+", add.centerX(), cy - (textPaint.ascent()+textPaint.descent())/2, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    hitZones.add(HitZone(RectF(x, topY, add.left, end), row.onClick))
                    hitZones.add(HitZone(add, row.quickAdd))
                    DrawKit.drawDottedHLine(canvas, x, right, end - Theme.dp(2f), Theme.dottedStep, Theme.fgPaint)
                    return end
                }
                val hasPreview = row.themeSwatch != null || row.stylePreviewId != null || row.homeDesignPreview != null || row.iconStylePreview != null
                if (hasPreview) {
                    val prevRowH = Theme.dp(66f)
                    val endY = topY + prevRowH + Theme.dp(4f)
                    if (endY < headerBottom() || topY > height) return endY
                    val boxW = if (row.homeDesignPreview != null) Theme.dp(36f) else Theme.dp(40f)
                    val boxH = if (row.homeDesignPreview != null) Theme.dp(48f) else Theme.dp(40f)
                    val boxL = x
                    val boxT = topY + (prevRowH - boxH) * 0.5f
                    val boxRect = RectF(boxL, boxT, boxL + boxW, boxT + boxH)

                    val swatch = row.themeSwatch
                    when {
                        swatch != null -> drawThemeSwatchBox(canvas, boxRect, swatch)
                        row.stylePreviewId != null -> HomeStyles.drawThumbnail(canvas, row.stylePreviewId, boxRect, Theme.borderPx)
                        row.homeDesignPreview != null -> RetroPreviewThumbnails.drawHomeDesignThumbnail(canvas, boxRect, row.homeDesignPreview, previewAlignBottom, iconPaint)
                        row.iconStylePreview != null -> RetroPreviewThumbnails.drawIconStyleThumbnail(canvas, boxRect, row.iconStylePreview, bitmapPaint)
                    }

                    val textX = boxL + boxW + Theme.dp(14f)
                    val valStr = row.value()
                    val triSpace = if (row.showChevron) Theme.dp(12f) else 0f
                    val valW = if (valStr.isNotEmpty()) {
                        Fonts.applyMono(textPaint, Theme.rowValueTextPx, Theme.fg)
                        textPaint.measureText(valStr) + triSpace + Theme.dp(8f)
                    } else 0f
                    val availTextW = (x + innerW - textX - valW).coerceAtLeast(40f)

                    Fonts.applyMono(textPaint, Theme.dp(14.5f), Theme.fg)
                    val lY = if (row.helperText.isNullOrEmpty()) {
                        val fm = textPaint.fontMetrics
                        topY + prevRowH * 0.5f - (fm.ascent + fm.descent) * 0.5f
                    } else {
                        topY + prevRowH * 0.40f
                    }
                    canvas.drawText(row.label, textX, lY, textPaint)

                    if (!row.helperText.isNullOrEmpty()) {
                        Fonts.applyMono(textPaint, Theme.dp(10.5f), Theme.dim)
                        val ellHelp = android.text.TextUtils.ellipsize(row.helperText, textPaint, availTextW, android.text.TextUtils.TruncateAt.END).toString()
                        canvas.drawText(ellHelp, textX, topY + prevRowH * 0.72f, textPaint)
                    }

                    if (valStr.isNotEmpty()) {
                        Fonts.applyMono(textPaint, Theme.rowValueTextPx, Theme.fg)
                        textPaint.textAlign = Paint.Align.RIGHT
                        val vFm = textPaint.fontMetrics
                        canvas.drawText(valStr, x + innerW - triSpace, topY + prevRowH * 0.5f - (vFm.ascent + vFm.descent) * 0.5f, textPaint)
                        textPaint.textAlign = Paint.Align.LEFT
                    }

                    if (row.showChevron) {
                        iconPaint.style = Paint.Style.FILL
                        iconPaint.color = Theme.dim
                        Fonts.drawPixelTriangleRight(canvas, x + innerW, topY + prevRowH * 0.5f, Theme.dp(5f), iconPaint)
                    }

                    DrawKit.drawDottedHLine(canvas, x, x + innerW, endY - Theme.dp(2f), Theme.dottedStep, Theme.fgPaint)
                    hitZones.add(HitZone(RectF(x - Theme.cardPad, topY, x + innerW + Theme.cardPad, endY), row.onClick))
                    return endY
                }

                val cy = topY + rowH * 0.5f
                Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
                val fm = textPaint.fontMetrics
                val base = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(row.label, x, base, textPaint)

                val valStr = row.value()
                Fonts.applyMono(textPaint, Theme.rowValueTextPx, Theme.dim)
                textPaint.textAlign = Paint.Align.RIGHT
                val vFm = textPaint.fontMetrics
                val vBase = cy - (vFm.ascent + vFm.descent) * 0.5f
                val triSpace = if (row.showChevron) Theme.dp(12f) else 0f
                if (valStr.isNotEmpty()) {
                    canvas.drawText(valStr, x + innerW - triSpace, vBase, textPaint)
                }
                textPaint.textAlign = Paint.Align.LEFT

                if (row.showChevron) {
                    iconPaint.color = Theme.dim
                    Fonts.drawPixelTriangleRight(canvas, x + innerW, cy, Theme.dp(5f), iconPaint)
                }

                var endY = topY + rowH
                row.helperText?.let { help ->
                    endY = drawHelperText(canvas, help, x, endY - Theme.dp(4f), innerW)
                }
                hitZones.add(HitZone(RectF(x - Theme.cardPad, topY, x + innerW + Theme.cardPad, endY), row.onClick))
                return endY
            }

            is SettingRow.Segmented -> {
                val labelH = Theme.dp(28f)
                Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
                val fm = textPaint.fontMetrics
                val base = topY + labelH * 0.55f - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(row.label, x, base, textPaint)

                val segTop = topY + labelH + Theme.dp(6f)
                val segH = Theme.segHeight
                val gap = Theme.segGap
                val count = row.options.size.coerceAtLeast(1)
                val btnW = (innerW - gap * (count - 1)) / count
                val sel = row.selectedIndex()

                for (i in 0 until count) {
                    val bl = x + i * (btnW + gap)
                    val br = bl + btnW
                    val bb = segTop + segH
                    val isSel = (i == sel)
                    if (isSel) {
                        canvas.drawRect(bl, segTop, br, bb, Theme.fillPaint)
                        Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.ink)
                    } else {
                        DrawKit.drawCrispBorder(canvas, bl, segTop, br, bb, Theme.borderPx, Theme.fgStrokePaint)
                        Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.fg)
                    }
                    textPaint.textAlign = Paint.Align.CENTER
                    val bFm = textPaint.fontMetrics
                    val bBase = segTop + segH * 0.5f - (bFm.ascent + bFm.descent) * 0.5f
                    Fonts.drawPixelText(canvas, row.options[i], (bl + br) * 0.5f, bBase, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT

                    val idx = i
                    hitZones.add(HitZone(RectF(bl, segTop - Theme.dp(4f), br, bb + Theme.dp(6f))) {
                        row.onSelect(idx)
                        invalidate()
                    })
                }
                var endY = segTop + segH + Theme.dp(14f)
                row.helperText?.let { help ->
                    endY = drawHelperText(canvas, help, x, endY - Theme.dp(4f), innerW)
                }
                return endY
            }

            is SettingRow.Stepper -> {
                val labelH = Theme.dp(28f)
                val current = row.value().coerceIn(row.min, row.max)
                Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
                val fm = textPaint.fontMetrics
                val base = topY + labelH * 0.55f - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(row.label, x, base, textPaint)

                // Current value top-right in dim
                Fonts.applyMono(textPaint, Theme.rowValueTextPx, Theme.dim)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(current.toString(), x + innerW, base, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                val ctrlTop = topY + labelH + Theme.dp(6f)
                val btnSz = Theme.stepperBtnSize
                val cellCount = (row.max - row.min).coerceAtLeast(1)
                val outerGap = Theme.dp(8f)
                val cellsAreaW = innerW - btnSz * 2f - outerGap * 2f
                val cellGap = Theme.stepperCellGap
                val cellW = ((cellsAreaW - cellGap * (cellCount - 1)) / cellCount)
                val cellH = Theme.stepperCellSize
                val cellTop = ctrlTop + (btnSz - cellH) * 0.5f

                // "-" button
                val minusRect = RectF(x, ctrlTop, x + btnSz, ctrlTop + btnSz)
                DrawKit.drawCrispBorder(canvas, minusRect.left, minusRect.top, minusRect.right, minusRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
                drawCenteredGlyph(canvas, minusRect, "-")
                hitZones.add(HitZone(RectF(minusRect.left - Theme.dp(4f), minusRect.top - Theme.dp(4f), minusRect.right + Theme.dp(4f), minusRect.bottom + Theme.dp(6f))) {
                    if (current > row.min) {
                        row.onChange(current - 1)
                        invalidate()
                    }
                })

                // 10 stepper cells
                var cx = x + btnSz + outerGap
                for (i in 0 until cellCount) {
                    val stepVal = row.min + i + 1
                    val cl = cx
                    val cr = cl + cellW
                    val cb = cellTop + cellH
                    if (current >= stepVal) {
                        canvas.drawRect(cl, cellTop, cr, cb, Theme.fillPaint)
                    } else {
                        DrawKit.drawCrispBorder(canvas, cl, cellTop, cr, cb, Theme.borderPx, Theme.fgStrokePaint)
                    }
                    val target = if (current == stepVal) stepVal - 1 else stepVal
                    hitZones.add(HitZone(RectF(cl, ctrlTop - Theme.dp(4f), cr + cellGap, ctrlTop + btnSz + Theme.dp(6f))) {
                        row.onChange(target.coerceIn(row.min, row.max))
                        invalidate()
                    })
                    cx += cellW + cellGap
                }

                // "+" button
                val plusRect = RectF(x + innerW - btnSz, ctrlTop, x + innerW, ctrlTop + btnSz)
                DrawKit.drawCrispBorder(canvas, plusRect.left, plusRect.top, plusRect.right, plusRect.bottom, Theme.borderPx, Theme.fgStrokePaint)
                drawCenteredGlyph(canvas, plusRect, "+")
                hitZones.add(HitZone(RectF(plusRect.left - Theme.dp(4f), plusRect.top - Theme.dp(4f), plusRect.right + Theme.dp(4f), plusRect.bottom + Theme.dp(6f))) {
                    if (current < row.max) {
                        row.onChange(current + 1)
                        invalidate()
                    }
                })

                var endY = ctrlTop + btnSz + Theme.dp(14f)
                row.helperText?.let { help ->
                    endY = drawHelperText(canvas, help, x, endY - Theme.dp(4f), innerW)
                }
                return endY
            }

            is SettingRow.Toggle -> {
                val cy = topY + rowH * 0.5f
                Fonts.applyMono(textPaint, Theme.rowLabelTextPx, Theme.fg)
                val fm = textPaint.fontMetrics
                val base = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(row.label, x, base, textPaint)

                val isOn = row.checked()
                val tw = Theme.toggleW
                val th = Theme.toggleH
                val tl = x + innerW - tw
                val tt = cy - th * 0.5f
                val tr = x + innerW
                val tb = tt + th
                if (isOn) {
                    canvas.drawRect(tl, tt, tr, tb, Theme.fillPaint)
                    Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.ink)
                } else {
                    DrawKit.drawCrispBorder(canvas, tl, tt, tr, tb, Theme.borderPx, Theme.fgStrokePaint)
                    Fonts.applyPixel(textPaint, Theme.pixelBtnTextPx, Theme.fg)
                }
                textPaint.textAlign = Paint.Align.CENTER
                val bFm = textPaint.fontMetrics
                val bBase = cy - (bFm.ascent + bFm.descent) * 0.5f
                Fonts.drawPixelText(canvas, if (isOn) row.onLabel else row.offLabel, (tl + tr) * 0.5f, bBase, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                var endY = topY + rowH
                row.helperText?.let { help ->
                    endY = drawHelperText(canvas, help, x, endY - Theme.dp(2f), innerW)
                }
                hitZones.add(HitZone(RectF(x - Theme.cardPad, topY, x + innerW + Theme.cardPad, topY + rowH)) {
                    row.onToggle(!isOn)
                    invalidate()
                })
                return endY
            }
        }
    }

    private fun drawCenteredGlyph(canvas: Canvas, rect: RectF, text: String) {
        Fonts.applyMono(textPaint, Theme.dp(17f), Theme.fg)
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val base = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, rect.centerX(), base, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawThemeSwatchBox(canvas: Canvas, r: RectF, spec: ThemeSpec) {
        if (spec.homeDesign.isStudio || spec in ThemeCatalog.featuredThemes) {
            HomeStyles.drawThumbnail(canvas, requireNotNull(spec.pairedBackdropId), r, Theme.borderPx, spec)
            return
        }
        iconPaint.style = Paint.Style.FILL
        iconPaint.color = spec.fg
        canvas.drawRect(r, iconPaint)

        // Subtle pixel dither dots over outer swatch matching organizer LCD grid
        iconPaint.color = spec.fillDot
        val step = Theme.dp(3f).coerceAtLeast(3f)
        var py = r.top + 2f
        while (py < r.bottom - 2f) {
            var px = r.left + 2f
            while (px < r.right - 2f) {
                canvas.drawRect(px, py, px + 1.5f, py + 1.5f, iconPaint)
                px += step
            }
            py += step
        }

        // Crisp center ink square
        val inset = r.width() * 0.28f
        iconPaint.color = spec.ink
        canvas.drawRect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset, iconPaint)

        DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
    }

    private fun drawHelperText(canvas: Canvas, text: String, x: Float, topY: Float, maxW: Float): Float {
        Fonts.applyMono(textPaint, Theme.helperTextPx, Theme.dim)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, maxW.roundToInt().coerceAtLeast(10))
            .setLineSpacing(0f, 1.35f)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, topY)
        layout.draw(canvas)
        canvas.restore()
        return topY + layout.height + Theme.dp(14f)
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
                    if (y >= headerBottom()) {
                        for (i in hitZones.indices.reversed()) {
                            if (hitZones[i].rect.contains(x, y)) {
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

/**
 * Factory for GDRetro settings and all settings sub-screens.
 */
object SettingsScreens {
    fun welcome(context: Context, host: LauncherHost, prefs: Prefs, repo: AppRepo) =
        CardSettingsScreen(context, host, "GDRetro  /  3.1") {
            listOf(
                SettingSection("MAKE IT YOURS", listOf(
                    SettingRow.Nav("Choose a look", { Theme.activeSpec.label },
                        "Try a complete theme or the classic LCD.") {
                        host.push(themePicker(context, host, prefs, repo))
                    },
                    SettingRow.Nav("Choose Home apps", { "Edit" }, "Hold an app to rearrange it in edit mode.") {
                        host.push(com.retro.launcher.ui.essentials.EssentialsScreen(context, host, repo, targetPage = 0))
                    },
                    SettingRow.Nav("Try drawing", { "Practice" },
                        "Draw a letter in empty Home space. Try P for Phone.") {
                        host.push(DrawGesturePadScreen(context, host, prefs, repo, null))
                    },
                )),
                SettingSection("YOUR DEVICE", listOf(
                    SettingRow.Nav("Restore a setup", { "Open file" }, "Only open backups you trust.") { host.pickSetup(false) },
                    SettingRow.Nav("Default launcher", { if (host.isDefaultLauncher()) "GDRetro" else "Choose" },
                        "Optional. You can change this later in Android settings.") { host.requestDefaultLauncher() },
                    SettingRow.Nav("Go to Home", { "Start" }, "Open the gear to change any setting later.") { host.popToRoot() },
                )),
            )
        }

    private fun handSettings(context: Context, host: LauncherHost, prefs: Prefs, repo: AppRepo): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        fun label(target: String?): String = when (HandCommands.action(target)) {
            null -> "Off"
            HandCommands.Action.APP -> repo.findByKey(target)?.displayLabel?.take(13) ?: "Missing app"
            else -> HandCommands.action(target)!!.label
        }
        fun pick(key: String?) {
            val current = if (key == null) prefs.qrApp else prefs.handBindings[key]
            fun save(value: String?) {
                if (key == null) prefs.qrApp = value
                else {
                    val next = prefs.handBindings.toMutableMap()
                    if (value == null) next.remove(key) else next[key] = value
                    prefs.handBindings = next
                }
                host.pop()
            }
            fun choice(name: String, value: String?) =
                SettingRow.Nav(name, { if (current == value) "Active" else "" }, showChevron = false) { save(value) }
            host.push(CardSettingsScreen(context, host, key?.let { HandCommands.title(it) } ?: "QR shortcut") {
                val actions = mutableListOf(choice(if (key?.contains('+') == true) "Remove sequence" else "Off", null))
                if (key != null) {
                    HandCommands.Action.entries.filterNot { it == HandCommands.Action.APP }.forEach {
                        actions.add(choice(it.label, it.name))
                    }
                }
                listOf(SettingSection("ACTION", actions),
                    SettingSection("OPEN APP", repo.allAppsSorted().map { choice(it.displayLabel, it.key) }))
            })
        }

        screen = CardSettingsScreen(context, host, "Hand gestures") {
            val bindings = prefs.handBindings
            val combos = bindings.keys.filter { '+' in it }
            val reserved = combos.map { it.substringBefore('+') }.toSet()
            val singles = HandCommands.gestures.map { (key, name) ->
                if (key in reserved) SettingRow.Nav(name, { "First pose" },
                    "Remove sequences starting with this pose to use it alone.", showChevron = false) {}
                else SettingRow.Nav(name, { label(bindings[key]) }) { pick(key) }
            }
            val custom = mutableListOf<SettingRow>(SettingRow.Nav("Add sequence", { "+" },
                "Choose an unused first pose, then a different pose. Hold each for half a second after READY.") {
                val starts = HandCommands.poses.keys.filter { first ->
                    first !in bindings && HandCommands.poses.keys.any { it != first && "$first+$it" !in bindings }
                }
                if (starts.isEmpty()) {
                    android.widget.Toast.makeText(context,"Set a pose to Off to free it for a sequence",android.widget.Toast.LENGTH_LONG).show()
                } else host.showActionOverlay("First pose", starts.map { first ->
                    HandCommands.title(first) to {
                        val ends = HandCommands.poses.keys.filter { it != first && "$first+$it" !in bindings }
                        host.showActionOverlay("Second pose", ends.map { second ->
                            HandCommands.title(second) to { pick("$first+$second") }
                        })
                    }
                })
            })
            combos.forEach { key ->
                custom.add(SettingRow.Nav(HandCommands.title(key), { "Edit" }, label(bindings[key])) { pick(key) })
            }
            listOf(
                SettingSection("OFFLINE  /  FRONT CAMERA", listOf(
                    SettingRow.Toggle("Show HAND on Home", checked = { prefs.handButtonEnabled },
                        helperText = "Tap HAND to start. Stops on touch, leaving Home or 12 seconds of inactivity. No frames saved.",
                        onToggle = { prefs.handButtonEnabled = it }),
                    SettingRow.Nav("Hold palm for READY", { "" },
                        "Use one swipe or hold a pose. Lower your hand between commands. I love you uses thumb, index and little finger.",
                        showChevron = false) {}
                )),
                SettingSection("QR SHORTCUT", listOf(
                    SettingRow.Nav("Open app", { label(prefs.qrApp) },
                        "Hold a QR still with HAND on. UPI details go to your chosen app. Verify the payee and amount before confirming.") { pick(null) },
                    SettingRow.Toggle("UPI codes only", checked = { prefs.qrPaymentsOnly },
                        helperText = "Other QR codes only open the app when this is off. Choose Off under Open app to disable scanning.",
                        onToggle = { prefs.qrPaymentsOnly = it })
                )),
                SettingSection("GESTURES  /  TAP TO ASSIGN", singles),
                SettingSection("CUSTOM SEQUENCES", custom),
                SettingSection("DEFAULTS", listOf(SettingRow.Nav("Reset actions", { "Reset" }) {
                    host.showActionOverlay("Reset gestures?", listOf(
                        "Restore default gestures" to {
                            prefs.handBindings = HandCommands.defaults
                            screen.reloadSections()
                        }, "Cancel" to {}
                    ))
                }))
            )
        }
        return screen
    }

    fun backups(context: Context, host: LauncherHost) =
        CardSettingsScreen(context, host, "Backup & restore") {
            listOf(SettingSection("LOCAL FILES", listOf(
                SettingRow.Nav("Save setup", { "Export" },
                    "Includes Home apps, folders, themes, gestures, notes and the active Home photo. Keep the unencrypted file private.") {
                    host.pickSetup(true)
                },
                SettingRow.Nav("Restore setup", { "Import" },
                    "Review before replacing your setup. Apps, permissions, focus code and activity history stay on this device.") {
                    host.pickSetup(false)
                },
            )))
        }

    fun main(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
        appRepo: AppRepo,
        onOpenEssentials: (Int) -> Unit,
        onWeatherChanged: () -> Unit,
        section: String? = null,
    ): CardSettingsScreen {
        if (section == null) return CardSettingsScreen(context, host, "GDRetro  /  3.1") {
            fun open(name: String) = host.push(main(context, host, prefs, appRepo, onOpenEssentials, onWeatherChanged, name))
            listOf(
                SettingSection("LOOK", listOf(
                    SettingRow.Nav("Theme", { Theme.activeSpec.label }, themeSwatch = Theme.activeSpec) {
                        host.push(themePicker(context, host, prefs, appRepo))
                    },
                    SettingRow.Nav("Colour lab", { "3 mixes" }) { host.push(PaletteScreen(context, host, prefs)) },
                    SettingRow.Nav("Home layout", { Theme.homeDesign.label }) { host.push(homeDesignPicker(context, host, prefs, appRepo)) },
                    SettingRow.Nav("Home & Lock style", { HomeStyles.find(prefs.homeStyleId).label }) { host.push(homeStylePicker(context, host, prefs)) },
                    SettingRow.Nav("Icon style", { prefs.iconStyle.label }) { host.push(iconStylePicker(context, host, prefs)) },
                    SettingRow.Nav("Display", { "Light & tint" }) { open("Display") },
                )),
                SettingSection("HOME", listOf(
                    SettingRow.Nav("Apps & pages", { if (prefs.appDrawerEnabled) "Drawer" else "Library" }) { open("Home") },
                    SettingRow.Nav("Widgets", { prefs.widgetPlacements.size.toString() }) { host.push(widgets(context, host, prefs)) },
                    SettingRow.Nav("Hand gestures", { if (prefs.handButtonEnabled) "Enabled" else "Off" }) {
                        host.push(handSettings(context, host, prefs, appRepo))
                    },
                    SettingRow.Nav("Draw board", { if (prefs.drawPadEnabled) "On" else "Off" }) { host.push(drawBoardSettings(context, host, prefs, appRepo)) },
                    SettingRow.Nav("Search", { "Apps & files" }) { open("Search") },
                    SettingRow.Nav("Backup & restore", { "Local" }) { host.push(backups(context, host)) },
                )),
                SettingSection("DEVICE", listOf(
                    SettingRow.Nav("Access & launcher", { "Manage" }) { open("Access") },
                    SettingRow.Nav("Time & weather", { "Region" }) { open("Region") },
                    SettingRow.Nav("Battery & insights", { "Details" }) { open("Battery") },
                    SettingRow.Nav("Quick setup", { "Guide" }) { host.push(welcome(context, host, prefs, appRepo)) },
                    SettingRow.Nav("About", { "3.1" }) { open("About") },
                )),
            )
        }

        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, section, prefs.takeIf { section == "Display" }) {
            val homeRows = ArrayList<SettingRow>()
            homeRows.add(
                SettingRow.Nav(
                    label = "Apps",
                    value = { "${appRepo.essentialsApps().size} on Home" },
                    onClick = { host.push(apps(context, host, prefs, appRepo, onOpenEssentials)) },
                ),
            )
            homeRows.add(
                SettingRow.Segmented(
                    label = "Apps position",
                    options = listOf("TOP", "BOTTOM"),
                    selectedIndex = { if (prefs.homeAppsAlignBottom) 1 else 0 },
                    onSelect = { idx ->
                        prefs.rememberLook()
                        prefs.homeAppsAlignBottom = (idx == 1)
                    },
                ),
            )
            homeRows.add(
                SettingRow.Toggle(
                    label = "Home edit",
                    onLabel = "ON",
                    offLabel = "OFF",
                    checked = { prefs.homeEditEnabled },
                    helperText = "On: drag widgets into empty spaces & reorder Home items.",
                    onToggle = { enabled -> prefs.homeEditEnabled = enabled },
                ),
            )
            homeRows.add(
                SettingRow.Nav(
                    label = "Draw board",
                    value = { if (prefs.drawPadEnabled) "${prefs.drawShortcuts.size} letters" else "Off" },
                    helperText = "Draw P (Phone), W, C, I in empty Home space to open apps without icons.",
                    onClick = { host.push(drawBoardSettings(context, host, prefs, appRepo)) },
                ),
            )
            homeRows.add(
                SettingRow.Nav(
                    label = "Widgets",
                    value = {
                        val n = prefs.widgetPlacements.size
                        if (n == 0) "None" else "$n active"
                    },
                    onClick = { host.push(widgets(context, host, prefs)) },
                ),
            )
            homeRows.add(
                SettingRow.Toggle(
                    label = "Home tabs",
                    onLabel = "MULTI",
                    offLabel = "SINGLE",
                    checked = { prefs.multiPageEnabled },
                    helperText = "Swipe left and right across multiple Home pages for widgets and extra apps.",
                    onToggle = { enabled ->
                        prefs.multiPageEnabled = enabled
                        screen.reloadSections()
                    },
                ),
            )
            if (prefs.multiPageEnabled) {
                homeRows.add(
                    SettingRow.Stepper(
                        label = "Pages",
                        min = 2,
                        max = 5,
                        value = { prefs.homePageCount },
                        onChange = { v -> prefs.homePageCount = v },
                    ),
                )
                homeRows.add(
                    SettingRow.Nav(
                        label = "Arrange tabs",
                        value = { "${prefs.homePageCount} tabs" },
                        helperText = "Unlock & drag tabs to reorder (auto-saves & locks).",
                        onClick = { host.push(HomeTabsScreen(context, host, prefs, appRepo)) },
                    ),
                )
            }
            homeRows.add(
                SettingRow.Toggle(
                    label = "App drawer",
                    onLabel = "ON",
                    offLabel = "OFF",
                    checked = { prefs.appDrawerEnabled },
                    helperText = "Off: hides the Apps drawer and opens faded monochrome Category Folders on a rightmost swipe.",
                    onToggle = { enabled -> prefs.appDrawerEnabled = enabled },
                ),
            )
            homeRows.add(
                SettingRow.Nav(
                    label = "App library",
                    value = { "${prefs.appLibraryCols} col · ${prefs.appLibraryLogoStyle.label}" },
                    onClick = { host.push(appLibrary(context, host, prefs, appRepo)) },
                ),
            )
            val pages = listOf(
            SettingSection(
                "SCREEN",
                listOf(
                    SettingRow.Toggle("Short transitions", checked = { prefs.motion },
                        onToggle = { prefs.motion = it }),
                    SettingRow.Segmented(
                        label = "Colors",
                        options = listOf("LIGHT", "DARK", "FOLLOW SUN"),
                        selectedIndex = {
                            when (prefs.colorsMode) {
                                ColorsMode.LIGHT -> 0
                                ColorsMode.DARK -> 1
                                ColorsMode.FOLLOW_SUN -> 2
                            }
                        },
                        onSelect = { idx ->
                            prefs.rememberLook()
                            prefs.colorsMode = when (idx) {
                                0 -> ColorsMode.LIGHT
                                1 -> ColorsMode.DARK
                                else -> ColorsMode.FOLLOW_SUN
                            }
                            host.applyThemeAndRefresh()
                        },
                    ),
                    SettingRow.Stepper(
                        label = "Tint",
                        min = 0,
                        max = 10,
                        value = { prefs.tint },
                        onChange = { v ->
                            prefs.rememberLook()
                            prefs.tint = v
                            host.applyThemeAndRefresh()
                        },
                    ),
                    SettingRow.Stepper(
                        label = "Contrast",
                        min = 0,
                        max = 10,
                        value = { prefs.contrast },
                        onChange = { v ->
                            prefs.rememberLook()
                            prefs.contrast = v
                            host.applyThemeAndRefresh()
                        },
                    ),
                    SettingRow.Toggle(
                        label = "Notification bar",
                        onLabel = "SHOWN",
                        offLabel = "HIDDEN",
                        checked = { prefs.notificationBarShown },
                        onToggle = { shown ->
                            prefs.notificationBarShown = shown
                            host.applyNotificationBar()
                        },
                    ),
                ),
            ),
            SettingSection(
                "HOME",
                homeRows,
            ),
            SettingSection(
                "ACCESS",
                listOf(
                    SettingRow.Nav("Bluetooth", { "Manage" },
                        "For connected accessory status and battery levels.") { host.requestBluetoothPermission() },
                    SettingRow.Nav("Screen time", { "Manage" },
                        "Usage access enables the screen time widget and insights.") { host.openUsageAccessSettings() },
                    SettingRow.Nav(
                        label = "Focus",
                        value = { if (prefs.focusCode.isEmpty()) "Code off" else "Code set" },
                        onClick = {
                            host.showInputOverlay(
                                title = "Focus code",
                                hint = "Numeric code (optional)",
                                initial = prefs.focusCode,
                                numericOnly = true,
                                allowEmpty = true,
                            ) { code ->
                                prefs.focusCode = code
                            }
                        },
                    ),
                    SettingRow.Nav(
                        label = "Pager",
                        value = { if (prefs.pagerEnabled) "On" else "Off" },
                        onClick = { host.push(pager(context, host, prefs)) },
                    ),
                    SettingRow.Nav(
                        label = "Media & notification",
                        value = { if (host.isNotificationListenerEnabled()) "Allowed" else "Allow" },
                        helperText = "Needed for Dynamic Island media controls & Pager.",
                        onClick = { host.openNotificationListenerSettings() },
                    ),
                    SettingRow.Nav(
                        label = "Health Connect",
                        value = { if (host.hasHealthPermission()) "Connected" else "Connect" },
                        helperText = "Steps, calories burned & sleep from Samsung Health / Health Connect.",
                        onClick = { host.requestHealthPermissions() },
                    ),
                    SettingRow.Nav(
                        label = "Default launcher",
                        value = { host.currentDefaultLauncherLabel() },
                        onClick = {
                            if (host.isDefaultLauncher()) {
                                host.openDefaultHomeSettings()
                            } else {
                                host.requestDefaultLauncher()
                            }
                        },
                    ),
                    SettingRow.Nav(
                        label = "Original launcher",
                        value = { host.otherLaunchers().firstOrNull()?.label ?: "Home settings" },
                        helperText = "Switch default Home app back or open your previous launcher.",
                        onClick = {
                            val others = host.otherLaunchers()
                            if (others.isEmpty()) {
                                host.openDefaultHomeSettings()
                            } else {
                                val actions = ArrayList<Pair<String, () -> Unit>>()
                                actions.add("Switch default Home app" to { host.openDefaultHomeSettings() })
                                for (o in others) {
                                    actions.add("Open ${o.label} once" to { host.launchHomeComponent(o.component) })
                                }
                                host.showActionOverlay("Original launcher", actions)
                            }
                        },
                    ),
                ),
            ),
            SettingSection(
                "SEARCH",
                listOfNotNull(
                    SettingRow.Toggle(
                        label = "Home screen search",
                        onLabel = "ON",
                        offLabel = "OFF",
                        checked = { prefs.homeSearchEnabled },
                        onToggle = { enabled -> prefs.homeSearchEnabled = enabled },
                    ),
                    SettingRow.Toggle(
                        label = "Apps menu search",
                        onLabel = "ON",
                        offLabel = "OFF",
                        checked = { prefs.drawerSearchEnabled },
                        onToggle = { enabled -> prefs.drawerSearchEnabled = enabled },
                    ),
                    SettingRow.Toggle(
                        label = "Search files on Home",
                        onLabel = "ON",
                        offLabel = "OFF",
                        checked = { prefs.searchFilesEnabled },
                        helperText = if (prefs.searchFilesEnabled && !FileSearchRepo.hasAllFilesAccess()) {
                            "All files access needed to include PDFs, docs & downloads."
                        } else {
                            "Include device files alongside apps when searching from Home."
                        },
                        onToggle = { enabled ->
                            prefs.searchFilesEnabled = enabled

                            screen.reloadSections()
                        },
                    ),
                    if (prefs.searchFilesEnabled) {
                        SettingRow.Nav(
                            label = "All files access",
                            value = { if (FileSearchRepo.hasAllFilesAccess()) "Allowed" else "Allow" },
                            onClick = { FileSearchRepo.openAllFilesAccessSettings(context) },
                        )
                    } else null,
                ),
            ),
            SettingSection(
                "REGION",
                listOf(
                    SettingRow.Nav(
                        label = "Time zones",
                        value = { Zones.summary(prefs) },
                        onClick = { host.push(timeZones(context, host, prefs)) },
                    ),
                    SettingRow.Segmented(
                        label = "Temperature",
                        options = listOf("BOTH", "°C", "°F"),
                        selectedIndex = {
                            when (prefs.tempUnit) {
                                TempUnit.BOTH -> 0
                                TempUnit.C -> 1
                                TempUnit.F -> 2
                            }
                        },
                        onSelect = { idx ->
                            prefs.tempUnit = when (idx) {
                                0 -> TempUnit.BOTH
                                1 -> TempUnit.C
                                else -> TempUnit.F
                            }
                        },
                    ),
                    SettingRow.Nav(
                        label = "Weather",
                        value = {
                            if (!prefs.weatherEnabled) "Off"
                            else String.format(java.util.Locale.US, "%.2f, %.2f", prefs.weatherLat, prefs.weatherLon)
                        },
                        onClick = { host.push(weather(context, host, prefs, onWeatherChanged)) },
                    ),
                    SettingRow.Toggle(
                        label = "Phone temp",
                        onLabel = "ON",
                        offLabel = "OFF",
                        checked = { prefs.showPhoneTemp },
                        helperText = "Show phone battery temperature beside weather on Home.",
                        onToggle = { enabled ->
                            prefs.showPhoneTemp = enabled
                            host.syncHomeStatusListeners()
                        },
                    ),
                ),
            ),
            SettingSection(
                "BATTERY & INSIGHTS",
                listOf(
                    SettingRow.Nav(
                        label = "Rated capacity",
                        value = { if (prefs.batteryRatedCapMah > 0) "${prefs.batteryRatedCapMah} mAh" else "Auto" },
                        helperText = "Factory rated battery capacity in mAh (e.g. 3880) used to compute Battery Health %.",
                        onClick = {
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
                                screen.reloadSections()
                            }
                        },
                    ),
                    SettingRow.Nav(
                        label = "First turned on",
                        value = { prefs.batteryStartDate.ifEmpty { "Not set" } },
                        helperText = "Date phone was first turned on (YYYY-MM-DD or DD/MM/YYYY) to show battery age.",
                        onClick = {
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
                                screen.reloadSections()
                            }
                        },
                    ),
                ),
            ),
            SettingSection(
                "ABOUT",
                listOf(
                    SettingRow.Nav(
                        label = "Version",
                        value = {
                            runCatching {
                                @Suppress("DEPRECATION")
                                context.packageManager.getPackageInfo(context.packageName, 0).versionName
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.0"
                        },
                        showChevron = false,
                        onClick = {},
                    ),
                    SettingRow.Nav(
                        label = "Made by GenDecoded",
                        value = { "gendecoded.com" },
                        showChevron = true,
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://gendecoded.com"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        },
                    ),
                ),
            ),
            )
            val target = when (section) {
                "Display" -> "SCREEN"
                "Battery" -> "BATTERY & INSIGHTS"
                else -> section.uppercase()
            }
            pages.filter { it.title == target }
        }
        return screen
    }

    fun widgets(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
    ): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        var tab = 0
        var page = 0
        screen = CardSettingsScreen(context, host, "Widgets") {
            val active = prefs.widgetPlacements
            val pageMax = if (prefs.multiPageEnabled) prefs.homePageCount else 1

            fun saveActive(next: List<WidgetPlacement>) {
                prefs.widgetPlacements = next
                host.syncHomeStatusListeners()
                screen.reloadSections()
            }

            fun applyStyleToAll(bg: Int = prefs.widgetDefaultBg, bd: Int = prefs.widgetDefaultBorder, vis: Int = prefs.widgetDefaultVis) {
                prefs.widgetDefaultBg = bg
                prefs.widgetDefaultBorder = bd
                prefs.widgetDefaultVis = vis
                val updated = active.map { it.copy(bgMode = bg, borderMode = bd, visibilityMode = vis) }
                saveActive(updated)
            }

            val sections = ArrayList<SettingSection>()
            val controls = mutableListOf<SettingRow>(
                SettingRow.Segmented("Collection", listOf("DAILY", "CLOCKS", "WORLD", "EDIT"), { tab },
                    onSelect = { tab = it; screen.reloadSections() })
            )
            if (tab != 3 && pageMax > 1) {
                controls.add(SettingRow.Segmented("Add to page", (1..pageMax).map { "P$it" }, { page },
                    onSelect = { page = it; screen.reloadSections() }))
            }
            sections.add(SettingSection("WIDGETS · ${active.size} SAVED", controls))
            if (tab != 3) {
                val faces = when (tab) {
                    0 -> WidgetCatalog.daily
                    1 -> WidgetCatalog.clocks.take(16)
                    else -> WidgetCatalog.clocks.drop(16)
                }
                sections.add(SettingSection("TAP TO CUSTOMIZE  ·  + TO ADD", faces.map { spec ->
                    val draft = WidgetPlacement("preview", spec.type, spec.supportedSizes.first(), page,
                        bgMode = prefs.widgetDefaultBg, borderMode = prefs.widgetDefaultBorder,
                        visibilityMode = prefs.widgetDefaultVis)
                    val existing = active.firstOrNull { it.type == spec.type && it.page == page }
                    SettingRow.Nav(spec.title, { if (existing == null) "Customize" else "On page ${page+1}" },
                        clockPreview = existing ?: draft, alreadyAdded = existing != null,
                        quickAdd = {
                            if (existing == null) {
                                saveActive(active + draft.copy(id = "${spec.type}_${System.currentTimeMillis()}"))
                                android.widget.Toast.makeText(context, "Added ${spec.title} to page ${page+1}", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                host.push(WidgetPreviewScreen(context, host, prefs, spec, existingWidget = existing))
                            }
                        },
                        onClick = { host.push(WidgetPreviewScreen(context, host, prefs, spec, existingWidget = existing, initialPage = page)) })
                }))
                return@CardSettingsScreen sections
            }
            sections.add(
                SettingSection(
                    "STYLE ALL WIDGETS",
                    listOf(
                        SettingRow.Segmented(
                            label = "Background",
                            options = listOf("SOLID", "SOFT", "CLEAR"),
                            selectedIndex = { prefs.widgetDefaultBg },
                            onSelect = { idx -> applyStyleToAll(bg = idx) },
                        ),
                        SettingRow.Segmented(
                            label = "Border",
                            options = listOf("CRISP", "SHADOW", "NONE"),
                            selectedIndex = { prefs.widgetDefaultBorder },
                            onSelect = { idx -> applyStyleToAll(bd = idx) },
                        ),
                        SettingRow.Segmented(
                            label = "Visibility",
                            options = listOf("SUBTLE", "NORMAL", "BOLD"),
                            selectedIndex = { prefs.widgetDefaultVis },
                            onSelect = { idx -> applyStyleToAll(vis = idx) },
                        ),
                    ),
                ),
            )
            if (active.isNotEmpty()) {
                sections.add(
                    SettingSection(
                        "ACTIVE ON HOME",
                        active.mapIndexed { idx, w ->
                            val spec = WidgetCatalog.find(w.type)
                            val title = spec?.title ?: w.type
                            val allowed = spec?.supportedSizes ?: listOf(WidgetSize.WIDE)
                            SettingRow.Nav(
                                label = title,
                                value = { "P${w.page + 1} · ${w.size.label}" },
                                showChevron = false,
                                onClick = {
                                    val actions = ArrayList<Pair<String, () -> Unit>>()
                                    if (spec != null) {
                                        actions.add("Preview & customize" to {
                                            host.push(WidgetPreviewScreen(context, host, prefs, spec, existingWidget = w))
                                        })
                                    }
                                    if (allowed.size > 1) {
                                        for (sz in allowed) {
                                            if (sz != w.size) {
                                                actions.add("Size: ${sz.label}" to {
                                                    val next = active.toMutableList()
                                                    next[idx] = w.copy(size = sz)
                                                    saveActive(next)
                                                })
                                            }
                                        }
                                    }
                                    if (pageMax > 1) {
                                        for (p in 0 until pageMax) {
                                            if (p != w.page) {
                                                actions.add("Move to Page ${p + 1}" to {
                                                    val next = active.toMutableList()
                                                    next[idx] = w.copy(page = p)
                                                    saveActive(next)
                                                })
                                            }
                                        }
                                    }
                                    if (idx > 0) {
                                        actions.add("Move up" to {
                                            val next = active.toMutableList()
                                            val item = next.removeAt(idx)
                                            next.add(idx - 1, item)
                                            saveActive(next)
                                        })
                                    }
                                    if (idx < active.lastIndex) {
                                        actions.add("Move down" to {
                                            val next = active.toMutableList()
                                            val item = next.removeAt(idx)
                                            next.add(idx + 1, item)
                                            saveActive(next)
                                        })
                                    }
                                    actions.add("Remove widget" to {
                                        val next = active.toMutableList()
                                        next.removeAt(idx)
                                        saveActive(next)
                                    })
                                    host.showActionOverlay(title, actions)
                                },
                            )
                        },
                    ),
                )
            }

            sections
        }
        return screen
    }

    fun apps(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
        appRepo: AppRepo,
        onOpenEssentials: (Int) -> Unit,
    ): CardSettingsScreen = CardSettingsScreen(context, host, "Apps") {
        val pageRows = ArrayList<SettingRow>()
        pageRows.add(
            SettingRow.Nav(
                label = if (prefs.multiPageEnabled) "Page 1 (Essentials)" else "Essentials",
                value = { "${appRepo.essentialsApps().size} of 32" },
                helperText = "Tip: hold any icon on Home to edit that page's apps.",
                onClick = { onOpenEssentials(0) },
            ),
        )
        if (prefs.multiPageEnabled) {
            for (p in 1 until prefs.homePageCount) {
                pageRows.add(
                    SettingRow.Nav(
                        label = "Page ${p + 1} apps",
                        value = { "${appRepo.appsForPage(p).size} of 32" },
                        onClick = { onOpenEssentials(p) },
                    ),
                )
            }
        }
        pageRows.add(
            SettingRow.Nav(
                label = "Hidden apps",
                value = {
                    val n = appRepo.hiddenCount()
                    if (n == 0) "None" else "$n hidden"
                },
                onClick = { host.push(hiddenApps(context, host, appRepo)) },
            ),
        )
        pageRows.add(
            SettingRow.Nav(
                label = "Renamed apps",
                value = {
                    val n = appRepo.renamedCount()
                    if (n == 0) "None" else "$n renamed"
                },
                onClick = { host.push(renamedApps(context, host, appRepo)) },
            ),
        )
        listOf(SettingSection(null, pageRows))
    }

    fun appLibrary(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
        appRepo: AppRepo,
    ): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "App library") {
            val allIds = AppFolders.allFolderIds(prefs)
            val renames = prefs.customFolderNames
            val hidden = prefs.hiddenFolders
            val customSet = prefs.customFolders.toHashSet()
            val built = AppFolders.build(context, appRepo.drawerApps(""), prefs)
            val countsById = built.associate { it.id to it.apps.size }

            val folderRows = ArrayList<SettingRow>()
            folderRows.add(
                SettingRow.Nav(
                    label = "+ Create custom folder",
                    value = { "" },
                    showChevron = false,
                    onClick = {
                        host.showInputOverlay(
                            title = "New folder name",
                            hint = "e.g. Work or Study",
                            initial = "",
                            numericOnly = false,
                            allowEmpty = false,
                        ) { raw ->
                            val clean = raw.trim()
                            if (clean.isNotEmpty() && clean !in allIds) {
                                prefs.customFolders = prefs.customFolders + clean
                                prefs.folderOrder = listOf(clean) + allIds
                                screen.reloadSections()
                            }
                        }
                    },
                ),
            )
            for (idx in allIds.indices) {
                val id = allIds[idx]
                val displayName = renames[id]?.trim().takeUnless { it.isNullOrEmpty() } ?: id
                val isHidden = id in hidden
                val count = countsById[id] ?: 0
                val statusText = if (isHidden) "Hidden" else "$count apps"
                folderRows.add(
                    SettingRow.Nav(
                        label = displayName,
                        value = { statusText },
                        showChevron = false,
                        onClick = {
                            val actions = ArrayList<Pair<String, () -> Unit>>()
                            actions.add(
                                "Rename folder" to {
                                    host.showInputOverlay(
                                        title = "Rename $displayName",
                                        hint = id,
                                        initial = renames[id] ?: displayName,
                                        numericOnly = false,
                                        allowEmpty = true,
                                    ) { next ->
                                        val map = prefs.customFolderNames.toMutableMap()
                                        if (next.isBlank()) map.remove(id) else map[id] = next.trim()
                                        prefs.customFolderNames = map
                                        screen.reloadSections()
                                    }
                                },
                            )
                            actions.add(
                                "Assign apps ($count)" to {
                                    host.push(folderAppsPicker(context, host, prefs, appRepo, id, displayName))
                                },
                            )
                            if (idx > 0) {
                                actions.add(
                                    "Move up" to {
                                        val next = allIds.toMutableList()
                                        val moved = next.removeAt(idx)
                                        next.add(idx - 1, moved)
                                        prefs.folderOrder = next
                                        screen.reloadSections()
                                    },
                                )
                            }
                            if (idx < allIds.lastIndex) {
                                actions.add(
                                    "Move down" to {
                                        val next = allIds.toMutableList()
                                        val moved = next.removeAt(idx)
                                        next.add(idx + 1, moved)
                                        prefs.folderOrder = next
                                        screen.reloadSections()
                                    },
                                )
                            }
                            if (id != "Other") {
                                actions.add(
                                    (if (isHidden) "Show folder" else "Hide folder") to {
                                        val next = prefs.hiddenFolders.toMutableSet()
                                        if (isHidden) next.remove(id) else next.add(id)
                                        prefs.hiddenFolders = next
                                        screen.reloadSections()
                                    },
                                )
                            }
                            if (id in customSet) {
                                actions.add(
                                    "Delete custom folder" to {
                                        prefs.customFolders = prefs.customFolders - id
                                        prefs.folderOrder = prefs.folderOrder - id
                                        val overrides = prefs.appFolderOverrides.toMutableMap()
                                        overrides.entries.removeAll { it.value == id }
                                        prefs.appFolderOverrides = overrides
                                        screen.reloadSections()
                                    },
                                )
                            }
                            host.showActionOverlay(displayName, actions)
                        },
                    ),
                )
            }

            listOf(
                SettingSection(
                    "LAYOUT",
                    listOf(
                        SettingRow.Segmented(
                            label = "Columns",
                            options = listOf("2", "3"),
                            selectedIndex = { if (prefs.appLibraryCols == 3) 1 else 0 },
                            onSelect = { i -> prefs.appLibraryCols = if (i == 1) 3 else 2 },
                        ),
                        SettingRow.Segmented(
                            label = "Logo style",
                            options = listOf("FADED", "PIXEL", "NAMES"),
                            selectedIndex = {
                                when (prefs.appLibraryLogoStyle) {
                                    FolderLogoStyle.FADED_MONO -> 0
                                    FolderLogoStyle.PIXEL -> 1
                                    FolderLogoStyle.TEXT -> 2
                                }
                            },
                            onSelect = { i ->
                                prefs.appLibraryLogoStyle = when (i) {
                                    1 -> FolderLogoStyle.PIXEL
                                    2 -> FolderLogoStyle.TEXT
                                    else -> FolderLogoStyle.FADED_MONO
                                }
                            },
                        ),
                        SettingRow.Toggle(
                            label = "Folder titles",
                            onLabel = "SHOWN",
                            offLabel = "HIDDEN",
                            checked = { prefs.appLibraryShowTitles },
                            onToggle = { shown -> prefs.appLibraryShowTitles = shown },
                        ),
                    ),
                ),
                SettingSection("FOLDERS", folderRows),
            )
        }
        return screen
    }

    fun folderAppsPicker(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
        appRepo: AppRepo,
        folderId: String,
        folderTitle: String,
    ): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, folderTitle) {
            val overrides = prefs.appFolderOverrides
            listOf(
                SettingSection(
                    "ASSIGN APPS TO $folderTitle",
                    appRepo.drawerApps("").map { app ->
                        SettingRow.Toggle(
                            label = app.displayLabel,
                            onLabel = "HERE",
                            offLabel = "AUTO",
                            checked = { overrides[app.key] == folderId },
                            onToggle = { assign ->
                                val next = prefs.appFolderOverrides.toMutableMap()
                                if (assign) next[app.key] = folderId else next.remove(app.key)
                                prefs.appFolderOverrides = next
                                screen.reloadSections()
                            },
                        )
                    },
                ),
            )
        }
        return screen
    }

    fun pager(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
    ): CardSettingsScreen = CardSettingsScreen(context, host, "Pager") {
        val mainCard = SettingSection(
            null,
            listOf(
                SettingRow.Toggle(
                    label = "Pager",
                    onLabel = "ON",
                    offLabel = "OFF",
                    checked = { prefs.pagerEnabled },
                    helperText = "When your phone's Do Not Disturb is on, Home becomes a pager: just the time and what gets through. Who gets through is set in your phone's Do Not Disturb.",
                    onToggle = { enabled ->
                        prefs.pagerEnabled = enabled
                        if (enabled && !host.isNotificationListenerEnabled()) {
                            host.openNotificationListenerSettings()
                        }
                    },
                ),
                SettingRow.Toggle(
                    label = "Message text",
                    onLabel = "SHOWN",
                    offLabel = "HIDDEN",
                    checked = { prefs.pagerShowMessageText },
                    helperText = "Hidden: the pager shows who a message is from, not what it says. Your phone's own setting for hiding sensitive notifications always wins.",
                    onToggle = { shown -> prefs.pagerShowMessageText = shown },
                ),
                SettingRow.Toggle(
                    label = "Countdown to leave",
                    onLabel = "ON",
                    offLabel = "OFF",
                    checked = { prefs.pagerCountdown },
                    helperText = "On: hold Leave for 3 seconds while it counts down. Off: a short hold is enough. Once you leave, Home stays until the screen turns off.",
                    onToggle = { on -> prefs.pagerCountdown = on },
                ),
                SettingRow.Nav(
                    label = "Do Not Disturb settings",
                    value = { "" },
                    onClick = { host.openDndSettings() },
                ),
            ),
        )
        if (host.isNotificationListenerEnabled()) {
            listOf(mainCard)
        } else {
            listOf(
                mainCard,
                SettingSection(
                    "ACCESS",
                    listOf(
                        SettingRow.Nav(
                            label = "Notification access",
                            value = { "Allow" },
                            helperText = "Needed so the pager can read notifications that pass Do Not Disturb.",
                            onClick = { host.openNotificationListenerSettings() },
                        ),
                    ),
                ),
            )
        }
    }

    fun themePicker(context: Context, host: LauncherHost, prefs: Prefs, repo: AppRepo): CardSettingsScreen =
        CardSettingsScreen(context, host, "Theme", prefs) {
            fun rows(themes: List<ThemeSpec>) = themes.map { spec ->
                val wallNote = spec.pairedBackdropId?.let { " + ${HomeStyles.find(it).label}" }.orEmpty()
                val noteText = if (spec.homeDesign.isStudio || spec in ThemeCatalog.signatureThemes) {
                    spec.homeDesign.note
                } else if (spec in ThemeCatalog.featuredThemes) {
                    "${spec.homeDesign.label}$wallNote"
                } else if (!spec.note.isNullOrEmpty()) {
                    "${spec.note} · ${spec.homeDesign.label}$wallNote"
                } else {
                    "${spec.homeDesign.label}$wallNote"
                }
                SettingRow.Nav(
                    label = spec.label,
                    value = { if (prefs.themeId == spec.id) "Active" else "" },
                    helperText = noteText,
                    showChevron = false,
                    themeSwatch = spec,
                    onClick = {
                        host.push(HomeLayoutPreviewScreen(context, host, prefs, repo, Theme.homeDesign, spec))
                    },
                )
            }
            listOf(
                SettingSection("MY COLOURS", listOf(
                    SettingRow.Nav("Colour lab", { "Create" }) { host.push(PaletteScreen(context, host, prefs)) }
                ) + rows(Theme.allThemes().filter { it.id.startsWith("palette_") })),
                SettingSection("STUDIO", rows(ThemeCatalog.studioThemes)),
                SettingSection("SIGNATURE", rows(ThemeCatalog.signatureThemes)),
                SettingSection("FEATURED THEMES", rows(ThemeCatalog.featuredThemes)),
                SettingSection("THEMES", rows(Theme.allThemes().filterNot { it.id.startsWith("palette_") } - ThemeCatalog.studioThemes.toSet() - ThemeCatalog.featuredThemes.toSet() - ThemeCatalog.signatureThemes.toSet())),
            )
        }

    fun homeDesignPicker(context: Context, host: LauncherHost, prefs: Prefs, appRepo: AppRepo): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Home layout", prefs) {
            val autoDesign = Theme.findTheme(prefs.themeId).homeDesign
            val rows = ArrayList<SettingRow>(HomeDesign.entries.size + 1)
            rows.add(
                SettingRow.Nav(
                    label = "Follow Theme",
                    value = { if (prefs.homeDesignOverride == "auto") "Active (${autoDesign.label})" else "Use theme" },
                    helperText = "Each theme applies its matching retro Home layout automatically.",
                    showChevron = false,
                    onClick = {
                        prefs.rememberLook()
                        prefs.homeDesignOverride = "auto"
                        host.applyThemeAndRefresh()
                        screen.reloadSections()
                    },
                ),
            )
            for (d in HomeDesign.entries) {
                rows.add(
                    SettingRow.Nav(
                        label = d.label,
                        value = { if (prefs.homeDesignOverride == d.key) "Active" else "Preview" },
                        helperText = d.note,
                        showChevron = true,
                        homeDesignPreview = d,
                        onClick = {
                            host.push(HomeLayoutPreviewScreen(context, host, prefs, appRepo, d))
                        },
                    ),
                )
            }
            listOf(
                SettingSection(
                    "PLACEMENT",
                    listOf(
                        SettingRow.Segmented(
                            label = "Apps position",
                            options = listOf("TOP", "BOTTOM"),
                            selectedIndex = { if (prefs.homeAppsAlignBottom) 1 else 0 },
                            helperText = "Updates every retro Home layout & thumbnail preview.",
                            onSelect = { idx ->
                                prefs.rememberLook()
                                prefs.homeAppsAlignBottom = (idx == 1)
                                host.applyThemeAndRefresh()
                                screen.reloadSections()
                            },
                        ),
                    ),
                ),
                SettingSection("RETRO HOME DESIGNS", rows),
            )
        }
        screen.useBottomPlacementInPreviews = { prefs.homeAppsAlignBottom }
        return screen
    }

    fun iconStylePicker(context: Context, host: LauncherHost, prefs: Prefs): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Icon style", prefs) {
            listOf(
                SettingSection(
                    "ICON RENDER STYLES",
                    IconStyle.entries.map { st ->
                        SettingRow.Nav(
                            label = st.label,
                            value = { if (prefs.iconStyle == st) "Active" else "Preview" },
                            helperText = st.note,
                            showChevron = true,
                            iconStylePreview = st,
                            onClick = {
                                host.push(IconStylePreviewScreen(context, host, prefs, st))
                            },
                        )
                    },
                )
            )
        }
        return screen
    }

    fun homeStylePicker(context: Context, host: LauncherHost, prefs: Prefs): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Home & Lock style", prefs) {
            listOf(
                SettingSection(
                    "PERSONAL WALLPAPER",
                    listOf(SettingRow.Nav(
                        label = "Choose photo",
                        value = { if (prefs.homeStyleId == "photo") "Active" else "Gallery" },
                        helperText = "Preview a photo for Home, Lock screen or both",
                        showChevron = true,
                        onClick = { host.pickWallpaper() },
                    )),
                ),
                SettingSection(
                    "BACKDROP INTENSITY",
                    listOf(
                        SettingRow.Segmented(
                            label = "Visibility",
                            options = listOf("SUBTLE", "MEDIUM", "BOLD"),
                            selectedIndex = { prefs.homeStyleStrength },
                            onSelect = { idx ->
                                prefs.homeStyleStrength = idx
                                HomeStyles.clearCache()
                                host.applyThemeAndRefresh()
                                screen.reloadSections()
                            },
                        ),
                    ),
                ),
                SettingSection(
                    "STYLES",
                    HomeStyles.ALL.map { style ->
                        SettingRow.Nav(
                            label = style.label,
                            value = { if (prefs.homeStyleId == style.id) "Active" else "Preview" },
                            helperText = style.note,
                            showChevron = true,
                            stylePreviewId = style.id,
                            onClick = {
                                host.push(StylePreviewScreen(context, host, prefs, style))
                            },
                        )
                    },
                ),
            )
        }
        return screen
    }

    fun timeZones(context: Context, host: LauncherHost, prefs: Prefs): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Time zones") {
            val selected = prefs.extraZones.toHashSet()
            listOf(
                SettingSection(
                    "EXTRA ZONES",
                    Zones.PRESETS.map { z ->
                        SettingRow.Toggle(
                            label = z.cityCaps,
                            onLabel = "ADDED",
                            offLabel = "OFF",
                            checked = { z.id in selected },
                            onToggle = { add ->
                                val next = prefs.extraZones.toMutableList()
                                if (add && z.id !in next) next.add(z.id)
                                if (!add) next.remove(z.id)
                                prefs.extraZones = next
                                screen.reloadSections()
                            },
                        )
                    },
                )
            )
        }
        return screen
    }

    fun hiddenApps(context: Context, host: LauncherHost, appRepo: AppRepo): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Hidden apps") {
            listOf(
                SettingSection(
                    "ALL APPS",
                    appRepo.allAppsSorted().map { app ->
                        SettingRow.Toggle(
                            label = app.displayLabel,
                            onLabel = "HIDDEN",
                            offLabel = "SHOWN",
                            checked = { appRepo.isHidden(app.key) },
                            onToggle = { hide ->
                                appRepo.setHidden(app.key, hide)
                                screen.reloadSections()
                            },
                        )
                    },
                )
            )
        }
        return screen
    }

    fun renamedApps(context: Context, host: LauncherHost, appRepo: AppRepo): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Renamed apps") {
            listOf(
                SettingSection(
                    "TAP TO RENAME",
                    appRepo.allAppsSorted().map { app ->
                        SettingRow.Nav(
                            label = app.displayLabel,
                            value = { if (appRepo.customName(app.key) != null) "Custom" else "" },
                            onClick = {
                                host.showInputOverlay(
                                    title = "Rename ${app.rawLabel}",
                                    hint = app.rawLabel,
                                    initial = appRepo.customName(app.key) ?: "",
                                    numericOnly = false,
                                    allowEmpty = true,
                                ) { name ->
                                    appRepo.setRenamed(app.key, name)
                                    screen.reloadSections()
                                }
                            },
                        )
                    },
                )
            )
        }
        return screen
    }

    fun weather(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
        onWeatherChanged: () -> Unit,
    ): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Weather") {
            listOf(
                SettingSection(
                    "OPEN-METEO",
                    listOf(
                        SettingRow.Toggle(
                            label = "Weather",
                            onLabel = "ON",
                            offLabel = "OFF",
                            checked = { prefs.weatherEnabled },
                            helperText = "Fetched at most once per 90 minutes while Home is visible. No GPS or location permission used.",
                            onToggle = { on ->
                                prefs.weatherEnabled = on
                                onWeatherChanged()
                                screen.reloadSections()
                            },
                        ),
                        SettingRow.Nav(
                            label = "Latitude",
                            value = { String.format(java.util.Locale.US, "%.4f", prefs.weatherLat) },
                            onClick = {
                                host.showInputOverlay(
                                    title = "Latitude (e.g. 22.57)",
                                    hint = "22.57",
                                    initial = prefs.weatherLat.toString(),
                                    numericOnly = true,
                                    allowEmpty = false,
                                ) { raw ->
                                    raw.toFloatOrNull()?.let { lat ->
                                        prefs.weatherLat = lat.coerceIn(-90f, 90f)
                                        prefs.weatherTimestampMs = 0L
                                        onWeatherChanged()
                                        screen.reloadSections()
                                    }
                                }
                            },
                        ),
                        SettingRow.Nav(
                            label = "Longitude",
                            value = { String.format(java.util.Locale.US, "%.4f", prefs.weatherLon) },
                            onClick = {
                                host.showInputOverlay(
                                    title = "Longitude (e.g. 88.36)",
                                    hint = "88.36",
                                    initial = prefs.weatherLon.toString(),
                                    numericOnly = true,
                                    allowEmpty = false,
                                ) { raw ->
                                    raw.toFloatOrNull()?.let { lon ->
                                        prefs.weatherLon = lon.coerceIn(-180f, 180f)
                                        prefs.weatherTimestampMs = 0L
                                        onWeatherChanged()
                                        screen.reloadSections()
                                    }
                                }
                            },
                        ),
                    ),
                )
            )
        }
        return screen
    }

    fun drawBoardSettings(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
        appRepo: AppRepo,
    ): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Draw board") {
            val coreLetters = listOf("P", "W", "C", "I")
            val shortcuts = prefs.drawShortcuts
            val allLetters = (coreLetters + shortcuts.keys.filter { it !in coreLetters }.sorted()).distinct()
            val customTemplates = prefs.customDrawTemplates

            val letterRows = ArrayList<SettingRow>(allLetters.size + 1)
            for (letter in allLetters) {
                val targetLabel = appRepo.drawShortcutLabel(letter)
                val savedCount = DrawGestureRecognizer.decodeInstanceList(customTemplates[letter]).size
                val isCustomName = letter.length > 1
                val note = when {
                    savedCount > 0 -> "$savedCount custom shape(s) saved (max 8) · tap to manage"
                    isCustomName -> "Custom shape · record a drawing so it recognizes"
                    else -> "Standard A–Z + tap to add your own writing variations"
                }
                letterRows.add(
                    SettingRow.Nav(
                        label = if (isCustomName) "Shape '$letter'" else "Draw '$letter'",
                        value = { targetLabel },
                        helperText = note,
                        onClick = {
                            val actions = ArrayList<Pair<String, () -> Unit>>()
                            actions.add("Assign app or custom action" to {
                                host.push(drawShortcutAppPicker(context, host, prefs, appRepo, letter))
                            })
                            actions.add("Add shape variation ($savedCount/8 saved)" to {
                                host.push(DrawGesturePadScreen(context, host, prefs, appRepo, letter))
                            })
                            if (savedCount > 0) {
                                actions.add("Clear saved custom shapes ($savedCount)" to {
                                    val next = prefs.customDrawTemplates.toMutableMap()
                                    next.remove(letter)
                                    prefs.customDrawTemplates = next
                                    screen.reloadSections()
                                })
                            }
                            if (letter in shortcuts) {
                                actions.add("Remove '$letter' shortcut" to {
                                    val next = prefs.drawShortcuts.toMutableMap()
                                    next.remove(letter)
                                    prefs.drawShortcuts = next
                                    screen.reloadSections()
                                })
                            }
                            host.showActionOverlay("Draw '$letter' · $targetLabel", actions)
                        },
                    ),
                )
            }
            letterRows.add(
                SettingRow.Nav(
                    label = "+ Add letter or custom shape",
                    value = { "" },
                    helperText = "Enter a letter (M, B, T) or custom shape name (STAR, BOLT, HEART).",
                    onClick = {
                        host.showInputOverlay(
                            title = "Letter or shape name",
                            hint = "e.g. M, F, or STAR",
                            initial = "",
                            numericOnly = false,
                            allowEmpty = false,
                        ) { raw ->
                            val clean = raw.trim().uppercase().filter { it.isLetterOrDigit() }.take(12)
                            if (clean.isNotEmpty()) {
                                host.push(drawShortcutAppPicker(context, host, prefs, appRepo, clean))
                            }
                        }
                    },
                ),
            )

            listOf(
                SettingSection(
                    "EMPTY-SPACE DRAW PAD",
                    listOf(
                        SettingRow.Toggle(
                            label = "Draw board on Home",
                            onLabel = "ON",
                            offLabel = "OFF",
                            checked = { prefs.drawPadEnabled },
                            helperText = "Draw letters or shapes in open Home space across any theme or layout; unmatched scribbles disappear quietly.",
                            onToggle = { on ->
                                prefs.drawPadEnabled = on
                                screen.reloadSections()
                            },
                        ),
                        SettingRow.Segmented(
                            label = "Sensitivity",
                            options = listOf("RELAXED", "NORMAL", "STRICT"),
                            selectedIndex = { prefs.gestureSensitivity.ordinal },
                            helperText = "Relaxed allows more variation. Strict needs a closer match.",
                            onSelect = { prefs.gestureSensitivity = DrawGestureRecognizer.Sensitivity.entries[it] },
                        ),
                        SettingRow.Toggle(
                            label = "Subtle corner guide",
                            onLabel = "SHOWN",
                            offLabel = "HIDDEN",
                            checked = { prefs.drawPadHintShown },
                            helperText = "Shows faint corner ticks & shortcut letters at the bottom of empty space.",
                            onToggle = { shown ->
                                prefs.drawPadHintShown = shown
                                screen.reloadSections()
                            },
                        ),
                        SettingRow.Nav(
                            label = "Test & practice drawing",
                            value = { "Open pad" },
                            helperText = "Try drawing P, W, C, dotted i, or extended multi-stroke shapes.",
                            onClick = { host.push(DrawGesturePadScreen(context, host, prefs, appRepo, null)) },
                        ),
                    ),
                ),
                SettingSection("SHORTCUTS & CUSTOM SHAPES", letterRows),
            )
        }
        return screen
    }

    fun drawShortcutAppPicker(
        context: Context,
        host: LauncherHost,
        prefs: Prefs,
        appRepo: AppRepo,
        letter: String,
    ): CardSettingsScreen {
        lateinit var screen: CardSettingsScreen
        screen = CardSettingsScreen(context, host, "Action for '$letter'") {
            val currentKey = prefs.drawShortcuts[letter]
            val actionRows = ArrayList<SettingRow>()
            for (preset in DrawActionCatalog.PRESETS) {
                actionRows.add(
                    SettingRow.Nav(
                        label = preset.title,
                        value = { if (currentKey == preset.id) "Active" else "" },
                        helperText = preset.subtitle,
                        showChevron = false,
                        onClick = {
                            val map = prefs.drawShortcuts.toMutableMap()
                            map[letter] = preset.id
                            prefs.drawShortcuts = map
                            host.pop()
                        },
                    ),
                )
            }
            actionRows.add(
                SettingRow.Nav(
                    label = "Speed dial number...",
                    value = {
                        if (currentKey?.startsWith(DrawActionCatalog.SPEED_DIAL_PREFIX) == true) {
                            DrawActionCatalog.displayLabel(currentKey) ?: ""
                        } else ""
                    },
                    helperText = "Opens dialer pre-filled with a favorite contact number.",
                    showChevron = false,
                    onClick = {
                        val existing = currentKey?.removePrefix(DrawActionCatalog.SPEED_DIAL_PREFIX).orEmpty()
                        host.showInputOverlay(
                            title = "Phone number for '$letter'",
                            hint = "+919876543210",
                            initial = existing,
                            numericOnly = true,
                            allowEmpty = false,
                        ) { raw ->
                            val actionVal = DrawActionCatalog.makeSpeedDial(raw)
                            val map = prefs.drawShortcuts.toMutableMap()
                            map[letter] = actionVal
                            prefs.drawShortcuts = map
                            host.pop()
                        }
                    },
                ),
            )
            actionRows.add(
                SettingRow.Nav(
                    label = "Open web URL...",
                    value = {
                        if (currentKey?.startsWith(DrawActionCatalog.URL_PREFIX) == true) {
                            DrawActionCatalog.displayLabel(currentKey) ?: ""
                        } else ""
                    },
                    helperText = "Opens any website or web app shortcut directly.",
                    showChevron = false,
                    onClick = {
                        val existing = currentKey?.removePrefix(DrawActionCatalog.URL_PREFIX).orEmpty()
                        host.showInputOverlay(
                            title = "Website URL for '$letter'",
                            hint = "https://example.com",
                            initial = existing,
                            numericOnly = false,
                            allowEmpty = false,
                        ) { raw ->
                            val actionVal = DrawActionCatalog.makeUrl(raw)
                            if (actionVal.isNotEmpty()) {
                                val map = prefs.drawShortcuts.toMutableMap()
                                map[letter] = actionVal
                                prefs.drawShortcuts = map
                                host.pop()
                            }
                        }
                    },
                ),
            )

            val appRows = ArrayList<SettingRow>()
            for (app in appRepo.allAppsSorted()) {
                appRows.add(
                    SettingRow.Nav(
                        label = app.displayLabel,
                        value = { if (currentKey == app.key) "Active" else "" },
                        showChevron = false,
                        onClick = {
                            val map = prefs.drawShortcuts.toMutableMap()
                            map[letter] = app.key
                            prefs.drawShortcuts = map
                            host.pop()
                        },
                    ),
                )
            }
            listOf(
                SettingSection("CUSTOM ACTIONS", actionRows),
                SettingSection("INSTALLED APPS", appRows),
            )
        }
        return screen
    }
}

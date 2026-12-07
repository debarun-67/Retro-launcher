package com.retro.launcher.ui.home

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.Icons
import com.retro.launcher.core.TempUnit
import com.retro.launcher.core.Theme
import com.retro.launcher.data.WeatherFormat
import com.retro.launcher.ui.DrawKit
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** Lightweight app item model shared between live HomeScreen and HomeLayoutPreviewScreen. */
data class HomeAppRenderItem(
    val packageName: String,
    val label: String,
    val iconOverrideId: String?,
)

/** Lightweight metric cell model shared between live InfoCell and preview mockups. */
data class HomeMetricRenderItem(
    val caption: String,
    val value: String,
    val pageCount: Int,
    val currentPage: Int,
)

/**
 * Shared retro Canvas renderer for Home screen chrome, info metrics, selected apps,
 * and search bar across all [HomeDesign] layouts.
 */
object RetroHomeRenderer {

    data class TagSlot(
        val index: Int,
        val l: Float,
        val t: Float,
        val r: Float,
        val b: Float,
    )

    data class BlockMetrics(
        val cols: Int,
        val rowPitch: Float,
        val totalHeight: Float,
        val framePadV: Float,
        val tagSlots: List<TagSlot> = emptyList(),
    )

    fun measureAppsBlock(
        design: HomeDesign,
        appCount: Int,
        availZoneH: Float,
        hasWidgets: Boolean,
        isSplitSide: Boolean,
        apps: List<HomeAppRenderItem> = emptyList(),
        blockW: Float = 0f,
        textPaint: TextPaint? = null,
    ): BlockMetrics {
        if (appCount <= 0) return BlockMetrics(1, 0f, 0f, 0f)
        return when (design) {
            HomeDesign.ORGANIZER -> {
                val cols = 4
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val natural = rows * Theme.homeRowPitch
                val pitch = if (!hasWidgets && natural <= availZoneH + Theme.dp(20f)) {
                    min(Theme.homeRowPitch, availZoneH / rows.coerceAtLeast(4))
                } else {
                    Theme.homeRowPitch
                }
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.CRT_BEZEL -> {
                val cols = 4
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val padV = Theme.dp(10f)
                val maxRowsH = (availZoneH - padV * 2f).coerceAtLeast(Theme.homeRowPitch)
                val natural = rows * Theme.homeRowPitch
                val pitch = if (!hasWidgets && natural <= maxRowsH + Theme.dp(16f)) {
                    min(Theme.homeRowPitch, maxRowsH / rows.coerceAtLeast(4))
                } else {
                    Theme.homeRowPitch
                }
                BlockMetrics(cols, pitch, rows * pitch + padV * 2f, padV)
            }
            HomeDesign.TEXT_ONLY -> {
                val cols = if (appCount >= 8) 2 else 1
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(if (cols == 1) 40f else 36f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.TELETEXT -> {
                val cols = 2
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(38f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.TERMINAL -> {
                val cols = 2
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(42f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.GAZETTE -> {
                val cols = 2
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(40f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.HANDHELD -> {
                val cols = 3
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(80f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.BLUEPRINT -> {
                val cols = 3
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(74f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.SPLIT_DECK -> {
                val cols = if (isSplitSide) 2 else 3
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(if (isSplitSide) 62f else 66f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.MATRIX_TAGS -> {
                val tp = textPaint ?: TextPaint()
                val availW = blockW.coerceAtLeast(Theme.dp(140f))
                Fonts.applyMono(tp, Theme.dp(12.5f), Theme.fg)
                val pillH = Theme.dp(34f)
                val hGap = Theme.dp(8f)
                val vGap = Theme.dp(8f)
                val padX = Theme.dp(24f)
                val slots = ArrayList<TagSlot>(apps.size)
                var x = 0f
                var y = 0f
                for (i in apps.indices) {
                    val label = apps[i].label
                    val pillW = (tp.measureText(label) + padX).coerceIn(Theme.dp(62f), availW)
                    if (x > 0f && x + pillW > availW) {
                        x = 0f
                        y += pillH + vGap
                    }
                    slots.add(TagSlot(i, x, y, x + pillW, y + pillH))
                    x += pillW + hGap
                }
                val totalH = if (slots.isEmpty()) 0f else y + pillH
                BlockMetrics(1, pillH + vGap, totalH, 0f, slots)
            }
            HomeDesign.POCKET_WATCH -> {
                val cols = 5
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(62f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.TYPEWRITER -> {
                val cols = 1
                val pitch = Theme.dp(36f)
                BlockMetrics(cols, pitch, appCount * pitch, 0f)
            }
            HomeDesign.DASHBOARD -> {
                val cols = 4
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(66f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.CASSETTE -> {
                val cols = 2
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(54f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
        }
    }

    fun measureVerticalInfoStackHeight(cellCount: Int): Float {
        if (cellCount <= 0) return 0f
        val cellH = Theme.dp(50f)
        val gap = Theme.dp(6f)
        return cellCount * cellH + (cellCount - 1) * gap
    }

    fun drawHomeHeader(
        canvas: Canvas,
        w: Float,
        margin: Float,
        headerTop: Float,
        design: HomeDesign,
        dateStr: String,
        weatherShort: String,
        weatherFull: String,
        batteryTempC: Float,
        weatherEnabled: Boolean,
        showPhoneTemp: Boolean,
        tempUnit: TempUnit,
        textPaint: TextPaint,
        drawPaint: Paint,
        settingsRectOut: RectF?,
        tempRectOut: RectF?,
    ): Float {
        val chipH = Theme.dateChipH
        val ruleY = (headerTop + chipH).roundToInt().toFloat()
        val headerCy = headerTop + chipH * 0.5f
        val chipTopPx = headerTop.roundToInt().toFloat()
        val isInvertedBar = (design == HomeDesign.SPLIT_DECK)

        if (isInvertedBar) {
            canvas.drawRect(margin, chipTopPx, w - margin, ruleY, Theme.fillPaint)
        }

        val displayDate = when (design) {
            HomeDesign.TERMINAL -> "> $dateStr"
            HomeDesign.TELETEXT -> "P100 $dateStr"
            HomeDesign.BLUEPRINT -> "LOG // $dateStr"
            HomeDesign.TEXT_ONLY -> dateStr.uppercase()
            HomeDesign.TYPEWRITER -> "No.01  $dateStr"
            HomeDesign.CASSETTE -> "SIDE A · $dateStr"
            HomeDesign.MATRIX_TAGS -> "[ $dateStr ]"
            HomeDesign.DASHBOARD -> "SYS // $dateStr"
            else -> dateStr
        }
        val isOutlinedChip = design == HomeDesign.TERMINAL || design == HomeDesign.BLUEPRINT || design == HomeDesign.CASSETTE
        val chipTextColor = when {
            isInvertedBar -> Theme.ink
            design == HomeDesign.TEXT_ONLY -> Theme.fg
            isOutlinedChip -> Theme.fg
            else -> Theme.ink
        }
        Fonts.applyMono(textPaint, Theme.dateChipTextPx, chipTextColor)
        val chipTextW = textPaint.measureText(displayDate)
        val chipPadH = if (design == HomeDesign.TEXT_ONLY || isInvertedBar) Theme.dp(10f) else Theme.dp(12f)
        val chipW = (chipTextW + chipPadH * 2f).roundToInt().toFloat()
        val chipRight = margin + chipW

        when (design) {
            HomeDesign.TEXT_ONLY -> Unit // Clean open typography, no box behind date
            HomeDesign.SPLIT_DECK -> Unit // Already drew full inverted bar
            HomeDesign.TERMINAL, HomeDesign.CASSETTE -> {
                canvas.drawRect(margin, chipTopPx, chipRight, ruleY, Theme.bgPaint)
                DrawKit.drawCrispBorder(canvas, margin, chipTopPx, chipRight, ruleY, Theme.borderPx, Theme.fgStrokePaint)
            }
            HomeDesign.POCKET_WATCH -> {
                val rad = (ruleY - chipTopPx) * 0.45f
                canvas.drawRoundRect(RectF(margin, chipTopPx, chipRight, ruleY), rad, rad, Theme.fillPaint)
            }
            HomeDesign.HANDHELD -> {
                val sh = Theme.dp(2.5f)
                canvas.drawRect(margin + sh, chipTopPx + sh, chipRight + sh, ruleY + sh, Theme.dimPaint)
                canvas.drawRect(margin, chipTopPx, chipRight, ruleY, Theme.fillPaint)
            }
            HomeDesign.BLUEPRINT -> {
                canvas.drawRect(margin, chipTopPx, chipRight, ruleY, Theme.bgPaint)
                DrawKit.drawCrispBorder(canvas, margin, chipTopPx, chipRight, ruleY, Theme.borderPx, Theme.fgStrokePaint)
                drawCornerTicks(canvas, margin, chipTopPx, chipRight, ruleY, Theme.dp(3.5f), drawPaint)
            }
            HomeDesign.CRT_BEZEL -> {
                canvas.drawRect(margin, chipTopPx, chipRight, ruleY, Theme.fillPaint)
                drawScanlines(canvas, margin, chipTopPx, chipRight, ruleY, drawPaint)
            }
            HomeDesign.GAZETTE -> {
                canvas.drawRect(margin, (chipTopPx - Theme.dp(4f)).coerceAtLeast(0f), w - margin, (chipTopPx - Theme.dp(2.5f)).coerceAtLeast(0f), Theme.dimPaint)
                canvas.drawRect(margin, chipTopPx, chipRight, ruleY, Theme.fillPaint)
            }
            HomeDesign.TELETEXT, HomeDesign.ORGANIZER, HomeDesign.MATRIX_TAGS, HomeDesign.TYPEWRITER, HomeDesign.DASHBOARD -> {
                canvas.drawRect(margin, chipTopPx, chipRight, ruleY, Theme.fillPaint)
            }
        }

        val chipFm = textPaint.fontMetrics
        val dateTextX = if (design == HomeDesign.TEXT_ONLY) margin else margin + chipPadH
        canvas.drawText(displayDate, dateTextX, headerCy - (chipFm.ascent + chipFm.descent) * 0.5f, textPaint)

        // Settings gear
        val gearRadius = Theme.dp(7.5f)
        val gearRight = if (isInvertedBar) w - margin - Theme.dp(8f) else w - margin - Theme.dp(2f)
        val gearCx = gearRight - gearRadius
        drawPaint.style = Paint.Style.FILL
        drawPaint.color = if (isInvertedBar) Theme.ink else Theme.fg
        Fonts.drawSettingsGear(canvas, gearCx, headerCy, gearRadius, drawPaint)
        settingsRectOut?.set(gearCx - Theme.dp(20f), headerTop - Theme.dp(10f), w, ruleY + Theme.dp(10f))
        val tempRightEdge = gearCx - gearRadius - Theme.dp(10f)

        // Weather + Phone temps
        val hasWeather = weatherEnabled && weatherFull.isNotEmpty()
        val showPhone = showPhoneTemp && !batteryTempC.isNaN()
        if (hasWeather || showPhone) {
            val cloudSz = Theme.dp(12.5f)
            val phoneSz = Theme.dp(11.5f)
            val cloudW = cloudSz * 1.15f
            val phoneW = phoneSz * 0.65f
            val iconGap = Theme.dp(4f)
            val groupGap = Theme.dp(10f)
            val leftBound = if (design == HomeDesign.TEXT_ONLY) margin + chipTextW + Theme.dp(8f) else chipRight + Theme.dp(8f)
            val availW = (tempRightEdge - leftBound).coerceAtLeast(0f)

            var wText = if (hasWeather) weatherFull else ""
            var pText = if (showPhone) WeatherFormat.formatTemp(batteryTempC, tempUnit) else ""

            val tempColor = if (isInvertedBar) Theme.ink else Theme.fg
            Fonts.applyMono(textPaint, Theme.tempLineTextPx, tempColor)

            fun measureTotal(wt: String, pt: String): Float {
                var tot = 0f
                if (wt.isNotEmpty()) tot += cloudW + iconGap + textPaint.measureText(wt)
                if (pt.isNotEmpty()) {
                    if (tot > 0f) tot += groupGap
                    tot += phoneW + iconGap + textPaint.measureText(pt)
                }
                return tot
            }

            var totalW = measureTotal(wText, pText)
            if (totalW > availW && availW > 0f) {
                if (hasWeather) wText = weatherShort
                if (showPhone) pText = WeatherFormat.formatShortTemp(batteryTempC, tempUnit)
                totalW = measureTotal(wText, pText)
                if (totalW > availW) {
                    val scaledPx = Theme.tempLineTextPx * (availW / totalW).coerceIn(0.75f, 1f)
                    Fonts.applyMono(textPaint, scaledPx, tempColor)
                    totalW = measureTotal(wText, pText)
                }
            }

            val tFm = textPaint.fontMetrics
            val textBaseY = headerCy - (tFm.ascent + tFm.descent) * 0.5f
            drawPaint.color = tempColor

            var curX = tempRightEdge - totalW
            if (wText.isNotEmpty()) {
                val wGroupLeft = curX
                Fonts.drawCloudGlyph(canvas, curX + cloudW * 0.5f, headerCy, cloudSz, drawPaint)
                curX += cloudW + iconGap
                canvas.drawText(wText, curX, textBaseY, textPaint)
                curX += textPaint.measureText(wText)
                tempRectOut?.set(wGroupLeft - Theme.dp(6f), headerTop - Theme.dp(8f), curX + Theme.dp(4f), ruleY + Theme.dp(8f))
                if (pText.isNotEmpty()) curX += groupGap
            } else {
                tempRectOut?.setEmpty()
            }

            if (pText.isNotEmpty()) {
                Fonts.drawPhoneGlyph(canvas, curX + phoneW * 0.5f, headerCy, phoneSz, drawPaint)
                curX += phoneW + iconGap
                canvas.drawText(pText, curX, textBaseY, textPaint)
            }
        } else {
            tempRectOut?.setEmpty()
        }

        // Bottom rule under header
        when (design) {
            HomeDesign.TEXT_ONLY -> {
                DrawKit.drawDottedHLine(canvas, margin, w - margin, ruleY, Theme.dottedStep, Theme.dimPaint)
            }
            HomeDesign.TERMINAL, HomeDesign.BLUEPRINT -> {
                DrawKit.drawDottedHLine(canvas, margin, w - margin, ruleY + Theme.borderPx * 0.5f, Theme.dottedStep, Theme.fgPaint)
            }
            HomeDesign.GAZETTE -> {
                canvas.drawRect(margin, ruleY, w - margin, ruleY + Theme.borderPx * 1.2f, Theme.fgPaint)
                canvas.drawRect(margin, ruleY + Theme.dp(3.5f), w - margin, ruleY + Theme.dp(4.5f), Theme.dimPaint)
            }
            HomeDesign.TELETEXT -> {
                canvas.drawRect(margin, ruleY, w - margin, ruleY + Theme.borderPx * 1.4f, Theme.fgPaint)
            }
            else -> {
                canvas.drawRect(margin, ruleY, w - margin, ruleY + Theme.borderPx, Theme.fgPaint)
            }
        }
        return ruleY
    }

    fun drawHorizontalInfoStrip(
        canvas: Canvas,
        margin: Float,
        contentW: Float,
        boxTop: Float,
        design: HomeDesign,
        cells: List<HomeMetricRenderItem>,
        textPaint: TextPaint,
        drawPaint: Paint,
        cellRectsOut: MutableList<RectF>?,
    ): Float {
        val boxBot = boxTop + Theme.infoBoxH
        val boxRight = margin + contentW
        val cellCount = cells.size.coerceAtLeast(1)
        val cellW = contentW / cellCount
        val maxCellW = (cellW - Theme.dp(10f)).coerceAtLeast(Theme.dp(24f))
        cellRectsOut?.clear()

        when (design) {
            HomeDesign.HANDHELD -> {
                val gap = Theme.dp(6f)
                val tileW = (contentW - gap * (cellCount - 1)) / cellCount
                val sh = Theme.dp(2.5f)
                for (i in 0 until cellCount) {
                    val tl = margin + i * (tileW + gap)
                    val tr = tl + tileW
                    cellRectsOut?.add(RectF(tl, boxTop, tr, boxBot))
                    canvas.drawRect(tl + sh, boxTop + sh, tr + sh, boxBot + sh, Theme.dimPaint)
                    canvas.drawRect(tl, boxTop, tr, boxBot, Theme.bgPaint)
                    DrawKit.drawCrispBorder(canvas, tl, boxTop, tr, boxBot, Theme.borderPx, Theme.fgStrokePaint)
                    drawCellContentsCentered(canvas, tl, boxTop, tileW, boxBot, cells[i], design, textPaint)
                }
                return boxBot
            }
            HomeDesign.TELETEXT -> {
                val capBandH = Theme.dp(19f)
                canvas.drawRect(margin, boxTop, boxRight, boxTop + capBandH, Theme.fillPaint)
                DrawKit.drawCrispBorder(canvas, margin, boxTop, boxRight, boxBot, Theme.borderPx, Theme.fgStrokePaint)
                for (i in 0 until cellCount) {
                    val cl = margin + i * cellW
                    val cr = cl + cellW
                    val cx = (cl + cr) * 0.5f
                    cellRectsOut?.add(RectF(cl, boxTop, cr, boxBot))
                    if (i > 0) {
                        canvas.drawRect(cl - 1f, boxTop, cl + 1f, boxBot, Theme.fgPaint)
                    }
                    val item = cells[i]
                    Fonts.applyPixel(textPaint, Theme.infoCaptionTextPx, Theme.ink, 0.12f)
                    textPaint.textAlign = Paint.Align.CENTER
                    val capFm = textPaint.fontMetrics
                    val capBase = boxTop + capBandH * 0.5f - (capFm.ascent + capFm.descent) * 0.5f
                    val cap = TextUtils.ellipsize(item.caption, textPaint, maxCellW, TextUtils.TruncateAt.END).toString()
                    Fonts.drawPixelText(canvas, cap, cx, capBase, textPaint)

                    Fonts.applyMono(textPaint, Theme.infoValueTextPx, Theme.fg)
                    val valText = TextUtils.ellipsize(item.value, textPaint, maxCellW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(valText, cx, boxTop + capBandH + Theme.dp(20f), textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    drawCellDots(canvas, cx, boxBot - Theme.dp(8f), item)
                }
                return boxBot
            }
            HomeDesign.TEXT_ONLY -> {
                // Airy open horizontal metric strip: hairlines top & bottom only
                canvas.drawRect(margin, boxTop, boxRight, boxTop + Theme.dp(1f), Theme.dimPaint)
                canvas.drawRect(margin, boxBot - Theme.dp(1f), boxRight, boxBot, Theme.dimPaint)
                for (i in 0 until cellCount) {
                    val cl = margin + i * cellW
                    val cr = cl + cellW
                    cellRectsOut?.add(RectF(cl, boxTop, cr, boxBot))
                    val item = cells[i]
                    val padL = if (i == 0) 0f else Theme.dp(6f)
                    Fonts.applyPixel(textPaint, Theme.infoCaptionTextPx, Theme.dim, 0.12f)
                    val cap = TextUtils.ellipsize(item.caption, textPaint, maxCellW - Theme.dp(8f), TextUtils.TruncateAt.END).toString()
                    Fonts.drawPixelText(canvas, cap, cl + padL, boxTop + Theme.dp(17f), textPaint)
                    if (item.pageCount > 1) {
                        val dotX = cl + padL + textPaint.measureText(cap) + Theme.dp(6f)
                        drawCellDotsLeftAligned(canvas, dotX, boxTop + Theme.dp(12.5f), item)
                    }
                    Fonts.applyMono(textPaint, Theme.infoValueTextPx, Theme.fg)
                    val valText = TextUtils.ellipsize(item.value, textPaint, maxCellW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(valText, cl + padL, boxTop + Theme.dp(40f), textPaint)
                }
                return boxBot
            }
            HomeDesign.DASHBOARD -> {
                val dashH = Theme.dp(80f)
                val dashBot = boxTop + dashH
                val heroW = (contentW * 0.52f).roundToInt().toFloat()
                val gap = Theme.dp(6f)
                val rightL = margin + heroW + gap
                val rightW = (boxRight - rightL).coerceAtLeast(40f)
                val rightCellH = (dashH - gap) * 0.5f

                // Left oversized hero cell (index 0)
                val heroR = margin + heroW
                cellRectsOut?.add(RectF(margin, boxTop, heroR, dashBot))
                DrawKit.drawCrispBorder(canvas, margin, boxTop, heroR, dashBot, Theme.borderPx, Theme.fgStrokePaint)
                if (cells.isNotEmpty()) {
                    val item = cells[0]
                    val padX = Theme.dp(10f)
                    val maxHeroW = (heroW - padX * 2f).coerceAtLeast(24f)
                    Fonts.applyPixel(textPaint, Theme.infoCaptionTextPx, Theme.homeLabel, 0.12f)
                    Fonts.drawPixelText(canvas, TextUtils.ellipsize(item.caption, textPaint, maxHeroW, TextUtils.TruncateAt.END).toString(), margin + padX, boxTop + Theme.dp(19f), textPaint)
                    if (item.pageCount > 1) {
                        val dotsW = item.pageCount * Theme.pageDotSize + (item.pageCount - 1) * Theme.pageDotSize
                        drawCellDotsLeftAligned(canvas, heroR - padX - dotsW, boxTop + Theme.dp(13f), item)
                    }
                    Fonts.applyMono(textPaint, Theme.dp(22f), Theme.fg)
                    canvas.drawText(TextUtils.ellipsize(item.value, textPaint, maxHeroW, TextUtils.TruncateAt.END).toString(), margin + padX, boxTop + Theme.dp(56f), textPaint)
                }

                // Right 2 stacked secondary cells (indices 1, 2)
                for (k in 0 until min(2, cells.size - 1)) {
                    val item = cells[k + 1]
                    val st = boxTop + k * (rightCellH + gap)
                    val sb = st + rightCellH
                    cellRectsOut?.add(RectF(rightL, st, boxRight, sb))
                    DrawKit.drawCrispBorder(canvas, rightL, st, boxRight, sb, Theme.borderPx, Theme.fgStrokePaint)
                    val padX = Theme.dp(8f)
                    val maxRW = (rightW - padX * 2f).coerceAtLeast(20f)
                    Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.1f)
                    Fonts.drawPixelText(canvas, TextUtils.ellipsize(item.caption, textPaint, maxRW, TextUtils.TruncateAt.END).toString(), rightL + padX, st + Theme.dp(13.5f), textPaint)
                    if (item.pageCount > 1) {
                        val dotsW = item.pageCount * Theme.pageDotSize + (item.pageCount - 1) * Theme.pageDotSize
                        drawCellDotsLeftAligned(canvas, boxRight - padX - dotsW, st + Theme.dp(9f), item)
                    }
                    Fonts.applyMono(textPaint, Theme.dp(13.5f), Theme.fg)
                    canvas.drawText(TextUtils.ellipsize(item.value, textPaint, maxRW, TextUtils.TruncateAt.END).toString(), rightL + padX, st + Theme.dp(30f), textPaint)
                }
                return dashBot
            }
            HomeDesign.POCKET_WATCH -> {
                val gap = Theme.dp(6f)
                val pillW = (contentW - gap * (cellCount - 1)) / cellCount
                val rad = Theme.infoBoxH * 0.42f
                drawPaint.color = Theme.fg
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = Theme.borderPx
                for (i in 0 until cellCount) {
                    val pl = margin + i * (pillW + gap)
                    val pr = pl + pillW
                    cellRectsOut?.add(RectF(pl, boxTop, pr, boxBot))
                    canvas.drawRoundRect(RectF(pl, boxTop, pr, boxBot), rad, rad, drawPaint)
                    drawCellContentsCentered(canvas, pl, boxTop, pillW, boxBot, cells[i], design, textPaint)
                }
                drawPaint.style = Paint.Style.FILL
                return boxBot
            }
            HomeDesign.TYPEWRITER -> {
                val gap = Theme.dp(6f)
                val cardW = (contentW - gap * (cellCount - 1)) / cellCount
                val tabH = Theme.dp(4f)
                for (i in 0 until cellCount) {
                    val cl = margin + i * (cardW + gap)
                    val cr = cl + cardW
                    cellRectsOut?.add(RectF(cl, boxTop, cr, boxBot))
                    canvas.drawRect(cl, boxTop, cr, boxTop + tabH, Theme.fillPaint)
                    DrawKit.drawCrispBorder(canvas, cl, boxTop, cr, boxBot, Theme.borderPx, Theme.fgStrokePaint)
                    drawCellContentsCentered(canvas, cl, boxTop + Theme.dp(2f), cardW, boxBot, cells[i], design, textPaint)
                }
                return boxBot
            }
            HomeDesign.CASSETTE -> {
                val deckBot = boxTop + Theme.infoBoxH
                DrawKit.drawCrispBorder(canvas, margin, boxTop, boxRight, deckBot, Theme.borderPx, Theme.fgStrokePaint)
                val spoolW = Theme.dp(22f)
                val reelR = Theme.dp(5.5f)
                val reelCy = (boxTop + deckBot) * 0.5f
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = Theme.borderPx
                drawPaint.color = Theme.fg
                canvas.drawCircle(margin + spoolW * 0.5f + Theme.dp(2f), reelCy, reelR, drawPaint)
                canvas.drawCircle(boxRight - spoolW * 0.5f - Theme.dp(2f), reelCy, reelR, drawPaint)
                drawPaint.style = Paint.Style.FILL
                canvas.drawCircle(margin + spoolW * 0.5f + Theme.dp(2f), reelCy, Theme.dp(1.8f), drawPaint)
                canvas.drawCircle(boxRight - spoolW * 0.5f - Theme.dp(2f), reelCy, Theme.dp(1.8f), drawPaint)

                val innerL = margin + spoolW + Theme.dp(4f)
                val innerW = (contentW - (spoolW + Theme.dp(4f)) * 2f).coerceAtLeast(40f)
                val cW = innerW / cellCount
                for (i in 0 until cellCount) {
                    val cl = innerL + i * cW
                    val cr = cl + cW
                    cellRectsOut?.add(RectF(cl, boxTop, cr, deckBot))
                    if (i > 0) DrawKit.drawDottedVLine(canvas, cl, boxTop + Theme.dp(6f), deckBot - Theme.dp(6f), Theme.dottedStep, Theme.fgPaint)
                    drawCellContentsCentered(canvas, cl, boxTop, cW, deckBot, cells[i], design, textPaint)
                }
                return deckBot
            }
            else -> Unit
        }

        drawInfoBoxFrame(canvas, margin, boxTop, boxRight, boxBot, design, drawPaint)
        for (i in 0 until cellCount) {
            val cl = margin + i * cellW
            val cr = cl + cellW
            cellRectsOut?.add(RectF(cl, boxTop, cr, boxBot))
            if (i > 0) {
                if (design == HomeDesign.GAZETTE) {
                    val divX = cl.roundToInt().toFloat()
                    canvas.drawRect(divX, boxTop + Theme.dp(6f), divX + 1.5f, boxBot - Theme.dp(6f), Theme.dimPaint)
                } else {
                    DrawKit.drawDottedVLine(canvas, cl, boxTop + Theme.dp(6f), boxBot - Theme.dp(6f), Theme.dottedStep, Theme.fgPaint)
                }
                if (design == HomeDesign.BLUEPRINT) {
                    val tick = Theme.dp(3f)
                    canvas.drawRect(cl - tick * 0.5f, boxTop - tick, cl + tick * 0.5f, boxTop + tick, Theme.fgPaint)
                    canvas.drawRect(cl - tick * 0.5f, boxBot - tick, cl + tick * 0.5f, boxBot + tick, Theme.fgPaint)
                }
            }
            drawCellContentsCentered(canvas, cl, boxTop, cellW, boxBot, cells[i], design, textPaint)
        }
        return boxBot
    }

    fun drawVerticalInfoStack(
        canvas: Canvas,
        left: Float,
        stackW: Float,
        stackTop: Float,
        cells: List<HomeMetricRenderItem>,
        textPaint: TextPaint,
        cellRectsOut: MutableList<RectF>?,
    ): Float {
        val cellH = Theme.dp(50f)
        val gap = Theme.dp(6f)
        cellRectsOut?.clear()
        var y = stackTop
        for (i in cells.indices) {
            val cb = y + cellH
            val cr = left + stackW
            cellRectsOut?.add(RectF(left, y, cr, cb))
            canvas.drawRect(left, y, cr, cb, Theme.bgPaint)
            DrawKit.drawCrispBorder(canvas, left, y, cr, cb, Theme.borderPx, Theme.fgStrokePaint)

            val padX = Theme.dp(8f)
            val maxW = (stackW - padX * 2f).coerceAtLeast(16f)
            val item = cells[i]
            Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.1f)
            val cap = TextUtils.ellipsize(item.caption, textPaint, maxW, TextUtils.TruncateAt.END).toString()
            Fonts.drawPixelText(canvas, cap, left + padX, y + Theme.dp(15f), textPaint)

            if (item.pageCount > 1) {
                val dotsW = item.pageCount * Theme.pageDotSize + (item.pageCount - 1) * Theme.pageDotSize
                drawCellDotsLeftAligned(canvas, cr - padX - dotsW, y + Theme.dp(10f), item)
            }

            Fonts.applyMono(textPaint, Theme.dp(14f), Theme.fg)
            val valText = TextUtils.ellipsize(item.value, textPaint, maxW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(valText, left + padX, y + Theme.dp(36f), textPaint)

            y = cb + gap
        }
        return if (cells.isEmpty()) stackTop else y - gap
    }

    fun drawAppsBlock(
        canvas: Canvas,
        left: Float,
        blockW: Float,
        appsTop: Float,
        design: HomeDesign,
        apps: List<HomeAppRenderItem>,
        metrics: BlockMetrics,
        editMode: Boolean,
        draggingAppIdx: Int,
        textPaint: TextPaint,
        drawPaint: Paint,
        bitmapPaint: Paint,
        onRecordAppHit: ((RectF, Int) -> Unit)?,
    ): Float {
        if (apps.isEmpty()) return appsTop
        val cols = metrics.cols
        val rowPitch = metrics.rowPitch
        val framePadV = metrics.framePadV

        if (design == HomeDesign.CRT_BEZEL) {
            val frameBot = appsTop + metrics.totalHeight
            val frameRight = left + blockW
            drawScanlines(canvas, left, appsTop, frameRight, frameBot, drawPaint)
            DrawKit.drawCrispBorder(canvas, left, appsTop, frameRight, frameBot, Theme.borderPx, Theme.fgStrokePaint)
            val inset = Theme.dp(2.5f)
            drawPaint.style = Paint.Style.STROKE
            drawPaint.strokeWidth = 1.5f
            drawPaint.color = Theme.dim
            DrawKit.drawCrispBorder(canvas, left + inset, appsTop + inset, frameRight - inset, frameBot - inset, 1.5f, drawPaint)
            drawPaint.style = Paint.Style.FILL
        }

        val innerL = if (design == HomeDesign.CRT_BEZEL) left + Theme.dp(6f) else left
        val innerW = if (design == HomeDesign.CRT_BEZEL) (blockW - Theme.dp(12f)).coerceAtLeast(40f) else blockW
        val gridTop = appsTop + framePadV

        if (design == HomeDesign.MATRIX_TAGS) {
            for (slot in metrics.tagSlots) {
                val i = slot.index
                val app = apps[i]
                val pl = left + slot.l
                val pt = appsTop + slot.t
                val pr = left + slot.r
                val pb = appsTop + slot.b
                val hitRect = RectF(pl, pt, pr, pb)
                onRecordAppHit?.invoke(hitRect, i)

                if (editMode && i == draggingAppIdx) {
                    DrawKit.drawCrispBorder(canvas, pl, pt, pr, pb, Theme.borderPx * 1.4f, Theme.fgStrokePaint)
                    continue
                }

                val filled = (i % 3 == 0)
                if (filled) {
                    canvas.drawRect(pl, pt, pr, pb, Theme.fillPaint)
                    Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.ink)
                } else {
                    canvas.drawRect(pl, pt, pr, pb, Theme.bgPaint)
                    DrawKit.drawCrispBorder(canvas, pl, pt, pr, pb, Theme.borderPx, Theme.fgStrokePaint)
                    Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.fg)
                }
                val fm = textPaint.fontMetrics
                val cy = (pt + pb) * 0.5f - (fm.ascent + fm.descent) * 0.5f
                val ell = TextUtils.ellipsize(app.label, textPaint, (pr - pl - Theme.dp(14f)).coerceAtLeast(16f), TextUtils.TruncateAt.END).toString()
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(ell, (pl + pr) * 0.5f, cy, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
            return appsTop + metrics.totalHeight
        }

        for (i in apps.indices) {
            val app = apps[i]
            val r = i / cols
            val c = i % cols
            val colGap = when (design) {
                HomeDesign.HANDHELD, HomeDesign.BLUEPRINT, HomeDesign.CASSETTE -> Theme.dp(8f)
                HomeDesign.TERMINAL, HomeDesign.TELETEXT, HomeDesign.GAZETTE, HomeDesign.SPLIT_DECK -> Theme.dp(10f)
                HomeDesign.TEXT_ONLY -> if (cols == 2) Theme.dp(12f) else 0f
                HomeDesign.DASHBOARD -> Theme.dp(4f)
                else -> 0f
            }
            val cellW = (innerW - colGap * (cols - 1)) / cols
            val cellLeft = innerL + c * (cellW + colGap)
            val cellTop = gridTop + r * rowPitch
            val hitRect = RectF(cellLeft, cellTop - Theme.dp(3f), cellLeft + cellW, cellTop + rowPitch - Theme.dp(2f))
            onRecordAppHit?.invoke(hitRect, i)

            if (editMode && i == draggingAppIdx) {
                DrawKit.drawCrispBorder(canvas, cellLeft + 2f, cellTop, cellLeft + cellW - 2f, cellTop + rowPitch - Theme.dp(6f), Theme.borderPx, Theme.fgStrokePaint)
                continue
            }

            when (design) {
                HomeDesign.TEXT_ONLY -> {
                    val tx = cellLeft + Theme.dp(2f)
                    val maxW = (cellW - Theme.dp(10f)).coerceAtLeast(24f)
                    val cy = cellTop + rowPitch * 0.5f
                    Fonts.applyMono(textPaint, Theme.dp(if (cols == 1) 17.5f else 14.5f), Theme.fg)
                    val fm = textPaint.fontMetrics
                    val base = cy - (fm.ascent + fm.descent) * 0.5f
                    val ell = TextUtils.ellipsize(app.label, textPaint, maxW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ell, tx, base, textPaint)
                }

                HomeDesign.TELETEXT -> {
                    val cardB = cellTop + rowPitch - Theme.dp(6f)
                    val cy = (cellTop + cardB) * 0.5f
                    val badgeW = Theme.dp(32f)
                    val badgeH = Theme.dp(20f)
                    val badgeR = RectF(cellLeft, cy - badgeH * 0.5f, cellLeft + badgeW, cy + badgeH * 0.5f)
                    canvas.drawRect(badgeR, Theme.fillPaint)
                    Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.ink, 0.06f)
                    textPaint.textAlign = Paint.Align.CENTER
                    val bFm = textPaint.fontMetrics
                    Fonts.drawPixelText(canvas, "${101 + i}", badgeR.centerX(), badgeR.centerY() - (bFm.ascent + bFm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT

                    val tx = badgeR.right + Theme.dp(8f)
                    val maxW = (cellLeft + cellW - tx - Theme.dp(4f)).coerceAtLeast(16f)
                    Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, maxW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ell, tx, cy - (fm.ascent + fm.descent) * 0.5f, textPaint)
                    DrawKit.drawDottedHLine(canvas, cellLeft, cellLeft + cellW, cardB, Theme.dottedStep, Theme.dimPaint)
                }

                HomeDesign.TERMINAL -> {
                    val cardB = cellTop + rowPitch - Theme.dp(6f)
                    val cy = (cellTop + cardB) * 0.5f
                    val iconSz = Theme.snapInt(20f)
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, cellLeft + Theme.dp(2f), (cy - iconSz * 0.5f).roundToInt().toFloat(), bitmapPaint)

                    val caretX = cellLeft + iconSz + Theme.dp(8f)
                    Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.dim)
                    val fm = textPaint.fontMetrics
                    val base = cy - (fm.ascent + fm.descent) * 0.5f
                    canvas.drawText(">", caretX, base, textPaint)

                    val tx = caretX + Theme.dp(12f)
                    val maxW = (cellLeft + cellW - tx - Theme.dp(2f)).coerceAtLeast(16f)
                    Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.fg)
                    val ell = TextUtils.ellipsize(app.label, textPaint, maxW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ell, tx, base, textPaint)
                    DrawKit.drawDottedHLine(canvas, cellLeft, cellLeft + cellW, cardB, Theme.dottedStep, Theme.dimPaint)
                }

                HomeDesign.GAZETTE -> {
                    val cardB = cellTop + rowPitch - Theme.dp(6f)
                    val cy = (cellTop + cardB) * 0.5f
                    val iconSz = Theme.snapInt(18f)
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    val ix = (cellLeft + cellW - iconSz - Theme.dp(2f)).roundToInt().toFloat()
                    canvas.drawBitmap(bmp, ix, (cy - iconSz * 0.5f).roundToInt().toFloat(), bitmapPaint)

                    val maxW = (ix - cellLeft - Theme.dp(6f)).coerceAtLeast(16f)
                    Fonts.applyMono(textPaint, Theme.dp(12.5f), Theme.fg)
                    val fm = textPaint.fontMetrics
                    val base = cy - (fm.ascent + fm.descent) * 0.5f
                    val ell = TextUtils.ellipsize(app.label, textPaint, maxW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ell, cellLeft + Theme.dp(2f), base, textPaint)
                    canvas.drawRect(cellLeft, cardB - 1f, cellLeft + cellW, cardB, Theme.dimPaint)
                }

                HomeDesign.HANDHELD -> {
                    val cardB = cellTop + rowPitch - Theme.dp(8f)
                    val cardR = cellLeft + cellW - Theme.dp(2f)
                    val sh = Theme.dp(2.5f)
                    canvas.drawRect(cellLeft + sh, cellTop + sh, cardR + sh, cardB + sh, Theme.dimPaint)
                    canvas.drawRect(cellLeft, cellTop, cardR, cardB, Theme.bgPaint)
                    DrawKit.drawCrispBorder(canvas, cellLeft, cellTop, cardR, cardB, Theme.borderPx, Theme.fgStrokePaint)

                    val iconSz = Theme.snapInt(28f)
                    val cx = (cellLeft + cardR) * 0.5f
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    val iy = (cellTop + Theme.dp(10f)).roundToInt().toFloat()
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), iy, bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.homeLabel)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cardR - cellLeft - Theme.dp(10f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, cardB - Theme.dp(8f) - fm.descent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.BLUEPRINT -> {
                    val cardB = cellTop + rowPitch - Theme.dp(8f)
                    val cardR = cellLeft + cellW
                    DrawKit.drawCrispBorder(canvas, cellLeft, cellTop, cardR, cardB, 1.5f, Theme.dimPaint.apply { style = Paint.Style.STROKE; strokeWidth = 1.5f })
                    Theme.dimPaint.style = Paint.Style.FILL
                    drawCornerTicks(canvas, cellLeft, cellTop, cardR, cardB, Theme.dp(3f), drawPaint)

                    val coord = "${'A' + r}${c + 1}"
                    Fonts.applyPixel(textPaint, Theme.dp(7f), Theme.dim, 0.08f)
                    Fonts.drawPixelText(canvas, coord, cellLeft + Theme.dp(5f), cellTop + Theme.dp(11f), textPaint)

                    val iconSz = Theme.snapInt(24f)
                    val cx = (cellLeft + cardR) * 0.5f
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), (cellTop + Theme.dp(14f)).roundToInt().toFloat(), bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.homeLabel)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cellW - Theme.dp(8f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, cardB - Theme.dp(7f) - fm.descent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.SPLIT_DECK -> {
                    val cardB = cellTop + rowPitch - Theme.dp(6f)
                    val cardR = cellLeft + cellW
                    DrawKit.drawCrispBorder(canvas, cellLeft, cellTop, cardR, cardB, 1.5f, Theme.dimPaint.apply { style = Paint.Style.STROKE; strokeWidth = 1.5f })
                    Theme.dimPaint.style = Paint.Style.FILL

                    val iconSz = Theme.snapInt(24f)
                    val cx = (cellLeft + cardR) * 0.5f
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), (cellTop + Theme.dp(8f)).roundToInt().toFloat(), bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.homeLabel)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cellW - Theme.dp(8f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, cardB - Theme.dp(6f) - fm.descent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.POCKET_WATCH -> {
                    val iconSz = Theme.snapInt(26f)
                    val labelMaxW = cellW - Theme.dp(4f)
                    val cx = cellLeft + cellW * 0.5f
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    val iconX = (cx - iconSz * 0.5f).roundToInt().toFloat()
                    val iconY = (cellTop + Theme.dp(4f)).roundToInt().toFloat()
                    canvas.drawBitmap(bmp, iconX, iconY, bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(8.5f), Theme.homeLabel)
                    val lblFm = textPaint.fontMetrics
                    val label = TextUtils.ellipsize(app.label, textPaint, labelMaxW, TextUtils.TruncateAt.END).toString()
                    val labelBase = iconY + iconSz + Theme.dp(5f) - lblFm.ascent
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(label, cx, labelBase, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.TYPEWRITER -> {
                    val rowB = cellTop + rowPitch - Theme.dp(4f)
                    val cy = (cellTop + rowB) * 0.5f
                    val keyTag = "[F${i + 1}]"
                    Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.08f)
                    val keyW = textPaint.measureText(keyTag)
                    val kFm = textPaint.fontMetrics
                    textPaint.textAlign = Paint.Align.RIGHT
                    Fonts.drawPixelText(canvas, keyTag, cellLeft + cellW - Theme.dp(2f), cy - (kFm.ascent + kFm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT

                    val maxLabelW = (cellW - keyW - Theme.dp(18f)).coerceAtLeast(32f)
                    Fonts.applyMono(textPaint, Theme.dp(14f), Theme.fg)
                    val fm = textPaint.fontMetrics
                    val label = TextUtils.ellipsize(app.label, textPaint, maxLabelW, TextUtils.TruncateAt.END).toString()
                    val labelW = textPaint.measureText(label)
                    canvas.drawText(label, cellLeft + Theme.dp(2f), cy - (fm.ascent + fm.descent) * 0.5f, textPaint)

                    val dotsStart = cellLeft + labelW + Theme.dp(10f)
                    val dotsEnd = cellLeft + cellW - keyW - Theme.dp(10f)
                    if (dotsEnd > dotsStart + Theme.dp(8f)) {
                        DrawKit.drawDottedHLine(canvas, dotsStart, dotsEnd, cy + Theme.dp(3f), Theme.dottedStep * 1.4f, Theme.dimPaint)
                    }
                    canvas.drawRect(cellLeft, rowB - 1f, cellLeft + cellW, rowB, Theme.dimPaint.apply { alpha = 85 })
                    Theme.dimPaint.alpha = 255
                }

                HomeDesign.DASHBOARD -> {
                    val cardB = cellTop + rowPitch - Theme.dp(4f)
                    val cardR = cellLeft + cellW
                    DrawKit.drawCrispBorder(canvas, cellLeft, cellTop, cardR, cardB, Theme.borderPx, Theme.fgStrokePaint)
                    val iconSz = Theme.snapInt(22f)
                    val cx = (cellLeft + cardR) * 0.5f
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), (cellTop + Theme.dp(9f)).roundToInt().toFloat(), bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(8.8f), Theme.fg)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cellW - Theme.dp(8f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, cardB - Theme.dp(7f) - fm.descent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.CASSETTE -> {
                    val cardB = cellTop + rowPitch - Theme.dp(6f)
                    val cardR = cellLeft + cellW
                    DrawKit.drawCrispBorder(canvas, cellLeft, cellTop, cardR, cardB, Theme.borderPx, Theme.fgStrokePaint)
                    canvas.drawRect(cellLeft, cellTop, cellLeft + Theme.dp(4f), cardB, Theme.fillPaint)

                    val iconSz = Theme.snapInt(22f)
                    val ix = (cellLeft + Theme.dp(10f)).roundToInt().toFloat()
                    val iy = ((cellTop + cardB) * 0.5f - iconSz * 0.5f).roundToInt().toFloat()
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, ix, iy, bitmapPaint)

                    val tx = ix + iconSz + Theme.dp(8f)
                    val maxW = (cardR - tx - Theme.dp(6f)).coerceAtLeast(16f)
                    Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
                    val ell = TextUtils.ellipsize(app.label, textPaint, maxW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ell, tx, cellTop + Theme.dp(22f), textPaint)

                    Fonts.applyPixel(textPaint, Theme.dp(7f), Theme.dim, 0.08f)
                    Fonts.drawPixelText(canvas, "CH ${String.format("%02d", i + 1)}", tx, cellTop + Theme.dp(36f), textPaint)
                }

                HomeDesign.MATRIX_TAGS -> Unit

                HomeDesign.ORGANIZER, HomeDesign.CRT_BEZEL -> {
                    val iconSz = Theme.homeIconSize
                    val labelMaxW = cellW - Theme.dp(6f)
                    val cx = cellLeft + cellW * 0.5f
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    val iconX = (cx - iconSz * 0.5f).roundToInt().toFloat()
                    val iconY = cellTop.roundToInt().toFloat()
                    canvas.drawBitmap(bmp, iconX, iconY, bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.homeLabelTextPx, Theme.homeLabel)
                    val lblFm = textPaint.fontMetrics
                    val label = TextUtils.ellipsize(app.label, textPaint, labelMaxW, TextUtils.TruncateAt.END).toString()
                    val labelBase = iconY + iconSz + Theme.homeLabelGap - lblFm.ascent
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(label, cx, labelBase, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }
            }
        }
        return appsTop + metrics.totalHeight
    }

    fun drawRetroSearchBar(
        canvas: Canvas,
        r: RectF,
        design: HomeDesign,
        totalDrawerAppsCount: Int,
        textPaint: TextPaint,
        drawPaint: Paint,
    ) {
        val searchHint = if (totalDrawerAppsCount > 0) "Search all $totalDrawerAppsCount apps" else "Search apps"
        when (design) {
            HomeDesign.HANDHELD -> {
                val sh = Theme.dp(3f)
                canvas.drawRect(r.left + sh, r.top + sh, r.right + sh, r.bottom + sh, Theme.dimPaint)
                canvas.drawRect(r, Theme.bgPaint)
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx * 1.15f, Theme.fgStrokePaint)
            }
            HomeDesign.CRT_BEZEL -> {
                drawScanlines(canvas, r.left, r.top, r.right, r.bottom, drawPaint)
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
                val inset = Theme.dp(3f)
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = 1.5f
                drawPaint.color = Theme.dim
                DrawKit.drawCrispBorder(canvas, r.left + inset, r.top + inset, r.right - inset, r.bottom - inset, 1.5f, drawPaint)
                drawPaint.style = Paint.Style.FILL
            }
            HomeDesign.BLUEPRINT -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
                drawCornerTicks(canvas, r.left, r.top, r.right, r.bottom, Theme.dp(4f), drawPaint)
            }
            HomeDesign.GAZETTE, HomeDesign.TEXT_ONLY -> {
                canvas.drawRect(r.left, r.bottom - Theme.borderPx * 1.1f, r.right, r.bottom, Theme.fgPaint)
                DrawKit.drawDottedHLine(canvas, r.left, r.right, r.top, Theme.dottedStep, Theme.dimPaint)
            }
            HomeDesign.SPLIT_DECK -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
                canvas.drawRect(r.left, r.top, r.left + Theme.dp(6f), r.bottom, Theme.fillPaint)
            }
            HomeDesign.TELETEXT -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
                canvas.drawRect(r.left, r.top, r.left + Theme.dp(42f), r.bottom, Theme.fillPaint)
                Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.ink, 0.08f)
                textPaint.textAlign = Paint.Align.CENTER
                val fm = textPaint.fontMetrics
                Fonts.drawPixelText(canvas, "P200", r.left + Theme.dp(21f), r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
            HomeDesign.POCKET_WATCH -> {
                val rad = r.height() * 0.45f
                drawPaint.color = Theme.fg
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = Theme.borderPx
                canvas.drawRoundRect(r, rad, rad, drawPaint)
                drawPaint.style = Paint.Style.FILL
            }
            HomeDesign.DASHBOARD -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
                val goW = Theme.dp(40f)
                canvas.drawRect(r.right - goW, r.top, r.right, r.bottom, Theme.fillPaint)
                Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.ink, 0.08f)
                textPaint.textAlign = Paint.Align.CENTER
                val fm = textPaint.fontMetrics
                Fonts.drawPixelText(canvas, "GO", r.right - goW * 0.5f, r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
            HomeDesign.CASSETTE -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
                canvas.drawRect(r.left, r.top, r.left + Theme.dp(5f), r.bottom, Theme.fillPaint)
                canvas.drawRect(r.right - Theme.dp(5f), r.top, r.right, r.bottom, Theme.fillPaint)
            }
            HomeDesign.MATRIX_TAGS -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
            }
            HomeDesign.TYPEWRITER -> {
                canvas.drawRect(r.left, r.bottom - Theme.borderPx * 1.1f, r.right, r.bottom, Theme.fgPaint)
                canvas.drawRect(r.left, r.top, r.left + Theme.dp(34f), r.top + Theme.dp(3f), Theme.fillPaint)
            }
            HomeDesign.TERMINAL, HomeDesign.ORGANIZER -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
            }
        }

        if (design == HomeDesign.TERMINAL) {
            Fonts.applyMono(textPaint, Theme.dp(14f), Theme.fg)
            val pFm = textPaint.fontMetrics
            val base = r.centerY() - (pFm.ascent + pFm.descent) * 0.5f
            canvas.drawText(">", r.left + Theme.dp(14f), base, textPaint)
            val termHint = if (totalDrawerAppsCount > 0) "find_app ($totalDrawerAppsCount)" else "find_app"
            Fonts.applyMono(textPaint, Theme.dp(13f), Theme.dim)
            val tFm = textPaint.fontMetrics
            val tBase = r.centerY() - (tFm.ascent + tFm.descent) * 0.5f
            val tx = r.left + Theme.dp(32f)
            canvas.drawText(termHint, tx, tBase, textPaint)
            val tw = textPaint.measureText(termHint)
            canvas.drawRect(tx + tw + Theme.dp(4f), r.centerY() - Theme.dp(6f), tx + tw + Theme.dp(11f), r.centerY() + Theme.dp(6f), Theme.fgPaint)
        } else {
            val leftOff = when (design) {
                HomeDesign.TELETEXT -> Theme.dp(56f)
                HomeDesign.SPLIT_DECK -> Theme.dp(24f)
                else -> Theme.dp(18f)
            }
            Fonts.drawMagnifier(canvas, r.left + leftOff, r.centerY(), Theme.dp(6f), Theme.borderPx * 0.95f, Theme.dimPaint)
            Fonts.applyMono(textPaint, Theme.dp(13f), Theme.dim)
            val sFm = textPaint.fontMetrics
            canvas.drawText(searchHint, r.left + leftOff + Theme.dp(18f), r.centerY() - (sFm.ascent + sFm.descent) * 0.5f, textPaint)
        }
    }

    private fun drawCellContentsCentered(
        canvas: Canvas,
        cellLeft: Float,
        boxTop: Float,
        cellW: Float,
        boxBot: Float,
        item: HomeMetricRenderItem,
        design: HomeDesign,
        textPaint: TextPaint,
    ) {
        val maxCellW = (cellW - Theme.dp(10f)).coerceAtLeast(Theme.dp(24f))
        val cx = cellLeft + cellW * 0.5f
        val rawCap = if (design == HomeDesign.TERMINAL) "[${item.caption}]" else item.caption
        Fonts.applyPixel(textPaint, Theme.infoCaptionTextPx, Theme.homeLabel, 0.12f)
        textPaint.textAlign = Paint.Align.CENTER
        val capText = TextUtils.ellipsize(rawCap, textPaint, maxCellW, TextUtils.TruncateAt.END).toString()
        Fonts.drawPixelText(canvas, capText, cx, boxTop + Theme.dp(17f), textPaint)

        Fonts.applyMono(textPaint, Theme.infoValueTextPx, Theme.fg)
        val valText = TextUtils.ellipsize(item.value, textPaint, maxCellW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(valText, cx, boxTop + Theme.dp(37.5f), textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        drawCellDots(canvas, cx, boxBot - Theme.dp(9.5f), item)
    }

    private fun drawCellDots(canvas: Canvas, cx: Float, dy: Float, item: HomeMetricRenderItem) {
        val pages = item.pageCount
        if (pages <= 1) return
        val dotSz = Theme.pageDotSize
        val dotGap = dotSz * 1.15f
        val totalDotW = pages * dotSz + (pages - 1) * dotGap
        var dx = (cx - totalDotW * 0.5f).roundToInt().toFloat()
        val y = dy.roundToInt().toFloat()
        val active = item.currentPage
        for (dp in 0 until pages) {
            val pPaint = if (dp == active) Theme.fgPaint else Theme.dimPaint
            canvas.drawRect(dx, y, dx + dotSz, y + dotSz, pPaint)
            dx += dotSz + dotGap
        }
    }

    private fun drawCellDotsLeftAligned(canvas: Canvas, startX: Float, y: Float, item: HomeMetricRenderItem) {
        val pages = item.pageCount
        if (pages <= 1) return
        val dotSz = Theme.pageDotSize * 0.85f
        val dotGap = dotSz * 1.1f
        var dx = startX
        val active = item.currentPage
        for (dp in 0 until pages) {
            val pPaint = if (dp == active) Theme.fgPaint else Theme.dimPaint
            canvas.drawRect(dx, y, dx + dotSz, y + dotSz, pPaint)
            dx += dotSz + dotGap
        }
    }

    private fun drawInfoBoxFrame(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, design: HomeDesign, drawPaint: Paint) {
        when (design) {
            HomeDesign.TERMINAL -> {
                DrawKit.drawCrispBorder(canvas, l, t, r, b, Theme.borderPx, Theme.fgStrokePaint)
                val k = Theme.dp(7f)
                val thick = Theme.borderPx * 1.7f
                canvas.drawRect(l, t, l + k, t + thick, Theme.fgPaint)
                canvas.drawRect(l, t, l + thick, t + k, Theme.fgPaint)
                canvas.drawRect(r - k, t, r, t + thick, Theme.fgPaint)
                canvas.drawRect(r - thick, t, r, t + k, Theme.fgPaint)
                canvas.drawRect(l, b - thick, l + k, b, Theme.fgPaint)
                canvas.drawRect(l, b - k, l + thick, b, Theme.fgPaint)
                canvas.drawRect(r - k, b - thick, r, b, Theme.fgPaint)
                canvas.drawRect(r - thick, b - k, r, b, Theme.fgPaint)
            }
            HomeDesign.BLUEPRINT -> {
                DrawKit.drawCrispBorder(canvas, l, t, r, b, Theme.borderPx, Theme.fgStrokePaint)
                drawCornerTicks(canvas, l, t, r, b, Theme.dp(5f), drawPaint)
            }
            HomeDesign.CRT_BEZEL -> {
                drawScanlines(canvas, l, t, r, b, drawPaint)
                DrawKit.drawCrispBorder(canvas, l, t, r, b, Theme.borderPx, Theme.fgStrokePaint)
                val inset = Theme.dp(2.5f)
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = 1.5f
                drawPaint.color = Theme.dim
                DrawKit.drawCrispBorder(canvas, l + inset, t + inset, r - inset, b - inset, 1.5f, drawPaint)
                drawPaint.style = Paint.Style.FILL
            }
            HomeDesign.GAZETTE -> {
                canvas.drawRect(l, t, r, t + Theme.borderPx * 1.3f, Theme.fgPaint)
                canvas.drawRect(l, b - Theme.borderPx, r, b, Theme.fgPaint)
            }
            else -> {
                DrawKit.drawCrispBorder(canvas, l, t, r, b, Theme.borderPx, Theme.fgStrokePaint)
            }
        }
    }

    fun drawCornerTicks(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, arm: Float, drawPaint: Paint) {
        val sw = Theme.borderPx
        drawPaint.style = Paint.Style.FILL
        drawPaint.color = Theme.fg
        val corners = arrayOf(l to t, r to t, l to b, r to b)
        for ((cx, cy) in corners) {
            canvas.drawRect(cx - arm, cy - sw * 0.5f, cx + arm, cy + sw * 0.5f, drawPaint)
            canvas.drawRect(cx - sw * 0.5f, cy - arm, cx + sw * 0.5f, cy + arm, drawPaint)
        }
    }

    fun drawScanlines(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, drawPaint: Paint) {
        drawPaint.style = Paint.Style.FILL
        drawPaint.color = Theme.fg
        drawPaint.alpha = 22
        val step = Theme.dp(3.5f).coerceAtLeast(3f)
        var y = t + step * 0.5f
        while (y < b) {
            canvas.drawRect(l, y, r, y + 1f, drawPaint)
            y += step
        }
        drawPaint.alpha = 255
    }
}

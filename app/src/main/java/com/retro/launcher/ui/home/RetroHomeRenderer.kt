package com.retro.launcher.ui.home

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.AppGrid
import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.Icons
import com.retro.launcher.core.TempUnit
import com.retro.launcher.core.Theme
import com.retro.launcher.data.WeatherFormat
import com.retro.launcher.ui.DrawKit
import kotlin.math.ceil
import kotlin.math.max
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
        val variableGrid: Boolean = false,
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
            HomeDesign.CINEMA, HomeDesign.SAIL, HomeDesign.GROOVE, HomeDesign.PAPERFOLD,
            HomeDesign.PRISM, HomeDesign.VERSE, HomeDesign.GARDEN, HomeDesign.LUNAR,
            HomeDesign.TRAIL, HomeDesign.PULSE,
            HomeDesign.POSTER, HomeDesign.DIAL, HomeDesign.ALMANAC,
            HomeDesign.MOSAIC, HomeDesign.HONEYCOMB, HomeDesign.HEADLINERS,
            HomeDesign.TICKETS, HomeDesign.FILES, HomeDesign.TIMELINE -> BlockMetrics(
                1, 0f, Theme.dp(AppGrid.height(design, appCount)), 0f, variableGrid = true,
            )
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
            HomeDesign.RETICLE -> {
                val cols = 3
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(74f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.ORBITAL -> {
                val cols = 3
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(76f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.BOTTOM_HUD -> {
                val cols = 4
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val natural = rows * Theme.homeRowPitch
                val pitch = if (!hasWidgets && natural <= availZoneH + Theme.dp(16f)) {
                    min(Theme.homeRowPitch, availZoneH / rows.coerceAtLeast(3))
                } else {
                    Theme.homeRowPitch
                }
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.RAIL_LEFT -> {
                val cols = if (isSplitSide && appCount >= 7) 2 else 1
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(if (cols == 1) 36f else 34f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.CAPSULE_MOD -> {
                val cols = 4
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(74f)
                BlockMetrics(cols, pitch, rows * pitch, 0f)
            }
            HomeDesign.NOTCH_DECK -> {
                val cols = 3
                val rows = ceil(appCount / cols.toFloat()).toInt().coerceAtLeast(1)
                val pitch = Theme.dp(72f)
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

    fun measureVerticalSpineHeight(cellCount: Int): Float {
        if (cellCount <= 0) return 0f
        val cellH = Theme.dp(54f)
        val gap = Theme.dp(8f)
        return cellCount * cellH + (cellCount - 1) * gap
    }

    fun measureBottomHudHeight(): Float {
        return Theme.dateChipH + Theme.dp(6f) + Theme.infoBoxH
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
        when (design) {
            HomeDesign.ORBITAL,
            HomeDesign.RETICLE,
            HomeDesign.BOTTOM_HUD,
            HomeDesign.RAIL_LEFT,
            HomeDesign.CAPSULE_MOD,
            HomeDesign.NOTCH_DECK,
            -> return drawCustomTopBar(
                canvas, w, margin, headerTop, design, dateStr, weatherShort, weatherFull,
                batteryTempC, weatherEnabled, showPhoneTemp, tempUnit,
                textPaint, drawPaint, settingsRectOut, tempRectOut,
            )
            else -> Unit
        }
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
            else -> Unit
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
            HomeDesign.RETICLE -> {
                val boxBotRT = boxTop + Theme.dp(72f)
                val cy = (boxTop + boxBotRT) * 0.5f
                val cx = margin + contentW * 0.5f
                // Dotted crosshair coordinate grid + outer corner brackets
                DrawKit.drawDottedHLine(canvas, margin, boxRight, cy, Theme.dottedStep, Theme.dimPaint)
                for (i in 0 until cellCount) {
                    val cl = margin + i * cellW
                    val cr = cl + cellW
                    cellRectsOut?.add(RectF(cl, boxTop, cr, boxBotRT))
                    if (i > 0) {
                        DrawKit.drawDottedVLine(canvas, cl, boxTop, boxBotRT, Theme.dottedStep, Theme.dimPaint)
                        drawReticleTarget(canvas, cl, cy, Theme.dp(3.5f), drawPaint)
                    }
                    val padT = Theme.dp(2f)
                    drawCellContentsCentered(canvas, cl, boxTop + padT, cellW, boxBotRT - padT, cells[i], design, textPaint)
                }
                drawCornerBrackets(canvas, margin, boxTop, boxRight, boxBotRT, Theme.dp(8f), Theme.borderPx, drawPaint)
                drawReticleTarget(canvas, cx, boxTop, Theme.dp(3f), drawPaint)
                drawReticleTarget(canvas, cx, boxBotRT, Theme.dp(3f), drawPaint)
                return boxBotRT
            }
            HomeDesign.ORBITAL -> {
                val dia = min((contentW - Theme.dp(12f)) / cellCount.toFloat(), Theme.dp(86f)).coerceAtLeast(Theme.dp(56f))
                val orbBot = boxTop + dia + Theme.dp(4f)
                val totalCirclesW = dia * cellCount
                val gap = ((contentW - totalCirclesW) / (cellCount - 1).coerceAtLeast(1)).coerceAtLeast(Theme.dp(4f))
                val startX = margin + (contentW - (totalCirclesW + gap * (cellCount - 1))) * 0.5f
                val outerR = dia * 0.5f
                val innerR = (outerR - Theme.dp(3.5f)).coerceAtLeast(outerR * 0.78f)
                val cy = boxTop + outerR
                // Subtle orbital equator line behind circles
                DrawKit.drawDottedHLine(canvas, margin + outerR * 0.5f, boxRight - outerR * 0.5f, cy, Theme.dottedStep * 1.3f, Theme.dimPaint)

                for (i in 0 until cellCount) {
                    val cl = startX + i * (dia + gap)
                    val cx = cl + outerR
                    cellRectsOut?.add(RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR))

                    canvas.drawCircle(cx, cy, outerR, Theme.bgPaint)
                    drawPaint.style = Paint.Style.STROKE
                    drawPaint.strokeWidth = Theme.borderPx
                    drawPaint.color = Theme.fg
                    canvas.drawCircle(cx, cy, outerR, drawPaint)

                    // Partial segmented inner ring arc
                    drawPaint.strokeWidth = 1.5f
                    drawPaint.color = Theme.dim
                    val innerRect = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
                    canvas.drawArc(innerRect, -135f, 90f, false, drawPaint)
                    canvas.drawArc(innerRect, 45f, 90f, false, drawPaint)
                    drawPaint.style = Paint.Style.FILL

                    val item = cells[i]
                    val maxOrbW = (dia * 0.78f).coerceAtLeast(Theme.dp(24f))
                    Fonts.applyPixel(textPaint, Theme.dp(7.5f), Theme.homeLabel, 0.1f)
                    textPaint.textAlign = Paint.Align.CENTER
                    val capText = TextUtils.ellipsize(item.caption, textPaint, maxOrbW, TextUtils.TruncateAt.END).toString()
                    Fonts.drawPixelText(canvas, capText, cx, cy - Theme.dp(9.5f), textPaint)

                    Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
                    val valFm = textPaint.fontMetrics
                    val valText = TextUtils.ellipsize(item.value, textPaint, maxOrbW, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(valText, cx, cy + Theme.dp(8f) - (valFm.ascent + valFm.descent) * 0.2f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    drawCellDots(canvas, cx, cy + outerR - Theme.dp(11f), item)
                }
                return orbBot
            }
            HomeDesign.CAPSULE_MOD -> {
                val capH = Theme.dp(80f)
                val capBot = boxTop + capH
                val orbDia = min(capH, (contentW * 0.36f)).coerceAtLeast(Theme.dp(56f))
                val orbR = orbDia * 0.5f
                val orbCx = margin + orbR
                val orbCy = boxTop + orbR

                // Left primary circular telemetry bubble (Cell 0)
                if (cells.isNotEmpty()) {
                    val item = cells[0]
                    cellRectsOut?.add(RectF(margin, boxTop, margin + orbDia, boxTop + orbDia))
                    canvas.drawCircle(orbCx, orbCy, orbR, Theme.fillPaint)
                    val maxOrbW = (orbDia * 0.78f).coerceAtLeast(Theme.dp(24f))
                    Fonts.applyPixel(textPaint, Theme.dp(7.8f), Theme.ink, 0.1f)
                    textPaint.textAlign = Paint.Align.CENTER
                    Fonts.drawPixelText(canvas, TextUtils.ellipsize(item.caption, textPaint, maxOrbW, TextUtils.TruncateAt.END).toString(), orbCx, orbCy - Theme.dp(9f), textPaint)
                    Fonts.applyMono(textPaint, Theme.dp(14.5f), Theme.ink)
                    val vFm = textPaint.fontMetrics
                    canvas.drawText(TextUtils.ellipsize(item.value, textPaint, maxOrbW, TextUtils.TruncateAt.END).toString(), orbCx, orbCy + Theme.dp(9f) - (vFm.ascent + vFm.descent) * 0.25f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (item.pageCount > 1) {
                        val dotSz = Theme.pageDotSize * 0.85f
                        val dotGap = dotSz * 1.1f
                        val totDotW = item.pageCount * dotSz + (item.pageCount - 1) * dotGap
                        var dx = orbCx - totDotW * 0.5f
                        val dy = orbCy + orbR - Theme.dp(10f)
                        for (dp in 0 until item.pageCount) {
                            drawPaint.color = Theme.ink
                            drawPaint.alpha = if (dp == item.currentPage) 255 else 110
                            canvas.drawRect(dx, dy, dx + dotSz, dy + dotSz, drawPaint)
                            dx += dotSz + dotGap
                        }
                        drawPaint.alpha = 255
                    }
                }

                // Right 2 stacked stadium pill bubbles (Cells 1, 2)
                val pillL = margin + orbDia + Theme.dp(8f)
                val pillW = (boxRight - pillL).coerceAtLeast(48f)
                val pillGap = Theme.dp(6f)
                val pillH = (capH - pillGap) * 0.5f
                val pillRad = pillH * 0.5f
                for (k in 0 until min(2, cells.size - 1)) {
                    val item = cells[k + 1]
                    val pt = boxTop + k * (pillH + pillGap)
                    val pb = pt + pillH
                    cellRectsOut?.add(RectF(pillL, pt, boxRight, pb))
                    drawPaint.style = Paint.Style.STROKE
                    drawPaint.strokeWidth = Theme.borderPx
                    drawPaint.color = Theme.fg
                    canvas.drawRoundRect(RectF(pillL, pt, boxRight, pb), pillRad, pillRad, drawPaint)
                    drawPaint.style = Paint.Style.FILL

                    val padX = Theme.dp(14f)
                    val cy = (pt + pb) * 0.5f
                    Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.1f)
                    val cFm = textPaint.fontMetrics
                    val capW = (pillW * 0.42f).coerceAtLeast(24f)
                    val capStr = TextUtils.ellipsize(item.caption, textPaint, capW, TextUtils.TruncateAt.END).toString()
                    Fonts.drawPixelText(canvas, capStr, pillL + padX, cy - (cFm.ascent + cFm.descent) * 0.5f, textPaint)

                    val dotsExtra = if (item.pageCount > 1) (item.pageCount * Theme.pageDotSize + item.pageCount * Theme.dp(2f) + Theme.dp(6f)) else 0f
                    Fonts.applyMono(textPaint, Theme.dp(13.5f), Theme.fg)
                    val vFm = textPaint.fontMetrics
                    val valMaxW = (pillW - capW - padX * 2f - dotsExtra - Theme.dp(6f)).coerceAtLeast(20f)
                    textPaint.textAlign = Paint.Align.RIGHT
                    val valX = boxRight - padX - dotsExtra
                    canvas.drawText(TextUtils.ellipsize(item.value, textPaint, valMaxW, TextUtils.TruncateAt.END).toString(), valX, cy - (vFm.ascent + vFm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (item.pageCount > 1) {
                        drawCellDotsLeftAligned(canvas, boxRight - padX - dotsExtra + Theme.dp(4f), cy - Theme.pageDotSize * 0.4f, item)
                    }
                }
                return capBot
            }
            HomeDesign.NOTCH_DECK -> {
                val gap = Theme.dp(6f)
                val podW = (contentW - gap * (cellCount - 1)) / cellCount
                val bevel = Theme.dp(7f)
                for (i in 0 until cellCount) {
                    val pl = margin + i * (podW + gap)
                    val pr = pl + podW
                    cellRectsOut?.add(RectF(pl, boxTop, pr, boxBot))
                    drawChamferedBox(canvas, pl, boxTop, pr, boxBot, bevel, filled = false, drawPaint = drawPaint)
                    // Top bevel accent tab
                    canvas.drawRect(pl + bevel + Theme.dp(2f), boxTop, pr - bevel - Theme.dp(2f), boxTop + Theme.dp(3f), Theme.fillPaint)
                    drawCellContentsCentered(canvas, pl, boxTop + Theme.dp(2f), podW, boxBot, cells[i], design, textPaint)
                }
                return boxBot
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

    /**
     * Vertical node spine for [HomeDesign.RAIL_LEFT]: continuous vertical line with circular
     * markers and crisp rounded telemetry pills.
     */
    fun drawVerticalSpineMetrics(
        canvas: Canvas,
        left: Float,
        stackW: Float,
        stackTop: Float,
        cells: List<HomeMetricRenderItem>,
        textPaint: TextPaint,
        drawPaint: Paint,
        cellRectsOut: MutableList<RectF>?,
    ): Float {
        val cellH = Theme.dp(54f)
        val gap = Theme.dp(8f)
        val spineX = left + Theme.dp(5f)
        val cardL = spineX + Theme.dp(9f)
        val cardW = (left + stackW - cardL).coerceAtLeast(36f)
        cellRectsOut?.clear()

        if (cells.isNotEmpty()) {
            val spineEnd = stackTop + cells.size * cellH + (cells.size - 1) * gap - cellH * 0.5f
            DrawKit.drawDottedVLine(canvas, spineX, stackTop + cellH * 0.5f, spineEnd, Theme.dottedStep, Theme.dimPaint)
        }

        var y = stackTop
        val rad = Theme.dp(7f)
        for (i in cells.indices) {
            val cb = y + cellH
            val cr = left + stackW
            val cy = (y + cb) * 0.5f
            cellRectsOut?.add(RectF(left, y, cr, cb))

            // Node circle + connector on the spine
            canvas.drawCircle(spineX, cy, Theme.dp(3.5f), Theme.fillPaint)
            canvas.drawRect(spineX + Theme.dp(3.5f), cy - 0.8f, cardL, cy + 0.8f, Theme.dimPaint)

            drawPaint.style = Paint.Style.STROKE
            drawPaint.strokeWidth = Theme.borderPx
            drawPaint.color = Theme.fg
            canvas.drawRoundRect(RectF(cardL, y, cr, cb), rad, rad, drawPaint)
            drawPaint.style = Paint.Style.FILL

            val padX = Theme.dp(7f)
            val maxW = (cardW - padX * 2f).coerceAtLeast(16f)
            val item = cells[i]
            Fonts.applyPixel(textPaint, Theme.dp(7.8f), Theme.dim, 0.1f)
            Fonts.drawPixelText(canvas, TextUtils.ellipsize(item.caption, textPaint, maxW, TextUtils.TruncateAt.END).toString(), cardL + padX, y + Theme.dp(16f), textPaint)

            if (item.pageCount > 1) {
                val dotsW = item.pageCount * Theme.pageDotSize + (item.pageCount - 1) * Theme.pageDotSize
                drawCellDotsLeftAligned(canvas, cr - padX - dotsW, y + Theme.dp(10.5f), item)
            }

            Fonts.applyMono(textPaint, Theme.dp(13.5f), Theme.fg)
            canvas.drawText(TextUtils.ellipsize(item.value, textPaint, maxW, TextUtils.TruncateAt.END).toString(), cardL + padX, y + Theme.dp(38f), textPaint)
            y = cb + gap
        }
        return if (cells.isEmpty()) stackTop else y - gap
    }

    /**
     * Bottom-docked telemetry band for [HomeDesign.BOTTOM_HUD]: renders inverted date header strip
     * and the 3-column metrics strip directly at `hudTop`. Returns bottom Y of telemetry band.
     */
    fun drawBottomHudTelemetry(
        canvas: Canvas,
        margin: Float,
        contentW: Float,
        hudTop: Float,
        dateStr: String,
        weatherShort: String,
        cells: List<HomeMetricRenderItem>,
        textPaint: TextPaint,
        drawPaint: Paint,
        cellRectsOut: MutableList<RectF>?,
    ): Float {
        val barH = Theme.dateChipH
        val barBot = hudTop + barH
        val right = margin + contentW
        canvas.drawRect(margin, hudTop, right, barBot, Theme.fillPaint)
        val pad = Theme.dp(10f)
        val cy = hudTop + barH * 0.5f

        Fonts.applyMono(textPaint, Theme.dateChipTextPx, Theme.ink)
        val dFm = textPaint.fontMetrics
        canvas.drawText("HUD // $dateStr", margin + pad, cy - (dFm.ascent + dFm.descent) * 0.5f, textPaint)

        if (weatherShort.isNotEmpty()) {
            Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.ink, 0.08f)
            val wFm = textPaint.fontMetrics
            textPaint.textAlign = Paint.Align.RIGHT
            Fonts.drawPixelText(canvas, weatherShort, right - pad, cy - (wFm.ascent + wFm.descent) * 0.5f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        val boxTop = barBot + Theme.dp(6f)
        return drawHorizontalInfoStrip(
            canvas = canvas,
            margin = margin,
            contentW = contentW,
            boxTop = boxTop,
            design = HomeDesign.BOTTOM_HUD,
            cells = cells,
            textPaint = textPaint,
            drawPaint = drawPaint,
            cellRectsOut = cellRectsOut,
        )
    }

    private fun drawGridApp(
        canvas: Canvas, design: HomeDesign, app: HomeAppRenderItem, index: Int, count: Int, slot: RectF,
        text: TextPaint, paint: Paint, bitmap: Paint,
    ) {
        val gap = Theme.dp(2.5f)
        val l = slot.left + gap
        val r = slot.right - gap
        val t = slot.top + gap
        val b = slot.bottom - gap
        val cx = slot.centerX()
        val cy = slot.centerY()
        val w = r - l
        val h = b - t
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Theme.borderPx
        paint.color = Theme.dim

        fun icon(x: Float, y: Float, dp: Float) {
            val size = min(Theme.dp(dp), w * 0.78f).roundToInt().coerceAtLeast(1)
            val image = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, size)
            canvas.drawBitmap(image, (x - size / 2f).roundToInt().toFloat(), (y - size / 2f).roundToInt().toFloat(), bitmap)
        }
        fun label(x: Float, y: Float, width: Float, size: Float, align: Paint.Align = Paint.Align.CENTER) {
            Fonts.applyMono(text, Theme.dp(size), Theme.homeLabel)
            text.textAlign = align
            val value = TextUtils.ellipsize(app.label, text, width.coerceAtLeast(1f), TextUtils.TruncateAt.END)
            canvas.drawText(value.toString(), x, y - (text.ascent() + text.descent()) / 2f, text)
            text.textAlign = Paint.Align.LEFT
        }

        when (design) {
            HomeDesign.CINEMA -> {
                canvas.drawRect(l, t, r, b, paint)
                for (i in 0..4) {
                    val x = l + w * (0.06f + i * 0.19f)
                    canvas.drawRect(x, t + gap, x + w * 0.12f, t + 2 * gap, Theme.dimPaint)
                    canvas.drawRect(x, b - 2 * gap, x + w * 0.12f, b - gap, Theme.dimPaint)
                }
                icon(cx, cy - Theme.dp(7f), 26f)
                label(cx, b - Theme.dp(15f), w - gap * 2, 10f)
            }
            HomeDesign.SAIL, HomeDesign.LUNAR, HomeDesign.TRAIL -> {
                icon(cx, cy - Theme.dp(8f), 25f)
                label(cx, b - Theme.dp(11f), w, 9.5f)
                if (design == HomeDesign.SAIL) {
                    canvas.drawArc(l + gap, b - Theme.dp(9f), r - gap, b, 20f, 140f, false, paint)
                } else if (design == HomeDesign.TRAIL) {
                    canvas.drawCircle(cx, b, gap, Theme.dimPaint)
                    if (index % 5 != 4 && index + 1 < count) {
                        val rise = if (index / 5 % 2 == 0) 11f else -11f
                        canvas.drawLine(cx, b, cx + slot.width(), b + Theme.dp(rise), paint)
                    }
                } else {
                    canvas.drawArc(cx - Theme.dp(19f), cy - Theme.dp(27f), cx + Theme.dp(19f),
                        cy + Theme.dp(11f), 145f, 250f, false, paint)
                }
            }
            HomeDesign.GROOVE -> {
                canvas.drawCircle(l + Theme.dp(16f), cy, Theme.dp(15f), paint)
                icon(l + Theme.dp(16f), cy, 16f)
                label(l + Theme.dp(38f), cy, w - Theme.dp(41f), 11.5f, Paint.Align.LEFT)
                canvas.drawRect(l, b, r, b + 1, Theme.dimPaint)
            }
            HomeDesign.PAPERFOLD -> {
                val d = Theme.dp(12f)
                canvas.drawPath(Path().apply {
                    moveTo(l, t); lineTo(r - d, t); lineTo(r, t + d); lineTo(r, b); lineTo(l, b); close()
                    moveTo(r - d, t); lineTo(r - d, t + d); lineTo(r, t + d)
                }, paint)
                icon(l + Theme.dp(19f), cy, 21f)
                label(l + Theme.dp(37f), cy, w - Theme.dp(45f), 11f, Paint.Align.LEFT)
            }
            HomeDesign.PRISM -> {
                val y = cy - Theme.dp(7f)
                canvas.save()
                canvas.rotate(45f, cx, y)
                val d = Theme.dp(15f)
                canvas.drawRect(cx - d, y - d, cx + d, y + d, paint)
                canvas.restore()
                icon(cx, y, 18f)
                label(cx, b - gap, w, 9f)
            }
            HomeDesign.VERSE -> {
                val large = index < 4
                Fonts.applyMono(text, Theme.dp(if (large) 23f else 13f), if (large) Theme.fg else Theme.dim)
                text.typeface = Typeface.SERIF
                text.textAlign = Paint.Align.LEFT
                val name = TextUtils.ellipsize(app.label, text, w - gap, TextUtils.TruncateAt.END)
                canvas.drawText(name.toString(), l, cy - (text.ascent() + text.descent()) / 2, text)
                if (large) canvas.drawRect(l, b, r - gap, b + 1, Theme.dimPaint)
            }
            HomeDesign.GARDEN -> {
                val inset = w * 0.09f
                val radius = min(w * 0.41f, h * 0.46f)
                canvas.drawPath(Path().apply {
                    moveTo(l + inset, b); lineTo(l + inset, t + radius)
                    arcTo(RectF(l + inset, t, r - inset, t + 2 * radius), 180f, 180f)
                    lineTo(r - inset, b); close()
                }, paint)
                icon(cx, cy - gap, 26f)
                label(cx, b - Theme.dp(12f), w - 2 * inset - gap, 9f)
            }
            HomeDesign.PULSE -> {
                canvas.drawRoundRect(l, t, r, b, gap, gap, paint)
                canvas.drawRect(l + gap, t + gap, l + 4 * gap, t + 2 * gap, if (index % 4 == 0) Theme.fgPaint else Theme.dimPaint)
                icon(cx, cy - Theme.dp(5f), 23f)
                label(cx, b - Theme.dp(9f), w - 2 * gap, 9f)
            }
            HomeDesign.POSTER, HomeDesign.ALMANAC -> {
                val poster = design == HomeDesign.POSTER
                val start = l + Theme.dp(if (poster) 21f else 32f)
                if (poster) {
                    Fonts.applyMono(text, Theme.dp(9f), Theme.dim)
                    text.textAlign = Paint.Align.LEFT
                    canvas.drawText((index + 1).toString().padStart(2, '0'), l, cy, text)
                } else {
                    icon(l + Theme.dp(12f), cy, 20f)
                    canvas.drawRect(l, b, r - gap, b + Theme.dp(0.45f), Theme.dimPaint)
                }
                Fonts.applyMono(text, Theme.dp(if (poster) 20f else 16f), Theme.fg)
                text.typeface = if (poster) Typeface.DEFAULT_BOLD else Typeface.SERIF
                text.textAlign = Paint.Align.LEFT
                val name = TextUtils.ellipsize(app.label, text, (r - start - gap).coerceAtLeast(1f), TextUtils.TruncateAt.END)
                canvas.drawText(name.toString(), start, cy - (text.ascent() + text.descent()) / 2, text)
            }
            HomeDesign.DIAL -> {
                icon(cx, cy - Theme.dp(7f), if (index < 8) 28f else 23f)
                label(cx, b - Theme.dp(8f), w, 9.5f)
            }
            HomeDesign.MOSAIC -> {
                val big = slot.height() > Theme.dp(90f)
                canvas.drawRect(l, t, r, b, if (big) Theme.fgStrokePaint else paint)
                if (big) {
                    val d = Theme.dp(5f)
                    canvas.drawRect(l, t, l + 3 * d, t + d, Theme.fgPaint)
                    canvas.drawRect(r - 3 * d, b - d, r, b, Theme.fgPaint)
                }
                icon(cx, cy - Theme.dp(if (big) 10f else 7f), if (big) 43f else 24f)
                label(cx, b - Theme.dp(if (big) 21f else 10f), w - 2 * gap, if (big) 13f else 9.5f)
            }
            HomeDesign.HONEYCOMB -> {
                val radius = min(w / 2f, Theme.dp(23f))
                val y = t + radius
                val half = radius / 2f
                val arm = radius * 0.866f
                val path = Path().apply {
                    moveTo(cx, y - radius); lineTo(cx + arm, y - half); lineTo(cx + arm, y + half)
                    lineTo(cx, y + radius); lineTo(cx - arm, y + half); lineTo(cx - arm, y - half); close()
                }
                canvas.drawPath(path, paint)
                icon(cx, y, 22f)
                label(cx, b - Theme.dp(6f), w, 9f)
            }
            HomeDesign.HEADLINERS -> {
                if (index < 3) {
                    canvas.drawRoundRect(l, t, r, b, Theme.dp(9f), Theme.dp(9f), paint)
                    canvas.drawRect(cx - w * 0.12f, t, cx + w * 0.12f, t + Theme.dp(3f), Theme.fgPaint)
                    icon(cx, cy - Theme.dp(8f), 37f)
                    label(cx, b - Theme.dp(15f), w - 2 * gap, 11f)
                } else {
                    icon(cx, cy - Theme.dp(7f), 23f)
                    label(cx, b - Theme.dp(8f), w, 9f)
                }
            }
            HomeDesign.TICKETS -> {
                val split = l + min(Theme.dp(40f), w * 0.31f)
                canvas.drawRect(l, t, r, b, paint)
                DrawKit.drawDottedVLine(canvas, split, t, b, Theme.dottedStep, Theme.dimPaint)
                for (y in floatArrayOf(t, b)) canvas.drawCircle(split, y, Theme.dp(3.2f), Theme.bgPaint)
                icon((l + split) / 2, cy, 21f)
                val x = split + Theme.dp(7f)
                Fonts.applyMono(text, Theme.dp(8f), Theme.dim)
                canvas.drawText("NO. " + (index + 1).toString().padStart(2, '0'), x, cy - Theme.dp(4f), text)
                label(x, cy + Theme.dp(7f), r - x - gap, 11f, Paint.Align.LEFT)
            }
            HomeDesign.FILES -> {
                val tab = Theme.dp(10f)
                canvas.drawRect(l, t + tab, r, b, paint)
                canvas.drawRect(l, t, l + w * 0.43f, t + tab, Theme.fgPaint)
                Fonts.applyMono(text, Theme.dp(8f), Theme.ink)
                canvas.drawText((index + 1).toString().padStart(2, '0'), l + gap, t + tab - Theme.dp(2f), text)
                label(cx, cy + tab / 2, w - 3 * gap, 11f)
            }
            HomeDesign.TIMELINE -> {
                val leftSide = index % 2 == 0
                val axis = if (leftSide) slot.right else slot.left
                val dir = if (leftSide) -1f else 1f
                val x = axis + dir * Theme.dp(26f)
                canvas.drawLine(axis, cy, axis + dir * Theme.dp(10f), cy, paint)
                canvas.drawCircle(axis, cy, Theme.dp(3f), Theme.fgPaint)
                icon(x, cy, 23f)
                label(x + dir * Theme.dp(18f), cy, w - Theme.dp(44f), 11f,
                    if (leftSide) Paint.Align.RIGHT else Paint.Align.LEFT)
            }
            else -> error("Unexpected grid $design")
        }
        paint.style = Paint.Style.FILL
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

        if (design == HomeDesign.DIAL) {
            SignatureHome.dial(canvas, innerL + innerW / 2f, gridTop + Theme.dp(146f), innerW)
            if (apps.size > 8) {
                val divider = gridTop + Theme.dp(300f)
                canvas.drawRect(innerL, divider, innerL + innerW, divider + Theme.dp(0.7f), Theme.dimPaint)
            }
        }
        if (design == HomeDesign.TIMELINE) {
            val axis = innerL + innerW / 2f
            canvas.drawLine(axis, gridTop, axis, gridTop + metrics.totalHeight, Theme.fgStrokePaint)
        }
        for (i in apps.indices) {
            val app = apps[i]
            if (metrics.variableGrid) {
                val cell = AppGrid.slot(design, i, apps.size)
                val x = innerL + innerW * cell.left
                val y = gridTop + Theme.dp(cell.top)
                val bounds = RectF(x, y, x + innerW * cell.width, y + Theme.dp(cell.height))
                onRecordAppHit?.invoke(bounds, i)
                if (editMode && i == draggingAppIdx) canvas.drawRect(bounds, Theme.fgStrokePaint)
                else drawGridApp(canvas, design, app, i, apps.size, bounds, textPaint, drawPaint, bitmapPaint)
                continue
            }
            val r = i / cols
            val c = i % cols
            val colGap = when (design) {
                HomeDesign.HANDHELD, HomeDesign.BLUEPRINT, HomeDesign.CASSETTE, HomeDesign.NOTCH_DECK, HomeDesign.RETICLE -> Theme.dp(8f)
                HomeDesign.TERMINAL, HomeDesign.TELETEXT, HomeDesign.GAZETTE, HomeDesign.SPLIT_DECK, HomeDesign.ORBITAL -> Theme.dp(10f)
                HomeDesign.TEXT_ONLY -> if (cols == 2) Theme.dp(12f) else 0f
                HomeDesign.RAIL_LEFT -> if (cols == 2) Theme.dp(10f) else 0f
                HomeDesign.DASHBOARD, HomeDesign.CAPSULE_MOD -> Theme.dp(5f)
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

                HomeDesign.RETICLE -> {
                    val cardB = cellTop + rowPitch - Theme.dp(8f)
                    val cardR = cellLeft + cellW
                    val cx = (cellLeft + cardR) * 0.5f
                    val cy = cellTop + (cardB - cellTop) * 0.42f
                    // Target corner brackets + dotted crosshairs behind icon
                    drawCornerBrackets(canvas, cellLeft, cellTop, cardR, cardB, Theme.dp(5.5f), 1.6f, drawPaint)
                    DrawKit.drawDottedHLine(canvas, cellLeft + Theme.dp(3f), cardR - Theme.dp(3f), cy, Theme.dottedStep * 1.1f, Theme.dimPaint)
                    DrawKit.drawDottedVLine(canvas, cx, cellTop + Theme.dp(3f), cardB - Theme.dp(16f), Theme.dottedStep * 1.1f, Theme.dimPaint)

                    val iconSz = Theme.snapInt(26f)
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), (cy - iconSz * 0.5f).roundToInt().toFloat(), bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.homeLabel)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cellW - Theme.dp(8f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, cardB - Theme.dp(6f) - fm.descent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.ORBITAL -> {
                    val ringR = Theme.dp(22f)
                    val cx = cellLeft + cellW * 0.5f
                    val ringCy = cellTop + ringR + Theme.dp(3f)
                    drawPaint.style = Paint.Style.STROKE
                    drawPaint.strokeWidth = Theme.borderPx
                    drawPaint.color = Theme.fg
                    canvas.drawCircle(cx, ringCy, ringR, drawPaint)
                    drawPaint.style = Paint.Style.FILL

                    val iconSz = Theme.snapInt(24f)
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), (ringCy - iconSz * 0.5f).roundToInt().toFloat(), bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(9.5f), Theme.homeLabel)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cellW - Theme.dp(6f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, ringCy + ringR + Theme.dp(5f) - fm.ascent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.RAIL_LEFT -> {
                    val rowB = cellTop + rowPitch - Theme.dp(4f)
                    val cy = (cellTop + rowB) * 0.5f
                    val idxTag = String.format("%02d", i + 1)
                    Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.08f)
                    val iFm = textPaint.fontMetrics
                    Fonts.drawPixelText(canvas, idxTag, cellLeft, cy - (iFm.ascent + iFm.descent) * 0.5f, textPaint)

                    val tx = cellLeft + Theme.dp(22f)
                    val maxW = (cellLeft + cellW - tx - Theme.dp(2f)).coerceAtLeast(20f)
                    Fonts.applyMono(textPaint, Theme.dp(if (cols == 1) 14f else 12.5f), Theme.fg)
                    val fm = textPaint.fontMetrics
                    canvas.drawText(TextUtils.ellipsize(app.label, textPaint, maxW, TextUtils.TruncateAt.END).toString(), tx, cy - (fm.ascent + fm.descent) * 0.5f, textPaint)
                    canvas.drawRect(cellLeft, rowB - 1f, cellLeft + cellW, rowB, Theme.dimPaint)
                }

                HomeDesign.CAPSULE_MOD -> {
                    val cardB = cellTop + rowPitch - Theme.dp(6f)
                    val cardR = cellLeft + cellW
                    val cx = (cellLeft + cardR) * 0.5f
                    val rad = (cardR - cellLeft) * 0.34f
                    drawPaint.style = Paint.Style.STROKE
                    drawPaint.strokeWidth = 1.5f
                    drawPaint.color = Theme.dim
                    canvas.drawRoundRect(RectF(cellLeft, cellTop, cardR, cardB), rad, rad, drawPaint)
                    drawPaint.style = Paint.Style.FILL

                    val iconSz = Theme.snapInt(24f)
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), (cellTop + Theme.dp(9f)).roundToInt().toFloat(), bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(9f), Theme.homeLabel)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cellW - Theme.dp(8f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, cardB - Theme.dp(7f) - fm.descent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                HomeDesign.NOTCH_DECK -> {
                    val cardB = cellTop + rowPitch - Theme.dp(7f)
                    val cardR = cellLeft + cellW
                    drawChamferedBox(canvas, cellLeft, cellTop, cardR, cardB, Theme.dp(6f), filled = false, drawPaint = drawPaint)
                    val cx = (cellLeft + cardR) * 0.5f
                    val iconSz = Theme.snapInt(24f)
                    val bmp = Icons.getBitmap(app.packageName, app.label, app.iconOverrideId, iconSz)
                    canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), (cellTop + Theme.dp(9f)).roundToInt().toFloat(), bitmapPaint)

                    Fonts.applyMono(textPaint, Theme.dp(9.2f), Theme.homeLabel)
                    val fm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(app.label, textPaint, (cellW - Theme.dp(10f)).coerceAtLeast(12f), TextUtils.TruncateAt.END).toString()
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(ell, cx, cardB - Theme.dp(7f) - fm.descent, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }

                else -> {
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
            HomeDesign.CINEMA, HomeDesign.SAIL, HomeDesign.GROOVE, HomeDesign.PAPERFOLD,
            HomeDesign.PRISM, HomeDesign.VERSE, HomeDesign.GARDEN, HomeDesign.LUNAR,
            HomeDesign.TRAIL, HomeDesign.PULSE,
            HomeDesign.POSTER, HomeDesign.DIAL, HomeDesign.ALMANAC,
            HomeDesign.MOSAIC, HomeDesign.HONEYCOMB, HomeDesign.HEADLINERS,
            HomeDesign.TICKETS, HomeDesign.FILES, HomeDesign.TIMELINE,
            HomeDesign.TERMINAL, HomeDesign.ORGANIZER -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
            }
            HomeDesign.RETICLE -> {
                DrawKit.drawDottedHLine(canvas, r.left + Theme.dp(6f), r.right - Theme.dp(6f), r.top, Theme.dottedStep, Theme.dimPaint)
                DrawKit.drawDottedHLine(canvas, r.left + Theme.dp(6f), r.right - Theme.dp(6f), r.bottom, Theme.dottedStep, Theme.dimPaint)
                drawCornerBrackets(canvas, r.left, r.top, r.right, r.bottom, Theme.dp(7f), Theme.borderPx, drawPaint)
            }
            HomeDesign.ORBITAL, HomeDesign.CAPSULE_MOD -> {
                val rad = r.height() * 0.5f
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = Theme.borderPx
                drawPaint.color = Theme.fg
                canvas.drawRoundRect(r, rad, rad, drawPaint)
                drawPaint.style = Paint.Style.FILL
                if (design == HomeDesign.CAPSULE_MOD) {
                    val dotR = (r.height() - Theme.dp(12f)) * 0.5f
                    val dotCx = r.right - Theme.dp(6f) - dotR
                    canvas.drawCircle(dotCx, r.centerY(), dotR, Theme.fillPaint)
                    Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.ink, 0.08f)
                    val fm = textPaint.fontMetrics
                    textPaint.textAlign = Paint.Align.CENTER
                    Fonts.drawPixelText(canvas, ">", dotCx, r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                }
            }
            HomeDesign.BOTTOM_HUD -> {
                DrawKit.drawCrispBorder(canvas, r.left, r.top, r.right, r.bottom, Theme.borderPx, Theme.fgStrokePaint)
                canvas.drawRect(r.left, r.top, r.left + Theme.dp(30f), r.bottom, Theme.fillPaint)
                Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.ink, 0.08f)
                val fm = textPaint.fontMetrics
                textPaint.textAlign = Paint.Align.CENTER
                Fonts.drawPixelText(canvas, "/", r.left + Theme.dp(15f), r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT
            }
            HomeDesign.RAIL_LEFT -> {
                canvas.drawRect(r.left, r.bottom - Theme.borderPx, r.right, r.bottom, Theme.fgPaint)
                canvas.drawCircle(r.left + Theme.dp(6f), r.centerY(), Theme.dp(3.5f), Theme.fillPaint)
            }
            HomeDesign.NOTCH_DECK -> {
                drawChamferedBox(canvas, r.left, r.top, r.right, r.bottom, Theme.dp(7f), filled = false, drawPaint = drawPaint)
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
                HomeDesign.BOTTOM_HUD -> Theme.dp(44f)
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

    private fun drawCustomTopBar(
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
        val topPx = headerTop.roundToInt().toFloat()
        val ruleY = (headerTop + chipH).roundToInt().toFloat()
        val cy = (topPx + ruleY) * 0.5f
        val rightEdge = w - margin
        val gearR = Theme.dp(7.5f)
        val hasWeather = weatherEnabled && weatherFull.isNotEmpty()
        val showPhone = showPhoneTemp && !batteryTempC.isNaN()
        val pText = if (showPhone) WeatherFormat.formatShortTemp(batteryTempC, tempUnit) else ""

        when (design) {
            HomeDesign.ORBITAL -> {
                // Centered circular-end stadium capsule uniting Date + Weather, flanked by dotted rules + right circular gear button
                val ringGearR = Theme.dp(13f)
                val gearCx = rightEdge - ringGearR
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = Theme.borderPx
                drawPaint.color = Theme.fg
                canvas.drawCircle(gearCx, cy, ringGearR, drawPaint)
                drawPaint.style = Paint.Style.FILL
                Fonts.drawSettingsGear(canvas, gearCx, cy, Theme.dp(6.5f), drawPaint)
                settingsRectOut?.set(gearCx - Theme.dp(18f), topPx - Theme.dp(8f), w, ruleY + Theme.dp(8f))

                val pillText = buildString {
                    append(dateStr.uppercase())
                    if (hasWeather) append("  ·  ").append(weatherShort)
                    if (pText.isNotEmpty()) append("  ").append(pText)
                }
                Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.ink)
                val maxPillW = (w - margin * 2f - ringGearR * 2f - Theme.dp(20f)).coerceAtLeast(80f)
                val ell = TextUtils.ellipsize(pillText, textPaint, maxPillW - Theme.dp(24f), TextUtils.TruncateAt.END).toString()
                val pillW = (textPaint.measureText(ell) + Theme.dp(26f)).coerceAtMost(maxPillW)
                val centerAreaR = gearCx - ringGearR - Theme.dp(8f)
                val pillCx = ((margin + centerAreaR) * 0.5f).coerceAtLeast(margin + pillW * 0.5f)
                val pillRect = RectF(pillCx - pillW * 0.5f, topPx, pillCx + pillW * 0.5f, ruleY)
                val rad = pillRect.height() * 0.5f
                canvas.drawRoundRect(pillRect, rad, rad, Theme.fillPaint)
                if (hasWeather) tempRectOut?.set(pillRect) else tempRectOut?.setEmpty()

                val fm = textPaint.fontMetrics
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(ell, pillRect.centerX(), cy - (fm.ascent + fm.descent) * 0.5f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                if (pillRect.left > margin + Theme.dp(6f)) {
                    DrawKit.drawDottedHLine(canvas, margin, pillRect.left - Theme.dp(4f), cy, Theme.dottedStep, Theme.dimPaint)
                }
                if (centerAreaR > pillRect.right + Theme.dp(6f)) {
                    DrawKit.drawDottedHLine(canvas, pillRect.right + Theme.dp(4f), centerAreaR, cy, Theme.dottedStep, Theme.dimPaint)
                }
                return ruleY
            }

            HomeDesign.CAPSULE_MOD -> {
                // Split Double-Pill Header: Left solid pill date + Right outlined temp capsule + Circular outlined gear
                val gearCircleR = Theme.dp(13f)
                val gearCx = rightEdge - gearCircleR
                drawPaint.style = Paint.Style.STROKE
                drawPaint.strokeWidth = Theme.borderPx
                drawPaint.color = Theme.fg
                canvas.drawCircle(gearCx, cy, gearCircleR, drawPaint)
                drawPaint.style = Paint.Style.FILL
                Fonts.drawSettingsGear(canvas, gearCx, cy, Theme.dp(6.5f), drawPaint)
                settingsRectOut?.set(gearCx - Theme.dp(18f), topPx - Theme.dp(8f), w, ruleY + Theme.dp(8f))

                Fonts.applyMono(textPaint, Theme.dateChipTextPx, Theme.ink)
                val datePad = Theme.dp(13f)
                val dateW = (textPaint.measureText(dateStr) + datePad * 2f).roundToInt().toFloat()
                val dateRect = RectF(margin, topPx, margin + dateW, ruleY)
                val dateRad = dateRect.height() * 0.5f
                canvas.drawRoundRect(dateRect, dateRad, dateRad, Theme.fillPaint)
                val dFm = textPaint.fontMetrics
                canvas.drawText(dateStr, dateRect.left + datePad, cy - (dFm.ascent + dFm.descent) * 0.5f, textPaint)

                val metaLabel = buildString {
                    if (hasWeather) append(weatherShort)
                    if (pText.isNotEmpty()) {
                        if (isNotEmpty()) append(" · ")
                        append(pText)
                    }
                }
                val rightBound = gearCx - gearCircleR - Theme.dp(8f)
                if (metaLabel.isNotEmpty() && rightBound > dateRect.right + Theme.dp(44f)) {
                    Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
                    val metaPad = Theme.dp(11f)
                    val metaW = (textPaint.measureText(metaLabel) + metaPad * 2f).coerceAtMost(rightBound - dateRect.right - Theme.dp(6f))
                    val metaRect = RectF(rightBound - metaW, topPx, rightBound, ruleY)
                    drawPaint.style = Paint.Style.STROKE
                    drawPaint.strokeWidth = Theme.borderPx
                    drawPaint.color = Theme.fg
                    canvas.drawRoundRect(metaRect, dateRad, dateRad, drawPaint)
                    drawPaint.style = Paint.Style.FILL
                    val mFm = textPaint.fontMetrics
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(TextUtils.ellipsize(metaLabel, textPaint, metaW - metaPad, TextUtils.TruncateAt.END).toString(), metaRect.centerX(), cy - (mFm.ascent + mFm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (hasWeather) tempRectOut?.set(metaRect) else tempRectOut?.setEmpty()
                } else {
                    tempRectOut?.setEmpty()
                }
                DrawKit.drawDottedHLine(canvas, margin, rightEdge, ruleY + Theme.dp(4f), Theme.dottedStep * 1.4f, Theme.dimPaint)
                return ruleY + Theme.dp(4f)
            }

            HomeDesign.RETICLE -> {
                // Split corner-bracketed reticle top bar with crosshair target gear ring
                val gearRingR = Theme.dp(12f)
                val gearCx = rightEdge - gearRingR
                drawReticleTarget(canvas, gearCx, cy, gearRingR * 0.9f, drawPaint)
                Fonts.drawSettingsGear(canvas, gearCx, cy, Theme.dp(6f), drawPaint)
                settingsRectOut?.set(gearCx - Theme.dp(18f), topPx - Theme.dp(8f), w, ruleY + Theme.dp(8f))

                Fonts.applyMono(textPaint, Theme.dateChipTextPx, Theme.fg)
                val dPad = Theme.dp(12f)
                val dStr = dateStr.uppercase()
                val dW = textPaint.measureText(dStr) + dPad * 2f
                val dRect = RectF(margin, topPx, margin + dW, ruleY)
                drawCornerBrackets(canvas, dRect.left, dRect.top, dRect.right, dRect.bottom, Theme.dp(6f), Theme.borderPx, drawPaint)
                val dFm = textPaint.fontMetrics
                canvas.drawText(dStr, dRect.left + dPad, cy - (dFm.ascent + dFm.descent) * 0.5f, textPaint)

                val metaStr = buildString {
                    if (hasWeather) append(weatherShort)
                    if (pText.isNotEmpty()) {
                        if (isNotEmpty()) append(" / ")
                        append(pText)
                    }
                }
                val rightBound = gearCx - gearRingR - Theme.dp(10f)
                if (metaStr.isNotEmpty() && rightBound > dRect.right + Theme.dp(36f)) {
                    Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
                    val mFm = textPaint.fontMetrics
                    val mBase = cy - (mFm.ascent + mFm.descent) * 0.5f
                    val mW = textPaint.measureText(metaStr)
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(metaStr, rightBound, mBase, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (hasWeather) tempRectOut?.set(rightBound - mW - Theme.dp(6f), topPx, rightBound + Theme.dp(4f), ruleY) else tempRectOut?.setEmpty()
                } else {
                    tempRectOut?.setEmpty()
                }
                DrawKit.drawDottedHLine(canvas, margin, rightEdge, ruleY + Theme.dp(2f), Theme.dottedStep, Theme.fgPaint)
                return ruleY + Theme.dp(2f)
            }

            HomeDesign.NOTCH_DECK -> {
                // Full-width 45-degree chamfered wing top bar
                val bevel = Theme.dp(7f)
                drawChamferedBox(canvas, margin, topPx, rightEdge, ruleY, bevel, filled = false, drawPaint = drawPaint)
                val gearCx = rightEdge - bevel - Theme.dp(10f)
                drawPaint.style = Paint.Style.FILL
                drawPaint.color = Theme.fg
                Fonts.drawSettingsGear(canvas, gearCx, cy, gearR, drawPaint)
                settingsRectOut?.set(gearCx - Theme.dp(18f), topPx - Theme.dp(8f), w, ruleY + Theme.dp(8f))

                val dLabel = "SYS // ${dateStr.uppercase()}"
                Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.ink)
                val dPad = Theme.dp(11f)
                val tabW = (textPaint.measureText(dLabel) + dPad * 2f + bevel * 0.6f).coerceAtMost((rightEdge - margin) * 0.58f)
                drawChamferedBox(canvas, margin, topPx, margin + tabW, ruleY, bevel, filled = true, drawPaint = drawPaint)
                val dFm = textPaint.fontMetrics
                canvas.drawText(TextUtils.ellipsize(dLabel, textPaint, tabW - dPad * 1.4f, TextUtils.TruncateAt.END).toString(), margin + bevel + Theme.dp(4f), cy - (dFm.ascent + dFm.descent) * 0.5f, textPaint)

                val metaStr = buildString {
                    if (hasWeather) append(weatherShort)
                    if (pText.isNotEmpty()) {
                        if (isNotEmpty()) append(" · ")
                        append(pText)
                    }
                }
                val rightBound = gearCx - gearR - Theme.dp(10f)
                if (metaStr.isNotEmpty() && rightBound > margin + tabW + Theme.dp(32f)) {
                    Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
                    val mFm = textPaint.fontMetrics
                    val mW = textPaint.measureText(metaStr)
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(metaStr, rightBound, cy - (mFm.ascent + mFm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (hasWeather) tempRectOut?.set(rightBound - mW - Theme.dp(6f), topPx, rightBound + Theme.dp(4f), ruleY) else tempRectOut?.setEmpty()
                } else {
                    tempRectOut?.setEmpty()
                }
                return ruleY
            }

            HomeDesign.BOTTOM_HUD -> {
                // Ultra-clean minimal upper strip while full Date + Metrics dock at the BOTTOM!
                val gearCx = rightEdge - gearR - Theme.dp(2f)
                drawPaint.style = Paint.Style.FILL
                drawPaint.color = Theme.fg
                Fonts.drawSettingsGear(canvas, gearCx, cy, gearR, drawPaint)
                settingsRectOut?.set(gearCx - Theme.dp(20f), topPx - Theme.dp(8f), w, ruleY + Theme.dp(8f))

                Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.14f)
                val tagFm = textPaint.fontMetrics
                Fonts.drawPixelText(canvas, "LAUNCH // DECK", margin, cy - (tagFm.ascent + tagFm.descent) * 0.5f, textPaint)

                val metaStr = if (hasWeather) weatherFull else if (pText.isNotEmpty()) pText else ""
                val rightBound = gearCx - gearR - Theme.dp(10f)
                if (metaStr.isNotEmpty() && rightBound > margin + Theme.dp(95f)) {
                    Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
                    val mFm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(metaStr, textPaint, rightBound - margin - Theme.dp(95f), TextUtils.TruncateAt.END).toString()
                    val mW = textPaint.measureText(ell)
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(ell, rightBound, cy - (mFm.ascent + mFm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (hasWeather) tempRectOut?.set(rightBound - mW - Theme.dp(6f), topPx, rightBound + Theme.dp(4f), ruleY) else tempRectOut?.setEmpty()
                } else {
                    tempRectOut?.setEmpty()
                }
                DrawKit.drawDottedHLine(canvas, margin, rightEdge, ruleY, Theme.dottedStep, Theme.dimPaint)
                return ruleY
            }

            HomeDesign.RAIL_LEFT -> {
                // Compact left-spine banner matching 28% vertical spine column + thin hairline rule
                val spineW = ((rightEdge - margin) * 0.30f).roundToInt().toFloat()
                canvas.drawRect(margin, topPx, margin + spineW, ruleY, Theme.fillPaint)
                Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.ink, 0.08f)
                val dFm = textPaint.fontMetrics
                val cap = TextUtils.ellipsize(dateStr.uppercase(), textPaint, spineW - Theme.dp(10f), TextUtils.TruncateAt.END).toString()
                textPaint.textAlign = Paint.Align.CENTER
                Fonts.drawPixelText(canvas, cap, margin + spineW * 0.5f, cy - (dFm.ascent + dFm.descent) * 0.5f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                val gearCx = rightEdge - gearR - Theme.dp(2f)
                drawPaint.style = Paint.Style.FILL
                drawPaint.color = Theme.fg
                Fonts.drawSettingsGear(canvas, gearCx, cy, gearR, drawPaint)
                settingsRectOut?.set(gearCx - Theme.dp(20f), topPx - Theme.dp(8f), w, ruleY + Theme.dp(8f))

                val metaStr = buildString {
                    if (hasWeather) append(weatherShort)
                    if (pText.isNotEmpty()) {
                        if (isNotEmpty()) append(" · ")
                        append(pText)
                    }
                }
                val rightBound = gearCx - gearR - Theme.dp(10f)
                if (metaStr.isNotEmpty() && rightBound > margin + spineW + Theme.dp(24f)) {
                    Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
                    val mFm = textPaint.fontMetrics
                    val ell = TextUtils.ellipsize(metaStr, textPaint, rightBound - (margin + spineW + Theme.dp(8f)), TextUtils.TruncateAt.END).toString()
                    val mW = textPaint.measureText(ell)
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(ell, rightBound, cy - (mFm.ascent + mFm.descent) * 0.5f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT
                    if (hasWeather) tempRectOut?.set(rightBound - mW - Theme.dp(6f), topPx, rightBound + Theme.dp(4f), ruleY) else tempRectOut?.setEmpty()
                } else {
                    tempRectOut?.setEmpty()
                }
                canvas.drawRect(margin + spineW, ruleY - 1.5f, rightEdge, ruleY, Theme.dimPaint)
                return ruleY
            }

            else -> return ruleY
        }
    }

    private fun drawCornerBrackets(
        canvas: Canvas,
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        arm: Float,
        thick: Float,
        drawPaint: Paint,
    ) {
        drawPaint.style = Paint.Style.FILL
        drawPaint.color = Theme.fg
        canvas.drawRect(l, t, l + arm, t + thick, drawPaint)
        canvas.drawRect(l, t, l + thick, t + arm, drawPaint)
        canvas.drawRect(r - arm, t, r, t + thick, drawPaint)
        canvas.drawRect(r - thick, t, r, t + arm, drawPaint)
        canvas.drawRect(l, b - thick, l + arm, b, drawPaint)
        canvas.drawRect(l, b - arm, l + thick, b, drawPaint)
        canvas.drawRect(r - arm, b - thick, r, b, drawPaint)
        canvas.drawRect(r - thick, b - arm, r, b, drawPaint)
    }

    private fun drawReticleTarget(canvas: Canvas, cx: Float, cy: Float, r: Float, drawPaint: Paint) {
        drawPaint.style = Paint.Style.STROKE
        drawPaint.strokeWidth = 1.5f
        drawPaint.color = Theme.fg
        canvas.drawCircle(cx, cy, r, drawPaint)
        drawPaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, (r * 0.28f).coerceAtLeast(1.5f), drawPaint)
    }

    private fun drawChamferedBox(
        canvas: Canvas,
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        bevel: Float,
        filled: Boolean,
        drawPaint: Paint,
    ) {
        val c = min(bevel, min((r - l) * 0.4f, (b - t) * 0.4f)).coerceAtLeast(2f)
        val path = Path().apply {
            moveTo(l + c, t)
            lineTo(r - c, t)
            lineTo(r, t + c)
            lineTo(r, b - c)
            lineTo(r - c, b)
            lineTo(l + c, b)
            lineTo(l, b - c)
            lineTo(l, t + c)
            close()
        }
        if (filled) {
            drawPaint.style = Paint.Style.FILL
            drawPaint.color = Theme.fg
            canvas.drawPath(path, drawPaint)
        } else {
            drawPaint.style = Paint.Style.STROKE
            drawPaint.strokeWidth = Theme.borderPx
            drawPaint.color = Theme.fg
            canvas.drawPath(path, drawPaint)
            drawPaint.style = Paint.Style.FILL
        }
    }
}

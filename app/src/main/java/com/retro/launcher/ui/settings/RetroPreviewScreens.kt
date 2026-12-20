package com.retro.launcher.ui.settings

import android.content.Context
import com.retro.launcher.ui.appendSamples
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.retro.launcher.core.DrawGestureRecognizer
import com.retro.launcher.core.Fonts
import com.retro.launcher.core.AppGrid
import com.retro.launcher.core.PersonalWallpaper
import com.retro.launcher.core.ThemeSpec
import com.retro.launcher.core.HomeDesign
import com.retro.launcher.core.HomeStyles
import com.retro.launcher.core.IconStyle
import com.retro.launcher.core.Icons
import com.retro.launcher.core.Prefs
import com.retro.launcher.core.TempUnit
import com.retro.launcher.core.Theme
import com.retro.launcher.data.AppRepo
import com.retro.launcher.ui.DrawKit
import com.retro.launcher.ui.LauncherHost
import com.retro.launcher.ui.Screen
import com.retro.launcher.ui.home.SignatureHome
import com.retro.launcher.ui.home.HomeAppRenderItem
import com.retro.launcher.ui.home.HomeLayoutMath
import com.retro.launcher.ui.home.HomeMetricRenderItem
import com.retro.launcher.ui.home.RetroHomeRenderer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Crisp inline miniature row thumbnails for [HomeDesign] and [IconStyle] inside Settings pickers.
 */
object RetroPreviewThumbnails {

    fun drawHomeDesignThumbnail(
        canvas: Canvas,
        rect: RectF,
        design: HomeDesign,
        alignBottom: Boolean,
        paint: Paint,
    ) {
        paint.style = Paint.Style.FILL
        paint.color = Theme.bg
        canvas.drawRect(rect, paint)
        DrawKit.drawCrispBorder(canvas, rect.left, rect.top, rect.right, rect.bottom, 1.5f, Theme.fgStrokePaint)

        val p = Theme.dp(3.5f)
        val l = rect.left + p
        val r = rect.right - p
        val t = rect.top + p
        val b = rect.bottom - p
        val w = (r - l).coerceAtLeast(10f)
        val h = (b - t).coerceAtLeast(12f)

        if (design.usesSignatureHeader) {
            paint.color = Theme.fg
            if (design == HomeDesign.DIAL) {
                canvas.drawCircle(rect.centerX(), t + h * 0.39f, w * 0.19f, paint)
                for (i in 0..7) {
                    val cell = AppGrid.slot(design, i, 8)
                    canvas.drawCircle(l + w * (cell.left + cell.width / 2), t + h * (cell.top + 30) / 375f, w * 0.055f, paint)
                }
                return
            }
            if (design.isStudio) {
                canvas.save()
                canvas.translate(l, t)
                val scale = w / Theme.dp(350f)
                canvas.scale(scale, scale)
                SignatureHome.header(canvas, design, 0f, 0f, Theme.dp(350f), null)
                canvas.restore()
            } else canvas.drawRect(l, t, l + w * 0.52f, t + h * 0.2f, paint)
            if (design == HomeDesign.ALMANAC) {
                repeat(9) { i -> canvas.drawCircle(l + w * (0.64f + i % 3 * 0.14f), t + h * (0.04f + i / 3 * 0.08f), w * 0.04f, paint) }
            }
        }
        // Header strip
        val hdrH = h * 0.14f
        paint.color = Theme.fg
        if (!design.usesSignatureHeader) when (design) {
            HomeDesign.SPLIT_DECK -> canvas.drawRect(l, t, r, t + hdrH, paint)
            HomeDesign.TEXT_ONLY -> {
                paint.color = Theme.dim
                canvas.drawRect(l, t + hdrH * 0.3f, l + w * 0.45f, t + hdrH * 0.8f, paint)
            }
            HomeDesign.TERMINAL, HomeDesign.BLUEPRINT -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRect(l, t, l + w * 0.46f, t + hdrH, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.ORBITAL -> {
                // Centered capsule header + right gear ring
                val pW = w * 0.60f
                val pL = l + (w - pW - hdrH) * 0.5f
                canvas.drawRoundRect(RectF(pL, t, pL + pW, t + hdrH), hdrH * 0.5f, hdrH * 0.5f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawCircle(r - hdrH * 0.5f, t + hdrH * 0.5f, hdrH * 0.48f, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.CAPSULE_MOD -> {
                canvas.drawRoundRect(RectF(l, t, l + w * 0.44f, t + hdrH), hdrH * 0.5f, hdrH * 0.5f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRoundRect(RectF(l + w * 0.50f, t, r - hdrH * 1.3f, t + hdrH), hdrH * 0.5f, hdrH * 0.5f, paint)
                canvas.drawCircle(r - hdrH * 0.5f, t + hdrH * 0.5f, hdrH * 0.45f, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.RETICLE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRect(l, t, l + w * 0.48f, t + hdrH, paint)
                canvas.drawCircle(r - hdrH * 0.5f, t + hdrH * 0.5f, hdrH * 0.45f, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.NOTCH_DECK -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRect(l, t, r, t + hdrH, paint)
                paint.style = Paint.Style.FILL
                canvas.drawRect(l, t, l + w * 0.46f, t + hdrH, paint)
            }
            HomeDesign.BOTTOM_HUD -> {
                // Ultra-minimal top strip (main HUD sits cleanly at bottom!)
                paint.color = Theme.dim
                canvas.drawRect(l, t + hdrH * 0.35f, r, t + hdrH * 0.55f, paint)
            }
            HomeDesign.RAIL_LEFT -> {
                canvas.drawRect(l, t, l + w * 0.30f, t + hdrH, paint)
                paint.color = Theme.dim
                canvas.drawRect(l + w * 0.32f, t + hdrH * 0.7f, r, t + hdrH * 0.9f, paint)
            }
            else -> canvas.drawRect(l, t, l + w * 0.46f, t + hdrH, paint)
        }

        val infoTop = t + hdrH + Theme.dp(2f)

        if (design == HomeDesign.SPLIT_DECK || design == HomeDesign.RAIL_LEFT) {
            val deckH = h * 0.56f
            val deckTop = if (alignBottom) b - deckH else infoTop
            val isSpine = (design == HomeDesign.RAIL_LEFT)
            val leftW = w * (if (isSpine) 0.28f else 0.34f)
            val rightL = l + leftW + Theme.dp(2f)
            val rightW = (r - rightL).coerceAtLeast(4f)
            val cellH = (deckH - Theme.dp(4f)) / 3f
            paint.color = Theme.dim
            for (i in 0..2) {
                val cy = deckTop + i * (cellH + Theme.dp(2f))
                if (isSpine) {
                    canvas.drawCircle(l + Theme.dp(1.2f), cy + cellH * 0.5f, Theme.dp(1f), paint)
                    canvas.drawRoundRect(RectF(l + Theme.dp(3.5f), cy, l + leftW, cy + cellH), Theme.dp(2f), Theme.dp(2f), paint)
                } else {
                    canvas.drawRect(l, cy, l + leftW, cy + cellH, paint)
                }
            }
            if (isSpine) {
                paint.color = Theme.fg
                for (i in 0..3) {
                    val ly = deckTop + i * (deckH / 4f)
                    canvas.drawRect(rightL, ly, rightL + rightW * (if (i % 2 == 0) 0.85f else 0.65f), ly + Theme.dp(2f), paint)
                }
            } else {
                val cols = 2
                val tw = (rightW - Theme.dp(2f)) / cols
                val th = (deckH - Theme.dp(4f)) / 2f
                paint.color = Theme.fg
                for (i in 0..3) {
                    val rr = i / cols
                    val cc = i % cols
                    val tx = rightL + cc * (tw + Theme.dp(2f))
                    val ty = deckTop + rr * (th + Theme.dp(2f))
                    canvas.drawRect(tx, ty, tx + tw, ty + th * 0.72f, paint)
                }
            }
            return
        }

        if (design == HomeDesign.BOTTOM_HUD) {
            // Reversed thumbnail: apps either at top OR just above bottom HUD + metrics block!
            val hudH = h * 0.28f
            val hudTop = b - hudH
            val appsH = h * 0.26f
            val upperBot = hudTop - Theme.dp(2.5f)
            val appsTop = if (alignBottom) (upperBot - appsH).coerceAtLeast(infoTop) else infoTop
            paint.color = Theme.fg
            drawMini4ColDots(canvas, l, appsTop, w, appsH, paint)
            canvas.drawRect(l, hudTop, r, hudTop + Theme.dp(3f), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            paint.color = Theme.dim
            canvas.drawRect(l, hudTop + Theme.dp(4f), r, b, paint)
            paint.style = Paint.Style.FILL
            return
        }

        // Info box on top
        val infoH = h * 0.22f
        val infoBot = infoTop + infoH
        paint.color = Theme.dim
        if (!design.usesSignatureHeader) when (design) {
            HomeDesign.TEXT_ONLY -> {
                canvas.drawRect(l, infoTop, r, infoTop + 1f, paint)
                canvas.drawRect(l, infoBot - 1f, r, infoBot, paint)
            }
            HomeDesign.TELETEXT -> {
                paint.color = Theme.fg
                canvas.drawRect(l, infoTop, r, infoTop + infoH * 0.4f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRect(l, infoTop, r, infoBot, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.DASHBOARD -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                val midX = l + w * 0.52f
                canvas.drawRect(l, infoTop, midX - 1f, infoBot, paint)
                val midY = (infoTop + infoBot) * 0.5f
                canvas.drawRect(midX + 1f, infoTop, r, midY - 0.5f, paint)
                canvas.drawRect(midX + 1f, midY + 0.5f, r, infoBot, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.CASSETTE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRect(l, infoTop, r, infoBot, paint)
                canvas.drawCircle(l + Theme.dp(3.5f), (infoTop + infoBot) * 0.5f, Theme.dp(2f), paint)
                canvas.drawCircle(r - Theme.dp(3.5f), (infoTop + infoBot) * 0.5f, Theme.dp(2f), paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.RETICLE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawLine(l, (infoTop + infoBot) * 0.5f, r, (infoTop + infoBot) * 0.5f, paint)
                canvas.drawLine(l + w / 3f, infoTop, l + w / 3f, infoBot, paint)
                canvas.drawLine(l + 2f * w / 3f, infoTop, l + 2f * w / 3f, infoBot, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.ORBITAL -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                val rad = min(w / 6.5f, infoH * 0.48f)
                val cy = (infoTop + infoBot) * 0.5f
                for (i in 0..2) {
                    val cx = l + w * (0.17f + i * 0.33f)
                    canvas.drawCircle(cx, cy, rad, paint)
                }
                paint.style = Paint.Style.FILL
            }
            HomeDesign.CAPSULE_MOD -> {
                val rad = min(w * 0.17f, infoH * 0.48f)
                canvas.drawCircle(l + rad, (infoTop + infoBot) * 0.5f, rad, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                val pL = l + rad * 2f + Theme.dp(2f)
                val ph = (infoH - Theme.dp(1.5f)) * 0.5f
                canvas.drawRoundRect(RectF(pL, infoTop, r, infoTop + ph), ph * 0.5f, ph * 0.5f, paint)
                canvas.drawRoundRect(RectF(pL, infoTop + ph + Theme.dp(1.5f), r, infoBot), ph * 0.5f, ph * 0.5f, paint)
                paint.style = Paint.Style.FILL
            }
            HomeDesign.NOTCH_DECK -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                val cw = (w - Theme.dp(3f)) / 3f
                for (i in 0..2) {
                    val xl = l + i * (cw + Theme.dp(1.5f))
                    canvas.drawRect(xl, infoTop, xl + cw, infoBot, paint)
                }
                paint.style = Paint.Style.FILL
            }
            else -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRect(l, infoTop, r, infoBot, paint)
                paint.style = Paint.Style.FILL
            }
        }

        // Apps block positioned TOP or BOTTOM
        val appsZoneTop = infoBot + Theme.dp(3f)
        val appsH = h * 0.34f
        val appsTop = if (alignBottom) b - appsH else appsZoneTop
        paint.color = Theme.fg

        when (design) {
            HomeDesign.CINEMA, HomeDesign.SAIL, HomeDesign.GROOVE, HomeDesign.PAPERFOLD,
            HomeDesign.PRISM, HomeDesign.VERSE, HomeDesign.GARDEN, HomeDesign.LUNAR,
            HomeDesign.TRAIL, HomeDesign.PULSE,
            HomeDesign.POSTER, HomeDesign.ALMANAC,
            HomeDesign.MOSAIC, HomeDesign.HONEYCOMB, HomeDesign.HEADLINERS,
            HomeDesign.TICKETS, HomeDesign.FILES, HomeDesign.TIMELINE -> {
                val count = if (design.isStudio) 10 else when (design) {
                    HomeDesign.MOSAIC -> 5
                    HomeDesign.HONEYCOMB -> 9
                    HomeDesign.HEADLINERS -> 8
                    HomeDesign.FILES -> 6
                    else -> 4
                }
                val scaleY = appsH / AppGrid.height(design, count)
                for (i in 0 until count) {
                    val cell = AppGrid.slot(design, i, count)
                    val x = l + w * cell.left
                    val y = appsTop + cell.top * scaleY
                    val gap = Theme.dp(0.7f)
                    paint.color = if (i % 2 == 0) Theme.fg else Theme.dim
                    canvas.drawRect(x + gap, y + gap, x + cell.width * w - gap, y + cell.height * scaleY - gap, paint)
                }
            }
            HomeDesign.TEXT_ONLY -> {
                // Horizontal text lines, no icon squares
                for (i in 0..2) {
                    val ly = appsTop + i * (appsH / 3f)
                    val lw = w * (if (i == 1) 0.52f else if (i == 2) 0.68f else 0.76f)
                    canvas.drawRect(l, ly, l + lw, ly + Theme.dp(2f), paint)
                }
            }
            HomeDesign.TELETEXT -> {
                // 2-col numbered pills + titles, no icons
                val cw = (w - Theme.dp(2f)) * 0.5f
                for (i in 0..3) {
                    val rr = i / 2
                    val cc = i % 2
                    val x0 = l + cc * (cw + Theme.dp(2f))
                    val y0 = appsTop + rr * (appsH * 0.5f)
                    paint.color = Theme.fg
                    canvas.drawRect(x0, y0, x0 + cw * 0.34f, y0 + Theme.dp(3f), paint)
                    paint.color = Theme.dim
                    canvas.drawRect(x0 + cw * 0.42f, y0 + 0.5f, x0 + cw, y0 + Theme.dp(2.5f), paint)
                }
            }
            HomeDesign.TERMINAL, HomeDesign.GAZETTE -> {
                // 2-col compact rows
                val cw = (w - Theme.dp(2f)) * 0.5f
                for (i in 0..3) {
                    val rr = i / 2
                    val cc = i % 2
                    val x0 = l + cc * (cw + Theme.dp(2f))
                    val y0 = appsTop + rr * (appsH * 0.5f)
                    paint.color = Theme.fg
                    canvas.drawRect(x0, y0, x0 + Theme.dp(3f), y0 + Theme.dp(3f), paint)
                    paint.color = Theme.dim
                    canvas.drawRect(x0 + Theme.dp(4.5f), y0 + 1f, x0 + cw, y0 + Theme.dp(2.5f), paint)
                }
            }
            HomeDesign.HANDHELD, HomeDesign.BLUEPRINT -> {
                // 3-col cards
                val cw = (w - Theme.dp(4f)) / 3f
                val ch = (appsH - Theme.dp(2f)) * 0.5f
                for (i in 0..5) {
                    val rr = i / 3
                    val cc = i % 3
                    val x0 = l + cc * (cw + Theme.dp(2f))
                    val y0 = appsTop + rr * (ch + Theme.dp(2f))
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1f
                    canvas.drawRect(x0, y0, x0 + cw, y0 + ch, paint)
                }
                paint.style = Paint.Style.FILL
            }
            HomeDesign.CRT_BEZEL -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = Theme.dim
                canvas.drawRect(l, appsTop - 1f, r, appsTop + appsH + 1f, paint)
                paint.style = Paint.Style.FILL
                paint.color = Theme.fg
                drawMini4ColDots(canvas, l + 2f, appsTop + 2f, w - 4f, appsH - 4f, paint)
            }
            HomeDesign.MATRIX_TAGS -> {
                // Wrapping horizontal pill chips, no icons
                val ph = Theme.dp(4f)
                paint.color = Theme.fg
                canvas.drawRect(l, appsTop, l + w * 0.40f, appsTop + ph, paint)
                paint.color = Theme.dim
                canvas.drawRect(l + w * 0.46f, appsTop, r - w * 0.1f, appsTop + ph, paint)
                val y2 = appsTop + ph + Theme.dp(2.5f)
                canvas.drawRect(l, y2, l + w * 0.56f, y2 + ph, paint)
                paint.color = Theme.fg
                canvas.drawRect(l + w * 0.62f, y2, r, y2 + ph, paint)
            }
            HomeDesign.POCKET_WATCH -> {
                // Tight 5-col mini glyph strip
                val cw = w / 5f
                val dot = Theme.dp(2.5f)
                for (i in 0..9) {
                    val rr = i / 5
                    val cc = i % 5
                    val cx = l + cc * cw + cw * 0.5f
                    val cy = appsTop + rr * (appsH * 0.5f) + dot * 0.6f
                    canvas.drawRect(cx - dot * 0.5f, cy - dot * 0.5f, cx + dot * 0.5f, cy + dot * 0.5f, paint)
                }
            }
            HomeDesign.TYPEWRITER -> {
                // Ruled full-width lines with right [F1] tag
                for (i in 0..2) {
                    val ly = appsTop + i * (appsH / 3f)
                    paint.color = Theme.fg
                    canvas.drawRect(l, ly, l + w * (if (i == 1) 0.46f else 0.58f), ly + Theme.dp(2f), paint)
                    paint.color = Theme.dim
                    canvas.drawRect(r - Theme.dp(4.5f), ly, r, ly + Theme.dp(2f), paint)
                }
            }
            HomeDesign.DASHBOARD -> {
                // 4-col calculator keypad grid
                val cw = w / 4f
                val ch = appsH * 0.48f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = Theme.fg
                for (i in 0..7) {
                    val rr = i / 4
                    val cc = i % 4
                    val x0 = l + cc * cw
                    val y0 = appsTop + rr * ch
                    canvas.drawRect(x0 + 0.5f, y0 + 0.5f, x0 + cw - 0.5f, y0 + ch - 0.5f, paint)
                }
                paint.style = Paint.Style.FILL
            }
            HomeDesign.CASSETTE -> {
                // 2-col wide stereo blocks with left accent bar
                val cw = (w - Theme.dp(2f)) * 0.5f
                val ch = appsH * 0.45f
                for (i in 0..3) {
                    val rr = i / 2
                    val cc = i % 2
                    val x0 = l + cc * (cw + Theme.dp(2f))
                    val y0 = appsTop + rr * (ch + Theme.dp(1.5f))
                    paint.color = Theme.fg
                    canvas.drawRect(x0, y0, x0 + Theme.dp(2f), y0 + ch, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1f
                    paint.color = Theme.dim
                    canvas.drawRect(x0, y0, x0 + cw, y0 + ch, paint)
                    paint.style = Paint.Style.FILL
                }
            }
            HomeDesign.ORBITAL -> {
                // 3-col round medallions
                val cw = w / 3f
                val rad = Theme.dp(2.2f)
                for (i in 0..5) {
                    val rr = i / 3
                    val cc = i % 3
                    val cx = l + cc * cw + cw * 0.5f
                    val cy = appsTop + rr * (appsH * 0.5f) + rad + 1f
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1f
                    paint.color = Theme.fg
                    canvas.drawCircle(cx, cy, rad, paint)
                }
                paint.style = Paint.Style.FILL
            }
            HomeDesign.RETICLE -> {
                // 3-col crosshair target dots
                val cw = w / 3f
                val ch = appsH * 0.46f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = Theme.dim
                canvas.drawLine(l, appsTop + ch, r, appsTop + ch, paint)
                canvas.drawLine(l + cw, appsTop, l + cw, appsTop + appsH, paint)
                canvas.drawLine(l + cw * 2f, appsTop, l + cw * 2f, appsTop + appsH, paint)
                paint.style = Paint.Style.FILL
                paint.color = Theme.fg
                for (i in 0..5) {
                    val rr = i / 3
                    val cc = i % 3
                    canvas.drawCircle(l + cc * cw + cw * 0.5f, appsTop + rr * ch + ch * 0.5f, Theme.dp(1.3f), paint)
                }
            }
            HomeDesign.CAPSULE_MOD -> {
                val cw = (w - Theme.dp(3f)) / 4f
                val ch = appsH * 0.46f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = Theme.fg
                for (i in 0..7) {
                    val rr = i / 4
                    val cc = i % 4
                    val x0 = l + cc * (cw + Theme.dp(1f))
                    val y0 = appsTop + rr * (ch + Theme.dp(1.5f))
                    canvas.drawRoundRect(RectF(x0, y0, x0 + cw, y0 + ch), cw * 0.35f, cw * 0.35f, paint)
                }
                paint.style = Paint.Style.FILL
            }
            HomeDesign.NOTCH_DECK -> {
                val cw = (w - Theme.dp(4f)) / 3f
                val ch = appsH * 0.46f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = Theme.fg
                for (i in 0..5) {
                    val rr = i / 3
                    val cc = i % 3
                    val x0 = l + cc * (cw + Theme.dp(2f))
                    val y0 = appsTop + rr * (ch + Theme.dp(1.5f))
                    canvas.drawRect(x0, y0, x0 + cw, y0 + ch, paint)
                }
                paint.style = Paint.Style.FILL
            }
            else -> {
                drawMini4ColDots(canvas, l, appsTop, w, appsH, paint)
            }
        }
    }

    private fun drawMini4ColDots(canvas: Canvas, l: Float, t: Float, w: Float, h: Float, paint: Paint) {
        val cw = w / 4f
        val dot = Theme.dp(3f)
        for (i in 0..7) {
            val rr = i / 4
            val cc = i % 4
            val cx = l + cc * cw + cw * 0.5f
            val cy = t + rr * (h * 0.5f) + dot * 0.6f
            canvas.drawRect(cx - dot * 0.5f, cy - dot * 0.5f, cx + dot * 0.5f, cy + dot * 0.5f, paint)
        }
    }

    fun drawIconStyleThumbnail(
        canvas: Canvas,
        rect: RectF,
        iconStyle: IconStyle,
        bitmapPaint: Paint,
    ) {
        canvas.drawRect(rect, Theme.bgPaint)
        DrawKit.drawCrispBorder(canvas, rect.left, rect.top, rect.right, rect.bottom, 1.5f, Theme.fgStrokePaint)

        val pad = Theme.dp(3.5f)
        val gap = Theme.dp(2.5f)
        val cell = ((rect.width() - pad * 2f - gap) * 0.5f).roundToInt().coerceAtLeast(10)
        val samples = arrayOf(
            "phone" to "Phone",
            "camera" to "Camera",
            "music" to "Music",
            "sparkle" to "AI",
        )
        for (i in samples.indices) {
            val r = i / 2
            val c = i % 2
            val ix = (rect.left + pad + c * (cell + gap)).roundToInt().toFloat()
            val iy = (rect.top + pad + r * (cell + gap)).roundToInt().toFloat()
            val bmp = Icons.getBitmap("", samples[i].second, samples[i].first, cell, iconStyle)
            canvas.drawBitmap(bmp, ix, iy, bitmapPaint)
        }
    }
}

/**
 * Full-screen interactive live preview for [HomeDesign] layouts.
 * Shows the actual selected apps (or sample items), weather/metrics cells,
 * and allows flipping TOP | BOTTOM placement plus cycling & applying any retro layout.
 */
class HomeLayoutPreviewScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val appRepo: AppRepo,
    initialDesign: HomeDesign,
    private val candidate: ThemeSpec? = null,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val fillPaint = Paint()
    private val bitmapPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var topInset = 0
    private var bottomInset = 0
    private var currentIdx: Int = HomeDesign.entries.indexOf(initialDesign).coerceAtLeast(0)
    private var useThemeWallpaper = false
    private var useThemeLayout = false
    private val selectedDesign: HomeDesign
        get() = if (candidate != null && useThemeLayout) candidate.homeDesign else HomeDesign.entries[currentIdx]

    override fun onShow() {
        candidate?.let { Theme.apply(prefs, preview = it, previewDesign = selectedDesign) }
        invalidate()
    }

    override fun onHide() {
        if (candidate != null) Theme.apply(prefs)
    }

    private var statusMessage: String? = null

    private val backRect = RectF()
    private val hitZones = ArrayList<Pair<RectF, () -> Unit>>()
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    private val sampleApps = listOf(
        HomeAppRenderItem("com.google.android.apps.messaging", "Messages", "messages"),
        HomeAppRenderItem("com.google.android.dialer", "Phone", "phone"),
        HomeAppRenderItem("com.android.camera2", "Camera", "camera"),
        HomeAppRenderItem("com.google.android.apps.youtube.music", "YT Music", "music"),
        HomeAppRenderItem("com.google.android.keep", "Notes", "notes"),
        HomeAppRenderItem("com.android.settings", "Settings", "settings"),
        HomeAppRenderItem("com.termux", "Terminal", "terminal"),
        HomeAppRenderItem("com.android.chrome", "Browser", "globe"),
    )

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

        hitZones.clear()
        val design = selectedDesign
        val style = candidate?.pairedBackdropId?.takeIf { useThemeWallpaper } ?: prefs.homeStyleId
        val photo = if (style == PersonalWallpaper.style.id) PersonalWallpaper.active else null
        HomeStyles.drawPreviewBackdrop(canvas, style, w, h, prefs.homeStyleStrength, photo)

        // Top header bar
        val hdrBottom = DrawKit.drawHeader(canvas, w, topInset, candidate?.label ?: "Preview · ${design.label}", true, textPaint, iconPaint, backRect)
        hitZones.add(RectF(backRect) to { host.pop() })

        val margin = Theme.screenMarginH
        val countBadge = if (candidate != null) "" else "${currentIdx + 1}/${HomeDesign.entries.size}"
        Fonts.applyPixel(textPaint, Theme.dp(10f), Theme.dim, 0.1f)
        val cFm = textPaint.fontMetrics
        val hdrCy = topInset + Theme.dp(8f) + Theme.dp(46f) * 0.5f
        textPaint.textAlign = Paint.Align.RIGHT
        Fonts.drawPixelText(canvas, countBadge, w - margin, hdrCy - (cFm.ascent + cFm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        // Bottom control dock geometry
        val pad = Theme.dp(12f)
        val dockL = margin
        val dockR = w - margin
        val innerW = (dockR - dockL) - pad * 2f
        val segH = Theme.dp(30f)
        val btnH = Theme.dp(36f)
        val dockH = pad * 2f + Theme.dp(34f) + Theme.dp(20f) + segH + Theme.dp(10f) + btnH +
            Theme.dp(if (candidate?.pairedBackdropId != null) 70f else 0f)
        val dockB = h - bottomInset - Theme.dp(12f)
        val dockT = dockB - dockH

        // Scaled live Home mockup viewport
        val framePadV = Theme.dp(10f)
        val availH = (dockT - hdrBottom - framePadV * 2f).coerceAtLeast(120f)
        val availW = (w - margin * 2f).coerceAtLeast(120f)
        val virtualW = w
        val virtualH = max(h * 0.72f, availH / (availW / virtualW))
        val scale = min(availW / virtualW, availH / virtualH).coerceIn(0.35f, 0.88f)
        val boxW = virtualW * scale
        val boxH = virtualH * scale
        val boxL = (w - boxW) * 0.5f
        val boxT = hdrBottom + (dockT - hdrBottom - boxH) * 0.5f

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = Theme.bg
        canvas.drawRect(boxL, boxT, boxL + boxW, boxT + boxH, fillPaint)
        canvas.save()
        canvas.clipRect(boxL, boxT, boxL + boxW, boxT + boxH)
        canvas.translate(boxL, boxT)
        HomeStyles.drawPreviewBackdrop(canvas, style, boxW, boxH, prefs.homeStyleStrength, photo)
        canvas.restore()
        DrawKit.drawCrispBorder(canvas, boxL, boxT, boxL + boxW, boxT + boxH, Theme.borderPx, Theme.fgStrokePaint)

        // Render actual Home layout scaled cleanly inside the viewport frame
        canvas.save()
        canvas.clipRect(boxL + Theme.borderPx, boxT + Theme.borderPx, boxL + boxW - Theme.borderPx, boxT + boxH - Theme.borderPx)
        canvas.translate(boxL, boxT)
        canvas.scale(scale, scale)
        drawScaledMockHome(canvas, virtualW, virtualH, design)
        canvas.restore()

        // Dock card
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = Theme.bg
        canvas.drawRect(dockL, dockT, dockR, dockB, fillPaint)
        DrawKit.drawCrispBorder(canvas, dockL, dockT, dockR, dockB, Theme.borderPx, Theme.fgStrokePaint)

        val innerL = dockL + pad
        var cy = dockT + pad
        if (candidate != null) {
            Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
            canvas.drawText("Layout · ${design.label}", innerL, cy - textPaint.ascent(), textPaint)
            cy += Theme.dp(28f)
            val gap = Theme.dp(8f)
            val half = (innerW - gap) / 2f
            val rowH = Theme.dp(42f)
            listOf("KEEP MINE", "USE THEME").forEachIndexed { index, label ->
                val left = innerL + index * (half + gap)
                val useDefault = index == 1
                drawDockBtn(canvas, RectF(left, cy, left + half, cy + rowH), label, useThemeLayout == useDefault) {
                    useThemeLayout = useDefault
                    Theme.apply(prefs, preview = candidate, previewDesign = selectedDesign)
                    invalidate()
                }
            }
            cy += rowH + Theme.dp(12f)
            if (candidate.pairedBackdropId != null) {
                Fonts.applyMono(textPaint, Theme.dp(13f), Theme.fg)
                canvas.drawText("Wallpaper · ${HomeStyles.find(style).label}", innerL, cy - textPaint.ascent(), textPaint)
                cy += Theme.dp(20f)
                listOf("KEEP MINE", "USE THEME").forEachIndexed { index, label ->
                    val left = innerL + index * (half + gap)
                    val paired = index == 1
                    drawDockBtn(canvas, RectF(left, cy, left + half, cy + rowH), label, useThemeWallpaper == paired) {
                        useThemeWallpaper = paired
                        invalidate()
                    }
                }
                cy += rowH + Theme.dp(8f)
            }
            drawDockBtn(canvas, RectF(innerL, cy, innerL + innerW, dockB - pad), "APPLY THEME", true) {
                prefs.rememberLook()
                prefs.themeId = candidate.id
                prefs.homeDesignOverride = if (useThemeLayout) "auto" else selectedDesign.key
                if (useThemeWallpaper) candidate.pairedBackdropId?.let { prefs.homeStyleId = it }
                host.pop()
                host.applyThemeAndRefresh()
            }
            return
        }
        val isExplicit = prefs.homeDesignOverride == design.key
        val autoDesign = Theme.findTheme(prefs.themeId).homeDesign
        val badge = statusMessage ?: when {
            isExplicit -> "LOCKED LAYOUT"
            prefs.homeDesignOverride == "auto" && autoDesign == design -> "THEME DEFAULT"
            else -> "PREVIEW"
        }

        Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
        val nFm = textPaint.fontMetrics
        val badgeColor = if (isExplicit) Theme.fg else Theme.dim
        canvas.drawText(design.note, innerL, cy - nFm.ascent, textPaint)
        cy += Theme.dp(18f)

        Fonts.applyPixel(textPaint, Theme.dp(9.5f), badgeColor, 0.08f)
        val bFm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, badge, innerL, cy - bFm.ascent, textPaint)
        cy += Theme.dp(16f)

        // Live Apps Position segmented toggle (TOP | BOTTOM)
        Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.1f)
        val pFm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, "APPS POSITION", innerL, cy - pFm.ascent, textPaint)
        cy += Theme.dp(18f)

        val posOpts = listOf("TOP", "BOTTOM")
        val segW = innerW / 2f
        val selPos = if (prefs.homeAppsAlignBottom) 1 else 0
        DrawKit.drawCrispBorder(canvas, innerL, cy, innerL + innerW, cy + segH, Theme.borderPx, Theme.fgStrokePaint)
        for (i in 0..1) {
            val sl = innerL + i * segW
            val sr = sl + segW
            val active = (i == selPos)
            if (active) {
                fillPaint.color = Theme.fg
                canvas.drawRect(sl, cy, sr, cy + segH, fillPaint)
            } else if (i > 0) {
                canvas.drawLine(sl, cy, sl, cy + segH, Theme.fgStrokePaint)
            }
            Fonts.applyPixel(textPaint, Theme.dp(10f), if (active) Theme.ink else Theme.fg, 0.08f)
            val lFm = textPaint.fontMetrics
            textPaint.textAlign = Paint.Align.CENTER
            Fonts.drawPixelText(canvas, posOpts[i], (sl + sr) * 0.5f, cy + segH * 0.5f - (lFm.ascent + lFm.descent) * 0.5f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            hitZones.add(RectF(sl, cy - Theme.dp(4f), sr, cy + segH + Theme.dp(4f)) to {
                val wantBottom = (i == 1)
                if (prefs.homeAppsAlignBottom != wantBottom) {
                    prefs.rememberLook()
                    prefs.homeAppsAlignBottom = wantBottom
                    statusMessage = if (wantBottom) "APPS MOVED TO BOTTOM" else "APPS MOVED TO TOP"
                    invalidate()
                }
            })
        }
        cy += segH + Theme.dp(10f)

        // Action row: < | AUTO | APPLY | >
        val gap = Theme.dp(6f)
        val navW = Theme.dp(40f)
        val midAvail = (innerW - navW * 2f - gap * 3f).coerceAtLeast(80f)
        val autoW = midAvail * 0.44f
        val applyW = midAvail * 0.56f

        drawDockBtn(canvas, RectF(innerL, cy, innerL + navW, cy + btnH), "<", filled = false) {
            currentIdx = (currentIdx - 1 + HomeDesign.entries.size) % HomeDesign.entries.size
            statusMessage = null
            invalidate()
        }
        val autoL = innerL + navW + gap
        drawDockBtn(canvas, RectF(autoL, cy, autoL + autoW, cy + btnH), "BY THEME", filled = prefs.homeDesignOverride == "auto") {
            prefs.rememberLook()
            prefs.homeDesignOverride = "auto"
            host.applyThemeAndRefresh()
            statusMessage = "FOLLOWING THEME (${Theme.findTheme(prefs.themeId).homeDesign.label.uppercase()})"
            invalidate()
        }
        val applyL = autoL + autoW + gap
        drawDockBtn(canvas, RectF(applyL, cy, applyL + applyW, cy + btnH), "USE LAYOUT", filled = isExplicit) {
            prefs.rememberLook()
            prefs.homeDesignOverride = design.key
            host.applyThemeAndRefresh()
            statusMessage = "${design.label.uppercase()} APPLIED"
            invalidate()
        }
        val nextL = applyL + applyW + gap
        drawDockBtn(canvas, RectF(nextL, cy, innerL + innerW, cy + btnH), ">", filled = false) {
            currentIdx = (currentIdx + 1) % HomeDesign.entries.size
            statusMessage = null
            invalidate()
        }
    }

    private fun drawScaledMockHome(canvas: Canvas, vw: Float, vh: Float, design: HomeDesign) {
        val margin = Theme.homeMarginH
        val contentW = vw - margin * 2f
        val dateStr = SimpleDateFormat("EEE MMM d", Locale.US).format(Date())
        val searchH = Theme.dp(42f)
        val searchRect = RectF(margin, vh - Theme.dp(14f) - searchH, vw - margin, vh - Theme.dp(14f))
        RetroHomeRenderer.drawRetroSearchBar(canvas, searchRect, design.chrome, appRepo.totalLaunchableCount().coerceAtLeast(42), textPaint, iconPaint)
        val zoneBot = searchRect.top - Theme.dp(16f)

        val ruleY = if (design.usesSignatureHeader) {
            SignatureHome.header(canvas, design, margin, Theme.dp(14f), contentW, null)
        } else RetroHomeRenderer.drawHomeHeader(
            canvas = canvas,
            w = vw,
            margin = margin,
            headerTop = Theme.dp(14f),
            design = design.chrome,
            dateStr = dateStr,
            weatherShort = "27°",
            weatherFull = "27°C / 80°F",
            batteryTempC = 32f,
            weatherEnabled = true,
            showPhoneTemp = true,
            tempUnit = TempUnit.C,
            textPaint = textPaint,
            drawPaint = iconPaint,
            settingsRectOut = null,
            tempRectOut = null,
        )

        val realApps = appRepo.appsForPage(0)
        val renderApps = if (realApps.isNotEmpty()) {
            realApps.take(8).map { HomeAppRenderItem(it.packageName, it.displayLabel, appRepo.iconOverride(it.key)) }
        } else {
            sampleApps
        }
        val mockMetrics = listOf(
            HomeMetricRenderItem("LOCAL", "22:14", 1, 0),
            HomeMetricRenderItem("STEPS", "4,120", 3, 0),
            HomeMetricRenderItem("SCREEN TIME", "1h 24m", 1, 0),
        )

        if (design == HomeDesign.SPLIT_DECK || design == HomeDesign.RAIL_LEFT) {
            val deckZoneTop = (ruleY + Theme.borderPx + Theme.dp(11f)).roundToInt().toFloat()
            val availH = (zoneBot - deckZoneTop).coerceAtLeast(80f)
            val isSpine = (design == HomeDesign.RAIL_LEFT)
            val stackW = (contentW * (if (isSpine) 0.30f else 0.36f)).roundToInt().toFloat()
            val rightL = margin + stackW + Theme.dp(10f)
            val rightW = (vw - margin - rightL).coerceAtLeast(60f)
            val stackH = if (isSpine) RetroHomeRenderer.measureVerticalSpineHeight(mockMetrics.size) else RetroHomeRenderer.measureVerticalInfoStackHeight(mockMetrics.size)
            val appMetrics = RetroHomeRenderer.measureAppsBlock(design, renderApps.size, availH, hasWidgets = false, isSplitSide = true, apps = renderApps, blockW = rightW, textPaint = textPaint)
            val layout = HomeLayoutMath.splitDeckLayout(deckZoneTop, zoneBot, stackH, appMetrics.totalHeight, prefs.homeAppsAlignBottom, Theme.dp(8f))
            if (isSpine) {
                RetroHomeRenderer.drawVerticalSpineMetrics(canvas, margin, stackW, layout[0], mockMetrics, textPaint, iconPaint, null)
            } else {
                RetroHomeRenderer.drawVerticalInfoStack(canvas, margin, stackW, layout[0], mockMetrics, textPaint, null)
            }
            RetroHomeRenderer.drawAppsBlock(canvas, rightL, rightW, layout[1], design, renderApps, appMetrics, false, -1, textPaint, iconPaint, bitmapPaint, null)
            drawEmptyWidgetHint(canvas, margin, contentW, layout[2], layout[3])
        } else if (design == HomeDesign.BOTTOM_HUD) {
            val upperTop = (ruleY + Theme.borderPx + Theme.dp(12f)).roundToInt().toFloat()
            val hudH = RetroHomeRenderer.measureBottomHudHeight()
            val availUpperH = (zoneBot - hudH - Theme.dp(8f) - upperTop).coerceAtLeast(Theme.homeRowPitch)
            val appMetrics = RetroHomeRenderer.measureAppsBlock(design, renderApps.size, availUpperH, hasWidgets = true, isSplitSide = false, apps = renderApps, blockW = contentW, textPaint = textPaint)
            val layout = HomeLayoutMath.bottomHudLayout(upperTop, zoneBot, hudH, appMetrics.totalHeight, prefs.homeAppsAlignBottom, Theme.dp(8f))
            RetroHomeRenderer.drawAppsBlock(canvas, margin, contentW, layout[0], design, renderApps, appMetrics, false, -1, textPaint, iconPaint, bitmapPaint, null)
            drawEmptyWidgetHint(canvas, margin, contentW, layout[1], layout[2])
            RetroHomeRenderer.drawBottomHudTelemetry(canvas, margin, contentW, layout[3], dateStr, "27°", mockMetrics, textPaint, iconPaint, null)
        } else {
            val boxTop = (ruleY + Theme.borderPx + Theme.dp(11f)).roundToInt().toFloat()
            val boxBot = if (design.usesSignatureHeader) ruleY else RetroHomeRenderer.drawHorizontalInfoStrip(canvas, margin, contentW, boxTop, design.chrome, mockMetrics, textPaint, iconPaint, null)
            val zoneTop = boxBot + Theme.dp(16f)
            val availH = (zoneBot - zoneTop).coerceAtLeast(Theme.homeRowPitch)
            val appMetrics = RetroHomeRenderer.measureAppsBlock(design, renderApps.size, availH, hasWidgets = true, isSplitSide = false, apps = renderApps, blockW = contentW, textPaint = textPaint)
            val (emptyTop, emptyBot) = HomeLayoutMath.emptyZone(zoneTop, zoneBot, appMetrics.totalHeight, prefs.homeAppsAlignBottom, Theme.dp(8f))
            val appsTop = HomeLayoutMath.appsTop(zoneTop, zoneBot, appMetrics.totalHeight, prefs.homeAppsAlignBottom)
            RetroHomeRenderer.drawAppsBlock(canvas, margin, contentW, appsTop, design, renderApps, appMetrics, false, -1, textPaint, iconPaint, bitmapPaint, null)
            drawEmptyWidgetHint(canvas, margin, contentW, emptyTop, emptyBot)
        }
    }

    private fun drawEmptyWidgetHint(canvas: Canvas, margin: Float, contentW: Float, emptyTop: Float, emptyBot: Float) {
        val h = emptyBot - emptyTop
        if (h < Theme.dp(42f)) return
        val midTop = emptyTop + Theme.dp(6f)
        val midBot = (midTop + min(h - Theme.dp(12f), Theme.dp(54f)))
        DrawKit.drawDottedHLine(canvas, margin, margin + contentW, midTop, Theme.dottedStep, Theme.dimPaint)
        DrawKit.drawDottedHLine(canvas, margin, margin + contentW, midBot, Theme.dottedStep, Theme.dimPaint)
        Fonts.applyPixel(textPaint, Theme.dp(9f), Theme.dim, 0.12f)
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, "WIDGET SPACE", margin + contentW * 0.5f, (midTop + midBot) * 0.5f - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawDockBtn(canvas: Canvas, rect: RectF, label: String, filled: Boolean, onTap: () -> Unit) {
        if (filled) {
            fillPaint.style = Paint.Style.FILL
            fillPaint.color = Theme.fg
            canvas.drawRect(rect, fillPaint)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.ink, 0.08f)
        } else {
            DrawKit.drawCrispBorder(canvas, rect.left, rect.top, rect.right, rect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.fg, 0.08f)
        }
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, label, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        hitZones.add(RectF(rect.left, rect.top - Theme.dp(4f), rect.right, rect.bottom + Theme.dp(4f)) to onTap)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x; downY = y; moved = false; return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop) moved = true
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    for (i in hitZones.indices.reversed()) {
                        if (hitZones[i].first.contains(x, y)) {
                            hitZones[i].second()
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

/**
 * Full-screen interactive live showcase for [IconStyle] (Pixel, Keycap, Invert, Dither, Outline).
 */
class IconStylePreviewScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    initialStyle: IconStyle,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val fillPaint = Paint()
    private val bitmapPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var topInset = 0
    private var bottomInset = 0
    private var currentIdx: Int = IconStyle.entries.indexOf(initialStyle).coerceAtLeast(0)
    private var statusMessage: String? = null

    private val backRect = RectF()
    private val hitZones = ArrayList<Pair<RectF, () -> Unit>>()
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    private val showcaseIcons = listOf(
        "phone" to "Phone",
        "messages" to "Messages",
        "camera" to "Camera",
        "music" to "Music",
        "mail" to "Mail",
        "calendar" to "Calendar",
        "notes" to "Notes",
        "code" to "Code",
        "gamepad" to "Games",
        "heart" to "Health",
        "sun" to "Weather",
        "settings" to "Settings",
    )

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

        hitZones.clear()
        val style = IconStyle.entries[currentIdx]

        canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)
        HomeStyles.getBackdropBitmap(prefs.homeStyleId, width, height, prefs.homeStyleStrength)?.let {
            canvas.drawBitmap(it, 0f, 0f, null)
        }

        val hdrBottom = DrawKit.drawHeader(canvas, w, topInset, "Icons · ${style.label}", true, textPaint, iconPaint, backRect)
        hitZones.add(RectF(backRect) to { host.pop() })

        val margin = Theme.screenMarginH
        val countBadge = "${currentIdx + 1}/${IconStyle.entries.size}"
        Fonts.applyPixel(textPaint, Theme.dp(10f), Theme.dim, 0.1f)
        val cFm = textPaint.fontMetrics
        val hdrCy = topInset + Theme.dp(8f) + Theme.dp(46f) * 0.5f
        textPaint.textAlign = Paint.Align.RIGHT
        Fonts.drawPixelText(canvas, countBadge, w - margin, hdrCy - (cFm.ascent + cFm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        val pad = Theme.dp(12f)
        val dockL = margin
        val dockR = w - margin
        val innerW = (dockR - dockL) - pad * 2f
        val btnH = Theme.dp(36f)
        val dockH = pad * 2f + Theme.dp(42f) + btnH
        val dockB = h - bottomInset - Theme.dp(12f)
        val dockT = dockB - dockH

        // Showcase card in middle viewport
        val cardT = hdrBottom + Theme.dp(14f)
        val cardB = (dockT - Theme.dp(14f)).coerceAtLeast(cardT + Theme.dp(160f))
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = Theme.bg
        canvas.drawRect(margin, cardT, w - margin, cardB, fillPaint)
        DrawKit.drawCrispBorder(canvas, margin, cardT, w - margin, cardB, Theme.borderPx, Theme.fgStrokePaint)

        val cardPad = Theme.dp(14f)
        val gridL = margin + cardPad
        val gridW = w - margin * 2f - cardPad * 2f
        var cy = cardT + cardPad

        Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.dim, 0.14f)
        Fonts.drawPixelText(canvas, "HOME GRID SIZE (${Theme.homeIconSize}PX)", gridL, cy + Theme.dp(10f), textPaint)
        cy += Theme.dp(22f)

        val cols = 4
        val colW = gridW / cols
        val iconSz = Theme.homeIconSize
        val rowPitch = Theme.dp(74f)
        for (i in showcaseIcons.indices) {
            val r = i / cols
            val c = i % cols
            val cx = gridL + c * colW + colW * 0.5f
            val iy = cy + r * rowPitch
            if (iy + rowPitch > cardB - Theme.dp(48f)) break
            val (id, label) = showcaseIcons[i]
            val bmp = Icons.getBitmap("", label, id, iconSz, style)
            canvas.drawBitmap(bmp, (cx - iconSz * 0.5f).roundToInt().toFloat(), iy.roundToInt().toFloat(), bitmapPaint)

            Fonts.applyMono(textPaint, Theme.homeLabelTextPx, Theme.homeLabel)
            textPaint.textAlign = Paint.Align.CENTER
            val fm = textPaint.fontMetrics
            canvas.drawText(label, cx, iy + iconSz + Theme.dp(5f) - fm.ascent, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        // Miniature row near bottom of card
        val miniLabelY = cardB - cardPad - Theme.dp(34f)
        DrawKit.drawDottedHLine(canvas, gridL, gridL + gridW, miniLabelY - Theme.dp(8f), Theme.dottedStep, Theme.dimPaint)
        Fonts.applyPixel(textPaint, Theme.dp(8.5f), Theme.dim, 0.14f)
        Fonts.drawPixelText(canvas, "ESSENTIALS / FOLDER SIZE", gridL, miniLabelY + Theme.dp(8f), textPaint)
        val miniSz = Theme.essIconSize.coerceAtLeast(24)
        val miniY = miniLabelY + Theme.dp(16f)
        val stepX = gridW / 6f
        for (i in 0 until 6) {
            val (id, label) = showcaseIcons[i]
            val cx = gridL + i * stepX + stepX * 0.5f
            val bmp = Icons.getBitmap("", label, id, miniSz, style)
            canvas.drawBitmap(bmp, (cx - miniSz * 0.5f).roundToInt().toFloat(), miniY.roundToInt().toFloat(), bitmapPaint)
        }

        // Control dock
        fillPaint.color = Theme.bg
        canvas.drawRect(dockL, dockT, dockR, dockB, fillPaint)
        DrawKit.drawCrispBorder(canvas, dockL, dockT, dockR, dockB, Theme.borderPx, Theme.fgStrokePaint)

        val innerL = dockL + pad
        var dy = dockT + pad
        Fonts.applyMono(textPaint, Theme.dp(12f), Theme.fg)
        val sFm = textPaint.fontMetrics
        canvas.drawText(style.note, innerL, dy - sFm.ascent, textPaint)
        dy += Theme.dp(18f)

        val isActive = prefs.iconStyle == style
        val badge = statusMessage ?: if (isActive) "ACTIVE ICON STYLE" else "PREVIEW"
        Fonts.applyPixel(textPaint, Theme.dp(9.5f), if (isActive) Theme.fg else Theme.dim, 0.08f)
        val bFm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, badge, innerL, dy - bFm.ascent, textPaint)
        dy += Theme.dp(18f)

        val gap = Theme.dp(8f)
        val navW = Theme.dp(46f)
        val applyW = (innerW - navW * 2f - gap * 2f).coerceAtLeast(80f)
        drawDockBtn(canvas, RectF(innerL, dy, innerL + navW, dy + btnH), "<", filled = false) {
            currentIdx = (currentIdx - 1 + IconStyle.entries.size) % IconStyle.entries.size
            statusMessage = null
            invalidate()
        }
        val appL = innerL + navW + gap
        drawDockBtn(canvas, RectF(appL, dy, appL + applyW, dy + btnH), "APPLY ICON STYLE", filled = isActive) {
            prefs.rememberLook()
            prefs.iconStyle = style
            host.applyThemeAndRefresh()
            statusMessage = "${style.label.uppercase()} APPLIED"
            invalidate()
        }
        val nextL = appL + applyW + gap
        drawDockBtn(canvas, RectF(nextL, dy, innerL + innerW, dy + btnH), ">", filled = false) {
            currentIdx = (currentIdx + 1) % IconStyle.entries.size
            statusMessage = null
            invalidate()
        }
    }

    private fun drawDockBtn(canvas: Canvas, rect: RectF, label: String, filled: Boolean, onTap: () -> Unit) {
        if (filled) {
            fillPaint.style = Paint.Style.FILL
            fillPaint.color = Theme.fg
            canvas.drawRect(rect, fillPaint)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.ink, 0.08f)
        } else {
            DrawKit.drawCrispBorder(canvas, rect.left, rect.top, rect.right, rect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.fg, 0.08f)
        }
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, label, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        hitZones.add(RectF(rect.left, rect.top - Theme.dp(4f), rect.right, rect.bottom + Theme.dp(4f)) to onTap)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x; downY = y; moved = false; return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop) moved = true
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    for (i in hitZones.indices.reversed()) {
                        if (hitZones[i].first.contains(x, y)) {
                            hitZones[i].second()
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

/**
 * Interactive retro canvas pad for testing letter recognition (P, W, C, I, etc.)
 * or recording a custom hand-drawn shape bound to a shortcut letter.
 */
class DrawGesturePadScreen(
    context: Context,
    private val host: LauncherHost,
    private val prefs: Prefs,
    private val appRepo: AppRepo,
    private val recordForLetter: String?,
) : View(context), Screen {

    override val view: View get() = this

    private val textPaint = TextPaint()
    private val iconPaint = Paint()
    private val fillPaint = Paint()
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.SQUARE
        strokeJoin = Paint.Join.MITER
    }
    private val trailPath = Path()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var topInset = 0
    private var bottomInset = 0

    private val strokes = ArrayList<ArrayList<DrawGestureRecognizer.StrokePt>>()
    private val padRect = RectF()
    private val backRect = RectF()
    private val hitZones = ArrayList<Pair<RectF, () -> Unit>>()

    private var drawingInPad = false
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private fun savedCount(): Int =
        if (recordForLetter == null) 0 else DrawGestureRecognizer.decodeInstanceList(prefs.customDrawTemplates[recordForLetter.uppercase()]).size

    private var statusText: String = if (recordForLetter != null) {
        val cnt = DrawGestureRecognizer.decodeInstanceList(prefs.customDrawTemplates[recordForLetter.uppercase()]).size
        "$cnt/8 variations saved · draw & tap ADD SHAPE"
    } else {
        "${prefs.gestureSensitivity.name} · Try a letter or shape"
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

        hitZones.clear()
        canvas.drawRect(0f, 0f, w, h, Theme.bgPaint)

        val title = if (recordForLetter != null) "Record '$recordForLetter'" else "Test Draw Board"
        val hdrBottom = DrawKit.drawHeader(canvas, w, topInset, title, true, textPaint, iconPaint, backRect)
        hitZones.add(RectF(backRect) to { host.pop() })

        val margin = Theme.screenMarginH
        val pad = Theme.dp(12f)
        val btnH = Theme.dp(36f)
        val dockH = pad * 2f + Theme.dp(24f) + btnH
        val dockB = h - bottomInset - Theme.dp(12f)
        val dockT = dockB - dockH

        val padTop = hdrBottom + Theme.dp(12f)
        val padBot = (dockT - Theme.dp(12f)).coerceAtLeast(padTop + Theme.dp(140f))
        padRect.set(margin, padTop, w - margin, padBot)

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = Theme.dim
        fillPaint.alpha = 18
        canvas.drawRect(padRect, fillPaint)
        fillPaint.alpha = 255
        DrawKit.drawCrispBorder(canvas, padRect.left, padRect.top, padRect.right, padRect.bottom, Theme.borderPx, Theme.fgStrokePaint)

        // Subtle crosshair guide inside draw pad
        DrawKit.drawDottedHLine(canvas, padRect.left + Theme.dp(8f), padRect.right - Theme.dp(8f), padRect.centerY(), Theme.dottedStep * 1.5f, Theme.dimPaint)
        DrawKit.drawDottedVLine(canvas, padRect.centerX(), padRect.top + Theme.dp(8f), padRect.bottom - Theme.dp(8f), Theme.dottedStep * 1.5f, Theme.dimPaint)

        if (strokes.isEmpty()) {
            Fonts.applyPixel(textPaint, Theme.dp(10f), Theme.dim, 0.14f)
            textPaint.textAlign = Paint.Align.CENTER
            val prompt = if (recordForLetter != null) "SKETCH '$recordForLetter' VARIATION HERE" else "DRAW HERE (P · W · C · I)"
            Fonts.drawPixelText(canvas, prompt, padRect.centerX(), padRect.centerY() - Theme.dp(10f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        } else {
            trailPaint.color = Theme.fg
            trailPaint.strokeWidth = Theme.dp(4f)
            for (s in strokes) {
                if (s.size < 2) continue
                trailPath.reset()
                trailPath.moveTo(s[0].x, s[0].y)
                for (i in 1 until s.size) trailPath.lineTo(s[i].x, s[i].y)
                canvas.drawPath(trailPath, trailPaint)
            }
        }

        // Control dock
        val dockL = margin
        val dockR = w - margin
        val innerW = (dockR - dockL) - pad * 2f
        val innerL = dockL + pad
        DrawKit.drawCrispBorder(canvas, dockL, dockT, dockR, dockB, Theme.borderPx, Theme.fgStrokePaint)

        Fonts.applyMono(textPaint, Theme.dp(11.5f), Theme.fg)
        val sFm = textPaint.fontMetrics
        canvas.drawText(android.text.TextUtils.ellipsize(statusText, textPaint, innerW, android.text.TextUtils.TruncateAt.END).toString(), innerL, dockT + pad - sFm.ascent, textPaint)

        val btnY = dockT + pad + Theme.dp(24f)
        val gap = Theme.dp(8f)
        if (recordForLetter != null) {
            val halfW = (innerW - gap) * 0.5f
            drawDockBtn(canvas, RectF(innerL, btnY, innerL + halfW, btnY + btnH), "CLEAR", filled = false) {
                strokes.clear()
                statusText = "${savedCount()}/8 saved · draw '$recordForLetter' variation"
                invalidate()
            }
            drawDockBtn(canvas, RectF(innerL + halfW + gap, btnY, innerL + innerW, btnY + btnH), "ADD SHAPE (${savedCount()}/8)", filled = strokes.isNotEmpty()) {
                if (strokes.isNotEmpty()) {
                    val encoded = DrawGestureRecognizer.encodeStrokes(strokes)
                    if (encoded.isNotEmpty()) {
                        val key = recordForLetter.uppercase()
                        val map = prefs.customDrawTemplates.toMutableMap()
                        map[key] = DrawGestureRecognizer.appendCustomInstance(map[key], encoded, maxInstances = 8)
                        prefs.customDrawTemplates = map
                        strokes.clear()
                        statusText = "Added! Now ${savedCount()}/8 variations saved"
                    } else {
                        statusText = "Draw larger · up to 16 strokes"
                    }
                    invalidate()
                }
            }
        } else {
            drawDockBtn(canvas, RectF(innerL, btnY, innerL + innerW, btnY + btnH), "CLEAR PAD", filled = false) {
                strokes.clear()
                statusText = "${prefs.gestureSensitivity.name} · Try a letter or shape"
                invalidate()
            }
        }
    }

    private fun drawDockBtn(canvas: Canvas, rect: RectF, label: String, filled: Boolean, onTap: () -> Unit) {
        if (filled) {
            fillPaint.style = Paint.Style.FILL
            fillPaint.color = Theme.fg
            canvas.drawRect(rect, fillPaint)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.ink, 0.08f)
        } else {
            DrawKit.drawCrispBorder(canvas, rect.left, rect.top, rect.right, rect.bottom, Theme.borderPx, Theme.fgStrokePaint)
            Fonts.applyPixel(textPaint, Theme.dp(9.5f), Theme.fg, 0.08f)
        }
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        Fonts.drawPixelText(canvas, label, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        hitZones.add(RectF(rect.left, rect.top - Theme.dp(4f), rect.right, rect.bottom + Theme.dp(4f)) to onTap)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x; downY = y; moved = false
                if (padRect.contains(x, y)) {
                    drawingInPad = true
                    if (recordForLetter == null && strokes.size >= 4) strokes.clear()
                    val s = ArrayList<DrawGestureRecognizer.StrokePt>()
                    s.add(DrawGestureRecognizer.StrokePt(x, y))
                    strokes.add(s)
                    invalidate()
                } else {
                    drawingInPad = false
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop) moved = true
                if (drawingInPad) {
                    val cur = strokes.lastOrNull()
                    if (cur != null && padRect.contains(x, y)) {
                        if (cur.appendSamples(event, padRect)) invalidate()

                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (drawingInPad) {
                    drawingInPad = false
                    val cur = strokes.lastOrNull()
                    if (cur != null) {
                        val endPt = if (cur.size == 1 && kotlin.math.hypot(x - cur[0].x, y - cur[0].y) < 2f) {
                            DrawGestureRecognizer.StrokePt(x + 2f, y + 2f)
                        } else {
                            DrawGestureRecognizer.StrokePt(x, y)
                        }
                        cur.add(endPt)
                    }
                    if (recordForLetter == null) {
                        val match = DrawGestureRecognizer.recognize(strokes, prefs.drawShortcuts.keys, prefs.customDrawTemplates, sensitivity = prefs.gestureSensitivity)
                        statusText = if (match != null) {
                            val target = appRepo.drawShortcutLabel(match.letter)
                            "Matched '${match.letter}' (${(match.confidence * 100).toInt()}%) -> $target"
                        } else {
                            "No clear match · add a stroke or clear"
                        }
                    } else {
                        statusText = "${strokes.size} stroke(s) captured · tap ADD SHAPE to save"
                    }
                    invalidate()
                    return true
                }
                if (!moved) {
                    for (i in hitZones.indices.reversed()) {
                        if (hitZones[i].first.contains(x, y)) {
                            hitZones[i].second()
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
